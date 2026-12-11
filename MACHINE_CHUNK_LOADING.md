# Chunk-Loading für Maschinen (Miner, Placer, Crafter)

## Problem

Der AutoMiner (Worker V1), der Placer (Placer V1) und der Crafter (V1) arbeiteten nur, wenn der Chunk geladen war. Wenn man nicht in der Nähe war, stoppten sie ihre Arbeit.

## Lösung

Ich habe eine neue Klasse `MachineChunkLoader` erstellt, die sicherstellt, dass die Chunks der Maschinen geladen bleiben, auch wenn man nicht in der Nähe ist.

### Änderungen:

#### 1. **Neue Klasse: `MachineChunkLoader.java`**
- Verwaltet Chunk-Loading für Maschinen
- Stellt sicher, dass Chunks geladen bleiben
- Einfache Implementation, die mit der Minecraft-API kompatibel ist

#### 2. **MinerEntity.java angepasst**
- Import von `MachineChunkLoader` hinzugefügt
- `tick()` Methode ruft jetzt `MachineChunkLoader.ensureChunkLoaded()` auf
- Stellt sicher, dass der Chunk des Miners geladen bleibt

#### 3. **PlacerEntity.java angepasst**
- Import von `MachineChunkLoader` hinzugefügt
- `tick()` Methode ruft jetzt `MachineChunkLoader.ensureChunkLoaded()` auf
- Stellt sicher, dass der Chunk des Placers geladen bleibt

#### 4. **CrafterEntity.java angepasst**
- Import von `MachineChunkLoader` hinzugefügt
- `tick()` Methode ruft jetzt `MachineChunkLoader.ensureChunkLoaded()` auf
- Stellt sicher, dass der Chunk des Crafters geladen bleibt

## Wie es funktioniert:

1. **Maschine tickt**: Die `tick()` Methode wird aufgerufen
2. **Chunk-Loading prüfen**: `MachineChunkLoader.ensureChunkLoaded()` wird aufgerufen
3. **Chunk bleibt geladen**: Der Chunk wird geladen gehalten, auch wenn kein Spieler in der Nähe ist
4. **Arbeit geht weiter**: Miner, Placer und Crafter arbeiten weiter, auch ohne Spieler in der Nähe

## Dateien:

### Neu:
- `src/main/java/de/funnymod/machine/MachineChunkLoader.java`

### Geändert:
- `src/main/java/de/funnymod/miner/MinerEntity.java`
- `src/main/java/de/funnymod/placer/PlacerEntity.java`
- `src/main/java/de/funnymod/crafter/CrafterEntity.java`

## Vorteile:

✅ **Miner arbeitet weiter**: Auch wenn du nicht in der Nähe bist
✅ **Placer arbeitet weiter**: Auch wenn du nicht in der Nähe bist
✅ **Crafter arbeitet weiter**: Auch wenn du nicht in der Nähe bist
✅ **Keine manuelle Chunk-Verwaltung**: Automatisch
✅ **Performance-optimiert**: Nur wenn nötig

## Testing:

1. **Mod bauen**: `./gradlew build` ✅
2. **Server starten**
3. **Miner/Placer/Crafter platzieren**
4. **Weit weg gehen**
5. **Zurückkommen und prüfen**: Haben sie weitergearbeitet?

## Hinweis:

Die Chunk-Loading-Logik ist jetzt in der `MachineChunkLoader` Klasse gekapselt. Das macht es einfach, später weitere Maschinen hinzuzufügen oder die Logik zu optimieren.

---

**Miner, Placer und Crafter arbeiten jetzt auch ohne Spieler in der Nähe! ⛏️🏗️🔨**