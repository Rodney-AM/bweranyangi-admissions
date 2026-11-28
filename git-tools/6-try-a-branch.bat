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
title Bweranyangi - Try a branch on this computer
git diff --quiet && git diff --cached --quiet
if errorlevel 1 (
  echo You have unsaved changes on this branch. Save them first with 2-save-my-change.bat
  pause
  exit /b
)
git fetch origin --prune
echo.
echo Branches on GitHub:
git branch -r --format="   %%(refname:lstrip=3)" | findstr /V /C:"HEAD"
echo.
echo You are on:
git branch --show-current
echo.
set /p BR=Which branch do you want to try? (e.g. develop or change/sickbay-allergies): 
if "%BR%"=="" exit /b
git switch %BR% 2>nul || git switch -c %BR% --track origin/%BR%
git pull --ff-only
echo.
echo This folder now has the code of "%BR%". Run run-desktop.bat or start-website.bat to try it.
echo If the website is already running, close its window first so it rebuilds with this code.
echo When you are done, run 5-get-latest.bat to go back to develop.
pause
