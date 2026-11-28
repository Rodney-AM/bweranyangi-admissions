@echo off
title Bweranyangi Girls - Build check
cd /d "%~dp0"
if not exist build-logs mkdir build-logs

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
echo Compiling all Kotlin modules and running tests.
echo The full log is saved to build-logs\build.log
echo.
rem cmd joins the build's normal output and its progress messages before PowerShell sees them,
rem so harmless messages (e.g. the web bundler's report) are not shown as red "NativeCommandError" text
powershell -NoProfile -ExecutionPolicy Bypass -Command "cmd /c '.\gradlew.bat :shared:jvmTest :server:compileKotlin :composeApp:compileKotlinWasmJs :composeApp:compileKotlinDesktop :server:processResources --console=plain --continue 2>&1' | Tee-Object -FilePath build-logs\build.log"
echo.
type build-logs\build.log | findstr /C:"BUILD SUCCESSFUL" >nul && (echo === BUILD OK ===) || (echo === BUILD FAILED - see build-logs\build.log ===)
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
goto end

:end
