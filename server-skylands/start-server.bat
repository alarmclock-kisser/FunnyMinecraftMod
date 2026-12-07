@echo off
cd /d "%~dp0"
echo Starting Fabric Server for Skylands+Lore...
echo.
java -Xms6G -Xmx8G -XX:+UseZGC -jar fabric-server-mc.26.1-loader.0.20.1-launcher.1.1.2.jar nogui
pause