@echo off
title PulseDesk
cd /d "%~dp0"
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0Launch-PulseDesk.ps1"
if errorlevel 1 pause
