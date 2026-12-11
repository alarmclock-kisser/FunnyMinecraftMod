# World Teleporter - Textur & Auto-Menü Update

## Was wurde geändert?

### 1. **Texturen erstellt** 🎨

#### Block-Textur (Top & Side):
- **Top**: Swirling Portal-Effekt mit lila/blauer Energie und weißen Funkeln
- **Side**: Dunkler Stein mit leuchtenden blauen/runen-artigen Linien
- Auflösung: 16x16 Pixel (Minecraft-Standard)
- Stil: Pixelart, keine Anti-Aliasing

#### Block-Modell:
- Datei: `models/block/world_teleporter.json`
- Verwendet `cube_bottom_top` Parent-Modell
- Top: Portal-Textur
- Side: Runen-Textur  
- Bottom: Vanilla Stein

### 2. **Auto-Menü-Öffnung** 🚪

Der World Teleporter verhält sich jetzt **wie das Teleporter Pad**:

#### Vorher:
- Menü öffnete nur bei Rechtsklick auf den Block

#### Jetzt:
- Menü öffnet sich **automatisch**, wenn man auf den Block **stellt**
- Funktioniert genau wie das Teleporter Pad
- Menü schließt sich automatisch, wenn man vom Block geht

#### Technische Implementierung:
- Tick-Handler prüft jede Sekunde, ob Spieler auf dem Block steht
- `standing()` Methode prüft:
  - Spieler ist am Leben
  - Nicht im Spectator-Modus
  - Nicht in einem Fahrzeug
  - Steht genau auf dem Block
  - Y-Position ist korrekt (ca. 1 Block über dem Block)

### 3. **Cleanup-System** 🧹

- Menü wird automatisch geschlossen, wenn Spieler disconnectet
- Verhindert Memory-Leaks und veraltete Menü-Instanzen

## Verwendung

### World Teleporter verwenden:

1. **Craften**: Cobblestone + Eisenblock + Lapisblock (siehe Rezept)
2. **Platzieren**: Block anywhere platzieren
3. **Draufstellen**: einfach auf den Block stellen
4. **Menü öffnet sich automatisch**: Welt auswählen und reisen!
5. **Vom Block gehen**: Menü schließt sich automatisch

### Keine Rechtsklick mehr nötig!

Das Menü öffnet sich jetzt automatisch beim Draufstellen, genau wie beim Teleporter Pad.

## Dateien

### Neue/Geänderte Dateien:

1. `WorldTeleporter.java` - Auto-Menü-Logik hinzugefügt
2. `WorldTeleporterMenu.java` - `hasActiveMenu()` und `removeMenu()` Methoden
3. `textures/block/world_teleporter_top.png` - Portal-Textur (NEU)
4. `textures/block/world_teleporter_side.png` - Runen-Textur (NEU)
5. `models/block/world_teleporter.json` - Block-Modell (NEU)

## Testing

### So testest du das Feature:

1. **Mod bauen**: `./gradlew build` ✅ (bereits done)
2. **JAR kopieren**: in `server-skylands/mods/`
3. **Server starten**
4. **World Teleporter craften und platzieren**
5. **Draufstellen**: Menü sollte sich automatisch öffnen!
6. **Vom Block gehen**: Menü schließt sich automatisch

## Vorteile

### Für Spieler:
- ✅ Intuitiver: einfach draufstellen, wie beim Pad
- ✅ Keine rechte Maustaste nötig
- ✅ Automatische Menü-Öffnung/Schließung

### für Server:
- ✅ Konsistente Erfahrung mit Teleporter Pad
- ✅ Weniger UI-Konflikte (kein Rechtsklick nötig)
- ✅ Automatische Cleanup bei Disconnect

## Vergleich: Pad vs. World Teleporter

| Feature | Teleporter Pad | World Teleporter |
|---------|----------------|------------------|
| Menü bei Draufstellen | ✅ Ja | ✅ Ja (NEU!) |
| Menü bei Rechtsklick | ❌ Nein | ❌ Nein |
| Automatische Schließung | ✅ Ja | ✅ Ja |
| Menü-Inhalt | Lokale Wegpunkte | Alle Welten |
| Cross-Dimension | ❌ Nein | ✅ Ja |

## Fazit

Der World Teleporter verhält sich jetzt **exakt wie das Teleporter Pad** - man stellt sich drauf und das Menü öffnet sich automatisch! 🚀

Die Texturen wurden ebenfalls erstellt und sehen stylisch aus mit Portal-Effekt und leuchtenden Runen.

---

**Viel Spaß beim Reisen zwischen den Welten! 🌍✨**