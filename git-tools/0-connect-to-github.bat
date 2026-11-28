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
title Bweranyangi - Connect this folder to GitHub (once)
if exist .git (
  echo This folder is already connected to GitHub.
  git remote -v
  pause
  exit /b
)
echo This connects this folder to https://github.com/Rodney-AM/bweranyangi-admissions
echo Your files stay as they are. A GitHub sign-in window may open - sign in there.
echo.
git init -b main
git remote add origin https://github.com/Rodney-AM/bweranyangi-admissions.git
git fetch origin
if errorlevel 1 (
  echo Could not reach GitHub or the sign-in was cancelled. Try again.
  rmdir /S /Q .git
  pause
  exit /b
)
git reset origin/main
rem Files this folder did not have yet (e.g. the GitHub build check in .github) are taken from GitHub
git checkout -- .
git branch --set-upstream-to=origin/main main
git switch -c develop --track origin/develop
echo.
echo Connected. You are on the "develop" branch.
echo Files that differ from GitHub (should be none):
git status --short
pause
