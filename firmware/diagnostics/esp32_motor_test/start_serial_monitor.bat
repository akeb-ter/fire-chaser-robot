@echo off
title ESP32 L298N Motor Driver Monitor (COM3 @ 115200)
echo ==================================================================
echo   ESP32 Fire Chaser - L298N Motor Driver Serial Monitor
echo   Port: COM3   Baud: 115200
echo   Commands: [w/s/a/d] Drive  [1-4] Single Side  [t] 5-Step Test
echo             [m] Burst/Hold   [+/-] PWM Speed   [x/Space] STOP
echo   Exit monitor: Ctrl+C
echo ==================================================================
echo.
"C:\Program Files\Arduino CLI\arduino-cli.exe" monitor -p COM3 -c baudrate=115200
echo.
echo Serial monitor closed. Press any key to close this window...
pause >nul
