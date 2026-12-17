@echo off
REM ============================================================
REM Cleanup Script für falsch generierte Server-Welten
REM ============================================================
REM 
REM Dieses Script löscht die falsch generierten MultiWorld-Welten
REM vom Server, damit beim nächsten Server-Start die originalen
REM Welten (mit korrekter level.dat und Generatoren) verwendet
REM werden können.
REM
REM WICHTIG: 
REM - Server MUSS Gestoppt sein, bevor dieses Script ausgeführt wird!
REM - Dies löscht NUR die generierten Server-Welten, NICHT die
REM   originalen Welt-Ordner die in server.properties konfiguriert sind!
REM
REM Verwende: cleanup-faux-server-worlds.bat [server-path]
REM Beispiel: cleanup-faux-server-worlds.bat "C:\MinecraftServer"
REM ============================================================

setlocal EnableDelayedExpansion

REM Standard-Pfad ( relativ zum Skript-Verzeichnis)
set SCRIPT_DIR=%~dp0
set DEFAULT_SERVER_PATH=%SCRIPT_DIR%server-skylands

REM Server-Pfad aus Argument oder Standard
set SERVER_PATH=%~1
if "%SERVER_PATH%"=="" set SERVER_PATH=%DEFAULT_SERVER_PATH%

echo ============================================================
echo Cleanup Script für falsch generierte Server-Welten
echo ============================================================
echo.
echo Server-Pfad: %SERVER_PATH%
echo.

REM Prüfe ob Server-Pfad existiert
if not exist "%SERVER_PATH%" (
    echo FEHLER: Server-Pfad existiert nicht: %SERVER_PATH%
    echo.
    echo Verwende: cleanup-faux-server-worlds.bat [server-path]
    echo Beispiel: cleanup-faux-server-worlds.bat "C:\MinecraftServer"
    pause
    exit /b 1
)

REM Prüfe ob server.properties existiert
if not exist "%SERVER_PATH%\server.properties" (
    echo FEHLER: server.properties nicht gefunden in: %SERVER_PATH%
    echo.
    echo Ist das der richtige Server-Pfad?
    pause
    exit /b 1
)

REM Warnung anzeigen
echo ============================================================
echo WARNUNG: Dieses Script löscht die falsch generierten 
echo MultiWorld-Welten vom Server!
echo ============================================================
echo.
echo Es werden gelöscht:
echo   - Alle 'dimensions/funnymod/multiworld_*' Ordner im Server-Root
echo   - Diese enthalten die falsch generierten Welten
echo.
echo NICHT gelöscht:
echo   - Die originalen Welt-Ordner die in server.properties
echo     als level1-name, level2-name, etc. konfiguriert sind
echo   - Die Hauptwelt 'world' (falls vorhanden)
echo.
echo ============================================================
echo.

REM Bestätigung abfragen
set CONFIRM=
set /p CONFIRM="Bist du sicher? (J/N): "
if /i not "%CONFIRM%"=="J" (
    echo Abgebrochen.
    pause
    exit /b 0
)

echo.
echo Starte Cleanup...
echo.

REM Zähler für gelöschte Welten
set DELETED_COUNT=0

REM Suche nach MultiWorld-Dimensions-Ordnern
for /d %%D in ("%SERVER_PATH%\dimensions\funnymod\multiworld_*") do (
    echo Lösche: %%D
    rmdir /s /q "%%D" 2>nul
    if !errorlevel! equ 0 (
        set /a DELETED_COUNT+=1
        echo   ✓ Gelöscht
    ) else (
        echo   ✗ Fehler beim Löschen
    )
)

REM Falls es einen alternativen Pfad gibt (direkt im Server-Root)
for /d %%D in ("%SERVER_PATH%\multiworld_*") do (
    echo Lösche: %%D
    rmdir /s /q "%%D" 2>nul
    if !errorlevel! equ 0 (
        set /a DELETED_COUNT+=1
        echo   ✓ Gelöscht
    ) else (
        echo   ✗ Fehler beim Löschen
    )
)

echo.
echo ============================================================
echo Cleanup abgeschlossen!
echo ============================================================
echo.
if %DELETED_COUNT% equ 0 (
    echo Keine MultiWorld-Welten zum Löschen gefunden.
    echo.
    echo Mögliche Ursachen:
    echo   - Die Server-Welten wurden noch nicht generiert
    echo   - Der Pfad ist falsch
    echo   - Die Welten wurden bereits gelöscht
) else (
    echo %DELETED_COUNT% MultiWorld-Welt(en) gelöscht.
    echo.
    echo Nächste Schritte:
    echo   1. Server neu starten
    echo   2. Die originalen Welten sollten jetzt korrekt verwendet werden
    echo   3. Prüfe die Server-Logs auf Meldungen wie:
    echo      "MultiWorld: '<worldname>' level.dat-Generator: ..."
    echo      "MultiWorld: '<worldname>' ist keine Abyss-Welt..."
)
echo.
echo ============================================================
pause
