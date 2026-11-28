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
title Bweranyangi - Start a change
echo Starts a new branch for one change, from the latest "develop".
echo.
git diff --quiet && git diff --cached --quiet
if errorlevel 1 (
  echo You have unsaved changes on branch:
  git branch --show-current
  echo Save them first with 2-save-my-change.bat
  pause
  exit /b
)
set /p NAME=Short name for the change (e.g. sickbay-allergies): 
if "%NAME%"=="" exit /b
set NAME=%NAME: =-%
git switch develop
git pull --ff-only
git switch -c change/%NAME%
echo.
echo You are now on branch change/%NAME%. Make your changes, then run 2-save-my-change.bat
pause
