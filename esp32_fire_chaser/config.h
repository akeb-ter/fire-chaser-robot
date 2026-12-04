#ifndef CONFIG_H
#define CONFIG_H

#include <Arduino.h>

// =========================================================================
// ESP32 GPIO PIN ASSIGNMENTS (38-Pin DevKitC / NodeMCU-32S)
// =========================================================================

// --- Sensors (Wi-Fi Safe: ADC1 Analog + Digital Input DO) ---
#define PIN_FLAME_LEFT       34  // ADC1_CH6 (Analog AO)
#define PIN_FLAME_CENTER     35  // ADC1_CH7 (Analog AO)
#define PIN_FLAME_RIGHT      32  // ADC1_CH4 (Analog AO)
#define PIN_SMOKE_MQ2        33  // ADC1_CH5 (Analog AO)
#define PIN_FLAME_CLOSE      25  // Digital DO (Close-Range Low-Sensitivity Flame Sensor)

// --- Actuators & Outputs ---
#define PIN_RELAY_PUMP       23  // Water Pump Relay (Configurable Active-LOW / HIGH)
#define PIN_BUZZER           22  // 5V Active Buzzer for Onboard Audio Alarm
#define PIN_SERVO_NOZZLE     21  // SG90/MG90S Water Nozzle Sweep Servo (PWM)

// --- L298N Dual H-Bridge Driver (4-Pin Digital Control; ENA & ENB jumpered to 5V) ---
#define PIN_MOTOR_IN1        27  // Left Motors Direction Fwd
#define PIN_MOTOR_IN2        16  // Left Motors Direction Rev
#define PIN_MOTOR_IN3        17  // Right Motors Direction Fwd
#define PIN_MOTOR_IN4        18  // Right Motors Direction Rev

// =========================================================================
// SYSTEM CONSTANTS & CALIBRATED DEFAULTS (Overridable via NVS Preferences)
// =========================================================================

// Wi-Fi Access Point & mDNS Defaults
#define AP_SSID              "FireChaser-ESP32"
#define AP_PASSWORD          "firechaser123"
#define DEFAULT_MDNS_HOST    "firechaser"
#define WEBSOCKET_PORT       81

// Sensor Thresholds (12-bit ADC1: 0 - 4095)
// Standard IR flame photodiode modules read LOW/near 0V when flame is close, ~4095 when dark
#define FLAME_DETECT_THRESH  2800  // ADC reading below this triggers flame detection
#define FLAME_SATURATE_LEVEL 900   // ADC reading below this indicates close proximity

// Default Runtime Settings (Persisted in ESP32 NVS Flash)
#define DEFAULT_FIRE_TIMEOUT_SEC    15    // Trigger alarm if flame persists > 15s
#define DEFAULT_RETREAT_MS          1200  // Reverse duration in Option 2 auto-retreat
#define DEFAULT_HEARTBEAT_MS        1200  // Safety: stop manual driving if no packet received in 1.2s
#define DEFAULT_PUMP_MAX_SEC        45    // Safety: auto-cutoff continuous pump after 45s (0 = off)
#define DEFAULT_RELAY_ACTIVE_LOW    true  // Most optoisolated 5V relays trigger on LOW
#define DEFAULT_FLAME_CLOSE_ACT_LOW true  // Standard 4-pin flame DO pulls LOW when close flame detected
#define DEFAULT_BUZZER_ENABLED      true  // Onboard 5V buzzer alarm active
#define TELEMETRY_INTERVAL_MS       100   // Broadcast telemetry JSON at 10 Hz

// Servo Sweep Range
#define SERVO_MIN_ANGLE      45    // Left spray limit
#define SERVO_CENTER_ANGLE   90    // Center straight spray
#define SERVO_MAX_ANGLE      135   // Right spray limit
#define SERVO_STEP_DELAY_MS  20    // Non-blocking sweep step speed

// Escalation Policies
enum EscalationPolicy {
    ESCALATION_OPTION_1 = 0, // Keep pumping in place + alert app & sound buzzer + await manual control
    ESCALATION_OPTION_2 = 1  // Auto-retreat to safe distance + alert app & sound buzzer + switch to manual control
};

// Robot Operational States
enum RobotState {
    STATE_IDLE_SCAN = 0,
    STATE_APPROACHING = 1,
    STATE_EXTINGUISHING = 2,
    STATE_ALARM = 3,
    STATE_RETREATING = 4,
    STATE_MANUAL = 5
};

enum RobotMode {
    MODE_AUTO = 0,
    MODE_MANUAL = 1
};

#endif // CONFIG_H
