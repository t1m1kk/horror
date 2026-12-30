@echo off
chcp 65001 >nul
title The Presence - связь
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0start-presence.ps1"
echo.
echo Окно можно закрыть.
pause
