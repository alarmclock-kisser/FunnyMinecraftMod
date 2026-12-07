# FunnyMinecraftMod – Features und Rezepte

Diese Übersicht beschreibt, **was im Mod-Projekt implementiert ist**. Bei neuen Features, Rezepten oder Änderungen an bestehenden Spielregeln soll sie mit aktualisiert werden. Die Minecraft-IDs sind in Klammern angegeben.

## Übersicht aller Features

| Feature | Kurzbeschreibung |
|---|---|
| [LAN mit Vanilla-Gästen](#minecraft-und-lan) | Beitreten ohne Modpaket; eigene Texturen über das Ressourcenpaket. |
| [SkyBlock-Welttyp](#skyblock-und-startinsel) | Fliegende Biominseln, Startinsel, Mineninseln und Strukturinseln. |
| [Skylands-Welttyp](#skylands) | Große, zusammenhängende Himmelslandschaften mit Klippen, Überhängen und 1024 Blöcken Bauhöhe. |
| [Banane](#nahrung) | Essbare Frucht, unter anderem aus Dschungelblättern. |
| [Bananen-Keks](#nahrung) | Craftbarer, essbarer Keks mit eigener Textur. |
| [Regen sammeln](#wasser-lava-und-erze) | Normale Fässer und Komposter sammeln Wasser. |
| [Ewige Lavaquelle](#wasser-lava-und-erze) | Lavaquellen können sich in SkyBlock und Skylands erneuern. |
| [Cobblestone-Erzgenerator](#wasser-lava-und-erze) | Bei Wasser-Lava-Kontakt kann statt Bruchstein Erz entstehen. |
| [Große Bäume und goldene Setzlinge](#bäume-und-kletterseil) | 2×2- und 3×3-Bäume sowie sehr hohe goldene Eichen und Birken. |
| [Kletterseil](#bäume-und-kletterseil) | Seitlich befestigen, frei nach unten verlängern und daran klettern. |
| [Greifhakenkanone](#greifhakenkanone) | Haken auf Blöcke schießen und sich daran heranziehen lassen. |
| [Teleporterstein und Karte](#teleporter-und-hearthstone) | Zielsteine setzen, benennen und über die Karte anreisen. |
| [Hearthstone](#teleporter-und-hearthstone) | Zum nächsten Teleporter oder ersatzweise zum Wiederbelebungspunkt reisen. |
| [Ewiger und Erleuchtender Hearthstone](#teleporter-und-hearthstone) | Schnellere Aufwertungen mit Schutz beim Tod. |
| [Worker (V1)](#worker-v1) | Per Redstone Blöcke abbauen oder reife Pflanzen ernten. |
| [Crafter (V1)](#crafter-v1) | Stellt ein Referenz-Item aus einem frei angeordneten Materialvorrat her. |
| [Placer (V1)](#placer-v1) | Blöcke setzen und zusammenhängende Reihen bis 256 Blöcke schieben. |
| [Itemrohr](#itemrohr) | Items bidirektional zwischen Trichtern, Rohren und Behältern transportieren. |
| [Selektives Itemrohr](#selektives-itemrohr) | Filtert einen Itemtyp aus einem Rohr-Bus und behält ein Muster zurück. |
| [Sicherere Block-Drops](#weitere-verbesserungen) | Drops in Lava- oder Feuernähe wählen möglichst sichere Flugwinkel. |
| [Abbauanzeigen-Fix](#weitere-verbesserungen) | Alte Abbaurisse beim Weltwechsel oder Blockersatz bereinigen. |

## Details

## Minecraft und LAN

- **Version:** Minecraft Java Edition **26.1**, Fabric Loader **0.20.1**, Fabric API **0.145.1+26.1** und Polymer. Java **25 oder neuer**.
- Der Host startet Minecraft mit Fabric und der Mod. Die Weltgenerierung, Maschinen und Spielregeln laufen auf dem Host.
- Ein Gast kann mit **Vanilla Java 26.1 ohne Fabric und ohne Modpaket** beitreten. Beim Beitritt muss er das vom Host angebotene **Ressourcenpaket** annehmen, damit die eigenen Texturen und Modelle angezeigt werden.
- Der Host öffnet seine Welt über **„Im LAN öffnen“**. Für die automatische LAN-Erkennung sendet die Mod die Ankündigung zusätzlich über geeignete lokale Netzwerkschnittstellen. Falls die Welt nicht erscheint, geht auch **Direktverbindung** mit `lokale-IP:LAN-Port`.
- Für den Host kommen Mod-JAR, Fabric API und Polymer in den Minecraft-`mods`-Ordner. Der Gast muss sie nicht installieren.

## SkyBlock und Startinsel

**Welttyp:** `funnymod:skyblock`. Beim Erstellen einer neuen Welt **SkyBlock** auswählen.

- Die Oberwelt besteht aus schwebenden Inseln mit Luft dazwischen. Die Inseln unterscheiden sich in Größe, Form und Höhe und verwenden bestehende Minecraft-Biome mit dazu passenden Oberflächen.
- Die Startinsel ist eine flache **Ebene** mit Gras und einem kleinen Eichenbaum. Um sie herum liegt ein Ebenen-Biompuffer, damit Deep-Dark-Sculk nicht von benachbarter Dekoration auf den Spawn wächst.
- Die Starttruhe enthält **Wasser- und Lavaeimer**, 4 Eichensetzlinge, 4 Knochenmehl, 2 Weizensamen, Brot, 2 Bananen und einen Bananen-Keks.
- Seltene größere und tiefere **Mineninseln** enthalten viel Stein und Tiefenschiefer sowie verschiedene Erze.
- Für ausgewählte Vanilla-Strukturen werden große Inseln an Strukturpositionen vorgesehen, darunter **Dörfer, Strongholds, Außenposten, Tempel, Iglus, Sumpfhütten, Ruinen und Portale**. Ihre tatsächliche Entstehung hängt von den Vanilla-Strukturregeln ab.
- Neue Weltgenerierung wirkt auf **neu erzeugte Chunks**. Bereits erzeugte Inseln oder von Spielern gebaute Blöcke werden durch ein Generator-Update nicht automatisch neu aufgebaut.

## Skylands

**Welttyp:** `funnymod:skylands`. Beim Erstellen einer neuen Welt **Skylands** auswählen. SkyBlock bleibt unverändert und kann weiterhin separat gewählt werden.

- Die Oberwelt besteht aus welligen Himmelslandschaften und weiteren Landmassen auf mehreren Höhen. Größe, Dichte und Verbindung lassen sich anpassen; zwischen ihnen bleibt ein tiefer Luftabgrund mit Absturzgefahr.
- Die Landmassen haben Klippen und zerklüftete Ober- und Unterseiten. Ihre Säulen werden zusammenhängend gefüllt, um vereinzelte Schwebeblöcke an Spitzen zu vermeiden.
- Beim Erstellen der Welt unter **Welt → Welttyp: Skylands → Anpassen** stehen Regler für Landmassengröße, Landfläche, Verbindung, Dicke, Höhenamplitude, Höhenbänder, Überhänge, Ebenenanzahl, Ebenenabstand und Ebenenvariation bereit. Höhlen und Struktur-Plateaus sind separat schaltbar. **Zurücksetzen** stellt die Standardwerte wieder her; **Fertig** übernimmt die Auswahl für die neue Welt.
- Die Vorgabe verwendet drei Ebenen im Abstand von 96 Blöcken. Für kleinere und stärker getrennte Landmassen Größe, Landfläche und Verbindung verringern; für gleichmäßigere Höhen innerhalb einer Landmasse die Höhenbänder erhöhen und die Höhenamplitude senken.
- Die Welt ist **1024 Blöcke hoch** (von Y = -64 bis Y = 959). Damit stehen deutlich mehr vertikale Flächen zum Bauen zur Verfügung als in der normalen Oberwelt mit 384 Blöcken. Die maximale Bauhöhe liegt bei **Y = 959**.
- Die Biome stammen aus der normalen Vanilla-Biomverteilung. **Ozean- und Flussbiome werden auf passende Landbiome abgebildet**, damit die Oberfläche natürlich und abwechslungsreich bleibt. Wälder, Ebenen, Wüsten, Savannen, Berge, Schnee- und Dschungelbiome kommen nebeneinander vor.
- Die **Startinsel** ist ein flaches Plateau mit Eichenbaum und einer Starttruhe. Der Inhalt entspricht der SkyBlock-Starttruhe: Wasser- und Lavaeimer, 4 Eichensetzlinge, 4 Knochenmehl, 2 Weizensamen, Brot, 2 Bananen und ein Bananen-Keks.
- Bei aktivierten Struktur-Plateaus werden flache Flächen für Strukturen eingebettet. Vorgesehen sind unter anderem **3 Dörfer, 2 Strongholds, 2 Außenposten, 2 Ruinenportale, ein Waldanwesen, Wüstentempel, Dschungeltempel, Sumpfhütten, Iglus und Trail-Ruinen**. Strongholds liegen in massivem Fels unter ihrer Plateaufläche. Ohne Plateaus gelten die normalen Platzierungsregeln für die unterstützten Strukturarten; ihre Entstehung ist nicht garantiert.
- Wie in SkyBlock wird beim ersten Laden die Spielregel für **Lavaquellenbildung** aktiviert.
- Die Einstellungen werden in der Welt gespeichert und gelten für neu erzeugte Chunks. Bereits erzeugte Landschaften oder Bauten werden nicht automatisch verändert; an Grenzen zu älteren Chunks können Übergänge entstehen.

## Nahrung

### Banane (`funnymod:banana`)

- Essbar: **2 Hungerpunkte**, Sättigungsmodifikator **0,2**. Stapelgröße: 64.
- Beim Abbau von **Dschungelblättern durch einen Spieler** besteht eine Chance von **12,5 %** auf eine zusätzliche Banane. Zwei Bananen liegen in der SkyBlock-Starttruhe.

### Bananen-Keks (`funnymod:banana_cookie`)

- Essbar: **5 Hungerpunkte**, Sättigungsmodifikator **0,3**. Stapelgröße: 64.
- **Rezept:** 1 Banane + 1 normaler Minecraft-Keks, beliebig im Handwerksfeld angeordnet → **1 Bananen-Keks**.
- Eine eigene Textur und deutsche sowie englische Namen sind im Ressourcenpaket enthalten.

## Wasser, Lava und Erze

### Regen in Fass und Komposter sammeln

Es gibt **kein separates Regenfass-Item**: Die normalen Minecraft-Blöcke dienen als Sammler.

1. Einen **leeren Komposter** oder ein **leeres Holzfass mit der Öffnung nach oben** unter freien Himmel stellen.
2. Bei Regen in einem Biom, in dem es regnet, füllt sich der Behälter in drei Stufen. Die erste Stufe erscheint nach höchstens etwa **3,2 Sekunden**, alle drei benötigen bei durchgehendem Regen und normalem Servertempo höchstens ungefähr **zwei Minuten**, während der Chunk aktiv ist.
3. Im Komposter zeigt eine **blaue Fläche** den Wasserstand; beim Fass wird der Stand per Klick angezeigt.
4. Mit einem **leeren Eimer** rechtsklicken: Bei **3/3** erhält man einen Wassereimer. Kurz loslassen, damit die Verwendung nicht direkt wiederholt wird. Eine kurze Eimer-Abklingzeit schützt vor versehentlichem sofortigem Ausgießen.

Ein Fass mit Inventarinhalt und ein Komposter mit Kompost sammeln kein Regenwasser. Mit einem **Wassereimer** und normalem Rechtsklick lässt sich ein vollständig leerer Komposter direkt auf **3/3** füllen. Ist bereits Wasser oder Kompost darin, bleiben Eimer und Komposter unverändert. **Shift + Rechtsklick** mit dem Wassereimer lässt das normale Ausgießen auf den Komposter zu.

### Ewige Lavaquelle

In einer SkyBlock- oder Skylands-Welt wird beim ersten Laden durch die Mod die Minecraft-Spielregel für die Lavaquellenbildung aktiviert. Sie kann anschließend über die Minecraft-Spielregel geändert werden.

- Ein **2×2-Becken** mit festem Boden und Rand bauen.
- Zwei Lavaquellen **diagonal gegenüberliegend** einsetzen und warten, bis neue Quellen entstanden sind.
- Eine Quelle abschöpfen und warten, bis sie sich neu bildet, bevor der nächste Eimer entnommen wird.

### Cobblestone-Erzgenerator

Wenn fließende Lava durch Kontakt mit Wasser zu **Bruchstein** erstarrt, kann **der neu entstandene Block selbst** stattdessen ein Erz werden. Es ist kein zusätzlicher Drop beim Abbauen und es gibt keine Chatmeldung.

| Entstehender Block | Wahrscheinlichkeit |
|---|---:|
| Kohleerz | 10 % |
| Eisenerz | 5 % |
| Kupfererz | 2 % |
| Golderz | 1 % |
| Diamanterz | 0,1 % |
| Lapislazulierz | 0,5 % |
| Redstone-Erz | 0,5 % |
| Bruchstein | 80,9 % |

Der Generator ist standardmäßig aktiv. In der Host-Datei `config/funnymod-skyblock.json` kann er über `"oreGeneratorEnabled": false` abgeschaltet werden; Minecraft anschließend neu starten. Beim Abbau von Bruchstein durch den Worker am Wasser-Lava-Generator wird ein frühzeitig geplanter Lavafluss bis zum normalen Lava-Fließintervall verzögert. Erze und Handabbau behalten ihr übliches Verhalten.

## Bäume und Kletterseil

### 2×2-Bäume

Vier gleiche Setzlinge im **2×2-Quadrat** können zu einem großen Baum wachsen. Die Mod ergänzt große Varianten für **Eiche, Birke, Akazie, Kirsche und Mangrove**; auch Azaleen können so wachsen. Die vorhandenen Minecraft-Riesenbäume, z. B. aus Fichten- und Tropenbaumsetzlingen, bleiben erhalten. Es muss ausreichend Platz über und um die Setzlinge vorhanden sein. Knochenmehl kann das Wachstum auslösen.

### Goldene Eichen- und Birkensetzlinge

Einen **Eichen- oder Birkensetzling** in die Mitte der Werkbank legen und je einen **Goldbarren oben, unten, links und rechts** darum platzieren. Das ergibt einen goldenen Setzling der jeweiligen Art (`funnymod:golden_oak_sapling` bzw. `funnymod:golden_birch_sapling`).

- Ein einzelner goldener Setzling wächst bei freiem Platz zu einer Eiche bzw. Birke mit **32–64 Blöcken Stammhöhe**. Vier gleiche goldene Setzlinge im **2×2-Quadrat** ergeben einen **2×2-Stamm mit 48–96 Blöcken**. Neun im **3×3-Quadrat** ergeben einen 3×3-Stamm mit **82–144 Blöcken**.
- Die Höhe wird beim Wachstum zufällig gewählt. Reichen Bauhöhe oder freier Platz nicht aus, wird der Baum niedriger; bei weniger als vier freien Stammblöcken bleiben die Setzlinge stehen. **Vorhandene Blöcke und Flüssigkeiten werden nicht entfernt:** Äste und Blätter entstehen nur auf freien Luftblöcken. Die bisherigen Setzlinge können auch mit Knochenmehl zum Wachstum angeregt werden.
- Goldene Eichen und Birken bekommen bei allen drei Stammgrößen zusätzlich zur Krone unregelmäßig verteilte kleine Äste mit Blattbüscheln entlang des Stammes. Ist dort kein Platz, wird der betroffene Ast oder Teil des Laubs ausgelassen.
- Die Bäume bestehen aus gewöhnlichem Eichen- bzw. Birkenholz und entsprechenden Blättern. Aus ihren Blättern fallen gegebenenfalls normale Setzlinge; goldene Setzlinge werden hergestellt. Ein ungepflanzter bzw. wieder abgebauter goldener Setzling bleibt als Gegenstand erhalten.

### 3×3-Bäume aus normalen Setzlingen

Neun gleiche Setzlinge als vollständiges **3×3-Quadrat** pflanzen. Daraus kann ein Baum mit 3×3 dickem Stamm wachsen. Sein zufälliger Höhenbereich liegt ungefähr **75 % über dem der entsprechenden 2×2-Variante** (auf ganze Blöcke gerundet). Über dem Stamm erhalten 3×3-Bäume eine zusätzliche Blattspitze, soweit dort Platz innerhalb der Weltgrenze ist; das gilt auch für goldene 3×3-Bäume. Unterstützt werden die Vanilla-Setzlinge von Eiche, Birke, Fichte, Tropenbaum, Akazie, Kirsche, Schwarzeiche und Fahleiche sowie Mangroven-Propagule und beide Azaleenarten. Die Platzprüfung und der Schutz vorhandener Blöcke entsprechen den goldenen Bäumen. Andere Mod-Setzlinge werden dadurch nicht automatisch unterstützt.

### Kletterseil (`funnymod:climbing_rope`)

**Rezept:** In einer senkrechten Spalte **Stock – Faden – Stock** → **3 Seilstücke**.

- Das erste Stück mit Rechtsklick **seitlich an einem festen Block** befestigen.
- Mit einem weiteren Seilstück auf das bestehende Seil rechtsklicken: Es wird **am unteren Ende** verlängert, sofern dort Luft und Platz innerhalb der Weltgrenze sind. Sonst wird nichts verbraucht.
- Das Seil kann frei nach unten hängen und wie eine Leiter zum Klettern verwendet werden. Entfernt man seine Halterung, fallen nicht mehr gestützte Teile ab.

## Greifhakenkanone

**ID:** `funnymod:grappling_hook`. **Rezept:** 2 Eisenbarren, 3 Kupferbarren und 3 Fäden in der Werkbank:

| Eisenbarren | Faden | Faden |
|---|---|---|
| Eisenbarren | Kupferbarren | Faden |
| Kupferbarren | Kupferbarren | leer |

- **Rechtsklick halten** lädt den Schuss; eine Anzeige zeigt den Ladestand. Nach **einer Sekunde** ist er voll geladen. Beim **Loslassen** fliegt der Haken los; kürzeres Laden ergibt einen schwächeren Schuss.
- Voll geladen erreicht der Haken bei **45° auf ebenem Gelände ungefähr 128 Blöcke**. Von hohen Bäumen oder anderem höherem Gelände kann er bei passendem Winkel auch **über 200 Blöcke** weit fliegen; die Seillänge ist auf **384 Blöcke** begrenzt. Hindernisse und nicht geladene Chunks können die Reichweite verkürzen. Der Haken verankert sich an Blöcken, nicht an Kreaturen oder Flüssigkeiten.
- Die Kanone kann auch in der **Nebenhand** getragen und genauso geladen, abgefeuert und ausgelöst werden. Ein Gegenstand in der Haupthand oder ein angeklickter Block kann nach den üblichen Minecraft-Regeln den Rechtsklick zuerst verbrauchen.
- Nach einem Treffer wartet der Haken: Ein **zweiter Rechtsklick** startet das Heranziehen. Am Ziel löst sich das Seil automatisch. Mit **Linksklick** lässt es sich auch während des Flugs, beim Warten oder während des Ziehens jederzeit lösen. Beim Ablegen, bei einem blockierten Seil oder wenn der Anker verschwindet, löst es sich ebenfalls. Das Werkzeug wird nicht verbraucht.
- Während des Ziehens wird die Fallstrecke zurückgesetzt; **nach dem Lösen ist Fallschaden wieder möglich**. In der Nähe von Abgründen aufpassen!
- Itemmodell und Seilpartikel funktionieren auch für Vanilla-LAN-Gäste, die das Ressourcenpaket annehmen. Das Seil besteht aus Partikeln; bei niedrigen Partikeleinstellungen kann es schlechter sichtbar sein.

## Teleporter und Hearthstone

### Teleporterstein (`funnymod:teleporter`)

**Rezept:**

| Bruchstein | Eisenblock | Bruchstein |
|---|---|---|
| Eisenblock | **Goldblock** | Eisenblock |
| Bruchstein | Eisenblock | Bruchstein |

Auf einen gesetzten Teleporter stellen, um die **Teleporterkarte** zu öffnen. Ein Goldmarker ist ein Ziel; ein Randpfeil zeigt einen Zielstein außerhalb des sichtbaren Ausschnitts. Der erste Klick auf einen Pfeil verschiebt nur den Ausschnitt, der anschließende Klick auf das Ziel startet die Reise. Über einem Ziel muss Platz zur sicheren Ankunft sein.

- **Zoom:** 11 Stufen. Auf dem Fabric-Host funktioniert das Mausrad; mit Vanilla sind die **`+`-/`−`-Tasten** anklickbar.
- Die Karte zeigt Minecraft-Oberflächenfarben aus geladenen und gespeicherten Gebieten um die Steine. Nicht erfasstes Gelände bleibt grau. Eine Dimensions-Schaltfläche erscheint, wenn in mehreren Dimensionen Teleporter vorhanden sind.
- **Benennen:** Auf dem aktuellen Stein stehen und **„Benennen“** wählen. Ohne eigenen Namen werden seine **X-, Y- und Z-Koordinaten** angezeigt. Ein leeres Namensfeld stellt den Koordinatennamen wieder her. Namen gelten für alle Spieler der Welt.

### Hearthstone (`funnymod:hearthstone`)

**Rezept:** 1 **Diamant** in der Mitte, je 1 **Lapislazuli** oben, unten, links und rechts; Ecken leer → **1 Hearthstone**.

Rechtsklick **vier Sekunden halten und stillstehen**. Ein Ladebalken zeigt den Fortschritt; danach reist der Spieler zum **nächstgelegenen Teleporterstein in derselben Dimension**. Gibt es dort keinen gültigen Teleporter, reist er ersatzweise zum persönlichen Wiederbelebungspunkt, etwa zum **Bett** oder geladenen **Wiederbelebungsanker**, bei Bedarf auch dimensionsübergreifend. Eine Ankerladung wird nicht verbraucht. Ist kein persönlicher Punkt verfügbar, wird der Weltspawn verwendet. Ein unsicherer Zielplatz verhindert die Reise. Bewegung, frühes Loslassen, Tod oder ein Dimensionswechsel brechen den Vorgang ab. Der Stein wird **nicht verbraucht**, kann aber wie andere Gegenstände verloren oder abgelegt werden.

### Ewiger Hearthstone (`funnymod:eternal_hearthstone`)

**Rezept:** 1 Hearthstone in der Mitte, auf allen acht umliegenden Feldern je 1 **Goldbarren** → **1 Ewiger Hearthstone**.

Er funktioniert wie der normale Hearthstone, wirkt aber in **55 Spielticks (2,75 Sekunden)** und hat einen goldenen Rand. Befindet er sich beim Tod in der **Nebenhand/Offhand**, wird er nach dem Respawn wiederhergestellt. Liegt er beim Tod in einem anderen Inventarplatz, gelten für ihn die normalen Drop-Regeln.

### Erleuchtender Hearthstone (`funnymod:radiant_hearthstone`)

**Rezept:** 1 Ewiger Hearthstone in der Mitte, je 1 **Diamant** oben, unten, links und rechts; Ecken leer → **1 Erleuchtender Hearthstone**.

Er wirkt in **36 Spielticks (1,8 Sekunden)** und hat einen goldenen Rand, eine animierte blau leuchtende Textur und den Minecraft-Glitzereffekt. Er wird beim Tod wiederhergestellt, wenn er **direkt im Spielerinventar, in der Nebenhand oder am Mauszeiger** gehalten wird. In Kisten oder anderen enthaltenen Gegenständen bleibt er nicht automatisch geschützt.

Beide Aufwertungen funktionieren ansonsten wie der normale Hearthstone: Sie werden beim Wirken nicht verbraucht, benötigen Stillstand und nutzen denselben Wiederbelebungspunkt als Ersatz, wenn in der aktuellen Dimension kein gültiger Teleporter existiert. Der Todesschutz respektiert die Minecraft-Regel `keepInventory`; wenn beim Wiederherstellen das Inventar voll ist, bleibt der geschützte Stein vorgemerkt, bis Platz vorhanden ist. Die Zeitangaben gelten bei normalem Servertempo.

## Worker (V1)

**ID:** `funnymod:auto_miner`. **Rezept:** Redstone-Staub in die Mitte; eine **Steinspitzhacke, Steinschaufel, Steinaxt und Steinhacke** auf die vier Seitenfelder. Die Reihenfolge der vier verschiedenen Werkzeuge ist egal, die Ecken bleiben leer.

- Per **Dauer-Redstonesignal**, z. B. Hebel, starten und stoppen – keine Clock nötig. Die markierte Front bearbeitet **einen Block direkt davor**.
- Das Inventar hat **5 obere Ausrüstungs-/Saatgutplätze** und **16 Ausgabefächer**. Die Reihenfolge der Ausrüstung ist **von links nach rechts**. Ausgabefächer dürfen auch von Hand befüllt und geleert werden.
- Beim Mining werden geeignete **Spitzhacken** verwendet. Der Worker wählt die erste geeignete Hacke und arbeitet mit etwa **halber normaler Abbaugeschwindigkeit**. Der Fortschritt wird als Abbaurisse angezeigt; ein tatsächlich abgebauter Block kostet Haltbarkeit. Effizienz beeinflusst das Tempo, und die Block-Drops werden anhand der verwendeten Spitzhacke ermittelt.
- **Alle direkt angrenzenden Kisten und Doppelkisten** können Werkzeuge liefern – auch oben, unten und seitlich. Eine Kiste direkt vor der markierten Front blockiert allerdings das Arbeitsfeld. Solange ein Ausrüstungsplatz frei ist, zieht der Worker Werkzeuge automatisch einzeln in den ersten freien Platz nach, auch ohne Redstonesignal und unabhängig vom gerade bearbeiteten Block. Andere Gegenstände bleiben in der Kiste. Angeschlossene Trichter und Itemrohre können ebenfalls Werkzeuge in die oberen Plätze liefern; sie beachten ihre normalen Transport- und Redstone-Regeln.
- Beim Mining verwendet der Worker weiterhin nur geeignete Spitzhacken. Fehlt eine passende Hacke, kann er sie bei freiem Ausrüstungsplatz gezielt aus einer angrenzenden Kiste nachholen. Beispiel: **Gold** ist für Eisenerz ungeeignet; eine **Stein- oder Eisenhacke** kann Roheisen daraus gewinnen.
- Reife unterstützte Pflanzen vor der Front können ohne Werkzeug geerntet werden. Die Erkennung nutzt unter anderem den Minecraft-Crop-Typ bzw. das Crop-Tag und den Reifezustand; zusätzlich gibt es Regeln für z. B. Beeren, Kakao, Netherwarzen, Melonen, Kürbisse und einige hohe Pflanzen. **Nicht jeder denkbare Mod-Crop ist damit automatisch garantiert kompatibel.**
- Zum Nachsäen muss **vor der Ernte mindestens ein passender Samen bzw. eine passende Pflanzzutat** in einem der fünf oberen Plätze liegen. Geerntetes passendes Saatgut füllt solche vorhandenen Stapel auf; ohne Vorlage geht es in die Ausgabe. Fehlt Saatgut zum Nachpflanzen, bleibt das Feld leer.
- Drops und nicht benötigtes Saatgut gehen bevorzugt in direkt angrenzende **Kisten ohne Werkzeuge**. Der Worker merkt sich seine Ausgabekiste und bleibt möglichst bei ihr, auch nach erneutem Laden. Kisten, in denen er Werkzeuge gesehen hat, werden nach dem Leeren nachrangig verwendet, solange andere geeignete Ausgabekisten Platz haben. Falls nötig folgen Kisten mit Werkzeugen und zuletzt die eigenen Ausgabefächer. Die Kiste oben ist ebenfalls als Ausgabe nutzbar; Doppelkisten zählen jeweils als ein Inventar. Sind alle benötigten Plätze voll, wartet der Worker **vor dem Abbau**, ohne Werkzeug zu verbrauchen.
- War eine frühere Werkzeugkiste schon vor diesem Update leer, kann ihre frühere Verwendung nicht sicher erkannt werden. Ein Werkzeug kurz hineinlegen, damit der Worker sie als Werkzeugvorrat merkt; auch ein sofort entnommenes Werkzeug wird dabei berücksichtigt.

## Placer (V1)

**ID:** `funnymod:placer`. **Rezept:** Kiste im oberen Mittelfeld, Redstone-Staub in der Mitte, die übrigen **sieben Felder mit Bruchstein** füllen.

- Bei jeder **steigenden Redstone-Flanke** versucht der Placer sofort einen Block zu setzen. Bei **Dauersignal** wiederholt er den Versuch alle **40 Spielticks** (2 Sekunden bei normalem Servertempo). Eine Clock kann ihn entsprechend schneller takten; blockierte Versuche werden nicht nachgeholt. Ohne Signal stoppt er.
- Sein Inventar hat **16 Materialplätze als 4×4-Feld**, bei 64er-Stapeln also bis zu **1.024 Blöcke**. Reihenfolge: **oben links nach rechts**, dann die nächste Zeile. Wenn intern keine Blockitems mehr liegen, kann er Material direkt aus angrenzenden Kisten oder Doppelkisten nehmen.
- Eine zusammenhängende Reihe desselben Blocktyps vor ihm wird beim nächsten Setzen nach vorn geschoben. Die maximale **Gesamtlänge ist 256 Blöcke**. Ein anderer Blocktyp, eine versperrte Position, Weltgrenze oder ein nicht verschiebbarer Block stoppt ihn **ohne Itemverbrauch**.
- Er lädt für seine Schiebelinie keine entfernten Chunks nach. Blockzustände wie die Achse von Baumstämmen bleiben beim Verschieben erhalten. Mehrteilige Blöcke wie Betten oder Türen werden nicht gesetzt; Block-Entities wie Kisten werden nicht in einer Reihe verschoben.
- Worker und Placer haben unterschiedliche Fronttexturen im Ressourcenpaket.

## Crafter (V1)

**ID:** `funnymod:crafter_v1`. **Rezept:** Eine Werkbank in die Mitte legen und alle acht umliegenden Felder mit Redstone-Staub füllen.

- Das einzelne obere Feld enthält ein **echtes Referenz-Item**. Es bestimmt den Itemtyp und wird beim Herstellen nicht verbraucht. Im Feld darunter stehen **neun Materialplätze**; ihre Reihenfolge ist egal. Darunter befinden sich **16 Ausgabeplätze**, auch für nicht stapelbare Werkzeuge.
- Der Crafter sucht ein passendes gewöhnliches **geformtes oder formloses Werkbankrezept** aus den vorhandenen Materialien. Bei mehreren passenden Rezepten wird eines deterministisch ausgewählt. Der Itemtyp der Vorlage zählt; Verzauberungen oder andere Eigenschaften der Vorlage werden nicht auf das Ergebnis kopiert. Ein Vorgang erzeugt die normale Menge des Rezepts, beispielsweise vier Bretter aus einem Stamm. Dynamische Spezialrezepte, die keine gewöhnlichen Zutaten vorgeben, werden nicht automatisch unterstützt.
- Bei jeder **steigenden Redstone-Flanke** versucht er einmal zu craften; bei Dauersignal folgt alle **40 Ticks** ein weiterer Versuch. Fehlende Zutaten oder volle Ausgabe stoppen den jeweiligen Versuch ohne Verbrauch; verpasste Pulse werden nicht nachgeholt.
- Signale werden einmal pro Spieltick abgetastet; ein vollständiger An-/Aus-Wechsel innerhalb desselben Ticks kann daher nicht zuverlässig als Puls erkannt werden. Das gilt auch für den Placer.
- Trichter und Itemrohre können Materialien in die neun Eingabefelder liefern; zum Abziehen der Ergebnisse wird ein **Trichter** benötigt, da Rohre nicht selbst aus Behältern ziehen. Bei bekannter Vorlage nimmt die automatische Zufuhr nur Zutaten passender gewöhnlicher Rezepte an und hält möglichst Platz für noch fehlende Zutaten frei; von Hand lassen sich die Felder frei bearbeiten. Die Vorlage ist für Automation geschützt. Rückgabeitems wie leere Eimer gehen ebenfalls in die Ausgabe; reicht für Ergebnis und sämtliche Rückgaben kein Platz, wird nichts verbraucht. Beim Abbauen fallen die enthaltenen Items heraus.

## Itemrohr

**ID:** `funnymod:item_pipe`. **Rezept:** vier **Eisenbarren** als Kreuz – oben, unten, links und rechts; Mitte und Ecken leer → **3 Rohre**.

- Rohre verbinden sich beim Platzieren automatisch sichtbar zu **geraden Strecken, Bögen, senkrechten Strecken, T-Stücken und Kreuzungen**. Ein benachbarter Trichter ohne nutzbares Ausgabeziel wird automatisch mit seiner **Ausgabe zum Rohr** ausgerichtet – egal, welches der beiden zuerst gesetzt wurde. Zeigt er bereits auf einen Behälter oder ein anderes Rohr, bleibt seine Verbindung erhalten. Ein Trichter kann in Vanilla nicht nach oben zeigen; ein Rohr über einem Trichter kann stattdessen in ihn ausgeben.
- Ein Rohr **zieht nicht selbstständig** aus einer Kiste oder aus dem Worker. Für den Start der Förderung braucht es einen **Trichter**, der Items in die Leitung schiebt. Beispiel: **Worker-Ausgabe → Trichter → Rohre → Kiste**. Für Werkzeugzufuhr: **Kiste → Trichter → Rohre → Worker**; der Worker nimmt darüber passende Werkzeuge und Saatgut in seine oberen Plätze an.
- Ein normaler Trichter nimmt Items von **oben**. Die Mod ergänzt für einen **waagerecht in ein Itemrohr zeigenden Trichter** eine Ausnahme: Er darf auch aus einer Kiste oder einem Worker **direkt hinter sich** entnehmen. Der normale Eingang von oben hat Vorrang, Redstone-Sperre und Trichtertempo bleiben erhalten. Trichter ohne Rohr behalten ihr Vanilla-Verhalten.
- Das System ist **bidirektional**: Items können von verschiedenen Seiten eingespeist werden. Jedes Rohr hat **5 Pufferplätze**; bei einem ungestörten Durchlauf erfolgt die Weitergabe frühestens nach **3 Spielticks** und mit höchstens einem Item pro drei Ticks pro Rohr.
- Wenn kein Ausgang Platz hat, bleiben Items im Rohr und stauen sich bis in vorherige Rohre bzw. Trichter zurück. Gegenläufige Stacks werden nicht miteinander vermischt; ein Trichter, der in das Rohr hineinzeigt, wird nicht als dessen Ausgang verwendet.
- Im **Rohrmenü** lässt sich für jedes Rohr die Verteilung mit dem Knopf umschalten: **Erstes verfügbares Ziel** (Vorgabe) nutzt den ersten passenden Ausgang, bis er rückgestaut ist, und weicht dann aus. **Reihum** verteilt einzelne Items abwechselnd auf verfügbare Ausgänge und überspringt volle. Direkte Trichter, die ins Rohr einspeisen, sind keine Ausgänge; andere als Eingang erkannte Rohräste werden bei Abzweigungen ebenfalls gemieden. Die Einstellung und die Position der Reihum-Verteilung werden gespeichert. Geschlossene Rohr-Ringe vermeiden, da Items darin kreisen können.
- Auf dem Fabric-Host passen sich Treff- und Kollisionsform exakt dem Mittelstück und den vorhandenen Rohrarmen an; freie Bereiche lassen sich anvisieren. Bei unmodifizierten Vanilla-Gästen sind aufgrund fester Minecraft-Ersatzblöcke nur **schmale Annäherungen** der Hitbox möglich, die besonders bei Kreuzungen von der sichtbaren Form abweichen können. Beim Abbauen fallen die gespeicherten Items heraus. Rohrtransport setzt aktive/geladene Chunks voraus.

## Selektives Itemrohr

**ID:** `funnymod:selective_item_pipe`. **Rezept:** In einer waagerechten Reihe **Redstone-Staub – Itemrohr – Redstone-Staub** → **1 selektives Itemrohr**.

- Das Rohr hat dieselben Anschlüsse, fünf Pufferplätze, Hitboxen und Verteilmodi wie ein normales Rohr, ist aber durch einen **roten Akzent** erkennbar.
- Es nimmt nur **einen Minecraft-Itemtyp** gleichzeitig an. Unterschiedliche Eigenschaften desselben Typs, etwa Haltbarkeit oder Verzauberungen, zählen nicht als eigener Typ. Mindestens **ein Item bleibt automatisch im Rohr**; durch manuelles Entnehmen des letzten Items wird der Filter wieder frei.
- Ein vollständig leeres Rohr übernimmt den Typ des **ersten eintreffenden Items**, egal ob von Hand oder automatisch. Für gezieltes Sortieren am besten das gewünschte Muster vor dem Start des Busses einlegen.
- Ein normales Busrohr im Modus **Erstes verfügbares Ziel** bevorzugt passende selektive Abzweige gegenüber der geraden Weiterleitung. Ist ein Filter voll oder passt der Typ nicht, kann der Bus andere Wege nutzen. Im Modus **Reihum** verteilt das Busrohr weiterhin zwischen allen verfügbaren Ausgängen; für vollständige Filter-Priorität am Bus daher **Erstes verfügbares Ziel** verwenden.

## Weitere Verbesserungen

- **Sicherere Block-Drops:** Beim Abbauen nahe Lava, Feuer oder einem brennenden Lagerfeuer bleiben normale Drops am Ursprungsblock und wählen möglichst zufällige Flugwinkel, die nicht zur Hitze führen. Das macht Items nicht feuerfest; Wasser oder später nachfließende Lava können sie trotzdem hineinbefördern.
- **Abbauanzeigen:** Ein clientseitiger Fix bereinigt alte Abbaurisse beim Weltwechsel bzw. wenn ein Block ersetzt wird. Die regulären Risse beim tatsächlichen Abbauen bleiben erhalten.
- **Kompatible Vanilla-Anzeigen:** Eigene Item- und Blocktexturen, Teleporterkarte und die Maschinenoberflächen werden über Polymer und das Host-Ressourcenpaket für Vanilla-Gäste bereitgestellt. Manche Vanilla-Oberflächen verwenden dabei einen breiteren Standardrahmen; der Host kann abweichende Fabric-Oberflächen erhalten.
