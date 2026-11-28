@echo off
title Bweranyangi Girls - Admissions online from this PC (free trial)
cd /d "%~dp0"
where java >nul 2>nul
if errorlevel 1 if not defined JAVA_HOME goto nojava
set "TRYARGS="
if /i "%~1"=="quick" set "TRYARGS=-Quick"
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0deploy\try-online.ps1" %TRYARGS%
pause
goto end
:nojava
echo.
echo Java is not installed on this computer.
echo The download page will open now: install "Temurin 21 (LTS)" for Windows (.msi),
echo tick "Set JAVA_HOME" during installation, then double-click this file again.
echo.
start "" https://adoptium.net/temurin/releases/?version=21^&os=windows
pause
:end
