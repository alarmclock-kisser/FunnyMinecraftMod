# Logging-System Test Anleitung

## Schneller Test

### 1. Mod starten und Log-Datei prüfen

1. Minecraft starten
2. Warten bis der Mod geladen ist (siehst du in der Konsole)
3. Prüfe ob der Ordner erstellt wurde:
   ```
   %appdata%\.minecraft\logs\FunnyMinecraftMod\
   ```

### 2. Logs überprüfen

Die neueste Log-Datei sollte etwa so aussehen:

```
=== FunnyMinecraftMod Log gestartet ===
Zeit: 2024-12-13 14:25:30.123
Version: 1.0.0
Java: 25.0.1
OS: Windows 11 10.0
=========================================
[2024-12-13 14:25:30.124] === FunnyMinecraftMod wird initialisiert ===
[2024-12-13 14:25:30.125] Items initialisiert
[2024-12-13 14:25:30.126] Grapple Hook initialisiert
...
```

### 3. World-Generation testen

1. Eine neue Welt erstellen (z.B. Abyss, Skyblock oder Skylands)
2. Die Welt betreten
3. Log-Datei erneut prüfen - sollte jetzt Einträge wie diese enthalten:

```
[2024-12-13 14:26:15.234] [WorldGen:ABYSS] === ChunkGenerator createState() gestartet ===
[2024-12-13 14:26:15.235] [WorldGen:ABYSS] Seed: 123456789
[2024-12-13 14:26:15.300] [ChunkLoad:ABYSS] Chunk (0, 0): fillFromNoise() gestartet
[2024-12-13 14:26:15.450] [ChunkLoad:ABYSS] Chunk (0, 0): Terrain generiert
[2024-12-13 14:26:15.600] [ChunkLoad:ABYSS] Chunk (0, 0): fillFromNoise() abgeschlossen in 366ms
```

### 4. Chunk-Logging testen

1. In der Welt herumlaufen
2. Log-Datei prüfen auf Chunk-Wechsel:

```
[2024-12-13 14:27:00.123] [ChunkLoad:CLIENT] Chunk gewechselt von (0, 0) zu (1, 0)
[2024-12-13 14:27:05.456] [ChunkLoad:ABYSS_CLIENT] Chunk (5, 3): Chunk geladen (Abyss-Welt erkannt)
```

## Was tun wenn etwas nicht funktioniert?

### Problem: Log-Ordner wird nicht erstellt

**Lösung:**
1. Prüfe ob du Schreibrechte auf `%appdata%\.minecraft\` hast
2. Erstelle den Ordner manuell:
   ```
   mkdir %appdata%\.minecraft\logs\FunnyMinecraftMod
   ```
3. Starte Minecraft neu

### Problem: Keine Logs in der Datei

**Lösung:**
1. Prüfe die Minecraft-Konsole auf Fehlermeldungen
2. Suche nach: "FunnyMod File-Logging aktiviert"
3. Wenn nicht da: APPDATA Variable prüfen

### Problem: Zu viele Log-Dateien

**Automatische Lösung:**
Das System löscht automatisch alte Logs und behält nur die letzten 10.

**Manuell:**
```powershell
# PowerShell: Lösche alle außer die neuesten 5
Get-ChildItem "$env:APPDATA\.minecraft\logs\FunnyMinecraftMod\*.txt" | 
  Sort-Object LastWriteTime -Descending | 
  Select-Object -Skip 5 | 
  Remove-Item
```

## Debugging-Modus

Um noch mehr Details zu loggen, kannst du in `FunnyModLogger.java` diese Zeile einkommentieren:

```java
// Debug-Logging aktivieren (nur für Entwicklung)
// FunnyModLogger.debug("Zusätzliche Debug-Information");
```

## Log-Dateien analysieren

### Nach bestimmten Mustern suchen

```powershell
# Alle Abyss-bezogenen Logs finden
Select-String -Path "$env:APPDATA\.minecraft\logs\FunnyMinecraftMod\*.txt" -Pattern "ABYSS"

# Chunk-Loading Events
Select-String -Path "$env:APPDATA\.minecraft\logs\FunnyMinecraftMod\*.txt" -Pattern "ChunkLoad"

# Fehler
Select-String -Path "$env:APPDATA\.minecraft\logs\FunnyMinecraftMod\*.txt" -Pattern "ERROR"
```

### Performance analysieren

```powershell
# Langsamste Chunk-Generierungen finden
Select-String -Path "$env:APPDATA\.minecraft\logs\FunnyMinecraftMod\*.txt" -Pattern "abgeschlossen in (\d+)ms" |
  ForEach-Object { [PSCustomObject]@{Line=$_.Line; Time=[int]$_.Matches.Groups[1].Value} } |
  Sort-Object Time -Descending |
  Select-Object -First 10
```

## Häufige Fragen

**Q: Werden die Logs gelöscht wenn ich Minecraft deinstalliere?**
A: Nein, sie bleiben im %appdata% Ordner. Du musst sie manuell löschen.

**Q: Können die Logs die Performance beeinträchtigen?**
A: Minimal. Das Logging ist optimiert und läuft asynchron. Bei sehr aktivem Logging kann es aber zu leichten Verzögerungen kommen.

**Q: Kann ich das Logging deaktivieren?**
A: Aktuell nicht, aber du kannst die Log-Dateien einfach löschen oder den Ordner umbenennen.

**Q: Wie groß werden die Logs?**
A: Pro Session etwa 1-5 MB, abhängig von der Spielzeit und Aktivität. Mit der automatischen Bereinigung werden max. 10 Sessions gespeichert.