@echo off
setlocal
cd /d "%~dp0"

echo ==================================================
echo  Uploading CRM-BACKEND12 to GitHub
echo  Repo: https://github.com/DIKsha161220/connectflow-springboot-backend.git
echo ==================================================

git status -s
echo.
git add .
git diff --cached --quiet
if %errorlevel%==0 (
    echo No new changes to commit. Pushing existing commits...
) else (
    git commit -m "Update ConnectFlow Spring Boot backend"
)

echo.
echo Pushing to origin/main...
git push -u origin main
if %errorlevel% neq 0 (
    echo.
    echo Push failed! Checking remote changes and retrying...
    git pull --rebase origin main
    if %errorlevel%==0 (
        git push -u origin main
    )
)

echo.
echo Done!
pause
