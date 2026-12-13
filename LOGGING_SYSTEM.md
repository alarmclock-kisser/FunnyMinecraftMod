# FunnyMinecraftMod Logging System

## Übersicht

Das Logging-System für FunnyMinecraftMod wurde erweitert, um detaillierte Informationen über World-Generation, Chunk-Loading und Client-Events zu sammeln. Dies hilft particularly bei der Fehlersuche bei Speicherproblemen und beim Debugging der Custom World Types (Abyss, Skyblock, Skylands).

## Log-Datei Standort

Die Log-Dateien werden erstellt in:
```
%appdata%/.minecraft/logs/FunnyMinecraftMod/
```

Jede Spiel-Sitzung erstellt eine neue Log-Datei mit Zeitstempel:
```
FunnyMinecraftMod_YYYY-MM-DD_HH-mm-ss.txt
```

## Was wird geloggt?

### 1. Mod-Initialisierung
- Alle Module werden beim Start geloggt
- Systeminformationen (Java-Version, OS, etc.)

### 2. World-Generation (Server-seitig)

#### Abyss Welt
- ChunkGenerator createState() und alle Parameter
- Noise-Generator Initialisierung
- Ozeaninseln Platzierung
- Chunk fillFromNoise() mit Timing
- prepareChunkWindow() für verticales Streaming
- Jede generierte Section wird geloggt

#### Skyblock Welt
- Biome-Pool Initialisierung
- Spawn-Insel Erstellung
- Struktur-Inseln Platzierung
- Island-Generierung pro Chunk
- Heightmap-Initialisierung

#### Skylands Welt
- Biome-Pool Initialisierung
- Spawn-Plateau Erstellung
- Struktur-Plateaus
- Spalten-Generierung
- Performance-Metriken

### 3. Chunk-Loading
- Jeder geladene Chunk wird geloggt mit Position
- Chunk-Wechsel werden getrackt
- Loading-Times werden gemessen
- Für Abyss: Section-basiertes Logging

### 4. Client-seitige Events
- Verbindung zum Server
- Welt-Betreten/Verlassen
- Chunk-Loading/Unloading Events
- Position des Spielers

### 5. Block-Events (Abyss-spezifisch)
- Block-Breaking in Abyss-Welt
- Mit Chunk-Position und Blocktyp

## Log-Format

```
[2024-12-13 14:25:30.123] [WorldGen:ABYSS] === ChunkGenerator createState() gestartet ===
[2024-12-13 14:25:30.124] [WorldGen:ABYSS] Seed: 123456789
[2024-12-13 14:25:30.125] [ChunkLoad:ABYSS] Chunk (0, 0): fillFromNoise() gestartet
[2024-12-13 14:25:30.234] [ChunkLoad:ABYSS] Chunk (0, 0): fillFromNoise() abgeschlossen in 109ms
```

## Verwendung

### Automatisch
Das Logging startet automatisch beim Laden des Mods. Keine Konfiguration nötig.

### Manuelle Logging-Aufrufe

```java
import de.funnymod.logging.FunnyModLogger;

// Allgemeines Logging
FunnyModLogger.log("Nachricht");

// World-Generation Logging
FunnyModLogger.logWorldGen("ABYSS", "Details...");

// Chunk-Loading Logging
FunnyModLogger.logChunkLoad("ABYSS", chunkX, chunkZ, "Details...");

// Player-Position Logging
FunnyModLogger.logPlayer(player, "Position update");

// Error Logging
FunnyModLogger.error("Fehler aufgetreten");
FunnyModLogger.logException("Exception occurred", exception);

// Debug Logging (nur in Datei, nicht in Konsole)
FunnyModLogger.debug("Debug information");
```

## Performance-Hinweise

- Das Logging ist optimiert und sollte die Performance minimal beeinflussen
- Debug-Meldungen werden nur in die Datei geschrieben, nicht in die Konsole
- File-I/O wird mit Buffering betrieben
- Shutdown-Hook stellt sicher, dass alle Logs gespeichert werden

## Problembehandlung

### Logs werden nicht erstellt?
1. Prüfe, ob `%appdata%/.minecraft/` existiert
2. Prüfe Schreibrechte im `.minecraft` Verzeichnis
3. Schaue in die Minecraft-Konsole nach Fehlermeldungen

### Zu viele Logs?
- Logs pro Session werden automatisch in separaten Dateien gespeichert
- Alte Log-Dateien können manuell gelöscht werden
- Das Verzeichnis wächst nicht unendlich, da jede Session eine neue Datei erstellt

### Performance-Probleme?
- Debug-Logging kann in FunnyModLogger.java deaktiviert werden
- Chunk-Loading Logs können bei Bedarf reduziert werden

## Dateien

### Neue Dateien:
- `src/main/java/de/funnymod/logging/FunnyModLogger.java` - Haupt-Logger-Klasse
- `src/main/java/de/funnymod/logging/ServerWorldLogger.java` - Server-seitige Events
- `src/client/java/de/funnymod/client/WorldEnterLogger.java` - Client World-Enter Events
- `src/client/java/de/funnymod/client/ChunkLoadLogger.java` - Chunk Loading Events

### Modifizierte Dateien:
- `src/main/java/de/funnymod/FunnyMod.java` - Logger-Initialisierung
- `src/client/java/de/funnymod/client/FunnyModClient.java` - Client Logger-Initialisierung
- `src/main/java/de/funnymod/abyss/AbyssChunkGenerator.java` - Detailed World-Gen Logging
- `src/main/java/de/funnymod/skyblock/world/SkyblockChunkGenerator.java` - Detailed World-Gen Logging
- `src/main/java/de/funnymod/skyblock/world/SkylandsChunkGenerator.java` - Detailed World-Gen Logging

## Für Developers

Wenn du mehr Details loggen möchtest:

1. **Chunk-basiertes Logging:**
   ```java
   FunnyModLogger.logChunkLoad("WORLD_TYPE", x, z, "Was gerade passiert");
   ```

2. **World-Generation Logging:**
   ```java
   FunnyModLogger.logWorldGen("WORLD_TYPE", "Was gerade passiert");
   ```

3. **Performance-Messung:**
   ```java
   long start = System.currentTimeMillis();
   // ... Code ...
   FunnyModLogger.debug("Dauer: " + (System.currentTimeMillis() - start) + "ms");
   ```

## Lizenz

SieheLICENSE-Datei im Hauptverzeichnis des Mods.