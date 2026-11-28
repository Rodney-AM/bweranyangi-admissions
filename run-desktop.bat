@echo off
title Bweranyangi Girls - Desktop staff portal
cd /d "%~dp0"
set BWERAS_SERVER_URL=http://localhost:8081
echo.
echo Opening the desktop staff portal (it uses the website on this computer, port 8081).
echo.

rem Is the website already running?
powershell -NoProfile -Command "try { Invoke-WebRequest -UseBasicParsing http://localhost:8081/health -TimeoutSec 3 | Out-Null; exit 0 } catch { exit 1 }"
if not errorlevel 1 goto run

echo The website is not running yet - starting it in its own window (keep that window open).
set BWERAS_NO_BROWSER=1
start "Bweranyangi website" cmd /k start-website.bat
set BWERAS_NO_BROWSER=
echo Waiting for the website to be ready (the first time this can take 10-20 minutes)...
powershell -NoProfile -Command "for($i=0;$i -lt 900;$i++){ try { Invoke-WebRequest -UseBasicParsing http://localhost:8081/health -TimeoutSec 2 | Out-Null; exit 0 } catch { Start-Sleep 2 } }; exit 1"
if errorlevel 1 (
  echo.
  echo The website did not start. Look at the "Bweranyangi website" window for the error,
  echo or send build-logs\website.log to the developer.
  echo.
  pause
  goto end
)

:run
echo Website ready. Starting the desktop app (the first time Gradle builds it - allow a few minutes).
echo.
call gradlew.bat :composeApp:run --console=plain
:end
pause
