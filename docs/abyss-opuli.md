# Abyss – OPuLi / operative Umsetzungsliste

Zuletzt aktualisiert: 2026-12-14

## Status

| Bereich | Status |
|---|---|
| Recherche & kanonische Tiefen | ✅ Dokumentiert |
| Grundgerüst / Settings / WorldType / Preset | ✅ Implementiert |
| Echte 20k Dimension-Höhe (Dedicated Server) | ✅ Smoke-Test erfolgreich |
| Volle 20k-Tiefe als Standard | ✅ Serverdimension Y=-20.000..2.031 |
| Vanilla-Client-Projektion / Mod-Client-Volltiefe | 🧪 Login-Fähigkeit, Registry- und Chunk-Projektion implementiert; Live-Test offen |
| Allgemeines vertikales 16³-Section-Streaming | ✅ Paket-/Lazy-Section-Selbsttest |
| Light-Engine-NPE bei Y=-1 Escape-Marker | ✅ Marker-Kollision behoben; 49-Chunk-Smoke-Test ohne Fehler |
| Lazy Terrain-Generierung pro vertikalem Section-Fenster | ✅ 256-Chunk-Cluster / 4-GB-Heap, 120s ohne OOM |
| Client-Abschnittsspeicher bei voller Höhe / Render-Distance 32 | 🧪 896-Block-Fenster + gemeinsame leere Sections; integrierter Lauf noch ausstehend |
| Hohe Sections speichern/laden | ✅ Block bei Y=-5000 über Neustart erhalten |
| Per-Client Registry-/Chunk-/Licht-Projektion | 🧪 Vanilla erhält 4.064 Blöcke; Mod-Client streamt volle Tiefe; Live-Test offen |
| Grundlegende Schacht-/Shelf-Generierung | 🚧 Erstes, sehr rohes Gelände im Code |
| Berginsel, sichere Kraterrand-Spawnstelle, Außen-Ozean | ✅ Frischer Dedicated-Server-RCON-Smoke-Test |
| Kanonische Layer-Umgebungen | 🚧 Biome-/Paletten-Mapping begonnen |
| Strukturen / Flora / Kreaturen | ⬜ Offen |
| Curse / Force Field / Depth Gauge | ⬜ Offen |
| Abyss-Konfigurations-UI im Welterstellungsmenü | ✅ Implementiert, Client-Klicktest offen |
| Optionale Ozeaninseln und Layoutparameter | ✅ Implementiert; 8/8 im Server-Smoke-Test platziert |
| Runtime-/Performance-Tests | ⬜ Offen |

## Sofortige technische Aufgaben

- [ ] Dedicated-Server im isolierten Testverzeichnis mit `funnymod:abyss` starten.
- [x] `AbyssDimensionHeightMixin` erweitert serverseitige DimensionType-Codec-Grenzen.
- [ ] Vanilla- und FunnyMod-Client verbinden; Projektion für Vanilla und volle 20k-Sections für Mod-Clients testen.
- [ ] Im Welterstellungsmenü Abyss → Anpassen öffnen, Werte ändern/zurücksetzen und „Fertig“ übernehmen.
- [ ] `BlockPos` Escape-Encoding im Netzwerk (Block-Update, Entity/Position) an Y=±20.000 prüfen.
- [x] Chunk-Dateien bei Y=-5000 speichern, Neustart und Wiederladen verifizieren.
- [x] Frische Welt prüfen: Luft im Schachtzentrum, Ozean bei Radius 7.000, Felsblock unter dem Spawn.
- [x] Optionale Inseln aktivieren: 8/8 Layout-Positionen erzeugt und Insel-Biom am geloggten Zentrum bestätigt.
- [x] Vor Lazy-Generierung: voller Chunk 202.304 → Rim-Fenster 22.309 Bytes; aktueller Lazy-Testchunk materialisiert nur 128 von 1.251 Sections.
- [x] Lazy Section Marker über ProtoChunk → LevelChunk geprüft; erster Rim-Bereich und Tiefenfenster bleiben als 128 erzeugte Sections markiert.
- [ ] Aufstieg/Abstieg und Abschnittsmarker über Save/Restart im Client verifizieren.
- [ ] Client-RAM/Rendering, Server-Chunk-Gen und Lighting unter normaler View-Distance messen.
- [ ] Mixins schlagen beim Dedicated-Serverstart nicht fehl und ein Vanilla-Client kann verbinden.

## Generator / Weltgestaltung

- [ ] Rim-Spawn zuverlässig oberhalb des Terrains bestätigen.
- [ ] Layer 1 mit langen Gras-/Felsklippen, felsigen Hohlräumen und versteinerten Baumresten ausbauen.
- [ ] Layer 2 als gefährlichen großen Wald bauen; Inverted Forest mit umgekehrten Baumformen/Wasserströmen visualisieren.
- [ ] Layer 3 mit ~4.000m-Äquivalent Vertikalklippe und Höhlengängen gestalten.
- [ ] Layer 4 mit feuchtem Dschungel, Ranken, riesigen konkaven Wasserschalen und Blumenfeld.
- [ ] Layer 5 als breite dunkle Wasser-/Kristallzone mit sicherer Ido-Front-Shelf.
- [ ] Layer 6: Kristallruinen, abgelegene Iruburu-artige Siedlung, geothermale Gefahren.
- [ ] Layer 7: absichtlich unbekannt/mysteriös halten.
- [ ] Optionale Nebeninseln im Client ansehen; Anzahl, Radiusbereich und Abstände über mehrere Seeds prüfen.
- [ ] Biome-Features nicht unkontrolliert über sämtliche 1251 Sections laufen lassen.
- [ ] `surface_noise` und `cave_density` derzeit noch nicht als fertige Spielwirkung behandeln; Verwendung ist offen.

## Gameplay und UI

- [x] Eigenes Welt-Erstellungsmenü/Settings-Screen für `max_depth`, Radien, Rauheit, Strukturen/Gameplay und Nebeninseln.
- [ ] Curse beim Aufstieg in definierte Höhen-/Layer-Schwellen (configurierbar, verständlich und testbar).
- [ ] Force-Field-Hinweise und Layer-Übergangsfeedback.
- [ ] Depth Gauge mit Tiefe und Layername.
- [ ] Gefahren/Mob-Dichte je Layer; `enable_mobs` aktuell noch keine Generatorwirkung.
- [ ] Strukturen pro Layer statt globaler Vanilla-StructureSets.

## Umsetzungshinweise / Grenzen

- `max_depth` Default und Codec-/UI-Maximum sind 20.000; die Serverdimension ist Y=-20.000..2.031. Das Server-Weltlayout bleibt fest bei Oberfläche Y=1.568. Vanilla erhält Y=-2.032..2.031 (3.600 Blöcke sichtbare Tiefe) und eine nur im Vanilla-Chunkpaket erzeugte virtuelle Bedrock-Unterkante bei Y=-2.032; Mod-Clients streamen die volle Tiefe ohne diese Barriere. Die Client-Projektion darf die gespeicherte Servergeometrie nicht verschieben.
- `VerticalChunkStreaming` ist eine allgemeine Funktion in `de.funnymod.chunk`, kein Abyss-Sonderfall. Sie greift nur bei Dimensionen über 1.024 Blöcken Höhe; Vanilla-Welten bleiben unverändert.
- Das Fenster umfasst aktuell 896 Y-Blöcke (56 Sections) und wird in 64-Block-Schritten verschoben. Beim Fensterwechsel werden bereits getrackte horizontale Chunks mit maximal 20 Updates pro Tick neu gesendet.
- Der aktuelle Vanilla-Log zeigt den Registry-Fehler: Der Host sendete weiter `min_y=-20000` und `height=22032`, was Vanilla vor dem Weltbeitritt ablehnt. Der neue Server-JAR muss den Login-Query und die Registry-Projektion enthalten; danach werden Sections, 12-Bit-Heightmaps und Licht passend pro Client gesendet.
- Neue Abyss-Chunks erzeugen nur die Sections im aktiven Fenster. Abschnitte außerhalb bleiben leer, bis der vertikale Stream sie anfordert; persistent gespeicherte Section-Marker verhindern Terrain-Neugenerierung über Spieleränderungen.
- Chunks aus älteren Abyss-Builds ohne Section-Marker werden als bereits vollständig generiert behandelt, damit Spielerbauten nicht überschrieben werden.
- Nebeninseln sind standardmäßig aus. Das Preset speichert `ocean_islands.enabled`, `count`, `min_distance`, `min_radius`, `max_radius` und `spacing`; Placement hängt am Seed.
- Der „Abyss → Anpassen“-Editor im Create-World-Menü enthält Tiefen-/Inselwerte und Nebeninsel-Toggle/Slider; ein echter Client-Klicktest steht noch aus.
- FunnyMinecraftMod muss für Abyss auf dem Server installiert sein. Vanilla-Clients benötigen kein Mod; installierte FunnyMod-Clients handeln beim Login die volle 20k-Tiefe aus.
- Die bisherige Generatorgeometrie ist ein Scaffold, noch kein visuell fertiges Abyss. Das Mixin/Netzwerk muss vor Feinarbeit validiert werden.
- Frühere Teststände nutzten Oberfläche Y=15 und Meeresspiegel Y=-96; das feste Serverlayout liegt 1.553 Blöcke höher (Oberfläche Y=1.568, Meeresspiegel Y=1.457). Bereits generierte Chunks werden nicht automatisch verschoben. Eine importierte Welt muss mit der Generatorversion geöffnet werden, mit der ihre Chunks erstellt wurden; bei einem Layoutwechsel zuerst sichern und gezielt migrieren oder eine frische Welt verwenden.
- Ein wiederverwendeter lokaler Teststand mit vielen persistenten, vor einer Generatoränderung erstellten Chunks ist bei der Licht-Neuberechnung abgestürzt. Frische Welt startet; Wiederherstellung/Migration solcher alten Prototypstände ist noch nicht geprüft. Für den ersten echten Test bitte eine **neue Abyss-Welt** erzeugen.
- WorldBorder ist 64.000 breit (ca. ±32.000).
- Forschungsdetails und Tiefen: `abyss-research-made-in-abyss.md`; technische Begründung: `abyss-technical-feasibility.md`.
