@echo off
title Bweranyangi Girls - TRAINING copy (port 8081)
cd /d "%~dp0"
rem Staff training: the practice copy, with every SMS and email to the participants' phones.
rem Participants open the address shown below on their phones (same Wi-Fi), type their name, phone and email,
rem and see every message the system sends them. Nothing reaches the sample applicants' numbers.

rem This computer's address on the Wi-Fi, so phones (and the links inside SMS) can reach it
for /f "usebackq delims=" %%i in (`powershell -NoProfile -Command "(Get-NetIPAddress -AddressFamily IPv4 | Where-Object { $_.IPAddress -match '^(192\.168|10\.|172\.(1[6-9]|2[0-9]|3[01]))' -and $_.PrefixOrigin -ne 'WellKnown' } | Sort-Object { if ($_.IPAddress -like '192.168.*') {0} else {1} } | Select-Object -First 1).IPAddress"`) do set LAN_IP=%%i
if not defined LAN_IP set LAN_IP=localhost

set BWERAS_DEMO=true
set PUBLIC_URL=http://%LAN_IP%:8081
set BWERAS_OPEN_PAGE=http://localhost:8081/training/people

rem Real SMS and email (optional, add later): the keys live OUTSIDE this folder, never in the code.
rem See docs\TRAINING-PHONES.md. Without them, messages show on the participants' phone pages only.
if exist "%USERPROFILE%\.bweranyangi\training-keys.bat" (
  call "%USERPROFILE%\.bweranyangi\training-keys.bat"
  echo Real SMS / email keys found: participants on the list will also get real messages.
) else (
  echo No SMS or email keys yet: messages show on the participants' phone pages only.
)

echo.
echo ==============================================================
echo   Participants open this on their phones (same Wi-Fi):
echo.
echo       http://%LAN_IP%:8081/training
echo.
echo   The trainer's screen (QR code and who joined) opens in Chrome.
echo   If Windows asks whether Java may use the network, choose
echo   "Private networks" and press Allow.
echo ==============================================================
echo.
call start-website.bat
