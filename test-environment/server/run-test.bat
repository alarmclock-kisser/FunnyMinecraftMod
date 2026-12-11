@echo off
title FunnyMod Test Server
echo.
echo ========================================
echo  FunnyMod Test Server - MC 26.1
echo ========================================
echo.
echo Mods-Verzeichnis: mods\
echo World-Verzeichnis: world\
echo.
echo Drücke STRG+C zum Beenden
echo.
java -Xms1G -Xmx2G -XX:+UseG1GC -jar fabric-loader.jar nogui