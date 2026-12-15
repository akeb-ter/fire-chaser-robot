#include <WiFi.h>
#include <ESPmDNS.h>
#include <Preferences.h>
#include <WebSocketsServer.h>
#include <ArduinoJson.h>
#include <ESP32Servo.h>
#include "config.h"

// =========================================================================
// RUNTIME CONFIGURATION (PERSISTED IN NVS FLASH)
// =========================================================================

struct RuntimeConfig {
    bool invertLeft;
    bool invertRight;
    bool swapChannels;
    TurningLogic turnLogic;
    uint16_t retreatMs;
    uint16_t heartbeatTimeoutMs;
    bool relayActiveLow;
    bool flameCloseActiveLow;
    uint16_t pumpMaxRunSec;
    uint16_t timeoutSec;
    EscalationPolicy escalation;
    bool buzzerEnabled;
    String mdnsHost;
    String staSsid;
    String staPass;
};

RuntimeConfig cfg = {
    false,                  // invertLeft
    false,                  // invertRight
    false,                  // swapChannels
    DEFAULT_TURN_LOGIC,     // turnLogic
    DEFAULT_RETREAT_MS,     // retreatMs
    DEFAULT_HEARTBEAT_MS,   // heartbeatTimeoutMs
    DEFAULT_RELAY_ACTIVE_LOW,
    DEFAULT_FLAME_CLOSE_ACT_LOW,
    DEFAULT_PUMP_MAX_SEC,
    DEFAULT_FIRE_TIMEOUT_SEC,
    ESCALATION_OPTION_1,
    DEFAULT_BUZZER_ENABLED,
    DEFAULT_MDNS_HOST,
    "",                     // staSsid (empty = AP only)
    ""                      // staPass
};

Preferences prefs;

// =========================================================================
// GLOBAL OBJECTS & STATE VARIABLES
// =========================================================================

WebSocketsServer webSocket = WebSocketsServer(WEBSOCKET_PORT);
Servo nozzleServo;

RobotMode currentMode = MODE_AUTO;
RobotState currentState = STATE_IDLE_SCAN;

// Sensor Readings
int flameLeft = 4095;
int flameCenter = 4095;
int flameRight = 4095;
int smokeLevel = 0;
bool flameClosePinHigh = true;
bool flameCloseDetected = false;

// Actuator States & Diagnostics
bool isPumpActive = false;
bool manualPumpOverride = false;
unsigned long pumpStartTime = 0;
int currentServoAngle = SERVO_CENTER_ANGLE;
bool servoSweepingRight = true;
bool manualServoSweep = false;
bool servoManualOverride = false;
bool lastAnyFireSeen = false;
bool isAlarmTriggered = false;
bool isAlarmSilenced = false;
int8_t appliedLeftDir = 0;
int8_t appliedRightDir = 0;
uint8_t appliedInPinsMask = 0;

// Timers & Watchdogs
unsigned long fireStartTime = 0;
float fireDurationSec = 0.0f;
unsigned long lastTelemetryTime = 0;
unsigned long lastServoStepTime = 0;
unsigned long lastServoTelemetryMs = 0;
unsigned long lastHeartbeatTime = 0;
unsigned long lastBuzzerToggleTime = 0;
bool buzzerState = false;
unsigned long retreatStartTime = 0;
unsigned long lastStaRetryTime = 0;
bool mdnsStarted = false;

// Manual Control Directives
bool manualFwd = false;
bool manualBack = false;
bool manualLeft = false;
bool manualRight = false;

// =========================================================================
// TURNING LOGIC STRING / ENUM MAPPING
// =========================================================================

const char* turningLogicToStr(TurningLogic logic) {
    switch (logic) {
        case TURN_PIVOT_COAST:  return "PIVOT_COAST";
        case TURN_PIVOT_BRAKE:  return "PIVOT_BRAKE";
        case TURN_WIGGLE_KTURN: return "WIGGLE_KTURN";
        case TURN_SKID_SPIN:    return "SKID_SPIN";
        case TURN_DIFF_ARC:
        default:                return "DIFF_ARC";
    }
}

TurningLogic parseTurningLogic(const char* str) {
    if (!str) return DEFAULT_TURN_LOGIC;
    if (strcmp(str, "PIVOT_COAST") == 0)  return TURN_PIVOT_COAST;
    if (strcmp(str, "PIVOT_BRAKE") == 0)  return TURN_PIVOT_BRAKE;
    if (strcmp(str, "WIGGLE_KTURN") == 0) return TURN_WIGGLE_KTURN;
    if (strcmp(str, "SKID_SPIN") == 0)    return TURN_SKID_SPIN;
    return TURN_DIFF_ARC;
}

// =========================================================================
// NVS PERSISTENCE HELPERS
// =========================================================================

void loadConfigFromNvs() {
    prefs.begin("firechaser", true);
    cfg.invertLeft         = prefs.getBool("inv_l", false);
    cfg.invertRight        = prefs.getBool("inv_r", false);
    cfg.swapChannels       = prefs.getBool("swap_lr", false);
    uint8_t turnRaw        = prefs.getUChar("turn_logic", (uint8_t)DEFAULT_TURN_LOGIC);
    cfg.turnLogic          = (turnRaw <= (uint8_t)TURN_SKID_SPIN) ? (TurningLogic)turnRaw : DEFAULT_TURN_LOGIC;
    cfg.retreatMs          = prefs.getUShort("retreat_ms", DEFAULT_RETREAT_MS);
    cfg.heartbeatTimeoutMs = prefs.getUShort("hb_ms", DEFAULT_HEARTBEAT_MS);
    cfg.relayActiveLow     = prefs.getBool("relay_low", DEFAULT_RELAY_ACTIVE_LOW);
    cfg.flameCloseActiveLow = prefs.getBool("close_low", DEFAULT_FLAME_CLOSE_ACT_LOW);
    cfg.pumpMaxRunSec      = prefs.getUShort("pump_max_s", DEFAULT_PUMP_MAX_SEC);
    cfg.timeoutSec         = prefs.getUShort("timeout_s", DEFAULT_FIRE_TIMEOUT_SEC);
    uint8_t escRaw         = prefs.getUChar("esc", 0);
    cfg.escalation         = (escRaw == 1) ? ESCALATION_OPTION_2 : ESCALATION_OPTION_1;
    cfg.buzzerEnabled      = prefs.getBool("buzzer_en", DEFAULT_BUZZER_ENABLED);
    cfg.mdnsHost           = prefs.getString("mdns_host", DEFAULT_MDNS_HOST);
    cfg.staSsid            = prefs.getString("sta_ssid", "");
    cfg.staPass            = prefs.getString("sta_pass", "");
    prefs.end();

    if (cfg.mdnsHost.length() == 0) cfg.mdnsHost = DEFAULT_MDNS_HOST;
}

void saveConfigToNvs() {
    prefs.begin("firechaser", false);
    prefs.putBool("inv_l", cfg.invertLeft);
    prefs.putBool("inv_r", cfg.invertRight);
    prefs.putBool("swap_lr", cfg.swapChannels);
    prefs.putUChar("turn_logic", (uint8_t)cfg.turnLogic);
    prefs.putUShort("retreat_ms", cfg.retreatMs);
    prefs.putUShort("hb_ms", cfg.heartbeatTimeoutMs);
    prefs.putBool("relay_low", cfg.relayActiveLow);
    prefs.putBool("close_low", cfg.flameCloseActiveLow);
    prefs.putUShort("pump_max_s", cfg.pumpMaxRunSec);
    prefs.putUShort("timeout_s", cfg.timeoutSec);
    prefs.putUChar("esc", (cfg.escalation == ESCALATION_OPTION_2) ? 1 : 0);
    prefs.putBool("buzzer_en", cfg.buzzerEnabled);
    prefs.putString("mdns_host", cfg.mdnsHost);
    prefs.putString("sta_ssid", cfg.staSsid);
    prefs.putString("sta_pass", cfg.staPass);
    prefs.end();
}

// =========================================================================
// MOTOR CONTROL PRIMITIVES (4-PIN LEDC PWM IN1-IN4; ENA/ENB JUMPERED 5V)
// =========================================================================

static int8_t clampMotorCmd(int8_t v) {
    if (v == MOTOR_BRAKE_SENTINEL) return MOTOR_BRAKE_SENTINEL;
    return (int8_t)constrain((int)v, -100, 100);
}

static void driveL298nPair(uint8_t pinFwd, uint8_t pinRev, int8_t cmd, uint32_t &dutyFwd, uint32_t &dutyRev) {
    const uint32_t maxDuty = (1UL << MOTOR_PWM_RES_BITS); // 256 = true 100% HIGH in esp32 core 4.0
    if (cmd == MOTOR_BRAKE_SENTINEL) {
        dutyFwd = maxDuty;
        dutyRev = maxDuty;
    } else if (cmd > 0) {
        dutyFwd = (maxDuty * (uint32_t)cmd) / 100UL;
        dutyRev = 0;
    } else if (cmd < 0) {
        dutyFwd = 0;
        dutyRev = (maxDuty * (uint32_t)(-cmd)) / 100UL;
    } else {
        dutyFwd = 0;
        dutyRev = 0;
    }
    ledcWrite(pinFwd, dutyFwd);
    ledcWrite(pinRev, dutyRev);
}

void setupMotors() {
    // Channels 8..11 sit in LEDC group 1 (separate timers from ESP32Servo timers 0..1)
    ledcAttachChannel(PIN_MOTOR_IN1, MOTOR_PWM_FREQ_HZ, MOTOR_PWM_RES_BITS, 8);
    ledcAttachChannel(PIN_MOTOR_IN2, MOTOR_PWM_FREQ_HZ, MOTOR_PWM_RES_BITS, 9);
    ledcAttachChannel(PIN_MOTOR_IN3, MOTOR_PWM_FREQ_HZ, MOTOR_PWM_RES_BITS, 10);
    ledcAttachChannel(PIN_MOTOR_IN4, MOTOR_PWM_FREQ_HZ, MOTOR_PWM_RES_BITS, 11);
    ledcWrite(PIN_MOTOR_IN1, 0);
    ledcWrite(PIN_MOTOR_IN2, 0);
    ledcWrite(PIN_MOTOR_IN3, 0);
    ledcWrite(PIN_MOTOR_IN4, 0);
}

// Accepts -100..+100 (percent throttle per channel) or MOTOR_BRAKE_SENTINEL (127 = active short brake)
void setMotors(int8_t leftCmd, int8_t rightCmd) {
    int8_t outLeft = clampMotorCmd(leftCmd);
    int8_t outRight = clampMotorCmd(rightCmd);

    if (cfg.swapChannels) {
        int8_t tmp = outLeft;
        outLeft = outRight;
        outRight = tmp;
    }

    if (cfg.invertLeft && outLeft != MOTOR_BRAKE_SENTINEL)   outLeft  = -outLeft;
    if (cfg.invertRight && outRight != MOTOR_BRAKE_SENTINEL) outRight = -outRight;

    uint32_t d1 = 0, d2 = 0, d3 = 0, d4 = 0;
    driveL298nPair(PIN_MOTOR_IN1, PIN_MOTOR_IN2, outLeft,  d1, d2);
    driveL298nPair(PIN_MOTOR_IN3, PIN_MOTOR_IN4, outRight, d3, d4);

    appliedLeftDir = outLeft;
    appliedRightDir = outRight;
    appliedInPinsMask = (d1 > 0 ? 1 : 0) | (d2 > 0 ? 2 : 0) | (d3 > 0 ? 4 : 0) | (d4 > 0 ? 8 : 0);
}

void driveForward()  { setMotors( 100,  100); }
void driveBackward() { setMotors(-100, -100); }
void stopMotors()    { setMotors(   0,    0); }

// Unified turning engine used by both AUTO flame tracking and MANUAL cockpit steering.
// turnDir: -1 = Turn Left, +1 = Turn Right
void applyTurn(int8_t turnDir, bool forwardHeld, bool backHeld) {
    int8_t innerCmd = 0;
    int8_t outerCmd = backHeld ? -100 : 100;

    if (forwardHeld && !backHeld) {
        switch (cfg.turnLogic) {
            case TURN_DIFF_ARC:   innerCmd = DIFF_ARC_DIAG_PCT; break;
            case TURN_PIVOT_BRAKE: innerCmd = MOTOR_BRAKE_SENTINEL; break;
            default:              innerCmd = 0; break;
        }
    } else if (backHeld && !forwardHeld) {
        switch (cfg.turnLogic) {
            case TURN_DIFF_ARC:   innerCmd = -DIFF_ARC_DIAG_PCT; break;
            case TURN_PIVOT_BRAKE: innerCmd = MOTOR_BRAKE_SENTINEL; break;
            default:              innerCmd = 0; break;
        }
    } else {
        // Stationary LEFT/RIGHT press OR Autonomous flame-vector steering
        switch (cfg.turnLogic) {
            case TURN_DIFF_ARC:
                innerCmd = DIFF_ARC_PURE_PCT;
                outerCmd = 100;
                break;
            case TURN_PIVOT_COAST:
                innerCmd = 0;
                outerCmd = 100;
                break;
            case TURN_PIVOT_BRAKE:
                innerCmd = MOTOR_BRAKE_SENTINEL;
                outerCmd = 100;
                break;
            case TURN_WIGGLE_KTURN: {
                // Alternate fwd-swing on outer side with rev-swing on inner side so the chassis rotates without all-wheel counter-stall
                bool fwdPhase = ((millis() / WIGGLE_PULSE_MS) % 2) == 0;
                if (fwdPhase) {
                    innerCmd = 0;
                    outerCmd = 100;
                } else {
                    innerCmd = -100;
                    outerCmd = 0;
                }
                break;
            }
            case TURN_SKID_SPIN:
                innerCmd = -100;
                outerCmd = 100;
                break;
        }
    }

    if (turnDir < 0) {
        setMotors(innerCmd, outerCmd);
    } else {
        setMotors(outerCmd, innerCmd);
    }
}

void turnLeft()  { applyTurn(-1, false, false); }
void turnRight() { applyTurn( 1, false, false); }

// =========================================================================
// ACTUATORS: PUMP RELAY, BUZZER, AND NOZZLE SERVO
// =========================================================================

int relayActiveLevel()   { return cfg.relayActiveLow ? LOW : HIGH; }
int relayInactiveLevel() { return cfg.relayActiveLow ? HIGH : LOW; }

void setWaterPump(bool enable) {
    if (enable && !isPumpActive) {
        pumpStartTime = millis();
    }
    isPumpActive = enable;
    digitalWrite(PIN_RELAY_PUMP, enable ? relayActiveLevel() : relayInactiveLevel());
}

void setupActuators() {
    pinMode(PIN_RELAY_PUMP, OUTPUT);
    digitalWrite(PIN_RELAY_PUMP, relayInactiveLevel());
    isPumpActive = false;

    pinMode(PIN_BUZZER, OUTPUT);
    digitalWrite(PIN_BUZZER, LOW);

    ESP32PWM::allocateTimer(0);
    ESP32PWM::allocateTimer(1);
    nozzleServo.setPeriodHertz(50);
    nozzleServo.attach(PIN_SERVO_NOZZLE, 500, 2500);
    currentServoAngle = SERVO_CENTER_ANGLE;
    nozzleServo.write(currentServoAngle);
}

void checkPumpSafetyCutoff() {
    if (isPumpActive && cfg.pumpMaxRunSec > 0) {
        unsigned long elapsedMs = millis() - pumpStartTime;
        if (elapsedMs >= (unsigned long)cfg.pumpMaxRunSec * 1000UL) {
            manualPumpOverride = false;
            setWaterPump(false);
        }
    }
}

void setServoAngleDirect(int angle) {
    currentServoAngle = constrain(angle, SERVO_MIN_ANGLE, SERVO_MAX_ANGLE);
    nozzleServo.write(currentServoAngle);
}

bool isServoActivelySweeping(bool anyFireSeen) {
    if (manualServoSweep) return true;
    if (currentMode != MODE_AUTO || servoManualOverride) return false;
    if (currentState == STATE_EXTINGUISHING) return true;
    if (currentState == STATE_ALARM && cfg.escalation == ESCALATION_OPTION_1 && anyFireSeen) return true;
    return false;
}

void updateServoController(bool anyFireSeen) {
    if (!isServoActivelySweeping(anyFireSeen)) {
        return;
    }

    unsigned long now = millis();
    if (now - lastServoStepTime >= SERVO_STEP_DELAY_MS) {
        lastServoStepTime = now;
        if (servoSweepingRight) {
            currentServoAngle += 2;
            if (currentServoAngle >= SERVO_MAX_ANGLE) {
                currentServoAngle = SERVO_MAX_ANGLE;
                servoSweepingRight = false;
            }
        } else {
            currentServoAngle -= 2;
            if (currentServoAngle <= SERVO_MIN_ANGLE) {
                currentServoAngle = SERVO_MIN_ANGLE;
                servoSweepingRight = true;
            }
        }
        nozzleServo.write(currentServoAngle);
    }
}

void updateBuzzerAlarm() {
    if (cfg.buzzerEnabled && isAlarmTriggered && !isAlarmSilenced) {
        unsigned long now = millis();
        if (now - lastBuzzerToggleTime >= 150) {
            lastBuzzerToggleTime = now;
            buzzerState = !buzzerState;
            digitalWrite(PIN_BUZZER, buzzerState ? HIGH : LOW);
        }
    } else {
        buzzerState = false;
        digitalWrite(PIN_BUZZER, LOW);
    }
}

// =========================================================================
// SENSOR READINGS
// =========================================================================

void readSensors() {
    flameLeft          = analogRead(PIN_FLAME_LEFT);
    flameCenter        = analogRead(PIN_FLAME_CENTER);
    flameRight         = analogRead(PIN_FLAME_RIGHT);
    smokeLevel         = analogRead(PIN_SMOKE_MQ2);
    flameClosePinHigh  = (digitalRead(PIN_FLAME_CLOSE) == HIGH);
    flameCloseDetected = cfg.flameCloseActiveLow ? !flameClosePinHigh : flameClosePinHigh;

    bool flameDetected = (flameLeft < FLAME_DETECT_THRESH ||
                          flameCenter < FLAME_DETECT_THRESH ||
                          flameRight < FLAME_DETECT_THRESH);
    lastAnyFireSeen = flameDetected || flameCloseDetected;
}

// =========================================================================
// AUTONOMOUS FIRE-CHASER STATE MACHINE
// =========================================================================

void runAutonomousStateMachine() {
    bool flameDetected = (flameLeft < FLAME_DETECT_THRESH ||
                          flameCenter < FLAME_DETECT_THRESH ||
                          flameRight < FLAME_DETECT_THRESH);
    bool anyFireSeen = flameDetected || flameCloseDetected;

    switch (currentState) {
        case STATE_IDLE_SCAN:
            stopMotors();
            if (!manualPumpOverride) {
                setWaterPump(false);
            }
            isAlarmTriggered = false;
            fireStartTime = 0;
            fireDurationSec = 0.0f;

            if (flameCloseDetected) {
                manualPumpOverride = false;
                servoManualOverride = false;
                currentState = STATE_EXTINGUISHING;
                fireStartTime = millis();
                setWaterPump(true);
            } else if (flameDetected) {
                currentState = STATE_APPROACHING;
            }
            break;

        case STATE_APPROACHING:
            if (!anyFireSeen) {
                currentState = STATE_IDLE_SCAN;
                break;
            }

            // Only stop and spray once the dedicated low-sensitivity close-range sensor triggers
            if (flameCloseDetected) {
                stopMotors();
                servoManualOverride = false;
                currentState = STATE_EXTINGUISHING;
                fireStartTime = millis();
                setWaterPump(true);
            } else {
                if (flameLeft < flameCenter && flameLeft < flameRight) {
                    turnLeft();
                } else if (flameRight < flameCenter && flameRight < flameLeft) {
                    turnRight();
                } else {
                    driveForward();
                }
            }
            break;

        case STATE_EXTINGUISHING:
            stopMotors();
            setWaterPump(true);

            fireDurationSec = (millis() - fireStartTime) / 1000.0f;

            // Keep spraying until both the close sensor AND L/C/R array confirm fire is out
            if (!anyFireSeen) {
                manualPumpOverride = false;
                servoManualOverride = false;
                if (!manualServoSweep) {
                    setServoAngleDirect(SERVO_CENTER_ANGLE);
                }
                setWaterPump(false);
                currentState = STATE_IDLE_SCAN;
                break;
            }

            if (fireDurationSec >= (float)cfg.timeoutSec) {
                currentState = STATE_ALARM;
                isAlarmTriggered = true;
                isAlarmSilenced = false;

                if (cfg.escalation == ESCALATION_OPTION_2) {
                    manualPumpOverride = false;
                    servoManualOverride = false;
                    if (!manualServoSweep) {
                        setServoAngleDirect(SERVO_CENTER_ANGLE);
                    }
                    setWaterPump(false);
                    currentState = STATE_RETREATING;
                    retreatStartTime = millis();
                }
            }
            break;

        case STATE_RETREATING:
            updateBuzzerAlarm();
            if (millis() - retreatStartTime < cfg.retreatMs) {
                driveBackward();
            } else {
                stopMotors();
                currentState = STATE_ALARM;
                currentMode = MODE_MANUAL;
            }
            break;

        case STATE_ALARM:
            updateBuzzerAlarm();
            if (cfg.escalation == ESCALATION_OPTION_1) {
                if (anyFireSeen) {
                    setWaterPump(true);
                } else {
                    setWaterPump(false);
                    if (!manualServoSweep && !servoManualOverride) {
                        setServoAngleDirect(SERVO_CENTER_ANGLE);
                    }
                }
            } else {
                setWaterPump(false);
            }
            break;

        case STATE_MANUAL:
            break;
    }
}

// =========================================================================
// MANUAL REMOTE CONTROLLER (4-PIN CONFIGURABLE TURNING LOGIC)
// =========================================================================

void runManualControl() {
    if (millis() - lastHeartbeatTime > cfg.heartbeatTimeoutMs) {
        manualFwd = manualBack = manualLeft = manualRight = false;
        stopMotors();
        return;
    }

    bool fwd   = manualFwd && !manualBack;
    bool back  = manualBack && !manualFwd;
    bool left  = manualLeft && !manualRight;
    bool right = manualRight && !manualLeft;

    if (left) {
        applyTurn(-1, fwd, back);
    } else if (right) {
        applyTurn( 1, fwd, back);
    } else if (fwd) {
        driveForward();
    } else if (back) {
        driveBackward();
    } else {
        stopMotors();
    }
}

// =========================================================================
// NETWORKING: SOFTAP + OPTIONAL ROUTER STA + mDNS
// =========================================================================

void startMdnsService() {
    MDNS.end();
    if (MDNS.begin(cfg.mdnsHost.c_str())) {
        MDNS.addService("firechaser", "tcp", WEBSOCKET_PORT);
        MDNS.addService("ws", "tcp", WEBSOCKET_PORT);
        mdnsStarted = true;
        Serial.printf("mDNS active: ws://%s.local:%d\n", cfg.mdnsHost.c_str(), WEBSOCKET_PORT);
    } else {
        mdnsStarted = false;
        Serial.println("mDNS setup failed.");
    }
}

void configureNetwork() {
    WiFi.persistent(false);
    WiFi.disconnect(false);
    delay(50);

    if (cfg.staSsid.length() > 0) {
        WiFi.mode(WIFI_AP_STA);
    } else {
        WiFi.mode(WIFI_AP);
    }

    WiFi.setSleep(false);
    WiFi.softAPConfig(IPAddress(192, 168, 4, 1), IPAddress(192, 168, 4, 1), IPAddress(255, 255, 255, 0));
    bool apOk = WiFi.softAP(AP_SSID, AP_PASSWORD, 6, 0, 4);
    WiFi.softAPbandwidth(WIFI_BW20);
    WiFi.setTxPower(WIFI_POWER_17dBm);

    if (cfg.staSsid.length() > 0) {
        WiFi.begin(cfg.staSsid.c_str(), cfg.staPass.c_str());
        lastStaRetryTime = millis();
        Serial.printf("AP+STA mode (ok=%d): AP=%s (%s, ch6, HT20), connecting STA=%s...\n",
                      apOk ? 1 : 0, AP_SSID, WiFi.softAPIP().toString().c_str(), cfg.staSsid.c_str());
    } else {
        Serial.printf("AP mode (ok=%d): SSID=%s, IP=%s (ch6, HT20, BSSID=%s)\n",
                      apOk ? 1 : 0, AP_SSID, WiFi.softAPIP().toString().c_str(), WiFi.softAPmacAddress().c_str());
    }
    startMdnsService();
}

// =========================================================================
// WEBSOCKET COMMUNICATION, TELEMETRY & BIDIRECTIONAL SETTINGS SYNC
// =========================================================================

void sendConfigSync(int8_t clientNum, const char* msgType) {
    JsonDocument doc;
    doc["type"]             = msgType;
    doc["invert_left"]      = cfg.invertLeft;
    doc["invert_right"]     = cfg.invertRight;
    doc["swap_channels"]    = cfg.swapChannels;
    doc["turn_logic"]       = turningLogicToStr(cfg.turnLogic);
    doc["retreat_ms"]       = cfg.retreatMs;
    doc["heartbeat_ms"]     = cfg.heartbeatTimeoutMs;
    doc["relay_active_low"] = cfg.relayActiveLow;
    doc["close_active_low"] = cfg.flameCloseActiveLow;
    doc["pump_max_sec"]     = cfg.pumpMaxRunSec;
    doc["timeout_sec"]      = cfg.timeoutSec;
    doc["escalation"]       = (cfg.escalation == ESCALATION_OPTION_2) ? "OPTION_2" : "OPTION_1";
    doc["buzzer_enabled"]   = cfg.buzzerEnabled;
    doc["mdns_host"]        = cfg.mdnsHost;
    doc["sta_ssid"]         = cfg.staSsid;
    doc["has_sta_pass"]     = (cfg.staPass.length() > 0);
    doc["wifi_mode"]        = (cfg.staSsid.length() > 0) ? "AP+STA" : "AP";
    doc["ap_ip"]            = WiFi.softAPIP().toString();
    doc["sta_ip"]           = (WiFi.status() == WL_CONNECTED) ? WiFi.localIP().toString() : "";

    String jsonBuffer;
    serializeJson(doc, jsonBuffer);
    if (clientNum >= 0) {
        webSocket.sendTXT((uint8_t)clientNum, jsonBuffer);
    } else {
        webSocket.broadcastTXT(jsonBuffer);
    }
}

void broadcastTelemetry() {
    JsonDocument doc;
    doc["type"]       = "telemetry";
    doc["mode"]       = (currentMode == MODE_AUTO) ? "AUTO" : "MANUAL";

    switch (currentState) {
        case STATE_IDLE_SCAN:     doc["state"] = "IDLE_SCAN"; break;
        case STATE_APPROACHING:   doc["state"] = "APPROACHING"; break;
        case STATE_EXTINGUISHING: doc["state"] = "EXTINGUISHING"; break;
        case STATE_ALARM:         doc["state"] = "ALARM"; break;
        case STATE_RETREATING:    doc["state"] = "RETREATING"; break;
        case STATE_MANUAL:        doc["state"] = "MANUAL"; break;
    }

    doc["flame_l"]          = flameLeft;
    doc["flame_c"]          = flameCenter;
    doc["flame_r"]          = flameRight;
    doc["flame_close"]      = flameCloseDetected;
    doc["flame_close_pin"]  = flameClosePinHigh ? 1 : 0;
    doc["smoke"]            = smokeLevel;
    doc["pump"]        = isPumpActive;
    doc["servo"]       = currentServoAngle;
    doc["servo_sweep"] = isServoActivelySweeping(lastAnyFireSeen);
    doc["fire_dur"]   = roundf(fireDurationSec * 10.0f) / 10.0f;
    doc["alarm"]      = isAlarmTriggered;
    doc["escalation"] = (cfg.escalation == ESCALATION_OPTION_1) ? "OPTION_1" : "OPTION_2";

    // Hardware & Diagnostic Telemetry
    doc["l_dir"]         = appliedLeftDir;
    doc["r_dir"]         = appliedRightDir;
    doc["in_pins"]       = appliedInPinsMask;
    doc["turn_logic"]    = turningLogicToStr(cfg.turnLogic);
    doc["relay_pin"]     = digitalRead(PIN_RELAY_PUMP);
    doc["buzzer_active"] = (cfg.buzzerEnabled && buzzerState && isAlarmTriggered && !isAlarmSilenced);
    doc["pump_run_s"]    = isPumpActive ? (roundf((millis() - pumpStartTime) / 100.0f) / 10.0f) : 0.0f;
    doc["uptime_ms"]     = millis();
    doc["rssi"]          = (WiFi.status() == WL_CONNECTED) ? WiFi.RSSI() : 0;
    doc["wifi_mode"]     = (cfg.staSsid.length() > 0) ? "AP+STA" : "AP";
    doc["ap_ip"]         = WiFi.softAPIP().toString();
    doc["sta_connected"] = (WiFi.status() == WL_CONNECTED);
    doc["sta_ip"]        = (WiFi.status() == WL_CONNECTED) ? WiFi.localIP().toString() : "";
    doc["hb_age_ms"]     = (currentMode == MODE_MANUAL) ? (millis() - lastHeartbeatTime) : 0;

    String jsonBuffer;
    serializeJson(doc, jsonBuffer);
    webSocket.broadcastTXT(jsonBuffer);
}

void handleWebSocketMessage(uint8_t num, uint8_t *payload, size_t length) {
    JsonDocument doc;
    DeserializationError error = deserializeJson(doc, payload, length);
    if (error) return;

    const char* cmd = doc["cmd"] | "";

    if (strcmp(cmd, "drive") == 0) {
        manualFwd   = doc["fwd"] | false;
        manualBack  = doc["back"] | false;
        manualLeft  = doc["left"] | false;
        manualRight = doc["right"] | false;
        lastHeartbeatTime = millis();
        if (currentMode == MODE_MANUAL) {
            runManualControl();
        }
    }
    else if (strcmp(cmd, "ping") == 0) {
        JsonDocument pong;
        pong["type"] = "pong";
        pong["ts"]   = doc["ts"].as<long long>();
        String out;
        serializeJson(pong, out);
        webSocket.sendTXT(num, out);
    }
    else if (strcmp(cmd, "get_settings") == 0) {
        sendConfigSync(num, "config_sync");
    }
    else if (strcmp(cmd, "set_mode") == 0) {
        const char* modeStr = doc["mode"] | "AUTO";
        if (strcmp(modeStr, "MANUAL") == 0) {
            currentMode = MODE_MANUAL;
            currentState = STATE_MANUAL;
            isAlarmSilenced = true;
            manualServoSweep = false;
            servoManualOverride = false;
            lastHeartbeatTime = millis();
        } else {
            currentMode = MODE_AUTO;
            currentState = STATE_IDLE_SCAN;
            isAlarmTriggered = false;
            manualServoSweep = false;
            servoManualOverride = false;
            setServoAngleDirect(SERVO_CENTER_ANGLE);
        }
        manualFwd = manualBack = manualLeft = manualRight = false;
        stopMotors();
        broadcastTelemetry();
    }
    else if (strcmp(cmd, "pump") == 0) {
        bool state = doc["state"] | false;
        manualPumpOverride = state;
        setWaterPump(state);
        broadcastTelemetry();
    }
    else if (strcmp(cmd, "servo") == 0) {
        int angle = doc["angle"] | SERVO_CENTER_ANGLE;
        manualServoSweep = false;
        servoManualOverride = true;
        setServoAngleDirect(angle);
        unsigned long now = millis();
        if (now - lastServoTelemetryMs >= 50) {
            lastServoTelemetryMs = now;
            broadcastTelemetry();
        }
    }
    else if (strcmp(cmd, "servo_sweep") == 0) {
        bool enabled = doc["enabled"] | false;
        manualServoSweep = enabled;
        servoManualOverride = !enabled && (currentMode == MODE_AUTO && (currentState == STATE_EXTINGUISHING || currentState == STATE_ALARM));
        if (enabled) {
            lastServoStepTime = millis();
        }
        broadcastTelemetry();
    }
    else if (strcmp(cmd, "settings") == 0) {
        bool netChanged = false;

        if (doc["invert_left"].is<bool>())      cfg.invertLeft   = doc["invert_left"].as<bool>();
        if (doc["invert_right"].is<bool>())     cfg.invertRight  = doc["invert_right"].as<bool>();
        if (doc["swap_channels"].is<bool>())    cfg.swapChannels = doc["swap_channels"].as<bool>();
        if (doc["turn_logic"].is<const char*>()) {
            cfg.turnLogic = parseTurningLogic(doc["turn_logic"].as<const char*>());
        }
        if (doc["retreat_ms"].is<int>())        cfg.retreatMs    = constrain(doc["retreat_ms"].as<int>(), 400, 3000);
        if (doc["heartbeat_ms"].is<int>())      cfg.heartbeatTimeoutMs = constrain(doc["heartbeat_ms"].as<int>(), 500, 3000);
        if (doc["relay_active_low"].is<bool>()) {
            cfg.relayActiveLow = doc["relay_active_low"].as<bool>();
            setWaterPump(isPumpActive); // Re-apply polarity immediately
        }
        if (doc["close_active_low"].is<bool>()) {
            cfg.flameCloseActiveLow = doc["close_active_low"].as<bool>();
        }
        if (doc["pump_max_sec"].is<int>())      cfg.pumpMaxRunSec = constrain(doc["pump_max_sec"].as<int>(), 0, 120);
        if (doc["timeout_sec"].is<int>())       cfg.timeoutSec    = constrain(doc["timeout_sec"].as<int>(), 5, 60);
        if (doc["escalation"].is<const char*>()) {
            const char* escStr = doc["escalation"];
            cfg.escalation = (strcmp(escStr, "OPTION_2") == 0) ? ESCALATION_OPTION_2 : ESCALATION_OPTION_1;
        }
        if (doc["buzzer_enabled"].is<bool>()) {
            cfg.buzzerEnabled = doc["buzzer_enabled"].as<bool>();
            updateBuzzerAlarm();
        }
        if (doc["mdns_host"].is<const char*>()) {
            String nextHost = String(doc["mdns_host"].as<const char*>());
            nextHost.trim();
            nextHost.toLowerCase();
            if (nextHost.endsWith(".local")) {
                nextHost.remove(nextHost.length() - 6);
            }
            if (nextHost.length() > 0 && nextHost != cfg.mdnsHost) {
                cfg.mdnsHost = nextHost;
                netChanged = true;
            }
        }
        if (doc["sta_ssid"].is<const char*>()) {
            String nextSsid = String(doc["sta_ssid"].as<const char*>());
            nextSsid.trim();
            if (nextSsid != cfg.staSsid) {
                cfg.staSsid = nextSsid;
                netChanged = true;
            }
        }
        if (doc["sta_pass"].is<const char*>()) {
            String nextPass = String(doc["sta_pass"].as<const char*>());
            if (doc["update_sta_pass"] | false || nextPass.length() > 0) {
                if (nextPass != cfg.staPass) {
                    cfg.staPass = nextPass;
                    netChanged = true;
                }
            }
        }

        saveConfigToNvs();
        sendConfigSync(num, "settings_ack");

        if (netChanged) {
            delay(150);
            configureNetwork();
        }
    }
    else if (strcmp(cmd, "silence_alarm") == 0) {
        isAlarmSilenced = true;
        updateBuzzerAlarm();
    }
}

void webSocketEvent(uint8_t num, WStype_t type, uint8_t *payload, size_t length) {
    switch (type) {
        case WStype_DISCONNECTED:
            manualFwd = manualBack = manualLeft = manualRight = false;
            stopMotors();
            break;
        case WStype_CONNECTED:
            lastHeartbeatTime = millis();
            sendConfigSync(num, "config_sync");
            broadcastTelemetry();
            break;
        case WStype_TEXT:
            handleWebSocketMessage(num, payload, length);
            break;
        default:
            break;
    }
}

// =========================================================================
// MAIN SETUP & LOOP
// =========================================================================

void setup() {
    Serial.begin(115200);
    loadConfigFromNvs();

    pinMode(PIN_FLAME_LEFT, INPUT);
    pinMode(PIN_FLAME_CENTER, INPUT);
    pinMode(PIN_FLAME_RIGHT, INPUT);
    pinMode(PIN_SMOKE_MQ2, INPUT);
    pinMode(PIN_FLAME_CLOSE, INPUT_PULLUP);

    setupMotors();
    setupActuators();
    configureNetwork();

    webSocket.begin();
    webSocket.onEvent(webSocketEvent);

    lastHeartbeatTime = millis();
    Serial.println("FireChaser ESP32 Firmware Ready (4-Pin Digital + NVS + mDNS).");
}

void loop() {
    webSocket.loop();
    readSensors();
    checkPumpSafetyCutoff();

    if (currentMode == MODE_AUTO) {
        runAutonomousStateMachine();
    } else {
        runManualControl();
        updateBuzzerAlarm();
    }
    updateServoController(lastAnyFireSeen);

    // Re-check STA Wi-Fi reconnect if configured
    if (cfg.staSsid.length() > 0 && WiFi.status() != WL_CONNECTED) {
        unsigned long now = millis();
        if (now - lastStaRetryTime >= 15000) {
            lastStaRetryTime = now;
            WiFi.reconnect();
        }
    }

    unsigned long now = millis();
    if (now - lastTelemetryTime >= TELEMETRY_INTERVAL_MS) {
        lastTelemetryTime = now;
        broadcastTelemetry();
    }
}
