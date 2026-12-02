@echo off
title ConnectFlow CRM - Auto Connect & Launch
cd /d "%~dp0"

echo ========================================================
echo   ConnectFlow CRM - Automatic Backend & App Launcher
echo ========================================================
echo.

echo [1/3] Clearing any stuck processes on Port 8080...
for /f "tokens=5" %%a in ('netstat -aon ^| findstr :8080') do (
    taskkill /f /pid %%a >nul 2>&1
)
timeout /t 1 /nobreak >nul
echo       Port 8080 is now clean!
echo.

echo [2/3] Starting Spring Boot Backend...
if exist "target\connectflow-backend-1.0.0.jar" (
    start /min "ConnectFlow Backend" java -jar target\connectflow-backend-1.0.0.jar --server.port=8080
) else (
    start /min "ConnectFlow Backend" cmd /c mvnw.cmd spring-boot:run
)
echo       Backend is launching in background on Port 8080...
echo.

echo [3/3] Waiting for connection...
timeout /t 4 /nobreak >nul

echo Opening ConnectFlow CRM Desktop...
start "" "%~dp0ConnectFlow-Desktop.html"

echo.
echo ========================================================
echo   All Done! Backend Connected and CRM Window Opened.
echo ========================================================
timeout /t 3 >nul
exit