@echo off
setlocal enabledelayedexpansion
cd /d "%~dp0"

echo Checking if port 8080 is already in use...
set "FOUND=0"
for /f "tokens=5" %%a in ('netstat -aon ^| findstr /C:":8080 " ^| findstr /C:"LISTENING"') do (
    if not "%%a"=="0" (
        echo Stopping existing process on port 8080 ^(PID: %%a^)...
        taskkill /F /PID %%a >nul 2>&1
        set "FOUND=1"
    )
)

if "!FOUND!"=="1" (
    echo Port 8080 cleared. Waiting 2 seconds...
    timeout /t 2 /nobreak >nul
) else (
    echo Port 8080 is free.
)

echo Starting ConnectFlow Spring Boot Backend on http://localhost:8080 ...
call "%~dp0mvnw.cmd" spring-boot:run
