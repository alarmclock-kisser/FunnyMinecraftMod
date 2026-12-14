# Abyss – OPuLi / operative Umsetzungsliste

Zuletzt aktualisiert: 2026-12-14

## Status

| Bereich | Status |
|---|---|
| Recherche & kanonische Tiefen | ✅ Dokumentiert |
| Grundgerüst / Settings / WorldType / Preset | ✅ Implementiert |
| Echte 20k Dimension-Höhe (Dedicated Server) | ✅ Smoke-Test erfolgreich |
| Volle 20k-Tiefe als Standard | ✅ Serverdimension Y=-20.000..2.031 |
| Volle Dimension auf Mod-Client | 🧪 Gleiches Y-Maß auf beiden Seiten; kompakter Paketkopf kompiliert, Live-Login offen |
| Allgemeines vertikales 16³-Section-Streaming | ✅ Paket-/Lazy-Section-Selbsttest |
| Light-Engine-NPE bei Y=-1 Escape-Marker | ✅ Marker-Kollision behoben; 49-Chunk-Smoke-Test ohne Fehler |
| Lazy Terrain-Generierung pro vertikalem Section-Fenster | ✅ 256-Chunk-Cluster / 4-GB-Heap, 120s ohne OOM |
| Client-Abschnittsspeicher bei voller Höhe / Render-Distance 32 | 🧪 896-Block-Fenster + gemeinsame leere Sections; integrierter Lauf noch ausstehend |
| Hohe Sections speichern/laden | ✅ Block bei Y=-5000 über Neustart erhalten |
| Server-/Client-Section-Window-Protokoll | 🧪 Vollständige Heightmaps/Lichtdaten plus markiertes Section-Fenster; Live-Test offen |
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
- [ ] FunnyMinecraftMod-Client verbinden; gleiche Dimensionhöhe, markierte Chunk-Sections, Heightmaps, Licht und Abstieg testen.
- [ ] Im Welterstellungsmenü Abyss → Anpassen öffnen, Werte ändern/zurücksetzen und „Fertig“ übernehmen.
- [ ] `BlockPos` Escape-Encoding im Netzwerk (Block-Update, Entity/Position) an Y=±20.000 prüfen.
- [x] Chunk-Dateien bei Y=-5000 speichern, Neustart und Wiederladen verifizieren.
- [x] Frische Welt prüfen: Luft im Schachtzentrum, Ozean bei Radius 7.000, Felsblock unter dem Spawn.
- [x] Optionale Inseln aktivieren: 8/8 Layout-Positionen erzeugt und Insel-Biom am geloggten Zentrum bestätigt.
- [x] Vor Lazy-Generierung: voller Chunk 202.304 → Rim-Fenster 22.309 Bytes; aktueller Lazy-Testchunk materialisiert nur 128 von 1.251 Sections.
- [x] Lazy Section Marker über ProtoChunk → LevelChunk geprüft; erster Rim-Bereich und Tiefenfenster bleiben als 128 erzeugte Sections markiert.
- [ ] Aufstieg/Abstieg und Abschnittsmarker über Save/Restart im Client verifizieren.
- [ ] Client-RAM/Rendering, Server-Chunk-Gen und Lighting unter normaler View-Distance messen.
- [ ] Mixins schlagen beim Dedicated-Serverstart nicht fehl und ein modded Client kann verbinden.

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

- `max_depth` Default und Codec-/UI-Maximum sind aktuell 20.000; die Dimension ist Y=-20.000..2.031. Der modded Client verwendet dieselbe Höhe. Die Oberfläche liegt bei Y=1.568; bei `max_depth` über 3.600 wird bei Y=-2.032 eine Bedrock-Grenze gesetzt. Normale horizontale View-Distance bleibt unverändert.
- `VerticalChunkStreaming` ist eine allgemeine Funktion in `de.funnymod.chunk`, kein Abyss-Sonderfall. Sie greift nur bei Dimensionen über 1.024 Blöcken Höhe; Vanilla-Welten bleiben unverändert.
- Das Fenster umfasst aktuell 896 Y-Blöcke (56 Sections) und wird in 64-Block-Schritten verschoben. Beim Fensterwechsel werden bereits getrackte horizontale Chunks mit maximal 20 Updates pro Tick neu gesendet.
- Der Server-Paket-Selbsttest hat die Byte-Reduktion bewiesen. Die frühere 4.064-Block-Clientprojektion wurde nach einem echten Decode-Fehler verworfen: Der Server sendete 52 Heightmap-Longs, der Client erwartete für 22.032 Blöcke 64. Der neue markierte Window-Pfad behält Heightmaps und Licht vollständig und muss noch praktisch im Client getestet werden.
- Neue Abyss-Chunks erzeugen nur die Sections im aktiven Fenster. Abschnitte außerhalb bleiben leer, bis der vertikale Stream sie anfordert; persistent gespeicherte Section-Marker verhindern Terrain-Neugenerierung über Spieleränderungen.
- Chunks aus älteren Abyss-Builds ohne Section-Marker werden als bereits vollständig generiert behandelt, damit Spielerbauten nicht überschrieben werden.
- Nebeninseln sind standardmäßig aus. Das Preset speichert `ocean_islands.enabled`, `count`, `min_distance`, `min_radius`, `max_radius` und `spacing`; Placement hängt am Seed.
- Der „Abyss → Anpassen“-Editor im Create-World-Menü enthält Tiefen-/Inselwerte und Nebeninsel-Toggle/Slider; ein echter Client-Klicktest steht noch aus.
- FunnyMinecraftMod muss für Abyss auf Server und Client installiert sein; unveränderte Vanilla-Clients werden vom FunnyMod-Section-Header nicht unterstützt.
- Die bisherige Generatorgeometrie ist ein Scaffold, noch kein visuell fertiges Abyss. Das Mixin/Netzwerk muss vor Feinarbeit validiert werden.
- Frühere Teststände nutzten Oberfläche Y=15 und Meeresspiegel Y=-96; das neue Layout liegt 1.553 Blöcke höher (Oberfläche Y=1.568, Meeresspiegel Y=1.457). Alte Welten werden nicht automatisch migriert; für das neue Layout eine frische Abyss-Welt erstellen.
- Ein wiederverwendeter lokaler Teststand mit vielen persistenten, vor einer Generatoränderung erstellten Chunks ist bei der Licht-Neuberechnung abgestürzt. Frische Welt startet; Wiederherstellung/Migration solcher alten Prototypstände ist noch nicht geprüft. Für den ersten echten Test bitte eine **neue Abyss-Welt** erzeugen.
- WorldBorder ist 64.000 breit (ca. ±32.000).
- Forschungsdetails und Tiefen: `abyss-research-made-in-abyss.md`; technische Begründung: `abyss-technical-feasibility.md`.
