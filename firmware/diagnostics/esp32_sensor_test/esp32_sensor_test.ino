/*
 * Automated RC Car Fire Chaser - All-Sensors Diagnostic Sketch
 *
 * Tests all 5 onboard sensors (Wi-Fi safe channels):
 *   - Left IR Flame Sensor   : GPIO 34 (ADC1_CH6, Analog AO)
 *   - Center IR Flame Sensor : GPIO 35 (ADC1_CH7, Analog AO)
 *   - Right IR Flame Sensor  : GPIO 32 (ADC1_CH4, Analog AO)
 *   - MQ-2 Smoke/Gas Sensor  : GPIO 33 (ADC1_CH5, Analog AO)
 *   - Close IR Flame Sensor  : GPIO 25 (Digital DO, Low-Sens Stopping Trigger)
 *
 * All motors, relay pump, and buzzer pins are forced to SAFE/OFF states
 * so bench testing will not drive motors or trigger the pump.
 */

#include <Arduino.h>

// --- Sensor Pins (matches esp32_fire_chaser/config.h) ---
static const int PIN_FLAME_LEFT   = 34; // ADC1_CH6
static const int PIN_FLAME_CENTER = 35; // ADC1_CH7
static const int PIN_FLAME_RIGHT  = 32; // ADC1_CH4
static const int PIN_SMOKE_MQ2    = 33; // ADC1_CH5
static const int PIN_FLAME_CLOSE  = 25; // Digital DO (Close-range stop sensor)

// --- Actuator Safe-Off Pins ---
static const int PIN_RELAY_PUMP   = 23; // Active-LOW relay -> HIGH = OFF
static const int PIN_BUZZER       = 22;
static const int PIN_MOTOR_IN1    = 27;
static const int PIN_MOTOR_IN2    = 16;
static const int PIN_MOTOR_IN3    = 17;
static const int PIN_MOTOR_IN4    = 18;

// --- Thresholds (matches esp32_fire_chaser/config.h) ---
static const int FLAME_DETECT_THRESH  = 2800; // Below this = flame detected
static const int SMOKE_DELTA_ALERT    = 350;  // Above baseline + 350 = elevated gas/smoke

static const unsigned long PRINT_INTERVAL_MS = 350;
static const int ADC_SAMPLES = 8;

int mq2Baseline = 0;
unsigned long lastPrintMs = 0;
bool compactMode = false;
bool closeActiveLow = true;

int readAveragedAdc(int pin, int samples = ADC_SAMPLES) {
    long sum = 0;
    for (int i = 0; i < samples; i++) {
        sum += analogRead(pin);
        delayMicroseconds(150);
    }
    return (int)(sum / samples);
}

float adcToVolts(int raw) {
    return (raw / 4095.0f) * 3.30f;
}

const char* classifyFlame(int raw) {
    if (raw < FLAME_DETECT_THRESH) return "FLAME! ";
    return "CLEAR  ";
}

const char* dominantFlameDirection(int left, int center, int right) {
    bool lHit = left < FLAME_DETECT_THRESH;
    bool cHit = center < FLAME_DETECT_THRESH;
    bool rHit = right < FLAME_DETECT_THRESH;

    if (!lHit && !cHit && !rHit) return "NONE";
    if (cHit && center <= left && center <= right) return "CENTER";
    if (lHit && left <= right) return "LEFT";
    return "RIGHT";
}

void calibrateMq2Baseline() {
    long acc = 0;
    for (int i = 0; i < 16; i++) {
        acc += readAveragedAdc(PIN_SMOKE_MQ2, 4);
        delay(10);
    }
    mq2Baseline = (int)(acc / 16);
    Serial.printf("\n[CAL] MQ-2 ambient baseline captured: %d (%.2f V)\n\n",
                  mq2Baseline, adcToVolts(mq2Baseline));
}

void printBanner() {
    Serial.println();
    Serial.println(F("=================================================================="));
    Serial.println(F("  FIRE CHASER ESP32 - ALL 5 SENSORS DIAGNOSTIC TEST"));
    Serial.println(F("=================================================================="));
    Serial.println(F("  Sensor Pins:"));
    Serial.printf("    Flame LEFT   : GPIO %d (ADC1 AO)\n", PIN_FLAME_LEFT);
    Serial.printf("    Flame CENTER : GPIO %d (ADC1 AO)\n", PIN_FLAME_CENTER);
    Serial.printf("    Flame RIGHT  : GPIO %d (ADC1 AO)\n", PIN_FLAME_RIGHT);
    Serial.printf("    MQ-2 SMOKE   : GPIO %d (ADC1 AO)\n", PIN_SMOKE_MQ2);
    Serial.printf("    Flame CLOSE  : GPIO %d (Digital DO, %s)\n",
                  PIN_FLAME_CLOSE, closeActiveLow ? "Active-LOW" : "Active-HIGH");
    Serial.println(F("  Close Sensor   : Triggers AUTO stop + pump spray when flame is close"));
    Serial.println(F("  Actuators      : Motors, Pump Relay & Buzzer locked SAFE OFF"));
    Serial.println(F("  Commands       : [r] recalibrate MQ-2 | [p] toggle Close polarity | [c] mode | [h] help"));
    Serial.println(F("=================================================================="));
}

void forceActuatorsSafeOff() {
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

void handleSerialCommands() {
    while (Serial.available() > 0) {
        char cmd = (char)Serial.read();
        if (cmd == 'r' || cmd == 'R') {
            calibrateMq2Baseline();
        } else if (cmd == 'p' || cmd == 'P') {
            closeActiveLow = !closeActiveLow;
            Serial.printf("\n[CFG] Close sensor DO polarity -> %s\n\n",
                          closeActiveLow ? "Active-LOW (LOW=fire)" : "Active-HIGH (HIGH=fire)");
        } else if (cmd == 'c' || cmd == 'C') {
            compactMode = !compactMode;
            Serial.printf("\n[MODE] Display switched to %s mode.\n\n",
                          compactMode ? "COMPACT" : "DETAILED");
        } else if (cmd == 'h' || cmd == 'H') {
            printBanner();
        }
    }
}

void setup() {
    forceActuatorsSafeOff();

    Serial.begin(115200);
    delay(600);

    analogReadResolution(12);
    analogSetAttenuation(ADC_11db);

    pinMode(PIN_FLAME_LEFT, INPUT);
    pinMode(PIN_FLAME_CENTER, INPUT);
    pinMode(PIN_FLAME_RIGHT, INPUT);
    pinMode(PIN_SMOKE_MQ2, INPUT);
    pinMode(PIN_FLAME_CLOSE, INPUT_PULLUP);

    printBanner();
    calibrateMq2Baseline();
}

void loop() {
    handleSerialCommands();

    unsigned long now = millis();
    if (now - lastPrintMs < PRINT_INTERVAL_MS) {
        delay(5);
        return;
    }
    lastPrintMs = now;

    int flameL = readAveragedAdc(PIN_FLAME_LEFT);
    int flameC = readAveragedAdc(PIN_FLAME_CENTER);
    int flameR = readAveragedAdc(PIN_FLAME_RIGHT);
    int smoke  = readAveragedAdc(PIN_SMOKE_MQ2);
    bool closeHigh = (digitalRead(PIN_FLAME_CLOSE) == HIGH);
    bool closeHit  = closeActiveLow ? !closeHigh : closeHigh;

    int smokeDelta = smoke - mq2Baseline;
    const char* smokeStatus = (smokeDelta >= SMOKE_DELTA_ALERT) ? "GAS/SMOKE!" : "NORMAL    ";
    const char* dir = dominantFlameDirection(flameL, flameC, flameR);

    if (compactMode) {
        Serial.printf("[%7lu ms] L:%4d(%s) C:%4d(%s) R:%4d(%s) | CLOSE(25):%-4s [%s] | DIR:%-6s | MQ2:%4d(%+5d)\n",
                      now,
                      flameL, classifyFlame(flameL),
                      flameC, classifyFlame(flameC),
                      flameR, classifyFlame(flameR),
                      closeHigh ? "HIGH" : "LOW",
                      closeHit ? "STOP-SPRAY!" : "CLEAR",
                      dir,
                      smoke, smokeDelta);
    } else {
        Serial.printf("[%7.1f s] L(34):%4d(%.2fV)[%s] | C(35):%4d(%.2fV)[%s] | R(32):%4d(%.2fV)[%s] | "
                      "CLOSE(25):%-4s [%s] | DIR:%-6s | MQ2(33):%4d(%+5d %s)\n",
                      now / 1000.0f,
                      flameL, adcToVolts(flameL), classifyFlame(flameL),
                      flameC, adcToVolts(flameC), classifyFlame(flameC),
                      flameR, adcToVolts(flameR), classifyFlame(flameR),
                      closeHigh ? "HIGH" : "LOW",
                      closeHit ? "STOP-SPRAY!" : "CLEAR      ",
                      dir,
                      smoke, smokeDelta, smokeStatus);
    }
}
