/*
 * Automated RC Car Fire Chaser - Buzzer & Relay Diagnostic Sketch
 *
 * Tests the onboard audio alarm buzzer and water pump relay:
 *   - 5V Active Buzzer : GPIO 22 (HIGH = ON, LOW = OFF)
 *   - Water Pump Relay : GPIO 23 (Default Active-LOW: LOW = ON, HIGH = OFF)
 *
 * All drive motor pins (IN1-IN4) are forced LOW (OFF) for safe bench testing.
 * Opens at 115200 baud, runs a brief 1-shot startup test after opening monitor,
 * and accepts live single-key Serial commands for manual or looped testing.
 */

#include <Arduino.h>

// --- Actuator Pins (matches esp32_fire_chaser/config.h) ---
static const int PIN_RELAY_PUMP = 23;
static const int PIN_BUZZER     = 22;

// --- Motor Safe-Off Pins ---
static const int PIN_MOTOR_IN1  = 27;
static const int PIN_MOTOR_IN2  = 16;
static const int PIN_MOTOR_IN3  = 17;
static const int PIN_MOTOR_IN4  = 18;

// --- State ---
bool relayActiveLow = true;   // Matches RELAY_ACTIVE_STATE = LOW in config.h
bool relayOn        = false;
bool buzzerOn       = false;
bool buzzerPulse    = false;
bool autoLoop       = false;

unsigned long lastPulseMs    = 0;
unsigned long lastAutoStepMs = 0;
unsigned long lastStatusMs   = 0;
int autoPhase                = 0;
bool pulsePhaseOn            = false;

void writeRelay(bool enable) {
    relayOn = enable;
    int activeLevel   = relayActiveLow ? LOW : HIGH;
    int inactiveLevel = relayActiveLow ? HIGH : LOW;
    digitalWrite(PIN_RELAY_PUMP, enable ? activeLevel : inactiveLevel);
}

void writeBuzzer(bool enable) {
    buzzerOn = enable;
    digitalWrite(PIN_BUZZER, enable ? HIGH : LOW);
}

void allOff() {
    autoLoop    = false;
    buzzerPulse = false;
    writeBuzzer(false);
    writeRelay(false);
}

void forceMotorsSafeOff() {
    pinMode(PIN_MOTOR_IN1, OUTPUT);
    pinMode(PIN_MOTOR_IN2, OUTPUT);
    pinMode(PIN_MOTOR_IN3, OUTPUT);
    pinMode(PIN_MOTOR_IN4, OUTPUT);
    digitalWrite(PIN_MOTOR_IN1, LOW);
    digitalWrite(PIN_MOTOR_IN2, LOW);
    digitalWrite(PIN_MOTOR_IN3, LOW);
    digitalWrite(PIN_MOTOR_IN4, LOW);
}

void printStatus() {
    Serial.printf("[STATUS] Buzzer(GPIO%d): %-6s | Relay(GPIO%d): %-3s (Mode: %s) | AutoLoop: %s\n",
                  PIN_BUZZER,
                  buzzerPulse ? "PULSE" : (buzzerOn ? "ON" : "OFF"),
                  PIN_RELAY_PUMP,
                  relayOn ? "ON" : "OFF",
                  relayActiveLow ? "Active-LOW" : "Active-HIGH",
                  autoLoop ? "ON" : "OFF");
}

void printHelp() {
    Serial.println();
    Serial.println(F("=================================================================="));
    Serial.println(F("  FIRE CHASER ESP32 - BUZZER & RELAY DIAGNOSTIC TEST"));
    Serial.println(F("=================================================================="));
    Serial.printf("  Buzzer Pin : GPIO %d (HIGH = ON)\n", PIN_BUZZER);
    Serial.printf("  Relay Pin  : GPIO %d (Currently: %s)\n",
                  PIN_RELAY_PUMP, relayActiveLow ? "Active-LOW" : "Active-HIGH");
    Serial.println(F("  Motors     : IN1-IN4 (GPIO 27/16/17/18) locked SAFE OFF"));
    Serial.println(F("------------------------------------------------------------------"));
    Serial.println(F("  Serial Commands (115200 baud):"));
    Serial.println(F("    [1] Buzzer pulse test (2 x 150ms alarm beeps)"));
    Serial.println(F("    [2] Relay click test  (600ms ON -> OFF)"));
    Serial.println(F("    [3] Combined test     (beeps -> 600ms relay click)"));
    Serial.println(F("    [b] Toggle Buzzer steady ON / OFF"));
    Serial.println(F("    [p] Toggle Buzzer alarm pulse mode (150ms ON / 150ms OFF)"));
    Serial.println(F("    [r] Toggle Relay ON / OFF"));
    Serial.println(F("    [i] Invert Relay polarity (Active-LOW <-> Active-HIGH)"));
    Serial.println(F("    [a] Toggle Auto-Loop cycle (repeats every ~4.5s)"));
    Serial.println(F("    [x] ALL OFF (stop buzzer, relay & auto-loop)"));
    Serial.println(F("    [h] Print this menu & status"));
    Serial.println(F("=================================================================="));
    printStatus();
}

void runBuzzerBeepTest() {
    Serial.println(F("[TEST] Buzzer 2x 150ms alarm beep..."));
    for (int i = 0; i < 2; i++) {
        writeBuzzer(true);
        delay(150);
        writeBuzzer(false);
        delay(150);
    }
    Serial.println(F("[TEST] Buzzer test done."));
}

void runRelayPulseTest() {
    Serial.printf("[TEST] Relay ON (%s) for 600ms...\n",
                  relayActiveLow ? "GPIO23=LOW" : "GPIO23=HIGH");
    writeRelay(true);
    delay(600);
    writeRelay(false);
    Serial.println(F("[TEST] Relay OFF."));
}

void handleSerialCommands() {
    while (Serial.available() > 0) {
        char cmd = (char)Serial.read();
        if (cmd == '\r' || cmd == '\n' || cmd == ' ') continue;

        switch (cmd) {
            case '1':
                allOff();
                runBuzzerBeepTest();
                printStatus();
                break;

            case '2':
                allOff();
                runRelayPulseTest();
                printStatus();
                break;

            case '3':
                allOff();
                runBuzzerBeepTest();
                delay(250);
                runRelayPulseTest();
                printStatus();
                break;

            case 'b':
            case 'B':
                autoLoop    = false;
                buzzerPulse = false;
                writeBuzzer(!buzzerOn);
                printStatus();
                break;

            case 'p':
            case 'P':
                autoLoop    = false;
                buzzerPulse = !buzzerPulse;
                if (!buzzerPulse) writeBuzzer(false);
                else {
                    lastPulseMs  = millis();
                    pulsePhaseOn = true;
                    writeBuzzer(true);
                }
                printStatus();
                break;

            case 'r':
            case 'R':
                autoLoop = false;
                writeRelay(!relayOn);
                printStatus();
                break;

            case 'i':
            case 'I':
                writeRelay(false);
                relayActiveLow = !relayActiveLow;
                writeRelay(false);
                Serial.printf("[CFG] Relay polarity set to %s (idle output = %s)\n",
                              relayActiveLow ? "Active-LOW" : "Active-HIGH",
                              relayActiveLow ? "HIGH" : "LOW");
                printStatus();
                break;

            case 'a':
            case 'A':
                if (autoLoop) {
                    allOff();
                } else {
                    buzzerPulse = false;
                    writeBuzzer(false);
                    writeRelay(false);
                    autoLoop       = true;
                    autoPhase      = 0;
                    lastAutoStepMs = millis();
                    Serial.println(F("[AUTO] Started repeat test loop (send [a] or [x] to stop)."));
                }
                printStatus();
                break;

            case 'x':
            case 'X':
            case '0':
                allOff();
                Serial.println(F("[SAFE] ALL OFF."));
                printStatus();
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

void updateAutoLoop() {
    if (!autoLoop) return;
    unsigned long now = millis();

    switch (autoPhase) {
        case 0: // Buzzer beep 1 ON
            Serial.println(F("[AUTO] Buzzer Beep 1..."));
            writeBuzzer(true);
            lastAutoStepMs = now;
            autoPhase = 1;
            break;
        case 1:
            if (now - lastAutoStepMs >= 150) {
                writeBuzzer(false);
                lastAutoStepMs = now;
                autoPhase = 2;
            }
            break;
        case 2:
            if (now - lastAutoStepMs >= 150) {
                writeBuzzer(true);
                lastAutoStepMs = now;
                autoPhase = 3;
            }
            break;
        case 3:
            if (now - lastAutoStepMs >= 150) {
                writeBuzzer(false);
                lastAutoStepMs = now;
                autoPhase = 4;
            }
            break;
        case 4: // Short pause then Relay click ON
            if (now - lastAutoStepMs >= 500) {
                Serial.println(F("[AUTO] Relay ON (600ms)..."));
                writeRelay(true);
                lastAutoStepMs = now;
                autoPhase = 5;
            }
            break;
        case 5:
            if (now - lastAutoStepMs >= 600) {
                writeRelay(false);
                Serial.println(F("[AUTO] Relay OFF. Next cycle in 3.0s..."));
                lastAutoStepMs = now;
                autoPhase = 6;
            }
            break;
        case 6:
            if (now - lastAutoStepMs >= 3000) {
                autoPhase = 0;
            }
            break;
    }
}

void setup() {
    forceMotorsSafeOff();

    pinMode(PIN_RELAY_PUMP, OUTPUT);
    pinMode(PIN_BUZZER, OUTPUT);
    allOff();

    Serial.begin(115200);
    delay(800);

    printHelp();

    // Wait briefly so newly opened serial monitor captures startup self-test
    delay(700);
    Serial.println(F("\n[BOOT] Running initial 1-shot Buzzer + Relay check..."));
    runBuzzerBeepTest();
    delay(250);
    runRelayPulseTest();
    Serial.println(F("[BOOT] Startup check complete. Ready for commands ([h] for menu).\n"));
    lastStatusMs = millis();
}

void loop() {
    handleSerialCommands();

    if (buzzerPulse) {
        unsigned long now = millis();
        if (now - lastPulseMs >= 150) {
            lastPulseMs  = now;
            pulsePhaseOn = !pulsePhaseOn;
            writeBuzzer(pulsePhaseOn);
        }
    }

    updateAutoLoop();

    // Periodic heartbeat every 5 seconds while idle so user knows board is alive
    unsigned long now = millis();
    if (!autoLoop && (now - lastStatusMs >= 5000)) {
        lastStatusMs = now;
        printStatus();
    }

    delay(5);
}
