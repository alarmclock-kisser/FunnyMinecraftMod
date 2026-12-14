# Abyss – Umsetzungsplan für FunnyMinecraftMod

> **Stand:** Die Abyss-Welt ist betretbar und sichtbar. Diese Datei beschreibt Zielbild (Wiki),
> aktuellen technischen Stand und die nächsten Ausbaustufen. Alle Größen/Skalierungen bleiben
> über die Welterstellungs-Optionen (`AbyssSettings`) einstellbar — der Generator liest sie
> konsequent, statt Werte hart zu codieren.

## 1. Zielbild nach Made in Abyss (Wiki)

Vorlage: Fandom-Wiki „The Abyss“. Die Abyss ist eine gewaltige Grube im Südozean von Beoluska,
Öffnungsdurchmesser ~1.000 m, über 20.000 m tief. Die Insel ist an **Aogashima** (Caldera-Insel)
angelehnt. Am Rand liegt die Stadt **Orth**. Das **Force Field** hüllt den Schacht in einen
vagen, sichtbegrenzenden Nebel; ab der 3. Schicht ist das Licht aus der Tiefe stärker als das
Oberflächenlicht.

### Die 7 Schichten (kanonische Tiefen, werden proportional auf `max_depth` skaliert)

| Schicht | Tiefe (kanonisch) | Charakter | Unsere Umsetzung (Ziel) |
|---|---|---|---|
| 1. Edge of the Abyss | 0–1.350 m | sonnig, grüne Felsgesichter mit Hohlräumen, versteinerte Bäume, Grasland mit Riesenpilzen, Höhlen in der Wand; Stadt **Orth** am Kraterrand; Nebelmeer im Schacht unter dem Rand | Grüne Felsinsel mit organischem Kraterhang, natürliche Vanilla-Villages auf der Insel (Strukturen-Option), Riesenpilze + versteinerte Bäume auf der Oberfläche, Höhlen in der Wand, Rim-Streams |
| 2. Forest of Temptation | 1.350–2.600 m | tropischer Regenwald, **riesige lilienpad-artige Pflanzen** (obere Hälfte, Deckung/Sichtschutz), Äste zeigen zur Mitte, **Amagiri**-Sprossen; tiefer der **Inverted Forest** (~1.700 m): Aufwind dreht alles um, kopfüber-Plattformen, Wasser fließt aufwärts, dunkler/kälter; **Seeker Camp** (2.540 m) im Giant Porta Tree; **Heaven's Waterfall** an der 2.600-m-Grenze; Flora: Amagiri, Eternal Fortunes, Ouba, Sainona; Fauna: Corpse-Weeper, Hammerbeak, Ottobas u. a. | Lilienpad-Riesenblätter auf Stielen über dem Schacht (zellbasiert, Fall wird vom Laub gebrochen), Riesenbäume auf Wandvorsprüngen, **umgekehrte Plattformen** (Grasunterseite, an Wurzelsträngen hängend) unter Shelf und Vorsprüngen (Inverted Forest), Seeker Camp mit Porta Tree/Zelten/Lagerfeuer, Amagiri + Eternal-Fortune-Sprenkler, Wasserfall an der Schichtgrenze, Riesenpilze. Offen: Aufwind-Spielgefühl, Nacht/Kälte-Feeling, eigene Kreaturen. **Canon-Check:** Der Wiki-Text belegt für den Inverted Forest wörtlich „upside-down platforms" (umgekehrte Plattformen, über die Delvers springen); umgekehrte Bäume gibt es im Anime in Schicht 2 nicht — die düsteren invertierten Bäume sitzen bei uns stattdessen in Schicht 5 (siehe dort) |
| 3. The Great Fault | 2.600–7.000 m | 4.000 m hohe senkrechte Klippe, großes Höhlennetz um den Hauptschacht | durchgehende Felswand mit Höhlenöffnungen (`cave_density`), Andorit/Tiefenschiefer-Palette |
| 4. Goblets of Giants | 7.000–12.000 m | feuchter Dschungel, riesige konkave Schalen („Flat-Creeper“), Eternal-Fortune-Blumenfeld bei ~9.000 m, Wasserfälle | Moos/Dschungel-Palette; **Goblet-Schalen** (konkave Moosscheiben auf Stielen, sammeln Wasser), **Eternal-Fortune-Wiese** (dichte weiße Blumenflecken auf dem Shelf), Wasserfälle an der Klippenwand |
| 5. Sea of Corpses | 12.000–13.000 m | kürzeste, aber mit Abstand breiteste Schicht: ein gewaltiges Meer, tens of times wider than Orth, teils kristallin, von schleimigem Wasser gehalten | **Schacht selbst ist in diesem Band mit Wasser geflutet** (Umsetzung erledigt); **düstere invertierte Bäume** hängen unter dem Shelf; später: kristalline Inseln im Meer |
| 6. Capital of the Unreturned | 13.000–15.500 m | kristallbedeckte Ruinenstadt („Golden City“), geothermale Ausbrüche, Eisenregen | Tiefenschiefer-Ziegel-Palette; **abgebrochene Ruinenpfeiler** (teils mit Goldblock-Krone), **Amethystkristall-Cluster** auf dem Shelf; später: zusammenhängende Ruinenstadt-Strukturen |
| 7. Final Maelstrom | 15.500–20.000 m+ | unbekannt, Gerüchte über einen Ring („Ring of the Essence“) und Gatekeeper | Obsidian/Blackstone-Palette, Grundgestein-Boden; später: Ring-Struktur als Landmarke |

Tiefster Punkt (theorisiert): 20.000 m+. Unsere Dimension: Y −20.000 bis 255 (Bauhöhe über
dem Spawn), Oberfläche bei Y=15.

## 2. Technischer Aufbau (Ist-Stand)

- **Echte vertikale Dimension**, keine Layer-Teleporter. `DimensionType`-Grenzen werden per
  Mixin erweitert (16-Bit-Y), hohe `BlockPos`-Werte nutzen ein Escape-Format.
- **WorldBorder** 64.000 Blöcke Durchmesser um den Ursprung; außerhalb der Hauptinsel
  (Radius aus `island_radius`) nur Ozean bis zur Border.
- **Clients müssen die Mod installiert haben.**
- **Chunk-Streaming** (`VerticalChunkStreaming`): Das Abyss-Fenster bleibt 896 Blöcke hoch
  (512 unter, 384 über der Kamera) und rollt in 64-Blöcke-Schritten. Bei 32 Chunks in den
  Videooptionen wird die horizontale Abyss-Sichtweite auf 40 Chunks erweitert; Server-Tracking,
  Client-Chunkcache, Render-Grid und Octree werden gemeinsam angepasst. Andere Dimensionen und
  niedrigere gewählte Sichtweiten bleiben unverändert. Multiplayer-Server dürfen weiterhin
  begrenzen. Vertikale Resends laufen durch den normalen, gedrosselten Vanilla-Chunk-Sender
  (inklusive Mod-Kontext), statt Pakete direkt auf dem Server-Tick zu serialisieren. Bereits
  verarbeitete Luft-Sections werden über kompakte Section-Ranges gemerkt und nicht pro Roll erneut
  generiert. Sehr ausführliche Per-Chunk-Logs sind standardmäßig aus. Nur Fenster-Sections werden
  gesendet/generiert; alles andere ist geteilte Luft (Client- und Server-Pool). Das Paket nutzt
  ein kompaktes Format mit Y-Header (`FVM1`), der Client dekodiert fensterbezogen.
- **Render-Grid**: Nur 57 Sections Höhe werden als Renderobjekte angelegt und schieben sich
  mit der Kamera. Wichtig: Der Vanilla-Octree wurde auf die Fenster-Unterkante umbasiert
  (sonst läge er bei Y=−20.000 und fände nie eine sichtbare Section — war der Sichtbarkeits-Bug).
  Bei maximaler Sichtweite sind das 81×81×57 ≈ 374.000 Render-Sections.
- **Lazy-Generierung**: Beim Chunk-Aufbau teilen sich alle unmaterialisierten Sections eine
  unveränderte Luft-Section. Terrain wird fensterweise materialisiert; ein persistentes
  Attachment (`abyss_generated_sections`) schützt Spieler-/Strukturänderungen. Legacy-Chunks
  ohne Marker werden nie überschrieben.

## 3. Terrain-System (Ist-Stand)

- **Inseloberfläche** `islandSurfaceY`: Makro-Noise (~1.500 Blöcke Features) + Detail (~300) +
  Ridge-Berge (~300, quadratisch geformt) über dem Meeresspiegel (Y=−96) mit welligem
  Küstenradius und Mikro-Rauigkeit. Oberflächenblock nach Höhe: Kiesstrand → Grasland mit
  Dirt-Flecken → Stein erst auf Gipfeln (Schwelle Y=85–125, abhängig von `surface_noise`).
  Die Höhenvariation wächst nur mit der Quadratwurzel des Schacht-Radius, damit große
  Einstellungen nicht an der Weltdecke in flache Plateaus klemmen. Der Spawn liegt auf echtem,
  sanft rollendem Terrain; die Sicherheitsfläche flacht es nicht ab.
  Flache Seen/Teiche in Tälern entstehen durch langsames Makro-Noise.
  **Kraterhang**: eine weiche, lokale Absenkung verbindet den natürlich verrauschten Lippenrand
  über `clamp(0,55 × base_radius, 128, 512)` Blöcke mit der vorhandenen Inselhöhe. Kein fester
  Höhenring und keine künstliche Donut-Erhebung; die Öffnungskante und der Hang teilen dieselbe
  organische Form.
  > Wichtig: `NormalNoise` skaliert Eingaben intern mit 2^firstOctave — alle Noise-Eingaben
  > im Generator sind auf echte Block-Featuregrößen kalibriert (siehe Kommentare im Code).
- **Schacht**: `openingRadiusAt(x,z,depth)` — der Grundradius wächst kontinuierlich bis höchstens
  25 % mit der konfigurierten Tiefe. Mehrskaliges Winkel-Noise verformt ihn organisch, aber
  begrenzt auf 8–18 % von `base_radius` und zusätzlich auf den freien Platz bis zur Inselküste.
  Die Grundform bleibt deshalb durchgehend begehbare Landschaft statt eines übergroßen Rohres.
- **Felswand**: durchgehendes Band an der (verbogenen) Öffnung, Dicke = `wall_thickness`
  (8–256), wellige Außenkante, mit zusammenhängenden 3D-Hohlräumen aus Ridge-/Detail-Noise ×
  `cave_density`. Die Wand
  folgt der Öffnung entlang der Höhe in kurzen Profilabschnitten. In der ersten Ebene verbreitert
  sie sich oben um dieselbe Breite wie der Kraterhang und läuft bis zum Ebenenboden auf die
  konfigurierte Wandstärke aus — so hängt kein gleich breites Rohr an der Landschaft. Der flache
  Inselkern wird an derselben Öffnung beschnitten, damit er weder in den Schacht hineinragt noch
  von der Wand abgeschnitten wird. Die Tiefenschicht
  unter der Inseloberfläche ist ebenfalls durchhöhlt → Höhlensysteme mit Mündern in der Schachtwand.
  Drei seedfeste **Rim-Streams** (schmale Wasserfälle) stürzen an der Kraterrandwand hinab.
- **Untergrund**: natürliche, deterministische Erzadern aus Kohle, Kupfer, Eisen, Gold, Lapislazuli,
  Redstone, Diamant und selten Smaragd werden in den Fels eingelagert; die Erz-Auswahl verschiebt
  sich mit der Tiefe und verwendet passende Stein-/Tiefenschiefer-Varianten. Die Erzadern und
  Hohlräume werden auch beim späteren vertikalen Materialisieren neuer Sections gesetzt.
- **Grasbänke (Schichten 1–2)**: vier Höhen je Schicht; Noise-Flecken formen begrünte
  Landzungen, die vom Felsrand in den Schacht auslaufen. Neue Optionen:
  `ledge_reach` (32–256, Standard 128), `ledge_thickness` (8–64, Standard 32) und
  `ledge_connectivity` (0–1, Standard 0,65). Der Verbindungswert mischt kleine Einzel-Patches
  zu breiteren, längeren Flächen; dieselben Profile werden für Chunk- und Höhenabfragen genutzt.
- **Layer-Shelves**: Am Boden jeder Schicht ein breiter Absatz (256 Blöcke) mit glatter
  Noise-Uferlinie (`layer_transition_width × surface_noise` als Amplitude).
- **Verbotener Wald** (Schicht 2): Riesige lilienpad-artige Blattscheiben auf Stielen spannen
  den Schacht in der oberen Schichtenhälfte (zellbasiert, mit Amagiri-Sprossen; der freie Fall
  endet im Laub). Riesenbäume auf den Wandvorsprüngen, Riesenpilze auf dem Shelf. Im tiefen
  Band werden keine künstlichen Dirt-Ringe unter den Blattkronen gesetzt; kurze tragende
  Aststränge und persistente Blätter verhindern das Verwelken. Die Lilienstiele sind begrenzt,
  statt bis fast zum Ebenenboden durchzulaufen. Im tiefen Band (Inverted Forest) hängen
  **umgekehrte Plattformen** (Wiki-Canon: „upside-down platforms",
  Wasser fließt aufwärts) hängen an Wurzelsträngen unter Shelf und Vorsprüngen.
  Seeker Camp am Giant Porta Tree (seedabhängiger Winkel auf dem Shelf) und Heaven's
  Waterfall an der Schichtgrenze.
- **Oberflächen-Landmarken** (Schicht 1): natürliche Vanilla-Villages über die Strukturen-Option
  (kein Eigenbau-Stadtring), Riesenpilze + versteinerte Bäume auf der Oberfläche, Hängemoos +
  Vogelnester an den Grasvorsprüngen. Vanilla-Strukturen werden wiederverwendet, wo sie passen
  (u. a. Ancient Cities tief unten, Ozeanmonumente im Meer, Minenschächte, Ruinenportale).
- **Nebel**: in der Abyss-Dimension wird der Distanznebel bei ca. 400 Blöcken an der Oberfläche,
  192 in den oberen Ebenen und 128 tiefer im Schacht voll sichtbar. Er verwendet die
  Dimensions-Nebelfarbe; Flüssigkeits- und Spezialnebel bleiben Vanilla.
- **Goblets & Ruinen** (Schichten 4/6): konkave Goblet-Schalen auf Stielen mit Wasserfüllung
  und dichte Eternal-Fortune-Wiesen (Schicht 4); abgebrochene Ruinenpfeiler mit Goldkronen
  und Amethystkristalle (Schicht 6).
- **Meer der Leichen** (Schicht 5): Schachtmitte ist im Band geflutet; düstere **invertierte
  Bäume** (Stamm nach unten, dunkle Krone) hängen unter dem Shelf tief unten im Dunkeln.
- **Ozean**: welliger Kiesboden (`oceanFloorY` mit Detail-Noise), Wasser bis Y=−96.
- **Nebeninseln**: optional (Welterstellung), reproduzierbare Positionen aus dem Seed,
  Anzahl/Min-Distanz/Min-/Max-Radius/Spacing aus den Optionen; gleiche Oberflächenlogik
  (Strand/Gras/Fels nach Höhe).

### Konfiguration (Welterstellungs-Optionen)

| Option | Bereich | Wirkung |
|---|---|---|
| Tiefe (`max_depth`) | 256–20.000 | skaliert alle Schichtgrenzen proportional |
| Schachtradius (`base_radius`) | 100–2.000 | Öffnungsradius an der Oberfläche (Wiki: ~500 ≙ 1.000 m Ø) |
| Inselradius (`island_radius`) | ≥ Schacht+Wand+128, ≤ 32.000 | Küstenradius; dahinter Ozean |
| Wandstärke (`wall_thickness`) | 8–256 | Felswand-Dicke |
| Übergangsbreite (`layer_transition_width`) | 5–200 | Shelf-Ufer-Rauigkeit × Surface-Noise |
| Surface Roughness (`surface_noise`) | 0–1 | Inselrelief, Krater-Verbiegung, Shelf-Welligkeit |
| Cave Density (`cave_density`) | 0–0,5 | Höhlen-Pockets in der Felswand |
| Grasbank-Ausladung (`ledge_reach`) | 32–256 | Reichweite der Landzungen in den Schacht (Standard 128) |
| Grasbank-Dicke (`ledge_thickness`) | 8–64 | Vertikale Felsstärke der Landzungen (Standard 32) |
| Verbindung (`ledge_connectivity`) | 0–1 | Von getrennten Patches bis zu langen, verbundenen Grasbänken (Standard 0,65) |
| Strukturen (`enable_structures`) | an/aus, Standard an | Vanilla-Dörfer, Strongholds, Minenschächte, Ruinenportale, Ancient Cities, Trial Chambers u. a.; volle Biom-Dekoration bleibt aus Performancegründen aus |
| Force Field / Curse | an/aus | spätere Gameplay-Systeme |
| Ozeaninseln | an/aus + Anzahl/Abstand/Radien/Spacing | Nebeninseln im Ozean |

Beispiel (aktueller Teststand Dr. A.): Tiefe 16.384, Schacht 384, Insel 1.536, Wand 48,
Transition 40, Roughness 35 %, Strukturen AN, 24 Nebeninseln (64–1.024, Abstand 512/768).

## 4. Bekannte Grenzen

- **Bereits erkundete Chunks** behalten ihr Terrain. Generator-Änderungen wirken nur in neuen
  Chunks → am besten frisch erzeugen (Standard-Testworkflow).
- **Horizontale Ferne**: Der Abyss nutzt bei 32 eingestellten Chunks bis zu 40 Chunks (≈640
  Blöcke); ein entfernter Multiplayer-Server kann diesen Radius weiterhin begrenzen. Die
  zusätzliche Sichtweite kostet Render-Sections und Chunk-Generierung.
- **Kein eigener Fog-Wand-Shader**: Minecraft-Nebel ist kugelförmig distanzbasiert; eine
  nur-vertikale Nebelwand würde die Inseloberfläche mit einnebeln. Stattdessen: großes Fenster
  (896) + schnelles Rolling, sodass ungeladene Bereiche kaum sichtbar werden.
- **Force Field / Curse** sind als Optionen vorhanden, aber gameplayseitig noch nicht aktiv
  (keine Aufstiegs-Schäden, kein Depth-Gauge-HUD o. Ä.).

## 5. Roadmap

1. **Generalisierte Höhlennetze** (Schicht 3 „Great Fault“): gangartige Hohlräume in der Wand
   + Shelf-Unterseiten, statt nur Pockets.
2. **Inverted Forest vertiefen** (Schicht 2 unten): Lilienpads + umgekehrte Plattformen
   (Canon) sind drin; die düsteren invertierten Bäume sitzen in Schicht 5 (siehe Tabelle).
   Offen: Aufwind-Springen als Spielgefühl (Physik-Hook), dunklere/kältere Stimmung,
   „Wasser fließt aufwärts“-Säulen als wiederkehrendes Motiv.
3. **Goblets of Giants** (Schicht 4): Goblet-Schalen + Eternal-Fortune-Wiesen sind drin;
   offen: größere trippige Schalen-Formen, dichtere Flora-Varietät.
4. **Sea of Corpses ausbauen** (Schicht 5): kristalline Inseln im gefluteten Band,
   Schleim-Wasser-Oberfläche.
5. **Capital of the Unreturned** (Schicht 6): Ruinenpfeiler + Amethystkristalle sind drin;
   offen: zusammenhängende Ruinenstadt-Strukturen, „Golden City“-Landmarke.
6. **Final Maelstrom** (Schicht 7): Ring-Landmarke am Boden, Gatekeeper-Platzhalter.
7. **Oberflächen-Features**: natürliche Vanilla-Villages + versteinerte Bäume sind drin
   (kein Eigenbau-Stadtring); offen: Praying Skeletons als Easter Eggs.
8. **Gameplay**: Curse of the Abyss (Aufstiegs-Strains pro Schicht), Force-Field-Nebel
   (dichteabhängig von Tiefe/Zentrumsnähe), Depth Gauge + Layer-Anzeige im HUD,
   Mob-Schwierigkeit pro Schicht.
9. **Performance**: Generator-Profiling (Fenster-Wiederverwendung), Chunk-Resend-Rate
   adaptiv nach Spieler-Geschwindigkeit.
10. **Tests**: Frisch-Welt mit Standard- und Extrem-Settings (Tiefe 20.000, Insel 32.000,
    Schacht 2.000), Save/Quit-Schleifen (RAM-Verlauf), Abstieg 0 → −20.000 im Flug,
    Multiplayer mit zweitem Client.

## 6. Verifikation

- `VerticalChunkStreamingTest`: Fenster-Lage am Kraterrand, 64er-Rolling mit Überlappung,
  Verhalten am Weltboden, Vanilla-Dimensionen unverändert.
- `AbyssLayersTest`: proportionale Skalierung der Schichtgrenzen.
- Im Spiel: neuer Abyss mit eigenen Optionen → Hügel/Berge, Strand, Seen, Ozean,
  Kraterrand; Flug nach unten: Walddecke (Schicht 2), Wasserband (Schicht 5), Grundgestein-Boden.
