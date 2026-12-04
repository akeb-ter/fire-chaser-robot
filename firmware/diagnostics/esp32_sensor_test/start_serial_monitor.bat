@echo off
title ESP32 Sensor Monitor (COM3 @ 115200)
echo ==================================================================
echo   ESP32 Fire Chaser - Sensor Diagnostic Serial Monitor
echo   Port: COM3   Baud: 115200
echo   Sketch commands: [r] Recalibrate MQ-2  [c] Compact  [h] Help
echo   Exit monitor: Ctrl+C
echo ==================================================================
echo.
"C:\Program Files\Arduino CLI\arduino-cli.exe" monitor -p COM3 -c baudrate=115200
echo.
echo Serial monitor closed. Press any key to close this window...
pause >nul
