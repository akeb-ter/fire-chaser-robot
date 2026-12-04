/*
 * Automated RC Car Fire Chaser - 360-Degree Continuous Servo Test & Calibrator
 *
 * Designed for 360-degree continuous-rotation servos on GPIO 21 (50 Hz PWM):
 *   - ~1500 us = STOP (adjustable with +/- to remove slow creep)
 *   - <1500 us = Spin direction A (Left)
 *   - >1500 us = Spin direction B (Right)
 *
 * Pump relay, buzzer, and L298N motor pins are locked SAFE OFF.
 * Runs a brief gentle 1-shot left/right nudge on boot, then accepts live
 * Serial Monitor commands (115200 baud) to calibrate STOP us & timed sweeps.
 */

#include <Arduino.h>
#include <ESP32Servo.h>

// --- Servo & Safety Pins (matches esp32_fire_chaser/config.h) ---
static const int PIN_SERVO_NOZZLE = 21;
static const int PIN_RELAY_PUMP   = 23;
static const int PIN_BUZZER       = 22;
static const int PIN_MOTOR_IN1    = 27;
static const int PIN_MOTOR_IN2    = 16;
static const int PIN_MOTOR_IN3    = 17;
static const int PIN_MOTOR_IN4    = 18;

Servo nozzleServo;

// --- 360 Calibration & Sweep Parameters ---
int stopUs           = 1500; // Neutral stop pulse (tune with +/- until shaft stops moving)
int currentUs        = 1500;
int speedOffsetUs    = 110;  // Gentle speed delta (+/-110 us from stopUs)
int sweepHalfTimeMs  = 350;  // Time spent moving each direction per sweep stroke
int pauseBetweenMs   = 150;  // Pause at stopUs between reversals

bool servoAttached   = false;
bool sweeping        = false;
int sweepPhase       = 0;    // 0:Left, 1:Pause, 2:Right, 3:Pause
unsigned long phaseStartMs = 0;
unsigned long lastStatusMs = 0;

String numBuffer = "";

void forceOthersSafeOff() {
    pinMode(PIN_RELAY_PUMP, OUTPUT);
    digitalWrite(PIN_RELAY_PUMP, HIGH);

    pinMode(PIN_BUZZER, OUTPUT);
    digitalWrite(PIN_BUZZER, LOW);

    pinMode(PIN_MOTOR_IN1, OUTPUT);
    pinMode(PIN_MOTOR_IN2, OUTPUT);
    pinMode(PIN_MOTOR_IN3, OUTPUT);
    pinMode(PIN_MOTOR_IN4, OUTPUT);
    digitalWrite(PIN_MOTOR_IN1, LOW);
    digitalWrite(PIN_MOTOR_IN2, LOW);
    digitalWrite(PIN_MOTOR_IN3, LOW);
    digitalWrite(PIN_MOTOR_IN4, LOW);
}

void attachServoIfNeeded() {
    if (!servoAttached) {
        nozzleServo.setPeriodHertz(50);
        nozzleServo.attach(PIN_SERVO_NOZZLE, 500, 2500);
        servoAttached = true;
    }
}

void writePulseUs(int us, bool logWrite = true) {
    us = constrain(us, 500, 2500);
    attachServoIfNeeded();
    currentUs = us;
    nozzleServo.writeMicroseconds(currentUs);
    if (logWrite) {
        const char* motion = (currentUs == stopUs) ? "STOP" : ((currentUs < stopUs) ? "DIR-A (L)" : "DIR-B (R)");
        Serial.printf("[SERVO] Pulse: %4d us (%s) | stopUs=%4d us | Sweep=%s\n",
                      currentUs, motion, stopUs, sweeping ? "ON" : "OFF");
    }
}

void stopServo(bool logStop = true) {
    sweeping = false;
    writePulseUs(stopUs, logStop);
}

void printStatus() {
    Serial.printf("[STATUS] GPIO%d: %s | Pulse=%4d us | stopUs=%4d us | Speed=+/-%d us | Stroke=%d ms | Sweep=%s\n",
                  PIN_SERVO_NOZZLE,
                  servoAttached ? "ATTACHED" : "DETACHED",
                  currentUs, stopUs, speedOffsetUs, sweepHalfTimeMs,
                  sweeping ? "ON" : "OFF");
}

void printHelp() {
    Serial.println();
    Serial.println(F("=================================================================="));
    Serial.println(F("  FIRE CHASER ESP32 - 360 CONTINUOUS SERVO TEST & CALIBRATOR"));
    Serial.println(F("=================================================================="));
    Serial.printf("  Servo Signal : GPIO %d (50 Hz, 500-2500 us)\n", PIN_SERVO_NOZZLE);
    Serial.printf("  Neutral Stop : %4d us | Speed Offset: +/-%d us | Stroke: %d ms\n",
                  stopUs, speedOffsetUs, sweepHalfTimeMs);
    Serial.println(F("------------------------------------------------------------------"));
    Serial.println(F("  Commands (115200 baud):"));
    Serial.println(F("    [x] STOP servo immediately (send calibrated stopUs)"));
    Serial.println(F("    [+] / [-] Trim stopUs by +5 / -5 us (stop slow creep!)"));
    Serial.println(F("    [l] Nudge Left  (timed slow pulse then auto-stop)"));
    Serial.println(F("    [r] Nudge Right (timed slow pulse then auto-stop)"));
    Serial.println(F("    [s] Toggle timed back-and-forth nozzle sweep"));
    Serial.println(F("    [[] / []] Shorten / Lengthen sweep stroke by 50 ms"));
    Serial.println(F("    [500..2500] Type exact microsecond pulse + Enter (e.g. 1490)"));
    Serial.println(F("    [d] Detach / Re-attach PWM (hard stop / freewheel)"));
    Serial.println(F("    [h] Print menu & status"));
    Serial.println(F("=================================================================="));
    printStatus();
}

void nudgeDirection(int deltaUs, const char* label) {
    sweeping = false;
    Serial.printf("[NUDGE] %s (%d us) for %d ms...\n", label, stopUs + deltaUs, sweepHalfTimeMs);
    writePulseUs(stopUs + deltaUs, false);
    delay(sweepHalfTimeMs);
    writePulseUs(stopUs, true);
}

void runStartupTest() {
    Serial.println(F("\n[BOOT] Gentle 360 test: Left nudge -> Stop -> Right nudge -> Stop..."));
    nudgeDirection(-speedOffsetUs, "Left");
    delay(250);
    nudgeDirection(+speedOffsetUs, "Right");
    Serial.println(F("[BOOT] Held at stopUs. If shaft still creeps, use [+] / [-] or [500..2500] to tune stopUs.\n"));
}

void processCharCommand(char cmd) {
    switch (cmd) {
        case 'x':
        case 'X':
        case 'c':
        case 'C':
            stopServo(true);
            break;

        case '+':
        case '=':
            sweeping = false;
            stopUs = constrain(stopUs + 5, 1300, 1700);
            Serial.printf("[TRIM] stopUs -> %d us\n", stopUs);
            writePulseUs(stopUs);
            break;

        case '-':
        case '_':
            sweeping = false;
            stopUs = constrain(stopUs - 5, 1300, 1700);
            Serial.printf("[TRIM] stopUs -> %d us\n", stopUs);
            writePulseUs(stopUs);
            break;

        case 'l':
        case 'L':
            nudgeDirection(-speedOffsetUs, "Left");
            break;

        case 'r':
        case 'R':
            nudgeDirection(+speedOffsetUs, "Right");
            break;

        case 's':
        case 'S':
            sweeping = !sweeping;
            if (sweeping) {
                sweepPhase   = 0;
                phaseStartMs = millis();
                writePulseUs(stopUs - speedOffsetUs, false);
                Serial.printf("[SWEEP] Timed 360 sweep STARTED (+/-%d us for %d ms). Send [s] or [x] to stop.\n",
                              speedOffsetUs, sweepHalfTimeMs);
            } else {
                stopServo(true);
                Serial.println(F("[SWEEP] Sweep STOPPED."));
            }
            break;

        case '[':
            sweepHalfTimeMs = constrain(sweepHalfTimeMs - 50, 100, 2000);
            Serial.printf("[CFG] Stroke time -> %d ms\n", sweepHalfTimeMs);
            break;

        case ']':
            sweepHalfTimeMs = constrain(sweepHalfTimeMs + 50, 100, 2000);
            Serial.printf("[CFG] Stroke time -> %d ms\n", sweepHalfTimeMs);
            break;

        case 'd':
        case 'D':
            sweeping = false;
            if (servoAttached) {
                nozzleServo.detach();
                servoAttached = false;
                Serial.println(F("[SERVO] PWM DETACHED (zero torque). Send [d] or [x] to re-attach."));
            } else {
                writePulseUs(stopUs);
                Serial.println(F("[SERVO] PWM RE-ATTACHED at stopUs."));
            }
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

void handleSerialInput() {
    while (Serial.available() > 0) {
        char ch = (char)Serial.read();

        if (ch >= '0' && ch <= '9') {
            if (numBuffer.length() < 5) numBuffer += ch;
            continue;
        }

        if (ch == '\r' || ch == '\n') {
            if (numBuffer.length() > 0) {
                int us = numBuffer.toInt();
                numBuffer = "";
                sweeping = false;
                if (us >= 500 && us <= 2500) {
                    writePulseUs(us, true);
                } else {
                    Serial.printf("[?] Enter pulse between 500 and 2500 us (got %d).\n", us);
                }
            }
            continue;
        }

        numBuffer = "";
        if (ch == ' ') continue;
        processCharCommand(ch);
    }
}

void updateTimedSweep() {
    if (!sweeping) return;
    unsigned long now = millis();

    switch (sweepPhase) {
        case 0: // Moving Left
            if (now - phaseStartMs >= (unsigned long)sweepHalfTimeMs) {
                writePulseUs(stopUs, false);
                phaseStartMs = now;
                sweepPhase   = 1;
            }
            break;
        case 1: // Pause at Left end
            if (now - phaseStartMs >= (unsigned long)pauseBetweenMs) {
                writePulseUs(stopUs + speedOffsetUs, false);
                phaseStartMs = now;
                sweepPhase   = 2;
            }
            break;
        case 2: // Moving Right
            if (now - phaseStartMs >= (unsigned long)sweepHalfTimeMs) {
                writePulseUs(stopUs, false);
                phaseStartMs = now;
                sweepPhase   = 3;
            }
            break;
        case 3: // Pause at Right end
            if (now - phaseStartMs >= (unsigned long)pauseBetweenMs) {
                writePulseUs(stopUs - speedOffsetUs, false);
                phaseStartMs = now;
                sweepPhase   = 0;
            }
            break;
    }
}

void setup() {
    forceOthersSafeOff();

    ESP32PWM::allocateTimer(0);
    ESP32PWM::allocateTimer(1);
    writePulseUs(stopUs, false);

    Serial.begin(115200);
    delay(800);

    printHelp();
    delay(700);
    runStartupTest();
    lastStatusMs = millis();
}

void loop() {
    handleSerialInput();
    updateTimedSweep();

    unsigned long now = millis();
    if (!sweeping && (now - lastStatusMs >= 5000)) {
        lastStatusMs = now;
        printStatus();
    }

    delay(2);
}
