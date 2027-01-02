@echo off
title Bweranyangi Girls - Admissions tests
cd /d "%~dp0"
rem Tests the admissions system on this computer, in two parts, and saves a report in test-results\.
rem   Part 1: the built-in tests (rules, messages, fees, letters, ID protection, reminders, clean-out ...)
rem   Part 2: a full run against a fresh practice copy on port 8099: applications, office work, fees, letters,
rem           QR check, S.5, group messages, lists, settings - about 140 checks.
rem Nothing is sent to real phones and the live site is never touched. Your practice data (data\) is not used.

if not exist test-results mkdir test-results
for /f "usebackq delims=" %%d in (`powershell -NoProfile -Command "Get-Date -Format yyyy-MM-dd_HHmm"`) do set STAMP=%%d
set REPORT=test-results\admissions-%STAMP%.txt
set E2E_DIR=%TEMP%\bweras-admissions-test
set PART1=not run
set PART2=not run

where java >nul 2>nul
if errorlevel 1 if not defined JAVA_HOME (
  echo Java is not installed. Install Java 21 ^(Temurin^) from https://adoptium.net and try again.
  pause
  goto end
)

echo ==============================================================
echo   ADMISSIONS TESTS - report: %REPORT%
echo ==============================================================
echo.
echo PART 1 of 2: the built-in tests (5 to 15 minutes the first time)
echo.
powershell -NoProfile -ExecutionPolicy Bypass -Command "cmd /c '.\gradlew.bat :shared:jvmTest :server:test --tests ug.bweranyangi.server.admissions.* --tests ug.bweranyangi.server.notify.* --tests ug.bweranyangi.server.SmsCreditTest --tests ug.bweranyangi.server.OversightTest --tests ug.bweranyangi.server.DeliveryAndBackupTest --console=plain --continue 2>&1' | ForEach-Object { $_; Add-Content -LiteralPath '%REPORT%' -Value "$_" -Encoding UTF8 }"
findstr /C:"BUILD SUCCESSFUL" "%REPORT%" >nul && (set PART1=PASSED) || (set PART1=FAILED - see the report, and server\build\reports\tests\test\index.html)
echo.
echo Part 1: %PART1%
echo.

echo PART 2 of 2: full run against a fresh practice copy
where python >nul 2>nul
if errorlevel 1 (
  echo.
  echo   Python is not installed, so part 2 cannot run.
  echo   Install it from https://www.python.org/downloads/ ^(tick "Add python.exe to PATH"^),
  echo   then run test-admissions.bat again.
  set PART2=skipped - Python not installed
  goto summary
)
python -m pip install --quiet --disable-pip-version-check requests >nul 2>nul

powershell -NoProfile -Command "if (Get-NetTCPConnection -LocalPort 8099 -State Listen -ErrorAction SilentlyContinue) { exit 1 }"
if errorlevel 1 (
  echo   Something is already using port 8099. Close it ^(or restart the computer^) and try again.
  set PART2=skipped - port 8099 in use
  goto summary
)

if exist "%E2E_DIR%" rmdir /s /q "%E2E_DIR%"
mkdir "%E2E_DIR%"
echo   Starting a fresh practice copy in a separate window (it closes by itself at the end)...
start "Admissions test server (closes by itself)" /min cmd /c "set BWERAS_DEMO=true&& set BWERAS_DATA_DIR=%E2E_DIR%&& set PORT=8099&& set PUBLIC_URL=http://localhost:8099&& gradlew.bat :server:run --console=plain > "%E2E_DIR%\server.log" 2>&1"
echo   Waiting for it to be ready (up to 20 minutes the first time)...
powershell -NoProfile -Command "$t = (Get-Date).AddMinutes(20); while ((Get-Date) -lt $t) { try { Invoke-WebRequest -UseBasicParsing http://localhost:8099/health -TimeoutSec 5 | Out-Null; exit 0 } catch { Start-Sleep 5 } }; exit 1"
if errorlevel 1 (
  echo   The practice copy did not start. See %E2E_DIR%\server.log
  set PART2=FAILED - the practice copy did not start
  goto stop
)
echo   Running the checks...
echo. >> "%REPORT%"
echo ===== PART 2: full run ===== >> "%REPORT%"
powershell -NoProfile -ExecutionPolicy Bypass -Command "python tools\e2e\admissions_check.py http://localhost:8099 'test-results\admissions-%STAMP%.json' 2>&1 | ForEach-Object { "$_"; Add-Content -LiteralPath '%REPORT%' -Value "$_" -Encoding UTF8 }; exit $LASTEXITCODE"
if errorlevel 1 (set PART2=FAILED - the FAIL lines above show which checks) else (set PART2=PASSED)
for /f "usebackq delims=" %%s in (`findstr /C:"checks passed" "%REPORT%"`) do set PART2=%PART2% ^(%%s^)

:stop
powershell -NoProfile -Command "Get-NetTCPConnection -LocalPort 8099 -State Listen -ErrorAction SilentlyContinue | ForEach-Object { Stop-Process -Id $_.OwningProcess -Force -ErrorAction SilentlyContinue }"

:summary
echo.
echo ==============================================================
echo   RESULT
echo     Part 1, built-in tests : %PART1%
echo     Part 2, full run       : %PART2%
echo   Report saved: %REPORT%
echo ==============================================================
echo. >> "%REPORT%"
echo RESULT: part 1 %PART1%; part 2 %PART2% >> "%REPORT%"
echo.
pause
:end
