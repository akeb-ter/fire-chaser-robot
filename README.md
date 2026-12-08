# Automated RC Car Fire Chaser (`fire-chaser-robot`)

> **Project Status:** **Commissioned Hardware & Software Build (2026)** — Designed, engineered, modeled, wired, and verified as a complete custom robotics deliverable.

An autonomous and remotely controllable fire-suppression mobile robot powered by an **ESP32-WROOM-32** and a companion **Android Jetpack Compose** landscape controller application over low-latency WebSockets (`TCP_NODELAY`) and zero-config mDNS (`firechaser.local`).

![Hero 3/4 Studio Render](docs/renders/03_hero_3q_view.png)

---

## Core System Highlights

### 1. Autonomous Suppression & Multi-Sensor Architecture (`esp32_fire_chaser/`)
- **3-Zone Long-Range IR Tracking (`GPIO 34, 35, 32`)**: Steers left, right, or straight forward toward detected thermal IR signatures on `ADC1` (Wi-Fi-safe analog channels).
- **Dedicated Close-Range Stop Sensor (`GPIO 25 DO`)**: Low-sensitivity digital flame trigger ensures the chassis drives all the way into effective nozzle range before halting (`STATE_EXTINGUISHING`), activating the water pump relay (`GPIO 23`), and sweeping the SG90 nozzle (`45°–135°` on `GPIO 21`).
- **Smoke & Gas Telemetry (`MQ-2` on `GPIO 33`)**: Continuous `ADC1` smoke monitoring streamed at `10 Hz`.
- **Dual-Escalation Safety Watchdog**: If flames persist past a configurable timeout (default `15s`), triggers onboard pulsed buzzer (`GPIO 22`) + phone audio/vibration alarms with selectable **Option 1** (hold & keep pumping) or **Option 2** (stop pump, auto-retreat, and hand off to Manual mode).
- **3S 18650 Anti-Brownout Power & Configurable 4WD L298N Turning**: `3× 18650` series pack (`11.1V–12.6V`), `5A–7.5A` inline fuse, dual `LM2596` buck isolation (`5.0V` logic + `1000 µF` cap / `7.4V` dedicated water pump), and 4-pin LEDC/digital `IN1–IN4` control (`GPIO 27, 16, 17, 18`; `ENA`/`ENB` jumpered to `+5V`) with 5 NVS-selectable turning profiles (`Differential Arc PWM`, `Pivot Coast`, `Pivot Brake`, `K-Turn Wiggle`, `Skid Spin`).

### 2. Android Landscape Controller (`android_app/`)
- **Zero-Config Discovery**: Resolves `firechaser.local` via Android `NsdManager` + Wi-Fi socket binding (`ConnectivityManager`), with automatic fallback to `192.168.4.1` (`FireChaser-ESP32` SoftAP) or optional `AP+STA` router Wi-Fi.
- **Ergonomic Split Controls**: Left panel vertical `FWD`/`BACK` throttle paddles + Right panel horizontal `LEFT`/`RIGHT` steering paddles with multi-touch `awaitEachGesture` input and haptics.
- **Center Tactical Console & Manual Pump Override**: Live sensor intensity bars (`FLAME L/C/R`, `CLOSE IO25`, `MQ-2`), fire engagement stopwatch, servo nozzle aim slider (`45°–135°`), and **PUMP ON/OFF** toggle usable even in `AUTO` idle mode with no fire.
- **Full-Screen Debug Console**: Structured monospace tables for Sensors (`Raw`, `Volts`, `State`), 4-Pin L298N & Actuator Pins, Network/Watchdog diagnostics (`RTT ms`, `Hz`, `RSSI`), and a pauseable live WebSocket RX/TX JSON log.
- **Bidirectional NVS Settings Sync**: 3-tab Settings modal (**Motor Driver**, **Relay & Triggers**, **Alarm & Network**) persisted in ESP32 `Preferences` (`NVS` flash) with instant `config_sync` / `settings_ack`.

---

## Repository Structure

```text
fire-chaser-robot/
├── esp32_fire_chaser/          # Main ESP32 autonomous FSM, NVS config, mDNS & WebSocket server
├── firmware/
│   └── diagnostics/            # Standalone bench test sketches (serial monitor @ 115200 baud)
│       ├── esp32_sensor_test/        # 3x Flame AO + Close Flame DO (IO25) + MQ-2 diagnostics
│       ├── esp32_buzzer_relay_test/  # Buzzer (IO22) & Relay (IO23) polarity/pulse tests
│       ├── esp32_servo_test/         # 180°/360° nozzle servo sweep & stop-pulse calibration
│       └── esp32_motor_test/         # L298N 4-pin bench sequence & burst drive tests
├── android_app/                # Kotlin + Jetpack Compose Android project (com.firechaser.app)
├── docs/
│   ├── HARDWARE_AND_STUDY_GUIDE.md   # Complete BOM, 38-pin allocation, safety & WebSocket spec
│   ├── circuit_schematic.{png,svg}   # A4-proportioned schematic (used pins only)
│   ├── perfboard_motherboard.{png,svg}# 48x65 2.54mm DIY solder & jumper layout
│   └── renders/                      # Cycles studio renders (Front, Left, Hero 3/4, Top)
├── blender/                    # Metric 3D assembly (.blend) & glTF export (.glb)
├── scripts/                    # Python generators for schematic & perfboard layouts
└── plan.md                     # Initial system revision architecture specification
```

---

## Pre-Built Android APK

Grab the ready-to-install debug APK directly from the **GitHub Releases** tab on this repository (no Android Studio build required), or connect your phone to the robot's default Wi-Fi hotspot:

- **SoftAP SSID:** `FireChaser-ESP32`
- **Password:** `firechaser123`
- **Endpoint:** `ws://firechaser.local:81` (or `ws://192.168.4.1:81`)

---

## Build Instructions

### ESP32 Firmware (`arduino-cli`)
Required libraries: `WebSockets`, `ArduinoJson`, `ESP32Servo`, plus built-in ESP32 `WiFi`, `ESPmDNS`, `Preferences`.
```powershell
arduino-cli compile --upload -p COM3 --fqbn esp32:esp32:esp32 esp32_fire_chaser
```

### Android App (`Gradle`)
```powershell
cd android_app
.\gradlew testDebugUnitTest assembleDebug
# APK output: app\build\outputs\apk\debug\app-debug.apk
```

---

## Hardware Documentation & Renders
- [Hardware Wiring & Study Guide](docs/HARDWARE_AND_STUDY_GUIDE.md)
- [Electrical Schematic (A4 PNG)](docs/circuit_schematic.png) | [SVG](docs/circuit_schematic.svg)
- [DIY 48×65 Perfboard Layout (PNG)](docs/perfboard_motherboard.png) | [SVG](docs/perfboard_motherboard.svg)
