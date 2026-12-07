@echo off
title FunnyMod Build & Deploy

echo.
echo ========================================
echo   FunnyMod Build & Deploy Script
echo ========================================
echo.

REM Set Java home
set JAVA_HOME=C:\Program Files\Microsoft\jdk-25.0.5.102-hotspot
set PATH=%JAVA_HOME%\bin;%PATH%

REM Ask for server directory
echo Please enter the server directory path:
set /p SERVER_DIR=Server directory: 

if "%SERVER_DIR%"=="" (
    echo ERROR: No server directory provided!
    pause
    exit /b 1
)

REM Check if server directory exists
if not exist "%SERVER_DIR%" (
    echo ERROR: Server directory does not exist!
    pause
    exit /b 1
)

REM Create mods directory if it doesn't exist
if not exist "%SERVER_DIR%\mods" mkdir "%SERVER_DIR%\mods"

REM Build the mod
echo.
echo [1/4] Building mod...
call gradlew.bat build --no-configuration-cache

if %errorlevel% neq 0 (
    echo.
    echo ERROR: Build failed!
    echo Please check the output above for errors.
    pause
    exit /b 1
)

echo [2/4] Build successful!
echo.

REM Get JAR filename
for /f "delims=" %%i in ('dir /b /s build\libs\*.jar ^| findstr /v sources') do set JAR_FILE=%%i

echo [3/4] Found JAR: %JAR_FILE%
echo.

REM Copy JAR to server mods folder
echo [4/4] Copying JAR to server mods folder...
copy "%JAR_FILE%" "%SERVER_DIR%\mods\" >nul

echo.
echo ========================================
echo   Deployment Complete!
echo ========================================
echo.
echo JAR deployed to: %SERVER_DIR%\mods\
echo.
echo Now you can start your server!
echo.
pause