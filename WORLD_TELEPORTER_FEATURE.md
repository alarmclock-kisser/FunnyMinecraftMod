# World Teleporter Feature - Implementierung

## Übersicht

Das World Teleporter Feature ermöglicht es Spielern, zwischen verschiedenen Welten/Dimensionen zu reisen. Es besteht aus einem neuen Block (World Teleporter) und einem Menü-System, das alle verfügbaren Welten anzeigt.

## Neue Dateien

### 1. `WorldTeleporter.java`
- Neuer Block-Typ für den World Teleporter
- Verwendet Polymer für client-seitige Darstellung
- Registriert im Creative-Mode-Tab "Functional Blocks"
- Öffnet das World Teleporter Menü bei Rechtsklick

### 2. `WorldTeleporterMenu.java`
- Menü-System ähnlich wie PadMenu
- Zeigt alle verfügbaren Welten als Buttons an
- Ermöglicht Teleportation zu anderen Welten
- Findet sichere Landepunkte in Zielwelten
- Utilisiert Command-System für Klick-Events

### 3. `WorldConfig.java`
- Konfigurationssystem für mehrere Welten
- Liest Welten aus `config/funnymod-worlds.properties`
- Unterstützt `level-name`, `level1-name`, `level2-name`, etc.
- Ermöglicht einfaches Hinzufügen/Entfernen von Welten

### 4. `world_teleporter.json` (Recipe)
- Crafting-Rezept für den World Teleporter
- Pattern: 
  ```
  C I C
  I L I
  C I C
  ```
  - C = Cobblestone
  - I = Iron Block
  - L = Lapis Block

## Geänderte Dateien

### `FunnyMod.java`
- WorldTeleporter.initialize() wurde zu den Initialisierungen hinzugefügt

### `PadMenu.java`
- **Sicherheits-Feature**: "Dimension →" Button entfernt
- Teleporter Pad zeigt jetzt nur noch Punkte in der aktuellen Welt an
- Erhöhte Sicherheit durch Beschränkung auf die eigene Welt

## Konfiguration

Die Welt-Konfiguration wird in `config/funnymod-worlds.properties` gespeichert:

```properties
# FunnyMod World Configuration
# Define additional worlds with level1-name, level2-name, etc.

# Hauptwelt
level-name=world

# Zusätzliche Welten
level1-name=skylands
level2-name=skyblock
level3-name=custom_world
```

## Features

### World Teleporter Block
- **Crafting**: Aus Cobblestone, Eisen-Blöcken und Lapis-Block
- **Platzierung**: Kann überall platziert werden
- **Interaktion**: Rechtsklick öffnet das Welt-Menü
- **Darstellung**: Verwendet Polymer für konsistente Client-Darstellung

### World Teleporter Menü
- **Welt-Liste**: Zeigt alle konfigurierten und verfügbaren Welten
- **Teleportation**: Sichere Teleportation zu anderen Welten
- **Landepunkt-Suche**: Findet automatisch sichere Landepunkte
- **Schließen-Button**: Ermöglicht das Schließen des Menüs

### Sicherheits-Features
- **PadMenu**: Zeigt nur noch Punkte in der aktuellen Welt an
- **WorldTeleporterMenu**: 
  - Prüft auf sichere Landepunkte (keine Blöcke, keine Flüssigkeiten, keine Feuer)
  - Validiert Welten-Grenzen
  - Prüft auf Kollisionen

## Verwendung

1. **World Teleporter craften**: 
   - Verwende das Crafting-Rezept (siehe oben)
   
2. **World Teleporter platzieren**:
   - Platziere den Block an einer beliebigen Stelle
   
3. **Menü öffnen**:
   - Rechtsklick auf den World Teleporter
   
4. **Welt auswählen**:
   - Klicke auf eine Welt in der Liste
   - Der Spieler wird zur ausgewählten Welt teleportiert

5. **Welten konfigurieren**:
   - Bearbeite `config/funnymod-worlds.properties`
   - Füge neue Welten mit `level1-name`, `level2-name`, etc. hinzu

## Technische Details

### Command-System
- Verwendet `funnyworld` Command für Klick-Events
- Ähnlich wie das `funnymap` Command des PadMenu
- Erlaubt server-seitige Verarbeitung von Menü-Interaktionen

### Dimensionserkennung
- Verwendet `level.dimension().identifier().getPath()` für Dimensionserkennung
- Filtert nicht-teleportierbare Dimensionen (Nether, End)
- Unterstützt benutzerdefinierte Dimensionen

### Sichere Teleportation
- Prüft auf World-Border-Grenzen
- Validiert Kollisionen mit Blöcken
- Prüft auf Flüssigkeiten und Feuer
- Fallback auf sicheren Landepunkt wenn nötig

## Zukünftige Erweiterungen

Mögliche Erweiterungen:
- координата-System für präzisere Teleportation
- Welt-spezifische Teleportationsziele
- cooldown-System für Balance
- Permissions/System für server-seitige Kontrolle
- Visualisierung der Welten im Menü

## Known Issues

- Die Welt-Konfiguration muss manuell bearbeitet werden
- Landepunkt-Suche ist einfach gehalten (könnte verbessert werden)
- Keine Validierung ob Welten existieren bevor sie in der Config hinzugefügt werden

## Testing

Um das Feature zu testen:
1. Mod bauen: `./gradlew build`
2. JAR in den mods-Ordner des Servers kopieren
3. Server starten
4. World Teleporter craften und platzieren
5. Menü öffnen und Welten testen
6. Konfiguration in `config/funnymod-worlds.properties` testen