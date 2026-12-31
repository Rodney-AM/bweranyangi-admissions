@echo off
title Bweranyangi Girls - put the website and admissions online
cd /d "%~dp0"
echo.
echo  PUTTING THE WEBSITE AND ADMISSIONS ONLINE
echo  =========================================
echo.

where gcloud >nul 2>nul
if errorlevel 1 (
  echo  The Google Cloud command line is not installed on this computer.
  echo  The download page opens now: install it ^(keep the default choices^),
  echo  close this window, then double-click go-live.bat again.
  start "" https://cloud.google.com/sdk/docs/install#windows
  echo.
  pause
  goto end
)

echo  Have these ready ^(the school creates them; passwords are typed here, hidden,
echo  and kept in Google Cloud's secret store - never in these files^):
echo.
echo    1. The school's Google account ^(bweranyangisss@gmail.com^) with Google Cloud
echo       billing switched on, and the Google Cloud project ID.
echo    2. The Neon database connection string ^(Neon ^> your project ^> Connect^).
echo    3. The Gmail app password for bweranyangisss@gmail.com.
echo    4. Optional: the Africa's Talking username and API key ^(live account^).
echo       Without them the site works; parents get emails, and SMS can be added later.
echo    5. Whoever manages bweranyangigirls.sc.ug, ready to add two or three records.
echo.
echo  Press Enter at a question to keep the suggestion in [brackets].
echo  The website starts on Google's free address, then moves to bweranyangigirls.sc.ug.
echo.
pause

powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0deploy\setup-cloud.ps1"
if errorlevel 1 goto end

echo.
echo  Now the school's own address: bweranyangigirls.sc.ug ^(and www.^)
echo  Have whoever manages the domain ready to add the records shown.
echo.
pause
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0deploy\connect-domain.ps1"

echo.
echo  =========================================
echo  NEXT, WITH THE DIRECTOR OF STUDIES
echo  =========================================
echo   1. Open the address above, sign in as dos with the temporary password,
echo      choose a new password and switch on two-step sign-in.
echo   2. Fees ^& settings: commitment fee and deadline, closing date, reporting
echo      dates, places, bank details, fees structure and requirements list.
echo   3. Create the staff accounts ^(admissions officers, bursar, gate^).
echo   4. One test application with a staff phone and email, all the way to
echo      the admission pack and its QR code; then remove it.
echo   5. Put an "Apply online" button on the school website pointing here.
echo.
echo  Later: deploy\deploy.bat puts updates online; deploy\first-password.bat
echo  shows the first password again; deploy\connect-domain.bat shows whether
echo  the school's address is ready.
echo.
pause
:end
