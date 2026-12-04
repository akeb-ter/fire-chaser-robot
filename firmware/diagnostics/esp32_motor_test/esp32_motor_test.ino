/*
 * Automated RC Car Fire Chaser - L298N Motor Driver Diagnostic Sketch
 *
 * Tests the L298N Dual H-Bridge + 4x 25GA370 12V DC Gear Motors:
 *   - Left Channel  : IN1 = GPIO 27 (Fwd), IN2 = GPIO 16 (Rev), ENA = GPIO 14 (PWM)
 *   - Right Channel : IN3 = GPIO 17 (Fwd), IN4 = GPIO 18 (Rev), ENB = GPIO 19 (PWM)
 *
 * Supports BOTH wiring modes:
 *   1. 4-Pin Mode (ENA/ENB 5V jumpers installed on L298N) -> full-voltage ON/OFF direction
 *   2. 6-Pin Mode (Jumpers removed, ENA->GPIO14, ENB->GPIO19) -> adjustable PWM speed
 *
 * Pump relay (GPIO 23) and buzzer (GPIO 22) are locked SAFE OFF.
 * Motors remain STOPPED on boot for bench safety; use Serial Monitor (115200 baud)
 * to run individual channel checks, robot directions, or the full auto-sequence.
 */

#include <Arduino.h>

// --- L298N Motor Pins (matches esp32_fire_chaser/config.h) ---
static const int PIN_MOTOR_ENA = 14; // Left channel PWM (optional if ENA 5V jumper is on)
static const int PIN_MOTOR_IN1 = 27; // Left Fwd
static const int PIN_MOTOR_IN2 = 16; // Left Rev
static const int PIN_MOTOR_IN3 = 17; // Right Fwd
static const int PIN_MOTOR_IN4 = 18; // Right Rev
static const int PIN_MOTOR_ENB = 19; // Right channel PWM (optional if ENB 5V jumper is on)

// --- Actuator Safe-Off Pins ---
static const int PIN_RELAY_PUMP = 23;
static const int PIN_BUZZER     = 22;

static const int PWM_FREQ_HZ = 1000;
static const int PWM_RES_BIT = 8;

int pwmSpeed             = 220;   // 0..255 (used if ENA/ENB wired to GPIO14/19)
bool continuousHold      = false; // false = 1500 ms safe burst; true = hold until [x]
unsigned long burstMs    = 1500;
unsigned long motionStartMs = 0;
bool motionActive        = false;
String currentAction     = "STOPPED";

void forceOthersSafeOff() {
    pinMode(PIN_RELAY_PUMP, OUTPUT);
    digitalWrite(PIN_RELAY_PUMP, HIGH); // RELAY_INACTIVE_STATE
    pinMode(PIN_BUZZER, OUTPUT);
    digitalWrite(PIN_BUZZER, LOW);
}

void setChannelPins(int inA, int inB, int enPin, int dirSpeed) {
    if (dirSpeed > 0) {
        digitalWrite(inA, HIGH);
        digitalWrite(inB, LOW);
        ledcWrite(enPin, constrain(dirSpeed, 0, 255));
    } else if (dirSpeed < 0) {
        digitalWrite(inA, LOW);
        digitalWrite(inB, HIGH);
        ledcWrite(enPin, constrain(-dirSpeed, 0, 255));
    } else {
        digitalWrite(inA, LOW);
        digitalWrite(inB, LOW);
        ledcWrite(enPin, 0);
    }
}

void driveMotors(int leftSpeed, int rightSpeed, const char* label) {
    setChannelPins(PIN_MOTOR_IN1, PIN_MOTOR_IN2, PIN_MOTOR_ENA, leftSpeed);
    setChannelPins(PIN_MOTOR_IN3, PIN_MOTOR_IN4, PIN_MOTOR_ENB, rightSpeed);

    currentAction = label;
    motionActive  = (leftSpeed != 0 || rightSpeed != 0);
    motionStartMs = millis();

    Serial.printf("[MOTOR] %-18s | L=%+4d (IN1=%d IN2=%d) | R=%+4d (IN3=%d IN4=%d) | Mode=%s\n",
                  label,
                  leftSpeed, digitalRead(PIN_MOTOR_IN1), digitalRead(PIN_MOTOR_IN2),
                  rightSpeed, digitalRead(PIN_MOTOR_IN3), digitalRead(PIN_MOTOR_IN4),
                  continuousHold ? "HOLD" : "1.5s BURST");
}

void stopAllMotors(bool logStop = true) {
    setChannelPins(PIN_MOTOR_IN1, PIN_MOTOR_IN2, PIN_MOTOR_ENA, 0);
    setChannelPins(PIN_MOTOR_IN3, PIN_MOTOR_IN4, PIN_MOTOR_ENB, 0);
    motionActive  = false;
    currentAction = "STOPPED";
    if (logStop) {
        Serial.println(F("[MOTOR] STOPPED (IN1=0 IN2=0 IN3=0 IN4=0, ENA=0 ENB=0)"));
    }
}

void printHelp() {
    Serial.println();
    Serial.println(F("=================================================================="));
    Serial.println(F("  FIRE CHASER ESP32 - L298N MOTOR DRIVER DIAGNOSTIC TEST"));
    Serial.println(F("=================================================================="));
    Serial.println(F("  Pins (matches config.h):"));
    Serial.printf("    LEFT  Motors : IN1=GPIO%d  IN2=GPIO%d  ENA=GPIO%d (or 5V jumper)\n",
                  PIN_MOTOR_IN1, PIN_MOTOR_IN2, PIN_MOTOR_ENA);
    Serial.printf("    RIGHT Motors : IN3=GPIO%d  IN4=GPIO%d  ENB=GPIO%d (or 5V jumper)\n",
                  PIN_MOTOR_IN3, PIN_MOTOR_IN4, PIN_MOTOR_ENB);
    Serial.printf("  PWM Speed      : %d / 255 (6-pin ENA/ENB mode)\n", pwmSpeed);
    Serial.printf("  Run Mode       : %s\n",
                  continuousHold ? "CONTINUOUS HOLD (press [x] or Space to stop)"
                                 : "SAFE 1.5s BURST (auto-stops after 1.5s)");
    Serial.println(F("  NOTE: Lift wheels off desk & turn ON 12V 3S battery/L298N power!"));
    Serial.println(F("------------------------------------------------------------------"));
    Serial.println(F("  Commands (115200 baud):"));
    Serial.println(F("    [w] Forward  (Left + Right Fwd)"));
    Serial.println(F("    [s] Backward (Left + Right Rev)"));
    Serial.println(F("    [a] Skid Turn Left  (Left Rev, Right Fwd)"));
    Serial.println(F("    [d] Skid Turn Right (Left Fwd, Right Rev)"));
    Serial.println(F("    [1] Left Motors ONLY Forward    [2] Left Motors ONLY Reverse"));
    Serial.println(F("    [3] Right Motors ONLY Forward   [4] Right Motors ONLY Reverse"));
    Serial.println(F("    [t] Run full 4-step bench test (LF -> LR -> RF -> RR -> FWD -> STOP)"));
    Serial.println(F("    [m] Toggle 1.5s Burst vs Continuous Hold mode"));
    Serial.println(F("    [+] / [-] Adjust ENA/ENB PWM speed (+/-25)"));
    Serial.println(F("    [x] / [Space] EMERGENCY STOP"));
    Serial.println(F("    [h] Print menu"));
    Serial.println(F("=================================================================="));
}

void runTimedStep(int leftSpeed, int rightSpeed, const char* label, unsigned long ms) {
    bool prevHold = continuousHold;
    continuousHold = true;
    driveMotors(leftSpeed, rightSpeed, label);
    unsigned long t0 = millis();
    while (millis() - t0 < ms) {
        if (Serial.available() > 0) {
            char abortKey = (char)Serial.read();
            if (abortKey == 'x' || abortKey == 'X' || abortKey == ' ') {
                continuousHold = prevHold;
                stopAllMotors(true);
                Serial.println(F("[TEST] Aborted by user!"));
                return;
            }
        }
        delay(10);
    }
    stopAllMotors(false);
    continuousHold = prevHold;
    delay(450);
}

void runFullSequence() {
    Serial.println(F("\n[TEST] Starting 5-step L298N sequence (press [x] or Space anytime to abort)..."));
    runTimedStep( pwmSpeed,         0, "1/5 LEFT FWD",  1100);
    if (!Serial.available()) runTimedStep(-pwmSpeed,         0, "2/5 LEFT REV",  1100);
    if (!Serial.available()) runTimedStep(        0,  pwmSpeed, "3/5 RIGHT FWD", 1100);
    if (!Serial.available()) runTimedStep(        0, -pwmSpeed, "4/5 RIGHT REV", 1100);
    if (!Serial.available()) runTimedStep( pwmSpeed,  pwmSpeed, "5/5 BOTH FWD",  1100);
    stopAllMotors(true);
    Serial.println(F("[TEST] Sequence complete.\n"));
}

void handleSerialCommands() {
    while (Serial.available() > 0) {
        char cmd = (char)Serial.read();
        if (cmd == '\r' || cmd == '\n') continue;

        switch (cmd) {
            case 'w':
            case 'W':
                driveMotors(pwmSpeed, pwmSpeed, "FORWARD");
                break;
            case 's':
            case 'S':
                driveMotors(-pwmSpeed, -pwmSpeed, "BACKWARD");
                break;
            case 'a':
            case 'A':
                driveMotors(-pwmSpeed, pwmSpeed, "TURN LEFT");
                break;
            case 'd':
            case 'D':
                driveMotors(pwmSpeed, -pwmSpeed, "TURN RIGHT");
                break;
            case '1':
                driveMotors(pwmSpeed, 0, "LEFT ONLY FWD");
                break;
            case '2':
                driveMotors(-pwmSpeed, 0, "LEFT ONLY REV");
                break;
            case '3':
                driveMotors(0, pwmSpeed, "RIGHT ONLY FWD");
                break;
            case '4':
                driveMotors(0, -pwmSpeed, "RIGHT ONLY REV");
                break;
            case 't':
            case 'T':
                runFullSequence();
                break;
            case 'm':
            case 'M':
                stopAllMotors(false);
                continuousHold = !continuousHold;
                Serial.printf("[CFG] Run mode -> %s\n",
                              continuousHold ? "CONTINUOUS HOLD" : "SAFE 1.5s BURST");
                break;
            case '+':
            case '=':
                pwmSpeed = constrain(pwmSpeed + 25, 80, 255);
                Serial.printf("[CFG] PWM Speed -> %d / 255\n", pwmSpeed);
                break;
            case '-':
            case '_':
                pwmSpeed = constrain(pwmSpeed - 25, 80, 255);
                Serial.printf("[CFG] PWM Speed -> %d / 255\n", pwmSpeed);
                break;
            case 'x':
            case 'X':
            case ' ':
            case '0':
                stopAllMotors(true);
                break;
            case 'h':
            case 'H':
            case '?':
                printHelp();
                break;
            default:
                Serial.printf("[?] Unknown command '%c'. Send [h] for help.\n", cmd);
                break;
        }
    }
}

void setup() {
    forceOthersSafeOff();

    pinMode(PIN_MOTOR_IN1, OUTPUT);
    pinMode(PIN_MOTOR_IN2, OUTPUT);
    pinMode(PIN_MOTOR_IN3, OUTPUT);
    pinMode(PIN_MOTOR_IN4, OUTPUT);

    ledcAttach(PIN_MOTOR_ENA, PWM_FREQ_HZ, PWM_RES_BIT);
    ledcAttach(PIN_MOTOR_ENB, PWM_FREQ_HZ, PWM_RES_BIT);

    stopAllMotors(false);

    Serial.begin(115200);
    delay(800);

    printHelp();
    stopAllMotors(true);
}

void loop() {
    handleSerialCommands();

    if (motionActive && !continuousHold) {
        if (millis() - motionStartMs >= burstMs) {
            Serial.println(F("[SAFE] 1.5s burst finished -> auto-stopping."));
            stopAllMotors(true);
        }
    }

    delay(5);
}
