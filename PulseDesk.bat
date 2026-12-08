@echo off
setlocal
title PulseDesk Launcher
cd /d "%~dp0"

echo.
echo  PulseDesk launcher
echo  ==================
echo.

powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0Launch-PulseDesk.ps1"
set ERR=%ERRORLEVEL%

if not "%ERR%"=="0" (
  echo.
  echo Launch failed with code %ERR%.
  echo Check logs\launcher.log and logs\server.log
  echo.
  pause
  exit /b %ERR%
)

exit /b 0
