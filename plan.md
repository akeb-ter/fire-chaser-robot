# Automated RC Car Fire Chaser — ESP32 & Android Studio Implementation Plan (3S 18650 Li-Ion Revision)

## Goal Description

Upgrade the **Automated RC Car Fire Chaser** design from [details.jpg](details.jpg) by replacing the Arduino Uno with an **ESP32** for integrated Wi-Fi communication, updating the power system to **3× rechargeable 3.7V 18650 Li-Ion batteries in a 3-slot series holder (3S: 11.1V nominal / 12.6V full)** with safety fusing and **Dual LM2596 Buck Converters**, using **25GA370 12V Metal Gear Motors (150–200 RPM)** for durable high-torque propulsion, and building an **Android Studio (Kotlin + Jetpack Compose)** mobile application.

### Core Workflow & System Capabilities
1. **Autonomous Fire Detection & Suppression (`AUTO` Mode)**:
   - Scans for fire using **3 front-mounted IR Flame Sensors** (Left, Center, Right) and monitors ambient smoke/combustible gas via an **MQ-2 Smoke/Gas Sensor** (both routed to `ADC1` to preserve 2.4 GHz Wi-Fi).
   - Navigates automatically toward the detected flame using the **L298N Motor Driver** driving **4× 25GA370 12V Metal Gear Motors** (150–200 RPM for high payload torque and ~40–60 cm/s response speed), and stops at close range once IR flame intensity reaches saturation (`FLAME_SATURATE_LEVEL`).
   - Activates the **5–9V Submersible Water Pump** powered by a dedicated **7.4V LM2596 Buck Converter** through a **5V Relay Module**, while sweeping the **SG90 Micro Servo** (`45°` to `135°`) to extinguish the fire evenly.
2. **Prolonged Fire Alarm & Dual Escalation (`ALARM` State)**:
   - Tracks continuous fire engagement duration. If the flame remains unextinguished past a configurable threshold (default `15 seconds`), the ESP32 sounds the **onboard 5V Active Buzzer** (loud rapid pulsed alert) and pushes an immediate **Wi-Fi WebSocket alarm event** to the Android app.
   - The Android app triggers simultaneous audio alert tones, vibration patterns, and a prominent flashing emergency takeover banner.
   - Supports two user-configurable escalation actions (selectable in the Android app Settings):
     - **Option 1 — Keep Pumping in Place + Alert & Prompt Takeover**: Robot holds its safe position, continues spraying and sweeping water, sounds the onboard buzzer and phone alarm, and switches/prompts for Manual Remote Control.
     - **Option 2 — Auto-Retreat + Switch to Manual Control**: Robot stops the pump, automatically reverses for `1.2 seconds` (`RETREAT_DURATION_MS`) to protect chassis components from thermal damage, sounds the onboard buzzer and phone alarm, and hands full control to the mobile app.
3. **Ergonomic Split Remote Controller (`MANUAL` Mode)**:
   - Landscape split-hand layout in Jetpack Compose:
     - **Left Side**: Hold-to-move **Forward** and **Backward** throttle buttons.
     - **Right Side**: Hold-to-move **Left** and **Right** steering buttons (supports combined throttle + steering or skid spin-in-place).
     - **Center Console**: Live sensor telemetry (Flame L/C/R, Smoke level, Fire duration timer), **Mode Switch (`AUTO` / `MANUAL`)**, **Water Pump Toggle**, and **Servo Nozzle Angle Slider / Sweep Toggle**.

---

## Power & Mechanical Architecture (3S 18650 Li-Ion Revision)

> [!IMPORTANT]
> **Key Revisions for the 3S 18650 Battery Holder Setup (11.1V–12.6V)**
> 1. **3S Rechargeable Battery Protection**: High-drain 18650 Li-Ion cells in series can deliver 20A+ into a short circuit. An inline **5A–7.5A Fuse** is placed immediately after the 3-slot battery holder positive terminal, followed by a heavy-duty SPST toggle switch (`SW1`). Cells are removed and recharged externally on a smart 18650 charger.
> 2. **Dual LM2596 Buck Architecture (Inductive Surge Isolation)**:
>    - **Buck #1 (Logic)**: Steps 11.1V–12.6V down to **5.0V Regulated** for the ESP32 `VIN`, sensors, SG90 servo, buzzer, and relay logic. Buffered by a **1000 µF / 16V electrolytic capacitor** to eliminate brownouts.
>    - **Buck #2 (Pump)**: Steps 11.1V–12.6V down to **7.4V–8.0V Dedicated** for the 5–9V submersible water pump. This prevents noisy motor inrush current from interfering with the microcontroller.
> 3. **High-Torque 25GA370 12V DC Metal Gear Motors (150–200 RPM)**:
>    - Paired with the lightweight 3S 18650 pack and water reservoir (~1.0–1.5 kg total), the **25GA370 12V (150–200 RPM)** metal gearboxes provide strong torque (>10 kg·cm combined stall torque) without gear stripping during skid-steering turns.

---

## System Architecture

```mermaid
flowchart TD
    subgraph Power["3S 18650 Li-Ion Power System (11.1V-12.6V)"]
        BATT["3x 3.7V 18650 Cells in 3-Slot Holder"]
        FUSE["Inline Fuse (5A-7.5A) + SW1 Switch"]
        BUCK1["LM2596 Buck #1 (3S -> 5.0V Regulated Logic)"]
        BUCK2["LM2596 Buck #2 (3S -> 7.4V Dedicated Pump Rail)"]
        CAP["1000uF / 16V Anti-Brownout Buffer Cap"]
    end

    subgraph Sensors["Sensors (ADC1 Safe & 5V Logic)"]
        FL["Left Flame Sensor (AO -> GPIO 34)"]
        FC["Center Flame Sensor (AO -> GPIO 35)"]
        FR["Right Flame Sensor (AO -> GPIO 32)"]
        MQ["MQ-2 Smoke/Gas Sensor (AO -> GPIO 33)"]
    end

    subgraph MCU["ESP32-WROOM-32 (38-Pin DevKitC / NodeMCU-32S)"]
        FSM["Autonomous Fire-Chaser FSM"]
        TMR["Fire Persistence Watchdog Timer"]
        WS["Async WebSocket Server (SoftAP + STA @ Port 81)"]
    end

    subgraph Actuators["Actuators"]
        L298N["L298N Driver (Fed by 12V Rail)"]
        MOTORS["4x 25GA370 12V Metal Gear Motors (150-200 RPM)"]
        RELAY["5V Relay Module (COM fed by Buck #2 7.4V)"]
        PUMP["5-9V Submersible Water Pump"]
        SERVO["SG90 / MG90S Nozzle Sweep Servo (GPIO 21)"]
        BUZZER["5V Active Buzzer Audio Alarm (GPIO 22)"]
    end

    subgraph Android["Android Studio Companion App (Kotlin + Compose)"]
        DASH["Live Telemetry & Emergency Flashing Banner"]
        CTRL["Split RC Controller (L: Throttle | R: Steering)"]
        SET["Settings (Timeout, Escalation Option 1 vs 2, Speed)"]
    end

    BATT --> FUSE
    FUSE --> BUCK1
    FUSE --> BUCK2
    FUSE -->|"12V Direct"| L298N
    BUCK1 --> CAP
    CAP -->|"5.0V Clean"| MCU
    CAP -->|"5.0V Logic"| Sensors
    CAP -->|"5.0V Logic"| BUZZER
    CAP -->|"5.0V Logic"| SERVO
    BUCK2 -->|"7.4V Pump Power"| RELAY
    RELAY --> PUMP
    L298N --> MOTORS

    Sensors --> MCU
    MCU --> Actuators
    MCU <-->|"Wi-Fi WebSocket (10Hz JSON Telemetry)"| Android
```

---

## ESP32 Pinout Mapping (38-Pin ESP32-WROOM-32)

| Component | Pin Function | 38-Pin Physical Pin | ESP32 GPIO | Pin Type | Notes |
| :--- | :--- | :---: | :--- | :--- | :--- |
| **Flame Sensor Left** | Analog AO | Pin 5 (Left) | `GPIO 34` | Input (`ADC1_CH6`) | Safe with Wi-Fi active |
| **Flame Sensor Center** | Analog AO | Pin 6 (Left) | `GPIO 35` | Input (`ADC1_CH7`) | Safe with Wi-Fi active |
| **Flame Sensor Right** | Analog AO | Pin 7 (Left) | `GPIO 32` | Input (`ADC1_CH4`) | Safe with Wi-Fi active |
| **MQ-2 Smoke Sensor** | Analog AO | Pin 8 (Left) | `GPIO 33` | Input (`ADC1_CH5`) | Safe with Wi-Fi active |
| **Water Pump Relay** | In (Signal) | Pin 37 (Right) | `GPIO 23` | Output (Digital) | Active-LOW / Active-HIGH trigger |
| **Active Buzzer** | Signal | Pin 36 (Right) | `GPIO 22` | Output (Digital) | Rapid pulse alarm on timeout |
| **Nozzle Sweep Servo** | PWM Signal | Pin 33 (Right) | `GPIO 21` | Output (LEDC/PWM) | 45° to 135° sweep |
| **L298N Driver** | ENA & ENB | — | *5V Jumpers* | Enable Tie | Kept jumpered to `+5V` on L298N (`GPIO 14` / `19` free) |
| **L298N Driver** | IN1 (Left Dir) | Pin 11 (Left) | `GPIO 27` | Output (Digital) | Motor direction control |
| **L298N Driver** | IN2 (Left Dir) | Pin 28 (Right) | `GPIO 16` | Output (Digital) | Motor direction control |
| **L298N Driver** | IN3 (Right Dir) | Pin 29 (Right) | `GPIO 17` | Output (Digital) | Motor direction control |
| **L298N Driver** | IN4 (Right Dir) | Pin 31 (Right) | `GPIO 18` | Output (Digital) | Motor direction control |
| **Logic Power Input** | 5V / VIN | Pin 19 (Left) | `5V / VIN` | Power In | From LM2596 Buck #1 (5.0V) |
| **Sensor 3.3V Output** | 3V3 | Pin 1 (Left) | `3V3` | Power Out | Feeds 3-Zone Flame Array VCC |
| **Common Ground** | GND | Pins 14, 20, 38 | `GND` | Ground Bus | Common ground for entire vehicle |

---

## Proposed Deliverables

1. **Documentation & Schematics (`docs/`)**:
   - `docs/circuit_schematic.png`: Publication-quality 300 DPI full 38-pin schematic with solid white background.
   - `docs/circuit_schematic.svg`: Infinite scalable vector schematic.
   - `docs/perfboard_motherboard.png`: 300 DPI Dual-View DIY 48 × 65 perfboard motherboard layout (Top Component View + Mirrored Bottom Solder View).
   - `docs/perfboard_motherboard.svg`: Infinite scalable vector perfboard layout.
   - `docs/HARDWARE_AND_STUDY_GUIDE.md`: Wiring pinout, 3S 18650 power distribution, and academic defense guide.
2. **ESP32 Arduino Firmware (`esp32_fire_chaser/`)**:
   - `esp32_fire_chaser/config.h`: Pin definitions, thresholds, Wi-Fi Access Point credentials.
   - `esp32_fire_chaser/esp32_fire_chaser.ino`: Full non-blocking firmware with state machine, dual alarm, and WebSocket server.
3. **Android Studio Mobile App (`android_app/`)**:
   - Complete project in Kotlin + Jetpack Compose with split controls (Left thumb: Throttle, Right thumb: Steering), live telemetry radar, audible + vibration alarm, and settings dialog.
