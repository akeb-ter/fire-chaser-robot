@echo off
title ESP32 360 Servo Monitor (COM3 @ 115200)
echo ==================================================================
echo   ESP32 Fire Chaser - 360 Servo Test ^& Calibration Monitor
echo   Port: COM3   Baud: 115200
echo   Commands: [s] Sweep  [l/r] Nudge  [+/-] Trim Stop  [500-2500] us
echo             [x] Stop   [[/]] Stroke ms  [d] Detach   [h] Help
echo   Exit monitor: Ctrl+C
echo ==================================================================
echo.
"C:\Program Files\Arduino CLI\arduino-cli.exe" monitor -p COM3 -c baudrate=115200
echo.
echo Serial monitor closed. Press any key to close this window...
pause >nul
