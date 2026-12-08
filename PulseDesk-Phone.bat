@echo off
setlocal
title PulseDesk for phone
cd /d "%~dp0"

echo.
echo  PulseDesk for your Android phone
echo  =================================
echo  Starts the live dashboard on this PC so the PulseDesk app can open it.
echo  Phone and PC must be on the same Wi-Fi.
echo.

powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0Launch-PulseDesk.ps1" -Lan
set ERR=%ERRORLEVEL%

if not "%ERR%"=="0" (
  echo.
  echo Launch failed with code %ERR%.
  echo Check logs\launcher.log and logs\server.err.log
  echo.
  pause
  exit /b %ERR%
)

exit /b 0
