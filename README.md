# FunnyMinecraftMod

Eine Minecraft-Mod für Fabric und Java Edition 26.1: SkyBlock-Inseln, Skylands-Landschaften, Maschinen, Teleporter und mehr.

Für eine neue Skylands-Welt im Welterstellungsmenü den Welttyp **Skylands** wählen und über **Anpassen** Landmassen und Höhenebenen einstellen. SkyBlock bleibt ein eigener Welttyp.

## Features und Rezepte

Die vollständige Übersicht steht in **[FEATURES.md](FEATURES.md)**. Sie beschreibt den Funktionsumfang des Projekt-Quellcodes und wird bei Erweiterungen und Änderungen mitgepflegt.

## CLI-Befehle (aus dem Projektordner)
| Befehl | Was er tut |
|---|---|
| `gradlew genSources` | Lädt & decompiliert Minecraft (1×, dauert eine Weile) |
| `gradlew runClient` | Startet Minecraft mit deinem Mod (Entwicklung) |
| `gradlew runServer` | Startet einen Test-Server (EULA + online-mode=false nötig) |
| `gradlew build` | Baut die fertige JAR → `build/libs/funnymod-1.0.0.jar` |

## Installation für die Spiel-Instanz
1. JAR aus `build/libs` in den `mods`-Ordner deiner Minecraft-Instanz kopieren
2. **Fabric Loader**, **Fabric API** und **Polymer** müssen in der Instanz installiert sein
   (z. B. über den Fabric-Installer oder einen Multi-Instance-Client)
3. Minecraft starten

## Struktur
```
src/main/java/de/funnymod/     → Mod-Logik (server + client)
src/client/java/de/funnymod/   → nur client-seitige Logik
src/main/resources/            → Mod-Metadaten + Assets (Icons, Modelle, Langs)
FEATURES.md                   → Spielanleitung und Feature-Übersicht
```
