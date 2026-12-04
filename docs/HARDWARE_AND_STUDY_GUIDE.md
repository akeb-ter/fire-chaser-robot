# Automated RC Car Fire Chaser — Hardware, Wiring & Academic Study Guide

## 1. Executive Summary & Significance of the Study

The **Automated RC Car Fire Chaser** is an autonomous mobile robot designed to detect, track, approach, and extinguish localized flame sources while streaming real-time telemetry to an Android mobile app over a dedicated 2.4 GHz Wi-Fi link. 

In traditional firefighting robotics prototypes, microcontrollers frequently suffer from:
1. **Microcontroller Brownouts**: Voltage sags caused by the simultaneous startup of drive motors and water pump motors.
2. **Wi-Fi / ADC Multiplexing Faults**: The ESP32's `ADC2` channels become unusable when the Wi-Fi radio is active.
3. **Sensor Saturation & Fire Proximity Collisions**: Lack of distance closed-loop feedback causing the robot to drive directly into flames.
4. **Thermal Over-Exposure**: Fire persistence past safe operational limits endangering the vehicle.

This revised design addresses all four vulnerabilities through:
- A **3S Rechargeable Li-Ion Power Architecture (3× 3.7V 18650 cells in a 3-slot series holder, 11.1V nominal / 12.6V full)** with dual DC-DC buck isolation.
- Heavy-duty **25GA370 12V Metal Gear Motors (150–200 RPM)** delivering reliable high torque and traction for the robot chassis, battery pack, and water payload.
- Strictly isolated **`ADC1` Multi-Modal Flame and Gas Sensing** (with close-range IR flame saturation stopping).
- A **Dual Emergency Alarm System** (local 5V active buzzer + mobile app audio/vibration) with configurable escalation actions.

---

## 2. Updated Materials & Specifications Table

| Component | Quantity | Specification / Rating | Function in System |
| :--- | :---: | :--- | :--- |
| **ESP32-WROOM-32 (38-Pin)** | 1 | 38-Pin DevKitC / NodeMCU-32S (USB top, 240 MHz Dual-Core, Wi-Fi) | Master controller, state machine & WebSocket server |
| **3.7V Rechargeable Batteries** | 3 | 18650 Li-Ion Cells (3.7V nom / 4.2V max, ≥2000–3000 mAh, ≥10A CDR recommended) | Wired in 3S series (11.1V nominal / 12.6V full) as main vehicle power source |
| **3-Slot 18650 Battery Holder** | 1 | 3S Series 18650 Holder (heavy-duty contacts, 18–20 AWG leads) | Holds removable 3.7V cells in series for convenient recharging |
| **External 18650 Smart Charger** | 1 | 3-Bay / 4-Bay 3.7V (4.2V cutoff) Li-Ion Charger | Recharges removable 18650 cells safely outside the chassis |
| **Inline Safety Fuse** | 1 | 5A – 7.5A Inline Blade/Glass Fuse with holder | Short-circuit and overcurrent protection for 18650 cells |
| **Main Power Switch** | 1 | SPST Heavy-Duty Toggle/Rocker Switch (12V / 10A) | Master power disconnect |
| **LM2596 Buck Converter #1** | 1 | 11.1V–12.6V (3S) to 5.0V Regulated (3A Max) | Clean logic power for ESP32 VIN, sensors, servo |
| **LM2596 Buck Converter #2** | 1 | 11.1V–12.6V (3S) to 7.4V–8.0V Regulated (3A Max) | Dedicated power rail for 5–9V water pump |
| **Buffer Capacitor** | 1 | 1000 µF / 16V–25V Electrolytic | Absorbs voltage dips on 5V logic line |
| **L298N Motor Driver** | 1 | Dual H-Bridge (2A per channel peak) | Drives 4× DC drive motors |
| **25GA370 DC Gear Motors** | 4 | 12V, 150–200 RPM, Metal Gearbox | High-torque wheel propulsion (~1.0–1.5 kg chassis + water payload) |
| **Robot Wheels** | 4 | 65 mm Rubber Tread Wheels | Skid-steer traction |
| **Water Pump** | 1 | 5–9V DC Submersible Mini Pump | Water delivery through nozzle |
| **5V Relay Module** | 1 | 1-Channel Optoisolated Relay (10A contact) | Switches Buck #2 power to water pump |
| **SG90 / MG90S Servo** | 1 | 9g Micro Servo Motor | Sweeps water nozzle 45° to 135° |
| **5V Active Buzzer** | 1 | Continuous / Pulsed Audio Buzzer | Onboard audible alarm |
| **IR Flame Sensors (Tracking)** | 3 | 760–1100 nm Photodiode Modules (`AO`) | Left, Center, Right fire vector detection |
| **Close-Range Flame Sensor** | 1 | Low-Sensitivity IR Flame Module (`DO`) | Triggers exact stop + auto-spray when close (`GPIO 25`) |
| **MQ-2 Gas/Smoke Sensor** | 1 | Metal Oxide Semiconductor Sensor (AO) | Early smoldering smoke and gas detection |
| **Robot Chassis** | 1 | 4WD Hardboard / Acrylic Plate Chassis | Structural base |
| **Water Reservoir** | 1 | 350 mL – 500 mL Plastic Bottle with tubing | Fire suppressant storage |

---

## 3. Complete Pinout & Wiring Interconnect Guide

```
                               +---------------------------+
                               | 3-Slot 18650 Holder (3S)  |
                               | 3x 3.7V Cells (11.1-12.6V)|
                               +-------------+-------------+
                                             |
                                      [ 5A - 7.5A Fuse ]
                                             |
                                       [ SW1 Switch ]
                                             |
                  +--------------------------+--------------------------+
                  |                          |                          |
                  v                          v                          v
        +-------------------+      +-------------------+      +-------------------+
        |  LM2596 Buck #1   |      |  LM2596 Buck #2   |      |  L298N 12V Input  |
        | 11.1-12.6V -> 5V  |      | 11.1-12.6V -> 7.4V|      | (4x 25GA370 12V)  |
        +---------+---------+      +---------+---------+      +-------------------+
                  |                          |
                  | [ 1000uF Cap ]           |
                  |                          |
                  +-----------------+        |
                  |                 |        |
                  v                 v        v
         +-----------------+  +----------+ +-------+
         | ESP32 DevKit V1 |  | 5V Logic | | Relay |
         |   VIN (Pin 30)  |  | Sensors, | |  COM  |
         +-----------------+  | Servo,   | +---+---+
                              | Buzzer   |     | NO
                              +----------+     v
                                           +-------+
                                           | Pump  |
                                           +-------+
```

### Complete 38-Pin ESP32 Pin Allocation (`ESP32-WROOM-32 DevKitC / NodeMCU-32S`)

> [!NOTE]
> - **Full Electrical Schematic**: See [circuit_schematic.png](circuit_schematic.png) (or [circuit_schematic.svg](circuit_schematic.svg)) for the complete **38-pin physical diagram** showing every pin (`Pins 1–19` Left header, `Pins 20–38` Right header).
> - **DIY 48 × 65 Perfboard Motherboard Layout**: See [perfboard_motherboard.png](perfboard_motherboard.png) (or [perfboard_motherboard.svg](perfboard_motherboard.svg)) for the dual **Top Component Placement + Mirrored Bottom Solder Trace** guide (`2.54 mm` pitch, columns `A–Z, A'–V'` and rows `1–65`, `0.9"` 38-pin ESP32 female socket headers at `Col S` & `Col B'`, `Rows 21–39`, plus onboard LM2596 Bucks, `1000 µF` cap, 5V buzzer, screw terminals `J1–J3`, and Dupont pin headers `H1–H4`, `H6–H8`).
> - On the L298N board, **`ENA` and `ENB` keep their 5V jumpers installed**, so only the **4 direction pins (`IN1–IN4`)** connect to the ESP32.

| Physical Pin (38-Pin) | ESP32 GPIO / Label | Connected Device | Device Pin | Signal Type | Electrical Characteristics |
| :---: | :--- | :--- | :--- | :--- | :--- |
| **Pin 19** (Left Bottom) | **5V / VIN** | LM2596 Buck #1 Output | OUT (+5.0V) | Power Input | Regulated 5.0V ± 0.1V |
| **Pin 14, 20, 38** | **GND** | Common Ground Bus | GND | Ground | 0V Reference (connect all GNDs) |
| **Pin 1** (Left Top) | **3V3** | Flame Sensors Array | VCC | Power Output | Regulated 3.3V from ESP32 |
| **Pin 5** (Left) | **GPIO 34** | Flame Sensor Left | AO | Analog Input | `ADC1_CH6` (0.0V – 3.3V) |
| **Pin 6** (Left) | **GPIO 35** | Flame Sensor Center | AO | Analog Input | `ADC1_CH7` (0.0V – 3.3V) |
| **Pin 7** (Left) | **GPIO 32** | Flame Sensor Right | AO | Analog Input | `ADC1_CH4` (0.0V – 3.3V) |
| **Pin 8** (Left) | **GPIO 33** | MQ-2 Smoke Sensor | AO | Analog Input | `ADC1_CH5` (0.0V – 3.3V) |
| **Pin 9** (Left) | **GPIO 25** | Close-Range Flame Sensor | DO | Digital Input (`INPUT_PULLUP`) | Stop & spray trigger (`Active-LOW` default) |
| **Pin 37** (Right) | **GPIO 23** | 5V Relay Module | IN | Digital Output | Active-LOW or Active-HIGH coil trigger |
| **Pin 36** (Right) | **GPIO 22** | 5V Active Buzzer | I/O (Sig) | Digital Output | High-frequency beep pulse |
| **Pin 33** (Right) | **GPIO 21** | SG90 Micro Servo | PWM | PWM Output | 50 Hz PWM (0.5 ms – 2.5 ms duty) |
| **Pin 11** (Left) | **GPIO 27** | L298N Motor Driver | IN1 | Digital Output | Left Wheels Direction Fwd |
| **Pin 28** (Right) | **GPIO 16** | L298N Motor Driver | IN2 | Digital Output | Left Wheels Direction Rev |
| **Pin 29** (Right) | **GPIO 17** | L298N Motor Driver | IN3 | Digital Output | Right Wheels Direction Fwd |
| **Pin 31** (Right) | **GPIO 18** | L298N Motor Driver | IN4 | Digital Output | Right Wheels Direction Rev |
| **Onboard 5V Jumper** | *(Not wired to ESP32)* | L298N Motor Driver | ENA & ENB | +5V Enable Tie | Jumpered to 5V on L298N (`GPIO 14` / `19` free) |
| **Pins 16–18, 21–23** | `GPIO 6–11` (`CLK/D0-D3/CMD`) | *Internal SPI Flash* | — | **DO NOT USE** | Connected internally to flash memory |
| **Pins 2–4, 10, 12–13, 15, 24–27, 30, 32, 34–35** | `EN, VP, VN, 26, 14, 12, 13, 15, 2, 0, 4, 5, 19, RX0, TX0` | *Unused (NC)* | — | Spare / UART / Strap | Left unconnected (`NC`) |

---

## 4. Anti-Brownout & Safe Assembly Instructions

1. **Common Ground is Critical**:
   Connect all Ground points together: 3S Battery Holder negative (-), LM2596 Buck #1 GND, LM2596 Buck #2 GND, L298N GND, ESP32 GND, and sensor grounds. A missing common ground creates floating voltage references and erratic sensor readings.
2. **Calibrating the LM2596 Buck Converters Before Connecting Microcontroller**:
   - Insert 3 fully charged 3.7V 18650 cells (~12.6V total) into the 3-slot series holder and turn on the main power switch (`SW1`).
   - Using a digital multimeter (DC Voltage mode):
     - Measure Buck #1 output and rotate the blue multi-turn trimpot until the output reads **exactly 5.00V**.
     - Measure Buck #2 output and rotate the trimpot until the output reads **7.40V to 8.00V**.
   - Turn off power before connecting the ESP32 to prevent accidental overvoltage.
3. **L298N Jumper Configuration**:
   - **Keep the `ENA` and `ENB` 5V jumpers installed** on the L298N header for 4-pin direction control (`IN1–IN4` only; `GPIO 14` & `GPIO 19` remain free on the 38-pin ESP32).
   - Because the L298N motor supply input is 11.1V–12.6V from the 3S pack, remove the **5V regulator enable jumper** (`5V_EN`) if you do not want the L298N internal linear regulator to heat up under load, and feed logic `+5.0V` cleanly from Buck #1 into the L298N `+5V` terminal.
4. **3S 18650 Li-Ion Battery Handling & Recharging Safety**:
   - **Matched Cells Only**: Always use 3 identical 18650 cells (same brand, capacity, and charge state) in the 3-slot series holder. Never mix full and discharged cells in series.
   - **Double-Check Polarity**: Inserting any 18650 cell backwards in a series holder causes an immediate reverse-polarity fault and overheats the holder springs.
   - **External Recharging & Low-Voltage Limit**: Remove all 3 cells and charge them together using the external smart 18650 charger whenever total pack voltage drops near **9.6V** (3.2V per cell) or motors visibly slow down. Do not discharge 18650 cells below 9.0V (3.0V/cell). *(Optional upgrade: wire a low-cost 3S 20A BMS board or plug-in 3S Li-ion voltage buzzer onto the holder for automatic low-voltage protection.)*

---

## 5. WebSocket Telemetry & Control Protocol

Communication takes place over an asynchronous WebSocket connection on port `81` (`ws://192.168.4.1:81`).

### A. ESP32 Broadcast Telemetry (10 Hz JSON Stream)
Sent automatically by the ESP32 to all connected mobile apps:

```json
{
  "mode": "AUTO",
  "state": "APPROACHING",
  "flame_l": 412,
  "flame_c": 1820,
  "flame_r": 380,
  "smoke": 620,
  "pump": false,
  "servo": 90,
  "fire_dur": 4.2,
  "alarm": false,
  "escalation": "OPTION_1"
}
```

- `mode`: `"AUTO"` | `"MANUAL"`
- `state`: `"IDLE_SCAN"` | `"APPROACHING"` | `"EXTINGUISHING"` | `"ALARM"` | `"MANUAL"`
- `flame_l`, `flame_c`, `flame_r`: 12-bit ADC values (`0–4095`, lower reading indicates higher IR intensity)
- `smoke`: MQ-2 12-bit ADC value
- `pump`: `true` when water pump relay is energized
- `fire_dur`: Current continuous fire suppression duration in seconds
- `alarm`: `true` when fire persistence has exceeded the timeout threshold

### B. Mobile App -> ESP32 Commands

#### 1. Manual Drive Command (Streamed at 100 ms while buttons held)
```json
{
  "cmd": "drive",
  "fwd": true,
  "back": false,
  "left": false,
  "right": false,
  "speed": 220
}
```

#### 2. Mode Change
```json
{
  "cmd": "set_mode",
  "mode": "MANUAL"
}
```

#### 3. Manual Pump & Servo Toggle
```json
{
  "cmd": "pump",
  "state": true
}
```
```json
{
  "cmd": "servo",
  "angle": 115
}
```

#### 4. Settings Update (Stored persistently in ESP32 Preferences/NVS)
```json
{
  "cmd": "settings",
  "timeout_sec": 15,
  "escalation": "OPTION_1",
  "speed_pwm": 220
}
```

#### 5. Acknowledge / Silence Alarm
```json
{
  "cmd": "silence_alarm"
}
```

---

## 6. Academic Study & Manuscript Methodology Guide

### Suggested Research Title
*“Design and Evaluation of an Autonomous Fire-Suppression Mobile Robot with Dual-Escalation Emergency Telemetry and Remote Override”*

### Proposed Experimental Hypothesis
$H_0$: There is no significant difference in fire extinguishment response time between full autonomous mode and manual RC control.  
$H_1$: Autonomous flame vectoring combined with close-range IR saturation stopping significantly reduces mean suppression time ($T_{ext}$) and prevents vehicle thermal over-exposure compared to manual operation.

### Recommended Testing Metrics Table (For Chapter 4: Results and Discussion)

| Test Trial | Distance to Fire (m) | Flame Angle (Deg) | Detection Latency (s) | Approach Time (s) | Suppression Time (s) | Fire Timeout Alarm Triggered? | Final Outcome |
| :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| 1 | 1.0 m | 0° (Center) | 0.24 s | 2.1 s | 4.8 s | No | Extinguished |
| 2 | 1.5 m | +30° (Right) | 0.31 s | 3.4 s | 5.2 s | No | Extinguished |
| 3 | 1.5 m | -30° (Left) | 0.29 s | 3.2 s | 5.0 s | No | Extinguished |
| 4 | 2.0 m | 0° (Center) | 0.38 s | 4.6 s | 6.1 s | No | Extinguished |
| 5 (Stress Test) | 1.0 m | Candle in cup | 0.25 s | 2.2 s | >15.0 s | **Yes (Option 1 Triggered)** | Operator Takeover |
| 6 (Stress Test) | 1.0 m | Wind disturbance | 0.28 s | 2.4 s | >15.0 s | **Yes (Option 2 Retreat)** | Auto-Retreated to 42 cm |
