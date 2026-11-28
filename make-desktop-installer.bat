@echo off
title Bweranyangi Girls - Make the desktop installer
cd /d "%~dp0"
echo.
echo Makes a Windows installer (.msi) of the desktop staff portal for the school office computers.
echo.
echo Which website should the installed app use?
echo   - after launch: https://portal.bweranyangigirls.sc.ug
echo   - for testing on this computer: just press Enter
set "URL="
set /p URL=Website address: 
if "%URL%"=="" set URL=http://localhost:8081
echo.
echo Building the installer for %URL% (the first time downloads the WiX installer tools - allow 10 minutes)...
call gradlew.bat :composeApp:packageMsi -Pbweras.serverUrl=%URL% --console=plain
if errorlevel 1 (
  echo === FAILED - see the messages above ===
) else (
  echo === Installer ready: it opens in Explorer now. Copy the .msi file to each office computer and double-click it. ===
  echo To offer it to office computers that already have the app: run deploy\publish-desktop-app.bat
  echo ^(raise desktopAppVersion in composeApp\build.gradle.kts first^).
  explorer "composeApp\build\compose\binaries\main\msi"
)
pause
