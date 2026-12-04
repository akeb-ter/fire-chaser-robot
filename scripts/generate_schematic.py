"""
Automated RC Car Fire Chaser - ESP32 Electrical Circuit Schematic (A4 Landscape, Used Pins Only)
Publication-grade IEEE schematic generator using SchemDraw.

Hardware Configuration:
  - MCU: ESP32-WROOM-32 DevKitC / NodeMCU-32S (38-Pin; Used Pins Only shown)
  - Power: 3x 3.7V 18650 Li-Ion Cells in 3-Slot Series Holder (3S: 11.1V Nom / 12.6V Max)
           + 5A-7.5A Inline Fuse + SW1 + Dual LM2596 Buck Converters (5.0V Logic + 7.4V Pump)
  - Drive: L298N Dual H-Bridge (ENA & ENB jumpered to 5V; 4-pin direction control IN1-IN4)
           + 4x 25GA370 12V Metal Gear Motors (150-200 RPM)
  - Sensors: 3-Zone Flame Array (ADC1), Close-Range Low-Sens Flame Sensor (GPIO 25 DO), MQ-2 Gas/Smoke (ADC1)
  - Actuators: 5V Optoisolated Relay + 5-9V Pump, 5V Active Buzzer, SG90 Nozzle Sweep Servo

Outputs:
  - docs/circuit_schematic.svg
  - docs/circuit_schematic.png (300 DPI, A4 Landscape proportioned, solid white background)
"""

import os
import schemdraw
import schemdraw.elements as elm
from schemdraw.elements import Ic, IcPin


def create_schematic():
    os.makedirs("docs", exist_ok=True)

    # Sized for A4 Landscape (~11.3" x ~7.7" => ~3390 x 2310 px @ 300 DPI)
    # so 9-11 pt labels remain large and crisp when placed on an A4 sheet.
    d = schemdraw.Drawing(fontsize=9.5, unit=1.55, inches_per_unit=0.222, lw=1.6)

    # =============================================================
    # 1. ESP32-WROOM-32 (38-PIN DEVKITC / NODEMCU-32S) - USED PINS ONLY
    #    Physical pin order (USB at TOP):
    #      Left column : Pin 1 (top) .. Pin 19 (bottom)
    #      Right column: Pin 38 (top) .. Pin 20 (bottom)
    #    Note: SchemDraw Ic lists side pins from BOTTOM to TOP.
    # =============================================================
    esp_w = 18.4
    esp_h = 17.8
    esp_x = -7.4
    esp_y = 3.2

    # Left Header (Used pins only): Pin 19 (bottom) -> Pin 1 (top)
    esp_pins_l = [
        IcPin(name='5V/VIN (+5V)', pin='19', anchorname='P19_VIN', side='L', lblsize=9.5, pinlblsize=8.5),
        IcPin(name='GND', pin='14', anchorname='P14_GND', side='L', lblsize=9.5, pinlblsize=8.5),
        IcPin(name='GPIO 27 (IN1)', pin='11', anchorname='P11_27', side='L', lblsize=9.5, pinlblsize=8.5),
        IcPin(name='GPIO 25 (Close)', pin='9', anchorname='P9_25', side='L', lblsize=9.5, pinlblsize=8.5),
        IcPin(name='GPIO 33 (MQ-2)', pin='8', anchorname='P8_33', side='L', lblsize=9.5, pinlblsize=8.5),
        IcPin(name='GPIO 32 (Flame R)', pin='7', anchorname='P7_32', side='L', lblsize=9.5, pinlblsize=8.5),
        IcPin(name='GPIO 35 (Flame C)', pin='6', anchorname='P6_35', side='L', lblsize=9.5, pinlblsize=8.5),
        IcPin(name='GPIO 34 (Flame L)', pin='5', anchorname='P5_34', side='L', lblsize=9.5, pinlblsize=8.5),
        IcPin(name='3V3 (Flame VCC)', pin='1', anchorname='P1_3V3', side='L', lblsize=9.5, pinlblsize=8.5),
    ]

    # Right Header (Used pins only): Pin 20 (bottom) -> Pin 38 (top)
    esp_pins_r = [
        IcPin(name='GND', pin='20', anchorname='P20_GND', side='R', lblsize=9.5, pinlblsize=8.5),
        IcPin(name='GPIO 16 (IN2)', pin='28', anchorname='P28_16', side='R', lblsize=9.5, pinlblsize=8.5),
        IcPin(name='GPIO 17 (IN3)', pin='29', anchorname='P29_17', side='R', lblsize=9.5, pinlblsize=8.5),
        IcPin(name='GPIO 18 (IN4)', pin='31', anchorname='P31_18', side='R', lblsize=9.5, pinlblsize=8.5),
        IcPin(name='GPIO 21 (Servo)', pin='33', anchorname='P33_21', side='R', lblsize=9.5, pinlblsize=8.5),
        IcPin(name='GPIO 22 (Buzzer)', pin='36', anchorname='P36_22', side='R', lblsize=9.5, pinlblsize=8.5),
        IcPin(name='GPIO 23 (Relay)', pin='37', anchorname='P37_23', side='R', lblsize=9.5, pinlblsize=8.5),
        IcPin(name='GND', pin='38', anchorname='P38_GND', side='R', lblsize=9.5, pinlblsize=8.5),
    ]

    esp32 = d.add(Ic(
        size=(esp_w, esp_h),
        pins=esp_pins_l + esp_pins_r
    ).at((esp_x, esp_y)).label(
        '[ USB AT TOP ]\n\n'
        'ESP32-WROOM-32\n'
        '(Used Pins Only)\n\n'
        'ADC1: 32-35\n'
        'Wi-Fi SoftAP\n'
        'WebSocket :81',
        loc='center', fontsize=9.0, color='navy'
    ))

    # =============================================================
    # 2. POWER MANAGEMENT SYSTEM (Top Row - Completely clear of Relay)
    # =============================================================
    power_y = 26.2

    batt_pins = [
        IcPin(name='(-)', anchorname='NEG', side='R', lblsize=9.5),
        IcPin(name='(+)', anchorname='POS', side='R', lblsize=9.5),
    ]
    battery = d.add(Ic(size=(7.0, 3.4), pins=batt_pins).at((-20.8, power_y)).label(
        '3S 18650 Holder\n3x 3.7V Li-Ion\n(11.1-12.6V)',
        'center', fontsize=9.0
    ))

    # Buck #1: 3S (11.1-12.6V) -> 5.0V Regulated Logic Rail
    buck1_pins_l = [
        IcPin(name='IN-', anchorname='GND_IN', side='L', lblsize=8.5),
        IcPin(name='IN+', anchorname='VIN', side='L', lblsize=8.5),
    ]
    buck1_pins_r = [
        IcPin(name='OUT-', anchorname='GND_OUT', side='R', lblsize=8.5),
        IcPin(name='+5V', anchorname='VOUT', side='R', lblsize=8.5),
    ]
    buck1 = d.add(Ic(size=(7.0, 3.4), pins=buck1_pins_l + buck1_pins_r).at((-8.2, power_y)).label(
        'LM2596\nBuck #1\n(5.0V)',
        'center', fontsize=9.0
    ))

    # Buck #2: 3S (11.1-12.6V) -> 7.4V Dedicated Pump Rail
    buck2_pins_l = [
        IcPin(name='IN-', anchorname='GND_IN', side='L', lblsize=8.5),
        IcPin(name='IN+', anchorname='VIN', side='L', lblsize=8.5),
    ]
    buck2_pins_r = [
        IcPin(name='OUT-', anchorname='GND_OUT', side='R', lblsize=8.5),
        IcPin(name='+7.4V', anchorname='VOUT', side='R', lblsize=8.5),
    ]
    buck2 = d.add(Ic(size=(7.0, 3.4), pins=buck2_pins_l + buck2_pins_r).at((4.2, power_y)).label(
        'LM2596\nBuck #2\n(7.4V)',
        'center', fontsize=9.0
    ))

    # =============================================================
    # 3. SENSOR MODULES (Left Side - Aligned with ESP32 Left Pins)
    # =============================================================
    sensor_x = -20.8

    flame_pins = [
        IcPin(name='AO R', anchorname='AO_R', side='R', lblsize=9.5),
        IcPin(name='AO C', anchorname='AO_C', side='R', lblsize=9.5),
        IcPin(name='AO L', anchorname='AO_L', side='R', lblsize=9.5),
        IcPin(name='GND', anchorname='GND', side='R', lblsize=9.5),
        IcPin(name='3.3V', anchorname='VCC', side='R', lblsize=9.5),
    ]
    flame_array = d.add(Ic(size=(7.6, 8.2), pins=flame_pins).at((sensor_x, 14.4)).label(
        '3-Zone IR\nFlame\nArray',
        'center', fontsize=9.5
    ))

    mq2_pins = [
        IcPin(name='GND', anchorname='GND', side='R', lblsize=9.5),
        IcPin(name='5V', anchorname='VCC', side='R', lblsize=9.5),
        IcPin(name='AO', anchorname='AO', side='R', lblsize=9.5),
    ]
    mq2 = d.add(Ic(size=(7.6, 4.4), pins=mq2_pins).at((sensor_x, 9.2)).label(
        'MQ-2 Gas /\nSmoke',
        'center', fontsize=9.5
    ))

    close_pins = [
        IcPin(name='GND', anchorname='GND', side='R', lblsize=9.5),
        IcPin(name='3.3V', anchorname='VCC', side='R', lblsize=9.5),
        IcPin(name='DO (Stop)', anchorname='DO', side='R', lblsize=9.5),
    ]
    flame_close = d.add(Ic(size=(7.6, 4.0), pins=close_pins).at((sensor_x, 3.0)).label(
        'Close-Range\nFlame (DO)',
        'center', fontsize=9.0
    ))

    # =============================================================
    # 4. ACTUATOR MODULES (Right Side - Aligned with ESP32 Right Pins)
    # =============================================================
    act_x = 15.2

    # L298N Dual H-Bridge: 4-Pin Direction Control (ENA/ENB Jumpered to 5V)
    l298n_pins_l = [
        IcPin(name='ENA=5V', anchorname='ENA', side='L', lblsize=8.5),
        IcPin(name='ENB=5V', anchorname='ENB', side='L', lblsize=8.5),
        IcPin(name='+5V In', anchorname='V5', side='L', lblsize=8.5),
        IcPin(name='IN1 (L+)', anchorname='IN1', side='L', lblsize=9.0),
        IcPin(name='IN2 (L-)', anchorname='IN2', side='L', lblsize=9.0),
        IcPin(name='IN3 (R+)', anchorname='IN3', side='L', lblsize=9.0),
        IcPin(name='IN4 (R-)', anchorname='IN4', side='L', lblsize=9.0),
    ]
    l298n_pins_r = [
        IcPin(name='GND', anchorname='GND', side='B', lblsize=9.0),
        IcPin(name='OUT4', anchorname='OUT4', side='R', lblsize=8.5),
        IcPin(name='OUT3', anchorname='OUT3', side='R', lblsize=8.5),
        IcPin(name='OUT2', anchorname='OUT2', side='R', lblsize=8.5),
        IcPin(name='OUT1', anchorname='OUT1', side='R', lblsize=8.5),
        IcPin(name='12V', anchorname='V12', side='R', lblsize=8.5),
    ]
    l298n = d.add(Ic(size=(8.4, 11.4), pins=l298n_pins_l + l298n_pins_r).at((act_x, 1.8)).label(
        'L298N\nDriver\n\nENA/ENB\nto 5V;\nNo 5V Reg',
        'center', fontsize=8.5
    ))

    servo_pins = [
        IcPin(name='GND', anchorname='GND', side='L', lblsize=9.0),
        IcPin(name='5V', anchorname='VCC', side='L', lblsize=9.0),
        IcPin(name='PWM', anchorname='PWM', side='L', lblsize=9.0),
    ]
    servo = d.add(Ic(size=(7.2, 3.0), pins=servo_pins).at((act_x, 14.0)).label(
        'SG90\nServo',
        'center', fontsize=9.5
    ))

    buzz_pins = [
        IcPin(name='GND', anchorname='GND', side='L', lblsize=9.0),
        IcPin(name='5V', anchorname='VCC', side='L', lblsize=9.0),
        IcPin(name='SIG', anchorname='SIG', side='L', lblsize=9.0),
    ]
    buzzer = d.add(Ic(size=(7.2, 3.0), pins=buzz_pins).at((act_x, 17.6)).label(
        '5V Active\nBuzzer',
        'center', fontsize=9.5
    ))

    relay_pins_l = [
        IcPin(name='GND', anchorname='GND', side='L', lblsize=8.5),
        IcPin(name='5V', anchorname='VCC', side='L', lblsize=8.5),
        IcPin(name='IN', anchorname='IN_SIG', side='L', lblsize=8.5),
        IcPin(name='COM', anchorname='COM', side='L', lblsize=8.5),
    ]
    relay_pins_r = [
        IcPin(name='NO', anchorname='NO', side='R', lblsize=9.0),
    ]
    relay = d.add(Ic(size=(7.2, 4.0), pins=relay_pins_l + relay_pins_r).at((act_x, 21.2)).label(
        '5V Relay\n(+7.4V\nCOM)',
        'center', fontsize=9.0
    ))

    # =============================================================
    # 5. POWER & GROUND ROUTING
    # =============================================================
    # ESP32 Grounds (All 3 physical GND pins)
    d.add(elm.Line().at(esp32.P14_GND).left(0.8))
    d.add(elm.Ground())
    d.add(elm.Line().at(esp32.P38_GND).right(0.8))
    d.add(elm.Ground())
    d.add(elm.Line().at(esp32.P20_GND).right(0.8))
    d.add(elm.Ground())

    # ESP32 5V / VIN (Pin 19 -> +5.0V Power Net Flag)
    d.add(elm.Line().at(esp32.P19_VIN).left(1.1))
    d.add(elm.Vdd(color='red').theta(0).label('+5.0V', 'top', color='red', fontsize=9.5))

    # Battery Protection and High 3S Bus (y = 31.2)
    bus_y = 31.2
    d.add(elm.Line().at(battery.POS).right(0.4))
    d.add(elm.Fuse().right(1.5).label('5-7.5A', 'top', fontsize=9.0))
    d.add(elm.Line().right(0.4))
    d.add(elm.Switch().right(1.5).label('SW1', 'top', fontsize=9.0))

    switch_end_x = battery.POS.x + 0.4 + 1.5 + 0.4 + 1.5
    d.add(elm.Line().at((switch_end_x, battery.POS.y)).to((switch_end_x, bus_y)))
    d.add(elm.Dot().label('+3S Battery Bus (11.1-12.6V)', 'top', ofst=(0, 0.25), color='darkred', fontsize=10.0))

    # Drop 1 -> Buck #1 VIN
    buck1_drop_x = buck1.VIN.x - 0.8
    d.add(elm.Line().at((switch_end_x, bus_y)).to((buck1_drop_x, bus_y)))
    d.add(elm.Dot())
    d.add(elm.Line().at((buck1_drop_x, bus_y)).to((buck1_drop_x, buck1.VIN.y)))
    d.add(elm.Line().to(buck1.VIN))

    # Drop 2 -> Buck #2 VIN
    buck2_drop_x = buck2.VIN.x - 0.8
    d.add(elm.Line().at((buck1_drop_x, bus_y)).to((buck2_drop_x, bus_y)))
    d.add(elm.Dot())
    d.add(elm.Line().at((buck2_drop_x, bus_y)).to((buck2_drop_x, buck2.VIN.y)))
    d.add(elm.Line().to(buck2.VIN))

    # Drop 3 -> L298N 12V / 3S Batt In via far-right perimeter rail (x = 28.6)
    far_right_x = 28.6
    d.add(elm.Line().at((buck2_drop_x, bus_y)).to((far_right_x, bus_y)))
    d.add(elm.Line().to((far_right_x, l298n.V12.y)))
    d.add(elm.Line().to(l298n.V12))

    # Battery & Buck Grounds
    d.add(elm.Line().at(battery.NEG).right(0.7))
    d.add(elm.Ground())
    d.add(elm.Line().at(buck1.GND_IN).down(0.5))
    d.add(elm.Ground())
    d.add(elm.Line().at(buck1.GND_OUT).down(0.5))
    d.add(elm.Ground())
    d.add(elm.Line().at(buck2.GND_IN).down(0.5))
    d.add(elm.Ground())
    d.add(elm.Line().at(buck2.GND_OUT).down(0.5))
    d.add(elm.Ground())

    # Buck #1 Output -> 1000uF Buffer Cap + +5.0V Rail Flag (well left of buck2_drop_x)
    cap_x = buck1.VOUT.x + 0.8
    d.add(elm.Line().at(buck1.VOUT).to((cap_x, buck1.VOUT.y)))
    d.add(elm.Capacitor(polar=True).down(1.6))
    d.add(elm.Ground())
    d.add(elm.Label().at((cap_x + 0.3, buck1.VOUT.y - 1.1)).label('1000uF', halign='left', fontsize=8.5))
    d.add(elm.Line().at((cap_x, buck1.VOUT.y)).right(1.1))
    d.add(elm.Vdd(color='red').theta(0).label('+5.0V Rail', 'top', ofst=(0, 0.15), color='red', fontsize=9.5))

    # Buck #2 Output -> +7.4V Rail directly to Relay COM (open gap between Buck #2 and Relay)
    relay_com_x = buck2.VOUT.x + 1.4
    d.add(elm.Line().at(buck2.VOUT).to((relay_com_x, buck2.VOUT.y)))
    d.add(elm.Dot().label('+7.4V', 'top', ofst=(0, 0.2), color='purple', fontsize=9.5))
    d.add(elm.Line().to((relay_com_x, relay.COM.y)))
    d.add(elm.Line().to(relay.COM))

    # =============================================================
    # 6. SENSOR CONNECTIONS (Left Side)
    # =============================================================
    d.add(elm.Wire('c', k=0.4).at(flame_array.VCC).to(esp32.P1_3V3))
    d.add(elm.Line().at(flame_array.GND).right(0.7))
    d.add(elm.Ground())
    d.add(elm.Wire('c', k=0.4).at(flame_array.AO_L).to(esp32.P5_34))
    d.add(elm.Wire('c', k=0.4).at(flame_array.AO_C).to(esp32.P6_35))
    d.add(elm.Wire('c', k=0.4).at(flame_array.AO_R).to(esp32.P7_32))

    # MQ-2 Gas / Smoke -> ESP32 GPIO 33 + +5.0V + GND
    d.add(elm.Wire('c', k=0.4).at(mq2.AO).to(esp32.P8_33))
    d.add(elm.Line().at(mq2.VCC).right(0.9))
    d.add(elm.Vdd(color='red').theta(0).label('+5.0V', 'right', ofst=(0.15, 0), color='red', fontsize=9.0))
    d.add(elm.Line().at(mq2.GND).right(0.35))
    d.add(elm.Ground())

    # Close-Range Flame Stop Sensor -> ESP32 GPIO 25 (DO) + +3.3V + GND
    d.add(elm.Wire('c', k=0.4).at(flame_close.DO).to(esp32.P9_25))
    d.add(elm.Line().at(flame_close.VCC).right(0.9))
    d.add(elm.Vdd(color='darkorange').theta(0).label('+3.3V', 'right', ofst=(0.15, 0), color='darkorange', fontsize=8.5))
    d.add(elm.Line().at(flame_close.GND).right(0.35))
    d.add(elm.Ground())

    # =============================================================
    # 7. ACTUATOR CONNECTIONS (Right Side)
    # =============================================================
    # 5V Relay Module -> GPIO 23 + +5.0V + GND + Submersible Pump
    d.add(elm.Wire('c', k=0.4).at(esp32.P37_23).to(relay.IN_SIG))
    d.add(elm.Line().at(relay.VCC).left(0.9))
    d.add(elm.Vdd(color='red').theta(0).label('+5.0V', 'top', color='red', fontsize=9.0))
    d.add(elm.Line().at(relay.GND).left(0.7))
    d.add(elm.Ground())

    d.add(elm.Line().at(relay.NO).right(1.0))
    d.add(elm.Motor().down(1.9).label('5-9V\nPump', 'right', fontsize=9.0))
    d.add(elm.Ground())

    # 5V Active Buzzer -> GPIO 22 + +5.0V + GND
    d.add(elm.Wire('c', k=0.4).at(esp32.P36_22).to(buzzer.SIG))
    d.add(elm.Line().at(buzzer.VCC).left(0.9))
    d.add(elm.Vdd(color='red').theta(0).label('+5.0V', 'top', color='red', fontsize=9.0))
    d.add(elm.Line().at(buzzer.GND).left(0.7))
    d.add(elm.Ground())

    # SG90 Micro Servo -> GPIO 21 + +5.0V + GND
    d.add(elm.Wire('c', k=0.4).at(esp32.P33_21).to(servo.PWM))
    d.add(elm.Line().at(servo.VCC).left(0.9))
    d.add(elm.Vdd(color='red').theta(0).label('+5.0V', 'top', color='red', fontsize=9.0))
    d.add(elm.Line().at(servo.GND).left(0.7))
    d.add(elm.Ground())

    # L298N 4-Pin Direction Control (IN1-IN4) + ENA/ENB Jumpered to +5.0V
    in1_drop_x = esp32.P11_27.x - 1.6
    under_esp_y = 0.8
    in1_rise_x = l298n.IN1.x - 2.6
    d.add(elm.Line().at(esp32.P11_27).to((in1_drop_x, esp32.P11_27.y)))
    d.add(elm.Line().to((in1_drop_x, under_esp_y)))
    d.add(elm.Line().to((in1_rise_x, under_esp_y)))
    d.add(elm.Line().to((in1_rise_x, l298n.IN1.y)))
    d.add(elm.Line().to(l298n.IN1))

    d.add(elm.Wire('c', k=0.4).at(esp32.P28_16).to(l298n.IN2))
    d.add(elm.Wire('c', k=0.4).at(esp32.P29_17).to(l298n.IN3))
    d.add(elm.Wire('c', k=0.4).at(esp32.P31_18).to(l298n.IN4))

    # L298N +5V Logic & ENA/ENB Onboard Jumpers tied to +5.0V
    jumper_bus_x = l298n.V5.x - 0.9
    d.add(elm.Line().at(l298n.V5).to((jumper_bus_x, l298n.V5.y)))
    d.add(elm.Dot())
    d.add(elm.Vdd(color='red').theta(0).label('+5.0V', 'top', ofst=(0, 0.15), color='red', fontsize=9.0))
    d.add(elm.Line().at((jumper_bus_x, l298n.V5.y)).to((jumper_bus_x, l298n.ENA.y)))
    d.add(elm.Line().to(l298n.ENA))
    d.add(elm.Line().at((jumper_bus_x, l298n.ENB.y)).to(l298n.ENB))

    d.add(elm.Line().at(l298n.GND).down(0.6))
    d.add(elm.Ground())

    # 4x 25GA370 12V Metal Gear Motors (150-200 RPM)
    d.add(elm.Line().at(l298n.OUT1).right(0.8))
    d.add(elm.Motor().down(1.9).label('Left\n25GA370', 'right', fontsize=9.0))
    d.add(elm.Line().to(l298n.OUT2))

    d.add(elm.Line().at(l298n.OUT3).right(0.8))
    d.add(elm.Motor().down(1.9).label('Right\n25GA370', 'right', fontsize=9.0))
    d.add(elm.Line().to(l298n.OUT4))

    # =============================================================
    # 8. TITLE BLOCK
    # =============================================================
    d.add(elm.Label().at((3.8, 33.6)).label(
        'AUTOMATED RC CAR FIRE CHASER — ESP32 ELECTRICAL SCHEMATIC (USED PINS ONLY)\n'
        'ESP32-WROOM-32 | 3S 18650 (11.1-12.6V) + Dual LM2596 (5V Logic / 7.4V Pump) | L298N 4-Pin (ENA/ENB = 5V)',
        fontsize=11.5, color='darkblue', halign='center'
    ))

    # Save SVG + Solid White PNG
    svg_path = os.path.join("docs", "circuit_schematic.svg")
    png_path = os.path.join("docs", "circuit_schematic.png")
    d.save(svg_path)
    d.save(png_path, transparent=False, dpi=300)
    print(f"Schematic successfully generated:\n - {svg_path}\n - {png_path}")


if __name__ == "__main__":
    create_schematic()
