# Abyss-Höhe 20.000 – technische Machbarkeit und Risiken

## Kurzantwort

**Ja, serverseitig mit einem unveränderten Vanilla-Client.** Der Server behält seine volle Abyss-Dimension; beim Registry-Handshake projiziert FunnyMinecraftMod den DimensionType auf die Vanilla-Y-Grenzen und sendet Chunk-, Heightmap-, Block-Entity- und Lichtdaten passend dazu. Minecraft 26.1 begrenzt DimensionTypes standardmäßig anhand der gepackten `BlockPos`-Y-Breite.

## Verifizierte Befunde im lokalen Minecraft 26.1 JAR

- `DimensionType.BITS_FOR_Y` wird aus `BlockPos.PACKED_Y_LENGTH` gelesen.
- `BlockPos` reserviert standardmäßig 12 Bits für Y; daraus resultiert `DimensionType.Y_SIZE = 4064`.
- `DimensionType` validiert `min_y`, `height` und `logical_height` gegen diese Bounds und verlangt Höhe/minY in Vielfachen von 16.
- `BlockPos` packt Koordinaten in ein `long`. Die bestehende Verteilung ist 26 Bits X, 12 Bits Y und 26 Bits Z.
- X/Z ±32.000 bleiben die gewünschte Weltgrenze; daher wäre ein naives Umverteilen der Bits (mehr Y, weniger X/Z) nicht die beste Lösung.

## Implementierter PoC-Ansatz

1. `AbyssDimensionHeightMixin` setzt vor dem Erstellen der DimensionType-Codec-Grenzen deren Bit-/Höhenwerte auf eine 16-Bit-Y-Kapazität. Damit liegt die zulässige symmetrische DimensionType-Range bei etwa ±32k. Der Server verwendet Y=-20.000..2.031 (Höhe 22.032); das stabile Server-Weltlayout hat Oberfläche und Meeresspiegel bei Y=1.568 bzw. 1.457.
2. `ExtendedBlockPosMixin` lässt gewöhnliche BlockPos-Werte im normalen Y-Bereich byte-identisch. Für Y außerhalb davon wird der sonst ungültige 12-Bit-Wert `0x7ff` als Escape-Marker genutzt; drei signierte 17-Bit-Koordinaten passen in die übrigen 52 Bits. Der unterstützte Escape-Koordinatenbereich ist [-65.536, 65.535].
3. Die Abyss-WorldBorder begrenzt X/Z auf 64.000 Durchmesser (±32.000), also innerhalb des Escape-Bereichs.
4. Der Server hält Y=-20.000..2.031 (Höhe 22.032). Für Vanilla wird der DimensionType zu Y=-2.032..2.031 (Höhe 4.064) projiziert. Die Serveroberfläche bleibt bei Y=1.568, sodass Vanilla 3.600 Blöcke Schacht sieht; tiefere Serverbereiche werden für Vanilla abgeschnitten und nur in dessen Chunkpaketen liegt eine virtuelle Bedrock-Unterkante. Serverwelt und Mod-Client behalten die volle Tiefe; die Client-Projektion verändert nicht die Generator-Koordinaten.

## Runtime-Ergebnisse (lokaler Dedicated-Server)

- Ein isolierter Fabric-Server startete mit `level-type=funnymod:abyss`; Log bestätigte den Abyss-Generator, die 20.016-Blöcke-Dimension und die 64.000er WorldBorder.
- In einer **frischen** Welt bestätigten RCON-Prüfungen: Block unter dem Spawn bei `(580,15,0)` ist Fels, `(0,14,0)` ist Luft im Krater, und `(7000,-96,0)` ist Ozeanwasser.
- Ein Server-Test des früheren Layouts startete die volle Abyss-Dimension `Y=-20000..15` erfolgreich mit normaler View-Distance.
- Vor Lazy-Generierung baute der Paket-Selbsttest ein echtes Chunk-Paket mit Filter: vollständige Daten 202.304 Bytes, Rim-Fenster 22.309 Bytes (11%) bei 1.251 Section-Slots. Das bestätigte die Filter-Mixin-Injektion und korrekte Protokolllänge.
- Mit Lazy-Generierung bestätigt der aktuelle Selbsttest, dass im Rim- plus Tiefenfenster nur 128 von 1.251 Sections materialisiert sind; Paketgröße 22.949 Bytes komplett vs. 22.309 Bytes mit aktuellem Fenster.
- Die vom Nutzer gelieferte Client-Crash-Datei (19:37) zeigt einen Light-Engine-NPE in `LayerLightSectionStorage.getStoredLevel` während `Preparing spawn area`, noch vor dem Join (`Player Count: 0`). Das Log dazu meldete `max_depth=18400` und Render Distance 32/32.
- Ursache in der damaligen JAR: Der Escape-Marker für gepackte `BlockPos`-Werte kollidierte mit vanilla Y=-1 (`0xFFF`). Der Marker ist auf `0x7FF` korrigiert und ein Regressionstest stellt sicher, dass Y=-1 nicht als Escape interpretiert wird.
- Nach dieser Korrektur startete ein frischer 20k Dedicated-Server und generierte 49 zusammenhängende Abyss-Chunks 120 Sekunden lang ohne den gemeldeten Light-Engine-Fehler.
- Der neue Serverlog vom 20:02 zeigte anschließend `OutOfMemoryError` in `AbyssChunkGenerator.fillBand` bei 4-GB-Heap und Render Distance 32. Terrain-/Biome-Generierung wurde daraufhin lazy pro vertikalem Section-Fenster umgestellt.
- Nach der Lazy-Generation-Änderung startete der 20k-Server und verarbeitete 256 zusammenhängende Chunks (4-GB-Heap, 120 Sekunden) ohne OOM. Attachment-Test zeigte 128 bereits erzeugte Sections nach Rim- und Tiefenfenster.
- Der integrierte Clientlog vom 23:03 zeigt keinen neuen Crash-Report: Die Welt erreicht 72 % Spawn-Fortschritt und loggt den Spieler ein; direkt danach steigt die View-Distance von 10 auf 32 und der Server meldet wiederholt Tick-Verzug. Für den eigentlichen Freeze wurde der Prozess offenbar beendet, bevor ein Crash-Report geschrieben wurde.
- Als Reaktion wurde das vertikale Fenster von 1.024 auf 256 Blöcke verkleinert (weiterhin volle 20.000 Blöcke Tiefe und unveränderte horizontale View-Distance). Der Schritt beträgt 128 Blöcke; nicht sichtbare und leere Client-Sections werden gemeinsam genutzt, mit Copy-on-Write vor Block-/Biome-Updates.
- Ein frischer Dedicated-Server mit 4-GB-Heap lief mit 256 forceloaded Chunks bei konfigurierter View-Distance 32 für 45 Sekunden ohne OOM. Beim Laden gab es zunächst ca. 15,7 Sekunden Tick-Verzug; das ist ein Teiltest, kein Beweis für einen stabilen integrierten Client bei 32 Render-Distance.
- Mit aktivierter Testoption wurden in einer frischen Welt 8/8 Nebeninseln reproduzierbar platziert (Beispiel-Radien 180–422); die Biome-Abfrage am geloggten Inselzentrum ergab das Insel-Biom statt Deep Ocean.
- Die Welt-Erstellungs-UI und der neue Client-Mixin kompilieren; ein visueller Create-World-Klicktest auf einem gestarteten Client steht noch aus.
- `AbyssDimensionHeightMixin` loggte die aktive Codec-Range `-32752..32751`.
- Über RCON wurde ein Block bei `Y=-5000` gesetzt. Beim Speichern war in der `.mca`-Chunk-NBT der Section-Eintrag als `TAG_Int Y=-313` vorhanden (nicht als überlaufender Byte).
- Nach sauberem Server-Neustart wurden 25 persistent chunks geladen; ein `/execute if block 0 -5000 0 minecraft:stone ...` bestätigte, dass der hohe Block erhalten blieb.
- Dieser Test beweist die **Dedicated-Server-Seite** inklusive Dimension, Section-NBT-Schreiben und Wiederladen. Er beweist noch nicht den Client-Handshake oder das Netzwerk-Rendering.
- Ein älterer isolierter Prototyp-Teststand mit 75 persistenten Chunks aus vorigen Generatorläufen crashte bei der Licht-Neuberechnung mit `LayerLightSectionStorage`-NPE. Die frische Welt startet und besteht die Insel-/Ozean-Checks. Migration alter Teststände ist offen; zunächst neue Abyss-Welten verwenden.

## Was noch nicht bewiesen ist

- Ein Vanilla-Login und längerer Lauf mit dem Registry-/Chunk-Projektionspfad steht noch aus. Das lokale Vanilla-Log vom 14.12.2026 zeigt, dass der damals installierte Server-JAR weiterhin `min_y=-20000`, `height=22032` sendete; Vanilla verwirft den DimensionType bereits während des Registry-Handshakes. Ein separater Fehler im integrierten Mod-Client zeigte 52 statt 64 Heightmap-Longs, weil dort die Registry-Projektion nicht aktiv war. Die feste 4.064-Block-Projektion bleibt für echte Vanilla-Verbindungen erforderlich.
- Alle Pfade, die gepackte BlockPos-Werte über Netzwerkpakete übertragen, insbesondere Block-Updates und Entity-Positionen. Vanilla-Spieler bleiben innerhalb des normalen Y-Bereichs; die tieferen Serverdaten werden nicht an sie übertragen.
- Lighting, längere Laufzeit und Netzwerk-/Speicherbedarf bei breiter Erkundung mit 1.377 serverseitigen Chunk-Sections. Die Chunk-Arrays teilen unmaterialisierte Luft-Sections bereits beim Aufbau; Terrain/Biome bleiben bis zum aktiven Höhenfenster lazy.

## Kompatibilität

- **Vanilla-Client vorgesehen:** FunnyMinecraftMod muss auf dem Server installiert sein; der Client benötigt kein Mod. Ein Login-Query unterscheidet Vanilla- von FunnyMod-Clients. Vanilla erhält DimensionType und Chunk-Nutzdaten für Y=-2.032..2.031 samt virtueller Unterkante; Mod-Clients verwenden die volle Dimension ohne diese Barriere.
- Die volle Dimension und bis zu 20.000 Blöcke Terrain-Tiefe bleiben serverseitig erhalten. Hohe Abyss-Positionen im Save benötigen zum Lesen weiterhin die Mod.
- Kein Promise für Mods, die selbst außerhalb der Vanilla-Grenzen gepackte BlockPos-Werte verwenden; Extended-Positionen außerhalb ±65.535 lösen bewusst eine klare Exception aus, statt still zu korruptieren.

## Performance-Warnung

22.032 Blöcke bedeuten **1.377 serverseitige Chunk-Sections pro vertikalem Chunk**. Vanilla erhält die 254 Sections der kompatiblen 4.064-Block-Sichtwelt ohne FunnyMod-Header; Mod-Clients verwenden das markierte Sliding-Window-Protokoll und können bis in die volle 20k-Tiefe streamen. Terrain bleibt serverseitig lazy pro Höhenfenster. Horizontale View-Distance bleibt unverändert.

Der Paketfilter und die Lazy-Generation sind serverseitig geprüft; der korrigierte Registry-Handshake, Vanilla-Login, Rendering und das Nachladen beim Fallen müssen noch praktisch getestet werden. Bereits bestehende Abyss-Welten werden nicht automatisch vertikal verschoben. Das Serverlayout bleibt daher auf Y=1.568 fixiert; für ältere Welten mit einer anderen Oberflächenhöhe muss zuerst der passende Generatorstand festgestellt und ein Backup erstellt werden.
