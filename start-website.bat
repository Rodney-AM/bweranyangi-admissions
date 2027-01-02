@echo off
title Bweranyangi Girls - Website and Admissions (port 8081)
cd /d "%~dp0"
if not exist build-logs mkdir build-logs
rem This edition uses port 8081 so it can run beside the full platform (8080)
set PORT=8081
if not defined PUBLIC_URL set PUBLIC_URL=http://localhost:8081
rem start-training.bat sets BWERAS_OPEN_PAGE to open the training phones page instead
if not defined BWERAS_OPEN_PAGE set BWERAS_OPEN_PAGE=http://localhost:8081

where java >nul 2>nul
if errorlevel 1 if not defined JAVA_HOME goto nojava
echo Checking the internet connection...
ipconfig /flushdns >nul 2>nul
powershell -NoProfile -Command "try { Resolve-DnsName repo.maven.apache.org -ErrorAction Stop | Out-Null; Resolve-DnsName plugins.gradle.org -ErrorAction Stop | Out-Null; exit 0 } catch { exit 1 }"
if errorlevel 1 (
  echo.
  echo Cannot reach the download servers ^(repo.maven.apache.org / plugins.gradle.org^).
  echo Check the internet connection ^(or turn off any VPN^) and try again.
  echo.
  pause
  goto end
)

echo.
echo Starting the Bweranyangi website (Kotlin / Ktor).
echo The first run downloads Gradle and libraries and builds the web portal - allow 10-20 minutes.
echo Chrome opens %BWERAS_OPEN_PAGE% when the server is ready.
echo Keep this window open. Close it to stop the website.
echo.
rem run-desktop.bat sets BWERAS_NO_BROWSER: it starts the website for the desktop app, so Chrome is not opened
if not defined BWERAS_NO_BROWSER start "" /b powershell -NoProfile -Command "for($i=0;$i -lt 600;$i++){try{Invoke-WebRequest -UseBasicParsing http://localhost:8081/health -TimeoutSec 2 | Out-Null; Start-Process chrome $env:BWERAS_OPEN_PAGE; break}catch{Start-Sleep 2}}"
powershell -NoProfile -ExecutionPolicy Bypass -Command "& .\gradlew.bat :server:run --console=plain 2>&1 | Tee-Object -FilePath build-logs\website.log"
goto end

:nojava
echo.
echo Java is not installed on this computer.
echo The download page will open now: install "Temurin 21 (LTS)" for Windows (.msi),
echo tick "Set JAVA_HOME" during installation, then double-click this file again.
echo.
start "" https://adoptium.net/temurin/releases/?version=21^&os=windows
pause
goto end

:end
