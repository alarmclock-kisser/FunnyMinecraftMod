# PadMenu Sicherheits-Verbesserung

## Änderung

Das normale Teleporter Pad (PadMenu) zeigt jetzt **nur noch Punkte in der aktuellen Welt** an.

## Vorher

- Das PadMenu hatte einen "Dimension →" Button
- Dieser Button erlaubte es, zwischen verschiedenen Welten/Dimensionen zu wechseln
- Man konnte Teleporter-Punkte in anderen Welten sehen und dorthin reisen

## Nachher

- Der "Dimension →" Button wurde **entfernt**
- Das PadMenu zeigt **nur noch Punkte in der aktuellen Welt** an
- Teleportation ist nur innerhalb derselben Welt möglich

## Begründung

### Sicherheitsgründe

1. **Kontrolle**: Server-Administratoren können jetzt besser kontrollieren, wohin Spieler reisen
2. **World-Border**: Verhindert versehentliches Überspringen von World-Border-Grenzen
3. **Performance**: Weniger Cross-Dimension-Operationen reduzieren Server-Last
4. **Stabilität**: Vermeidet Probleme mit Chunk-Loading über Dimensionen hinweg

### Use-Case

- **Innerhalb einer Welt**: Das PadMenu ist ideal für Reise innerhalb derselben Welt
- **Zwischen Welten**: Dafür gibt es jetzt den separaten **World Teleporter** Block

## Code-Änderung

### Entfernt (Zeile 126-127 in PadMenu.java):

```java
var worlds=new ArrayList<ServerLevel>();for(var world:p.level().getServer().getAllLevels())if(!PadAtlas.pads(world).isEmpty())worlds.add(world);
if(worlds.size()>1)buttons.add(button("Dimension →",85,m.action(()->{m.view=worlds.get((worlds.indexOf(m.view)+1)%worlds.size());m.center(BlockPos.of(PadAtlas.pads(m.view).stream().findFirst().orElse(m.origin.asLong())));render(p,m);})));
```

### Hinzugefügt:

- Button "Standort" wurde zu "Zentrum" umbenannt (zentriert einfach die Karte)
- Die `view` Variable wird jetzt nie von `originWorld` geändert

## Auswirkung

### Für Spieler

- **Positive**: Mehr Kontrolle darüber, wohin man reist
- **Negativ**: Keine direkte Cross-Dimension-Reise mehr über das PadMenu

### Für Server-Administratoren

- **Positive**: Bessere Kontrolle über Spieler-Bewegung zwischen Dimensionen
- **Positive**: Weniger Probleme mit World-Borders und Chunk-Loading

### Für die Mod-Entwicklung

- **Positive**: Sauberere Trennung zwischen intra-world (PadMenu) und inter-world (WorldTeleporter) Travel
- **Positive**: Weniger Code-Komplexität in PadMenu

## Alternative Travel-Optionen

Für Cross-Dimension-Reisen gibt es jetzt:

1. **World Teleporter** (neuer Block):
   - Explizites Menü für Welt-Wechsel
   - Sichere Landepunkt-Suche
   - Konfigurierbare Welt-Liste

2. **Andere Methoden** (vanilla/mod):
   - Nether-Portale
   - End-Portale  
   - Andere Mods mit Dimension-Travel

## Fazit

Die Änderung erhöht die Sicherheit und Kontrolle über Spieler-Bewegung, ohne die核心-Features des PadMenu zu beeinträchtigen. Für Cross-Dimension-Reisen steht mit dem World Teleporter eine bessere, kontrolliertere Alternative zur Verfügung.