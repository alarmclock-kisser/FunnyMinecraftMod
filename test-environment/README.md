# FunnyMod Test Environment

## Struktur
```
test-environment/server/
├── fabric-loader.jar       # Fabric Loader 0.20.1
├── fabric-server.jar       # Minecraft 26.1 Server
├── server.properties       # Server-Konfiguration
├── eula.txt               # EULA akzeptiert
├── mods/                  # Hier die Mod JARs
│   └── funnymod-1.0.0.jar
├── world/                 # Welt-Daten (wird generiert)
└── run-test.bat           # Server starten
```

## Server starten
```bash
cd test-environment\server
.\run-test.bat
```

## Mod deployen
Das Mod wird automatisch von Gradle in `test-environment/server/mods/` kopiert:
```bash
.\gradlew.bat build
```

Oder manuell:
```powershell
Copy-Item build\libs\funnymod-1.0.0.jar test-environment\server\mods\
```

## Testen
1. Server starten: `.\run-test.bat`
2. Minecraft Client öffnen
3. Multiplayer → Direct Connect → `localhost`
4. Teste die Features:
   - WorldTeleporter: Platzieren, abbauen (sollte als Item droppen)
   - Hearthstone: Benutzen (sollte zum Respawn-Punkt teleportieren)
   - MultiWorld: Zu anderer Welt teleportieren

## Konfiguration
- **Port**: 25565
- **Gamemode**: Survival
- **Difficulty**: Peaceful
- **Online-Mode**: FALSE (kein Mojang-Login nötig)
- **Spawn-Protection**: 0 (kein Spawn-Schutz)

## Logs
Die Server-Logs erscheinen in der Konsole. Für detaillierte Logs:
- `logs/latest.log` - Aktuelle Log-Datei
- `logs/debug.log` - Debug-Logs

## Debugging
- Alle FunnyMod-Logs haben `[WorldTeleporter]`, `[Hearthstone]`, oder `[MultiWorld]` Präfixe
- Suche nach `FunnyMod.LOGGER` Output in der Konsole