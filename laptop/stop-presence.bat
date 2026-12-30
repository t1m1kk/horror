@echo off
chcp 65001 >nul
title The Presence - стоп
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0stop-presence.ps1"
echo.
pause
