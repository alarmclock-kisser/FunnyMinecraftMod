# Cleanup Script für falsch generierte Server-Welten

## Problem

Wenn MultiWorld-Welten auf dem Server geladen werden, können sie **falsch generiert** werden, wenn:

1. Die `level.dat` der originalen Welt nicht korrekt gelesen wird
2. Der Generator aus der Registry statt aus der `level.dat` verwendet wird
3. Die Welt in Singleplayer mit einem anderen Generator erstellt wurde

### Beispiele für das Problem:

- **Abyss-Welt**: Wird in Singleplayer als Abyss-Welt erstellt, aber auf dem Server als Skylands-Welt mit quadratischem Loch neu generiert
- **Superflache-Welt**: Wird als Superflache-Welt erstellt, aber auf dem Server als Skylands-Welt neu generiert

## Lösung

Das Cleanup-Script löscht die **falsch generierten** MultiWorld-Welten vom Server, damit beim nächsten Server-Start die **originalen** Welten (mit korrekter `level.dat` und Generatoren) verwendet werden können.

## Verwendung

### Option 1: Mit Standard-Pfad (server-skylands)

```batch
cleanup-faux-server-worlds.bat
```

Das Script verwendet automatisch den Pfad `server-skylands` relativ zum Skript-Verzeichnis.

### Option 2: Mit spezifischem Server-Pfad

```batch
cleanup-faux-server-worlds.bat "C:\MinecraftServer"
```

## Was wird gelöscht?

Das Script löscht:

- **`dimensions/funnymod/multiworld_*`** - Die falsch generierten MultiWorld-Welten
- **`multiworld_*`** (falls direkt im Server-Root) - Alternative Struktur

## Was wird NICHT gelöscht?

Das Script löscht **NICHT**:

- ❌ Die originalen Welt-Ordner die in `server.properties` als `level1-name`, `level2-name`, etc. konfiguriert sind
- ❌ Die Hauptwelt `world`
- ❌ Andere Server-Daten

## Voraussetzungen

1. **Server muss gestoppt sein!**
   - Das Script kann nicht ausgeführt werden, während der Server läuft
   - Sonst können Dateien nicht gelöscht werden

2. **Richtiger Server-Pfad**
   - Standard: `server-skylands` (relativ zum Skript-Verzeichnis)
   - Oder: Expliziter Pfad als Argument angeben

## Nächste Schritte nach dem Cleanup

1. **Server neu starten**
   ```batch
   # Mit deinem Server-Start-Script
   start-server.bat
   ```

2. **Server-Logs prüfen**
   
   Achte auf diese Meldungen:
   ```
   MultiWorld: '<worldname>' level.dat-Generator: <Generator-Klasse> (DimensionType: minY=..., height=...)
   MultiWorld: '<worldname>' ist keine Abyss-Welt, behalte level.dat-Generator: ...
   ```
   
   Oder Warnungen:
   ```
   MultiWorld: '<worldname>' hat keinen Overworld-LevelStem in level.dat!
   MultiWorld: '<worldname>' verwende Registry-Generator statt level.dat-Generator!
   ```

3. **Welten im Spiel testen**
   - Teleportiere zu den MultiWorld-Welten
   - Prüfe ob sie jetzt korrekt aussehen (Abyss, Superflach, etc.)

## Debugging

### Wenn die Welten immer noch falsch generiert werden:

1. **Prüfe die Server-Logs** auf die Debug-Meldungen von MultiWorld
2. **Prüfe die level.dat** der originalen Welten:
   - Öffne die Welt mit einem NBT-Editor (z.B. NBTExplorer)
   - Prüfe ob der Generator korrekt gespeichert ist
   - Prüfe den DimensionType

3. **Manuell testen**:
   - Lösche die MultiWorld-Welten manuell
   - Starte den Server
   - Schaue in die Logs was passiert

## Technische Details

### Warum werden die Welten falsch generiert?

Minecraft speichert den Welt-Generator in der `level.dat`. Wenn eine Welt erstellt wird:

1. **Singleplayer**: Der Client erstellt die Welt mit dem ausgewählten Generator
2. **Server**: Der Server liest die `level.dat` und verwendet den gespeicherten Generator

**Problem**: Wenn der Server den Generator nicht aus der `level.dat` lesen kann (z.B. weil er nicht in der Registry ist), fällt er auf den Standard-Generator zurück.

### Was macht das Cleanup-Script?

Das Script löscht die **generierten** Welt-Daten vom Server. Diese Daten wurden mit dem falschen Generator erstellt. Beim nächsten Server-Start:

1. Der Server liest die `server.properties`
2. Die originalen Welt-Ordner werden gefunden
3. Die `level.dat` wird gelesen
4. Der **richtige** Generator wird verwendet
5. Neue Chunks werden mit dem richtigen Generator generiert

## Beispiel

### Vorher (falsch generiert):

```
server-skylands/
  dimensions/
    funnymod/
      multiworld_flache_erde/     ← Falsch generiert (Skylands statt Superflach)
      multiworld_abyss/           ← Falsch generiert (Skylands mit Loch statt Abyss)
```

### Nach Cleanup:

```
server-skylands/
  # MultiWorld-Ordner gelöscht
```

### Nach Server-Neustart:

```
server-skylands/
  dimensions/
    funnymod/
      multiworld_flache_erde/     ← Korrekt generiert (Superflach)
      multiworld_abyss/           ← Korrekt generiert (Abyss)
```

## Häufige Fragen

### Q: Kann ich das Script während des Server-Laufs ausführen?

**A:** Nein! Der Server muss gestoppt sein, damit die Dateien gelöscht werden können.

### Q: Was passiert wenn ich die originalen Welt-Ordner lösche?

**A:** Das Script löscht **nie** die originalen Welt-Ordner! Nur die generierten MultiWorld-Welten.

### Q: Kann ich das Script auch für andere Welten verwenden?

**A:** Ja, das Script löscht alle `multiworld_*` Ordner. Es ist universell für alle MultiWorld-Welten.

### Q: Was wenn ich die Welten behalten will?

**A:** Dann führe das Script **nicht** aus. Aber dann werden die Welten weiter falsch generiert.

## Siehe auch

- `MultiWorld.java` - Die Logik zum Laden der MultiWorld-Welten
- `server.properties` - Die Konfiguration der MultiWorld-Welten
- Debug-Logging in `MultiWorld.loadOne()` - Zeigt welchen Generator verwendet wird

---

**Version:** 1.0  
**Datum:** 2026-12-17  
**Kompatibel mit:** Minecraft 26.1 + Fabric
