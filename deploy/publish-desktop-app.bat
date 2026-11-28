@echo off
title Bweranyangi - Publish a new office app version
cd /d "%~dp0"
powershell -NoProfile -ExecutionPolicy Bypass -File publish-desktop-app.ps1
pause
