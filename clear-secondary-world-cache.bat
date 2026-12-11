@echo off
setlocal
title FunnyMod - alten MultiWorld-Chunkcache sichern und entfernen

echo.
echo Dieses Skript entfernt NUR den alten FunnyMod-Laufzeitcache der Zusatzwelt:
echo   dimensions\funnymod\multiworld_second_skyland_sparse
echo Die echten Save-Chunks unter dimensions\minecraft\overworld bleiben unangetastet.
echo Zuerst wird der Cache in einen Backup-Ordner kopiert.
echo.

set "WORLD=C:\Users\op\AppData\Roaming\.minecraft\saves\Second-Skyland-Sparse"
set /p "WORLD=Voller Pfad zum Save-Ordner (ohne Anfuehrungszeichen) [%WORLD%]: "
if not defined WORLD set "WORLD=C:\Users\op\AppData\Roaming\.minecraft\saves\Second-Skyland-Sparse"

if not exist "%WORLD%\level.dat" (
    echo FEHLER: level.dat nicht gefunden unter:
    echo   %WORLD%
    echo Es wurde nichts geloescht.
    pause
    exit /b 1
)

set "CACHE=%WORLD%\dimensions\funnymod\multiworld_second_skyland_sparse"
if not exist "%CACHE%" (
    echo Kein alter FunnyMod-Chunkcache gefunden. Es wurde nichts veraendert.
    pause
    exit /b 0
)

echo.
echo Gefundener Cache:
echo   %CACHE%
echo.
set /p "STOPPED=Server und Minecraft-Client sind vollstaendig beendet? Tippe STOPPED: "
if /i not "%STOPPED%"=="STOPPED" (
    echo Abgebrochen. Es wurde nichts veraendert.
    pause
    exit /b 1
)

for /f %%T in ('powershell -NoProfile -Command "Get-Date -Format yyyyMMdd-HHmmss"') do set "STAMP=%%T"
set "BACKUP=%WORLD%_old-funnymod-cache-backup-%STAMP%"
set "BACKUP_CACHE=%BACKUP%\dimensions\funnymod\multiworld_second_skyland_sparse"

echo Sichere den Cache nach:
echo   %BACKUP_CACHE%
robocopy "%CACHE%" "%BACKUP_CACHE%" /E /COPY:DAT /DCOPY:DAT /R:1 /W:1 /XJ
if errorlevel 8 (
    echo FEHLER beim Backup. Der Cache wurde NICHT geloescht.
    pause
    exit /b 1
)

echo.
echo Backup abgeschlossen. Nur der alte FunnyMod-Cache wird geloescht.
set /p "CONFIRM=Zum Fortfahren DELETE CACHE tippen: "
if not "%CONFIRM%"=="DELETE CACHE" (
    echo Abgebrochen. Backup bleibt erhalten; Cache wurde nicht geloescht.
    pause
    exit /b 1
)

rmdir /s /q "%CACHE%"
if exist "%CACHE%" (
    echo FEHLER: Cache-Ordner konnte nicht entfernt werden.
    echo Backup liegt weiterhin unter: %BACKUP%
    pause
    exit /b 1
)

echo Fertig. Der alte Laufzeitcache wurde entfernt.
echo Backup: %BACKUP%
echo Starte den Server jetzt mit der neuesten FunnyMod-JAR.
pause
exit /b 0
