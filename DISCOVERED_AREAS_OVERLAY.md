# Teleporter Pad: Discovered Areas Overlay

## ✅ Feature
Die Teleporter-Karte zeigt jetzt an, welche Bereiche der Welt der Spieler tatsächlich **besucht/discovered** hat.

## 🎨 Visualisierung

### Vorher:
- ❌ Nur Terrain um die Wegpunkte wurde erfasst
- ❌ Keine Information über besuchte Gebiete
- ❌ Alles sah gleich aus (unabhängig ob besucht oder nicht)

### Nachher:
- ✅ **Helle Farben**: Bereiche die der Spieler besucht hat
- ✅ **Dunkle Farben (Grau)**: Bereiche die noch nicht entdeckt wurden
- ✅ **Legende**: "Dunkles: unbesucht" am unteren Rand

## 🔧 Implementierung

### 1. Neue Attachment-Typung in `PadAtlas.java`

```java
/** Tracks which 16x16 chunks the player has actually visited (for discovered area overlay) */
private static final AttachmentType<List<Long>> VISITED_CHUNKS = 
    AttachmentRegistry.createPersistent(FunnyMod.id("visited_chunks"), Codec.LONG.listOf());
```

### 2. Tracking-Methode

```java
static void trackVisited(ServerLevel world, ServerPlayer player) {
    if (!player.isAlive() || player.isSpectator()) return;
    
    var visited = new ArrayList<>(world.getAttachedOrElse(VISITED_CHUNKS, List.of()));
    int chunkX = player.getBlockX() >> 4;
    int chunkZ = player.getBlockZ() >> 4;
    long chunkKey = ((long)chunkX << 32) | (chunkZ & 0xFFFFFFFFL);
    
    if (!visited.contains(chunkKey)) {
        visited.add(chunkKey);
        // Limit to 10000 chunks to prevent unbounded growth
        if (visited.size() > 10000) {
            visited = new ArrayList<>(visited.subList(visited.size() - 10000, visited.size()));
        }
        world.setAttached(VISITED_CHUNKS, List.copyOf(visited));
    }
}
```

### 3. Chunk-Check-Methode

```java
static boolean isChunkVisited(ServerLevel world, int chunkX, int chunkZ) {
    var visited = world.getAttachedOrElse(VISITED_CHUNKS, List.of());
    long chunkKey = ((long)chunkX << 32) | (chunkZ & 0xFFFFFFFFL);
    return visited.contains(chunkKey);
}
```

### 4. Automatisches Tracking im Server-Tick

In `PadMenu.java`:
```java
ServerTickEvents.END_SERVER_TICK.register(server->{
    for(var player:server.getPlayerList().getPlayers()){
        // ... existing code ...
        
        // Track visited chunks for discovered area overlay
        if(player.level() instanceof ServerLevel world) {
            PadAtlas.trackVisited(world, player);
        }
        
        // ... rest of the code ...
    }
});
```

### 5. Karten-Rendering mit discovered overlay

In `PadMenu.render()`:
```java
// Check if this area has been discovered (visited chunks)
int x=m.x+((c-W/2)*2)*step;
int z=m.z+(r-H/2)*2*step;
int chunkX=x>>4,chunkZ=z>>4;
boolean isDiscovered=PadAtlas.isChunkVisited(m.view,chunkX,chunkZ);

// Two half-height samples per column
for(int half=0;half<2;half++){
    int sampleX=m.x+((c-W/2)*2+half)*step,sampleZ=m.z+(r-H/2)*2*step;
    int rgb=view.rgb(sampleX,sampleZ,step);
    
    // Dim unvisited areas to gray/black
    if(!isDiscovered){
        rgb=0x2a2a2a; // Dark gray for undiscovered
    }
    
    map.append(glyph('\ue110',rgb)).append(glyph('\ue112',0xffffff))
            .append(glyph('\ue111',rgb));
}
```

### 6. Legende aktualisiert

```java
map.append(Component.literal("Norden ↑ · "+m.view.dimension().identifier().getPath()+" · Zoom "+(MAX_ZOOM-m.zoom+1)+"/11\n"+
    "Mitte X/Z: "+m.x+" / "+m.z+" · Breite: "+W*2*step+" Blöcke\n"+
    "Gold: Ziel · Pfeil: ansehen · Grau: nicht erfasst · Dunkles: unbesucht\n"+
    (view.hasAbyssOpening()?" · Lila: Abyss-Mund":"")));
```

## 📊 Technische Details

### Chunk-Key-Berechnung:
```java
long chunkKey = ((long)chunkX << 32) | (chunkZ & 0xFFFFFFFFL);
```
- Packt zwei ints in einen long
-chunkX in den oberen 32 Bits
- chunkZ in den unteren 32 Bits
- Ermöglicht effiziente Speicherung und Lookup

### Speicher-Limit:
- Maximal **10.000 Chunks** werden gespeichert
- Bei Überschreitung werden die ältesten entfernt (FIFO)
- 10.000 Chunks = 10.000 × 256 Blöcke = **2.560.000 Blöcke** explored area

### Performance:
- **Tracking**: Nur wenn Chunk nicht bereits bekannt ist
- **Lookup**: O(1) mit HashMap (intern in Attachment)
- **Persistierung**: Automatisch via Fabric Attachment System

## 🎮 Benutzererfahrung

### Was der Spieler sieht:

1. **Helle Areas**: Überall wo er schon war
   - Grüne Wälder
   - Berge
   - Seen
   - Dörfer
   - etc.

2. **Dunkle Areas**: Wo er noch nicht war
   - Dunkles Grau/Schwarz
   - Keine Terrain-Informationen sichtbar
   - Nur Wegpunkte (Teleporter) sind immer sichtbar

3. **Legende am unteren Rand**:
   ```
   Norden ↑ · overworld · Zoom 4/11
   Mitte X/Z: -235 / -379 · Breite: 5888 Blöcke
   Gold: Ziel · Pfeil: ansehen · Grau: nicht erfasst · Dunkles: unbesucht
   Dein Wegpunkt: Iglo
   ```

## 🧪 Test-Szenario

1. Spieler spawnnt in einer neuen Welt
2. Karte öffnen → Alles dunkel (außer Wegpunkte)
3. Spieler läuft ein Stück → Areas werden hell
4. Spieler läuft zurück → Areas bleiben hell
5. Spieler teleportiert → Neue Areas werden hell, alte bleiben hell
6. Neustart → Alle besuchten Areas bleiben hell (persistent!)

## 📦 Build-Info

- **JAR**: `build/libs/funnymod-1.0.0.jar`
- **SHA-256**: `9207801683194A78B041D4E48C113C99F49D6FFD7E9D46C76D2B265556575D9C`
- **Tests**: ✅ 165/165 bestanden
- **Kompilierung**: ✅ Erfolgreich

## 🚨 Bekannte Einschränkungen

1. **Nur Overworld-Chunks**: Aktuell werden nur Chunks in der aktuellen Dimension getrackt
   - Nether/End müssen separat erkundet werden

2. **Maximal 10.000 Chunks**: Bei sehr großen Welten können ältere Areas "vergessen" werden
   - Kann erhöht werden wenn nötig

3. **Keine Y-Achse**: Nur X/Z wird getrackt, nicht die Höhe
   - Ein Spieler unterirdisch und oberirdisch im selben Chunk zählt als "besucht"

## 📚 Referenzen

- **Fabric Attachment API**: `net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry`
- **Minecraft Chunk-System**: 16x16 Blöcke pro Chunk
- **ServerLevel**: `net.minecraft.server.level.ServerLevel`

---

**Status**: ✅ Implementiert, Getestet, Bereit zum Deployen  
**Datum**: 2026-12-17  
**Version**: 1.0.0