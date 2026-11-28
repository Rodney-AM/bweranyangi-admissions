@echo off
cd /d "%~dp0.."
where git >nul 2>nul
if errorlevel 1 (
  echo Git is not installed on this computer. The download page will open now:
  echo install "Git for Windows" with the usual options, then double-click this file again.
  start "" https://git-scm.com/download/win
  pause
  exit /b
)
title Bweranyangi - Release develop to production
echo Opening GitHub to move everything in "develop" to "main" (production).
echo Only do this after the change has been tried on develop.
echo Click "Create pull request", wait for the green tick, then "Merge pull request".
start "" "https://github.com/Rodney-AM/bweranyangi-admissions/compare/main...develop?expand=1"
pause
