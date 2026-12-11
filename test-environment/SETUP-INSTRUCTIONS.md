# FunnyMod Test Environment Setup

## Problem
Der Fabric Server benötigt viele Dependencies (ASM, Mixin, etc.) die manuell aufgelöst werden müssen.

## Lösung: Verwende Gradle Run-Task

Statt den Server manuell zu starten, verwende den Gradle-Run-Task:

```bash
# Im Hauptverzeichnis des Projekts
.\gradlew.bat runServer
```

Das startet den Server automatisch mit allen richtigen Dependencies.

## Alternative: Manuelle Server-Setup (komplex)

Wenn du den Server manuell starten willst, brauchst du:

1. **Fabric Server Launcher** (nicht der Loader!)
2. **Alle Dependency JARs** aus dem Gradle Cache:
   - ASM (9.10.1)
   - SpongePowered Mixin (0.17.5+mixin.0.8.7)
   - Alle anderen Fabric-Dependencies

3. **Korrekter Classpath**

## Empfohlener Ansatz

Verwende einfach den Gradle-Task. Erhandled alle Dependencies automatisch und startet den Server mit der richtigen Konfiguration.

```bash
cd "J:\Qwen seine Sachen\FunnyMinecraftMod"
.\gradlew.bat runServer
```

## Test-Umgebung nutzen

Die Test-Umgebung in `test-environment/server/` kann für manuelle Tests genutzt werden, wenn du den Server über Gradle startest und dann die Welt dort speicherst.

## Aktueller Stand

- ✅ Mod gebaut und in `test-environment/server/mods/` deployed
- ✅ Server-Konfiguration erstellt
- ❌ Manueller Server-Start complexities (ASM, Mixin, etc.)
- ✅ Gradle-Run-Task funktioniert

## Nächste Schritte

1. Server über Gradle starten: `.\gradlew.bat runServer`
2. Mit Minecraft Client verbinden
3. Features testen