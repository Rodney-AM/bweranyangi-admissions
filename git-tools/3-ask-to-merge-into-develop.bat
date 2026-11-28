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
title Bweranyangi - Merge my change into develop
for /f %%B in ('git branch --show-current') do set BRANCH=%%B
echo Opening GitHub to merge %BRANCH% into develop (testing).
echo Click "Create pull request", wait for the green tick, then "Merge pull request".
start "" "https://github.com/Rodney-AM/bweranyangi-admissions/compare/develop...%BRANCH%?expand=1"
pause
