@echo off
title Create ConnectFlow CRM Desktop Shortcut
cd /d "%~dp0"
cscript //nologo "%~dp0Create-Desktop-Shortcut.vbs"
echo.
echo Shortcut created on your Desktop!
timeout /t 3 >nul
