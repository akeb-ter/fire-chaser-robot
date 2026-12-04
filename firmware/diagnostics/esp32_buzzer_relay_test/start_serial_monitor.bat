@echo off
title ESP32 Buzzer & Relay Monitor (COM3 @ 115200)
echo ==================================================================
echo   ESP32 Fire Chaser - Buzzer ^& Relay Serial Monitor
echo   Port: COM3   Baud: 115200
echo   Commands: [1] Buzzer  [2] Relay  [3] Both  [b/p/r/i/a/x/h]
echo   Exit monitor: Ctrl+C
echo ==================================================================
echo.
"C:\Program Files\Arduino CLI\arduino-cli.exe" monitor -p COM3 -c baudrate=115200
echo.
echo Serial monitor closed. Press any key to close this window...
pause >nul
