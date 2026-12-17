@echo off
setlocal
set "HTML_FILE=%~dp0ConnectFlow-Followup-Date-Guide.html"
set "PDF_FILE=%~dp0ConnectFlow-Followup-Date-Guide.pdf"
set "HTML_URL=file:///%HTML_FILE:\=/%"

set "BROWSER="
if exist "C:\Program Files\Google\Chrome\Application\chrome.exe" set "BROWSER=C:\Program Files\Google\Chrome\Application\chrome.exe"
if not defined BROWSER if exist "C:\Program Files (x86)\Google\Chrome\Application\chrome.exe" set "BROWSER=C:\Program Files (x86)\Google\Chrome\Application\chrome.exe"
if not defined BROWSER if exist "C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe" set "BROWSER=C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe"
if not defined BROWSER if exist "C:\Program Files\Microsoft\Edge\Application\msedge.exe" set "BROWSER=C:\Program Files\Microsoft\Edge\Application\msedge.exe"

if not defined BROWSER (
    echo Chrome or Edge not found. Opening HTML file in default browser...
    start "" "%HTML_FILE%"
    pause
    exit /b 1
)

echo Creating PDF: "%PDF_FILE%" ...
"%BROWSER%" --headless --disable-gpu --no-pdf-header-footer --print-to-pdf="%PDF_FILE%" "%HTML_URL%"

if exist "%PDF_FILE%" (
    echo.
    echo PDF created successfully: "%PDF_FILE%"
    start "" "%PDF_FILE%"
) else (
    echo.
    echo Could not auto-generate PDF. Opening HTML file so you can click "Save as PDF"...
    start "" "%HTML_FILE%"
    pause
)
endlocal
