@echo off
setlocal
chcp 65001 >nul
title StoragePulse One-Click Start
set "ROOT=E:\Projects\Web\summerVacInternship\StoragePulse"

if not exist "%ROOT%\scripts\start-demo.ps1" (
  echo StoragePulse project was not found:
  echo %ROOT%
  echo.
  pause
  exit /b 1
)

powershell.exe -NoLogo -NoProfile -ExecutionPolicy Bypass -File "%ROOT%\scripts\start-demo.ps1"
set "RC=%ERRORLEVEL%"
if not "%RC%"=="0" (
  echo.
  echo StoragePulse failed to start. Review the message above and the project logs folder.
  pause
)
exit /b %RC%
