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
title Bweranyangi - Save my change to GitHub
for /f %%B in ('git branch --show-current') do set BRANCH=%%B
if /i "%BRANCH%"=="main" (
  echo You are on "main" ^(production^). Changes never go straight to main.
  echo Run 1-start-a-change.bat first.
  pause
  exit /b
)
echo Branch: %BRANCH%
echo.
git status --short
echo.
set /p MSG=What did you change? (one line): 
if "%MSG%"=="" set MSG=Update
git add -A
git commit -m "%MSG%"
git push -u origin %BRANCH%
echo.
echo Saved to GitHub on branch %BRANCH%. GitHub now builds and tests it (see the "Actions" tab).
echo When it is ready, run 3-ask-to-merge-into-develop.bat
pause
