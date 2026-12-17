package de.funnymod.teleport;

import com.google.common.collect.ImmutableList;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.LayeredRegistryAccess;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.RegistryLayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelDataAndDimensions;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.ServerLevelData;
import net.minecraft.world.level.storage.WorldData;
import de.funnymod.FunnyMod;
import de.funnymod.abyss.AbyssChunkGenerator;
import org.slf4j.Logger;

import java.io.IOException;
import java.io.Reader;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;

/**
 * MultiWorld: lädt zusätzliche Welten aus level1-name, level2-name, … der server.properties.
 *
 * Die Werte dürfen absolute Pfade (mit level.dat) oder Ordnernamen sein (relativ zum
 * Server-Root / saves-Ordner). level1-type/level1-seed werden toleriert, aber nicht
 * benötigt – jede Welt bringt ihr eigenes level.dat inkl. Generator mit.
 *
 * Zusaätzlich geladene Welten werden in die levels-Map des Servers eingetragen,
 * aber mit einem eindeutigen Dimension-Key (multiworld_<foldername>), damit es
 * keine Kollision mit "overworld" gibt.
 *
 * Die Welt-Parser-Logik ({@link WorldEntryParser}) ist bewusst von Minecraft-getrennt,
 * damit sie ohne MC-Runtime unit-getestet werden kann.
 */
public final class MultiWorld {
    private static final Logger LOG = FunnyMod.LOGGER;
    private static final List<ServerLevel> extraLevels = new ArrayList<>();
    private static boolean attempted = false;

    private MultiWorld() {}

    // ── Öffentliche API ──────────────────────────────────────────────────────

    public static void initialize() {
        ServerLifecycleEvents.SERVER_STARTED.register(MultiWorld::onServerStarted);
        ServerLifecycleEvents.SERVER_STOPPING.register(MultiWorld::onServerStopping);
    }

    /** Alle zusätzlich geladenen Welten (nicht in der server.levels-Map). */
    public static List<ServerLevel> getExtraLevels() {
        return List.copyOf(extraLevels);
    }

    /** Sucht eine Welt (overworld-Dimension oder MultiWorld-Extra) – erst in den Extras, dann in den Server-Levels.
     *  Akzeptiert vollen Pfad oder nur Ordnernamen. */
    public static Optional<ServerLevel> findByName(MinecraftServer server, String nameOrPath) {
        String wanted = Paths.get(nameOrPath).getFileName() != null
                ? Paths.get(nameOrPath).getFileName().toString()
                : nameOrPath;
        
        // 1. In den Extras suchen (nach Ordnernamen)
        for (ServerLevel level : extraLevels) {
            if (saveFolderName(level).equalsIgnoreCase(wanted)) return Optional.of(level);
        }
        
        // 2. Auch im vollen Pfad suchen (falls jemand den Pfad direkt übergeben hat)
        for (int i = 0; i < extraLevels.size(); i++) {
            if (i < extraLevelNames.size() && extraLevelNames.get(i).equalsIgnoreCase(nameOrPath)) {
                return Optional.of(extraLevels.get(i));
            }
        }
        
        // 3. In den Server-Levels suchen
        for (ServerLevel level : server.getAllLevels()) {
            String dimPath = level.dimension().identifier().getPath();
            if (dimPath.equalsIgnoreCase(wanted)) return Optional.of(level);
        }
        
        return Optional.empty();
    }

    /** Alle Welten (Extras + Server-Levels) mit Save-Ordner-Namen.
     *  Der Nether (Höllen-Dimension) wird nur gelistet, wenn dort bereits
     *  ein World-Teleporter-Block platziert wurde. */
    public static List<WorldEntry> listAll(MinecraftServer server) {
        List<WorldEntry> result = new ArrayList<>();
        
        // Extras zuerst (mit Ordnernamen)
        for (int i = 0; i < extraLevels.size(); i++) {
            ServerLevel lvl = extraLevels.get(i);
            String name = (i < extraLevelNames.size()) ? extraLevelNames.get(i) : saveFolderName(lvl);
            result.add(new WorldEntry(name, lvl, true));
        }
        
        // Server-Levels (Hauptwelt + Nether/End werden gefiltert, außer mit TP-Block)
        for (ServerLevel lvl : server.getAllLevels()) {
            String dimPath = lvl.dimension().identifier().getPath();
            boolean isNether = dimPath.equals(Level.NETHER.identifier().getPath());
            boolean isEnd = dimPath.equals(Level.END.identifier().getPath());
            
            // Nether nur anzeigen, wenn ein Teleporter-Block vorhanden ist
            if (isNether) {
                boolean hasTeleporter = WorldTeleporterIndex.hasAnyTeleporter(lvl);
                if (!hasTeleporter) continue;
            }
            
            // End immer überspringen
            if (isEnd) continue;
            
            // Prüfen ob dieses Level schon in den Extras ist (Duplikat vermeiden)
            boolean isExtra = extraLevels.contains(lvl);
            if (!isExtra) {
                // Für die Hauptwelt: verwende den Dimension-Pfad als Anzeigename
                result.add(new WorldEntry(dimPath, lvl, false));
            }
        }
        return result;
    }

    // ── Lifecycle ────────────────────────────────────────────────────────────

    private static void onServerStarted(MinecraftServer server) {
        if (attempted) return;
        attempted = true;
        try {
            loadExtraWorlds(server);
        } catch (Throwable t) {
            LOG.error("MultiWorld: Unerwarteter Fehler beim Laden zusätzlicher Welten", t);
        }
    }

    private static void onServerStopping(MinecraftServer server) {
        for (ServerLevel lvl : extraLevels) {
            try {
                LOG.info("MultiWorld: Speichere extra Welt '{}'…", saveFolderName(lvl));
                
                // Normales Speichern für alle Welttypen
                lvl.save(null, true, false);
                lvl.getChunkSource().close();
            } catch (Throwable t) {
                LOG.warn("MultiWorld: Fehler beim Speichern von '{}'", saveFolderName(lvl), t);
            }
        }
        extraLevels.clear();
        extraLevelNames.clear();
        attempted = false;
    }

    // ── Laden ────────────────────────────────────────────────────────────────

    private static void loadExtraWorlds(MinecraftServer server) {
        if (!(server instanceof DedicatedServer)) return;

        Path propsFile = server.getServerDirectory().resolve("server.properties");
        if (!Files.exists(propsFile)) {
            LOG.debug("MultiWorld: keine server.properties gefunden, überspringe.");
            return;
        }

        // 1. Einträge parsen
        List<WorldEntryParser.Entry> entries;
        try (Reader r = Files.newBufferedReader(propsFile)) {
            Properties props = new Properties();
            props.load(r);
            entries = WorldEntryParser.parse(props);
        } catch (IOException e) {
            LOG.warn("MultiWorld: konnte server.properties nicht lesen: {}", e.getMessage());
            return;
        }
        if (entries.isEmpty()) {
            LOG.debug("MultiWorld: keine level<n>-name-Einträge konfiguriert.");
            return;
        }
        LOG.info("MultiWorld: {} zusätzliche Welt(en) konfiguriert.", entries.size());

        // 2. Basisverzeichnis bestimmen (wo die Welten liegen)
        Path mainWorldPath = server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT);
        Path baseDir = mainWorldPath.getParent() != null ? mainWorldPath.getParent() : mainWorldPath;
        LOG.info("MultiWorld: Basisverzeichnis: {}", baseDir);

        // 3. LevelStorageAccess des Servers holen (das Feld heißt storageSource, ist aber vom Typ LevelStorageAccess)
        LevelStorageSource.LevelStorageAccess mainAccess = getField(MinecraftServer.class, server, "storageSource");
        if (mainAccess == null) {
            LOG.error("MultiWorld: LevelStorageAccess nicht verfügbar.");
            return;
        }
        // Den LevelStorageSource vom Access holen (parent())
        LevelStorageSource storageSource = mainAccess.parent();
        if (storageSource == null) {
            LOG.error("MultiWorld: LevelStorageSource (parent) nicht verfügbar.");
            return;
        }

        // 4. Executor + Registries vom Server holen
        Executor executor = getField(MinecraftServer.class, server, "executor");
        if (executor == null) {
            executor = Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "MultiWorld-ChunkLoader");
                t.setDaemon(true);
                return t;
            });
        }
        LayeredRegistryAccess<RegistryLayer> registries = server.registries();
        Registry<LevelStem> levelStemRegistry = registries
                .compositeAccess()
                .lookupOrThrow(net.minecraft.core.registries.Registries.LEVEL_STEM);

        // 5. Jede Welt laden
        for (WorldEntryParser.Entry entry : entries) {
            try {
                ServerLevel lvl = loadOne(server, entry, baseDir, storageSource, executor, levelStemRegistry);
                if (lvl != null) {
                    extraLevels.add(lvl);
                    // Nur den Ordnernamen speichern, nicht den vollen Pfad
                    String folderName = Paths.get(entry.name()).getFileName().toString();
                    extraLevelNames.add(folderName);
                    LOG.info("MultiWorld: ✓ '{}' (als '{}') geladen.", entry.name(), folderName);
                    
                    // Welt in die levels-Map des Servers eintragen, damit sie getickt wird
                    registerLevelInServer(server, lvl);
                }
            } catch (Throwable t) {
                LOG.error("MultiWorld: Welt '{}' konnte nicht geladen werden: {}", entry.name(), t.getMessage());
                LOG.debug("MultiWorld: Details:", t);
            }
        }
        LOG.info("MultiWorld: {} zusätzliche Welt(en) aktiv.", extraLevels.size());
    }
    
    /**
     * Trägt eine Welt in die levels-Map des Servers ein, damit sie getickt wird.
     * Das geht nur mit Reflection, weil das Feld private ist.
     */
    @SuppressWarnings("unchecked")
    private static void registerLevelInServer(MinecraftServer server, ServerLevel level) {
        try {
            Field levelsField = MinecraftServer.class.getDeclaredField("levels");
            levelsField.setAccessible(true);
            Map<ResourceKey<Level>, ServerLevel> levels = (Map<ResourceKey<Level>, ServerLevel>) levelsField.get(server);
            levels.put(level.dimension(), level);
            LOG.info("MultiWorld: Welt {} in levels-Map eingetragen (jetzt {} Welten total).", level.dimension(), levels.size());
        } catch (Exception e) {
            LOG.warn("MultiWorld: Konnte Welt nicht in levels-Map eintragen: {}", e.getMessage());
            e.printStackTrace();
        }
    }

    /** Lädt eine einzelne Welt. */
    private static ServerLevel loadOne(
            MinecraftServer server,
            WorldEntryParser.Entry entry,
            Path baseDir,
            LevelStorageSource storageSource,
            Executor executor,
            Registry<LevelStem> levelStemRegistry) throws Exception {

        // 1. Verzeichnis auflösen (absoluter Pfad oder relativ zum baseDir)
        Path dir = WorldEntryParser.resolveDir(baseDir, entry);
        if (dir == null) {
            LOG.warn("MultiWorld: '{}' nicht gefunden (weder absolut noch unter {}).",
                    entry.name(), baseDir);
            return null;
        }
        LOG.info("MultiWorld: Lade '{}' aus {}…", entry.name(), dir);
        
        // Debug: Zeige was in diesem Verzeichnis ist
        if (Files.exists(dir)) {
            LOG.info("MultiWorld: Verzeichnis {} existiert. Inhalt:", dir);
            try (var stream = Files.list(dir)) {
                stream.forEach(p -> LOG.info("  - {}", p.getFileName()));
            }
        } else {
            LOG.warn("MultiWorld: Verzeichnis {} existiert NICHT!", dir);
        }

        // Nicht stillschweigend mit leerer Welt bzw. dem Generator der Hauptwelt
        // starten, wenn der konfigurierte Save keine gespeicherten Chunks enthält.
        if (!WorldEntryParser.hasSavedChunks(dir)) {
            LOG.error("MultiWorld: '{}' hat keine gespeicherten Region-Dateien (*.mca). "
                    + "Die Welt wird nicht geladen, damit kein leerer Ersatz-Save entsteht. "
                    + "Prüfe level1-name und kopiere den vollständigen Weltordner inklusive region/.", dir);
            return null;
        }

        // 2. LevelStorageAccess erstellen (privater Konstruktor)
        LevelStorageSource.LevelStorageAccess access = createAccess(storageSource, dir);
        if (access == null) return null;
        LOG.info("MultiWorld: Quelle der gespeicherten Overworld-Chunks: {}",
                access.getDimensionPath(Level.OVERWORLD));

        // 3. Level-Daten fixen und lesen
        var dynamic = access.getUnfixedDataTag(false);
        if (dynamic == null) {
            LOG.warn("MultiWorld: level.dat von '{}' ist leer/ungültig.", entry.name());
            return null;
        }
        var dataConfig = LevelStorageSource.readDataConfig(dynamic);
        
        // HolderLookup.Provider aus der RegistryAccess holen
        HolderLookup.Provider holderProvider = (HolderLookup.Provider) server.registryAccess();
        
        LevelDataAndDimensions dataAndDims = LevelStorageSource.getLevelDataAndDimensions(
                access, dynamic, dataConfig, levelStemRegistry, holderProvider);

        WorldData worldData = dataAndDims.worldDataAndGenSettings().data();
        ServerLevelData serverLevelData = worldData.overworldData();
        
        // Seed aus WorldGenSettings holen (bereits dekodiert)
        long seed = dataAndDims.worldDataAndGenSettings().genSettings().options().seed();

        // Generator/Dimension-Typ aus dem level.dat des Ziel-Saves verwenden,
        // nicht den der Hauptwelt. Sonst werden fehlende Chunks falsch generiert.
        LevelStem overworldStem = dataAndDims.dimensions().dimensions().getValue(LevelStem.OVERWORLD);
        if (overworldStem == null) {
            LOG.warn("MultiWorld: '{}' hat keinen Overworld-LevelStem in level.dat!", entry.name());
            overworldStem = levelStemRegistry.getValue(LevelStem.OVERWORLD);
            if (overworldStem == null) {
                LOG.warn("MultiWorld: Kein Overworld-LevelStem in der Registry für '{}'.", entry.name());
                return null;
            }
            LOG.warn("MultiWorld: '{}' verwende Registry-Generator statt level.dat-Generator!", entry.name());
        }
        
        // CRITICAL: Logge welchen Generator die Welt haben soll
        LOG.info("MultiWorld: '{}' level.dat-Generator: {} (DimensionType: minY={}, height={})",
                entry.name(),
                overworldStem.generator().getClass().getSimpleName(),
                overworldStem.type().value().minY(),
                overworldStem.type().value().height());

        // A saved LevelStem may contain a stale/direct DimensionType snapshot from an
        // earlier client-compatible projection. Extra worlds must always use the
        // server's full-height type; the Vanilla projection is per-connection only.
        if (overworldStem.generator() instanceof AbyssChunkGenerator) {
            DimensionType savedType = overworldStem.type().value();
            LOG.info("MultiWorld: Abyss '{}' saved stem type minY={}, height={}, generator={}",
                    entry.name(), savedType.minY(), savedType.height(),
                    overworldStem.generator().getClass().getSimpleName());
            ResourceKey<DimensionType> abyssTypeKey = ResourceKey.create(
                    Registries.DIMENSION_TYPE, FunnyMod.id("abyss"));
            Holder<DimensionType> serverAbyssType = server.registryAccess()
                    .lookupOrThrow(Registries.DIMENSION_TYPE)
                    .getOrThrow(abyssTypeKey);
            overworldStem = new LevelStem(serverAbyssType, overworldStem.generator());
            LOG.info("MultiWorld: Abyss '{}' now uses server type minY={}, height={}.",
                    entry.name(), serverAbyssType.value().minY(), serverAbyssType.value().height());
        } else {
            // NICHT Abyss: Verwende den Generator und DimensionType aus level.dat UNVERÄNDERT
            // Superflache-Welten, Skylands, etc. sollten ihren eigenen Generator behalten
            LOG.info("MultiWorld: '{}' ist keine Abyss-Welt, behalte level.dat-Generator: {} (minY={}, height={})",
                    entry.name(),
                    overworldStem.generator().getClass().getSimpleName(),
                    overworldStem.type().value().minY(),
                    overworldStem.type().value().height());
        }

        // 5. ServerLevel instanziieren (analog zu MinecraftServer.createLevels)
        // WICHTIG: Wir müssen einen eindeutigen Dimension-Key verwenden, da Level.OVERWORLD
        // schon von der Hauptwelt belegt ist. Wir erstellen einen neuen Key basierend auf dem Ordnernamen.
        ResourceKey<Level> dimensionKey = ResourceKey.create(
            net.minecraft.core.registries.Registries.DIMENSION,
            FunnyMod.id("multiworld_" + Paths.get(dir.getFileName().toString()).toString().toLowerCase().replaceAll("[^a-z0-9_]", "_"))
        );

        ServerLevel level = new ServerLevel(
                server,
                executor,
                access,
                serverLevelData,
                dimensionKey,  // Eindeutiger Key statt Level.OVERWORLD
                overworldStem,
                false,           // isDebug
                seed,
                ImmutableList.of(),  // customSpawners
                true             // tickTime: scheduled block/fluid ticks need an advancing game time
        );

        LOG.info("MultiWorld: Laufzeitwelt '{}' aktiv: minY={}, height={}, generator={}",
                entry.name(), level.getMinY(), level.getHeight(),
                level.getChunkSource().getGenerator().getClass().getSimpleName());

        return level;
    }

    // ── Hilfsmethoden (Reflection für private Felder/Konstruktoren) ──────────

    /** Liest ein privates Feld einer Klasse (z. B. MinecraftServer.storageSource). */
    @SuppressWarnings("unchecked")
    private static <T> T getField(Class<?> owner, Object instance, String fieldName) {
        try {
            Field f = owner.getDeclaredField(fieldName);
            f.setAccessible(true);
            return (T) f.get(instance);
        } catch (Exception e) {
            LOG.debug("MultiWorld: Feld {}.{} nicht accessible: {}", owner.getSimpleName(), fieldName, e.getMessage());
            return null;
        }
    }

    private static LevelStorageSource.LevelStorageAccess createAccess(
            LevelStorageSource storageSource, Path dir) {
        try {
            // Konstruktor: private LevelStorageAccess(LevelStorageSource, String levelId, Path)
            var ctor = LevelStorageSource.LevelStorageAccess.class.getDeclaredConstructor(
                    LevelStorageSource.class, String.class, Path.class);
            ctor.setAccessible(true);
            String levelId = dir.getFileName().toString();
            return ctor.newInstance(storageSource, levelId, dir);
        } catch (Exception e) {
            LOG.error("MultiWorld: LevelStorageAccess-Erstellung fehlgeschlagen: {}", e.getMessage());
            return null;
        }
    }

    /** Gibt den Save-Ordner-Namen eines ServerLevel zurück. */
    private static String saveFolderName(ServerLevel level) {
        // Bei Extras: der Ordnername wurde beim Erstellen gesetzt; wir können ihn nicht direkt auslesen.
        // Für Server-Levels: Dimension-Pfad (z. B. "overworld", "skylands_lore").
        // Für MultiWorld-Extras: wir müssen den Namen beim Erstellen mitgeben.
        // Hack: wir speichern den Namen in einer separaten Liste.
        int idx = extraLevels.indexOf(level);
        if (idx >= 0 && idx < extraLevelNames.size()) {
            return extraLevelNames.get(idx);
        }
        // Fallback: Dimension-Pfad
        return level.dimension().identifier().getPath();
    }

    /** Parallel zu extraLevels: die Save-Ordner-Namen der Extras. */
    private static final List<String> extraLevelNames = new ArrayList<>();

    // ── WorldEntry: Datenklasse für die Welten-Liste ─────────────────────────

    /** Eine Welteintrag mit Save-Ordner-Name, ServerLevel und Flag ob extra. */
    public record WorldEntry(String name, ServerLevel level, boolean isExtra) {}

    // ── Interne Parser-Klasse (reine Logik, unit-testbar) ────────────────────

    /**
     * Parser für level&lt;n&gt;-name-Einträge aus server.properties.
     * Trennt die Logik von Minecraft, damit sie ohne MC-Runtime testbar ist.
     */
    public static final class WorldEntryParser {
        private static final int MAX_ENTRIES = 20;

        /** Repräsentiert einen konfigurierten Welteintrag. */
        public record Entry(int index, String name, String type, String seed) {
            public Entry(int index, String name) {
                this(index, name, null, null);
            }
        }

        /**
         * Parst alle level&lt;n&gt;-name-Einträge aus Properties.
         * Toleriert level&lt;n&gt;-type und level&lt;n&gt;-seed (werden ignoriert).
         *
         * @param props die eingelesenen Properties
         * @return Liste gefundener Einträge (aufsteigend nach index)
         */
        public static List<Entry> parse(Properties props) {
            List<Entry> entries = new ArrayList<>();
            for (int i = 1; i <= MAX_ENTRIES; i++) {
                String name = props.getProperty("level" + i + "-name");
                if (name != null && !name.isBlank()) {
                    String type = props.getProperty("level" + i + "-type");
                    String seed = props.getProperty("level" + i + "-seed");
                    entries.add(new Entry(i, name.trim(), type, seed));
                }
            }
            return entries;
        }

        /**
         * Löst das Verzeichnis für einen Eintrag auf.
         * @param baseDir das Basisverzeichnis (z. B. Parent des Server-Roots)
         * @param entry    der Welteintrag
         * @return Pfad zum Welt-Verzeichnis oder null wenn nicht gefunden
         */
        public static Path resolveDir(Path baseDir, Entry entry) {
            String name = entry.name();
            Path abs = Paths.get(name);

            // 1. Absoluter Pfad mit level.dat?
            if (abs.isAbsolute() && Files.isDirectory(abs) && Files.exists(abs.resolve("level.dat"))) {
                return abs;
            }

            // 2. Relativ zum baseDir?
            Path rel = baseDir.resolve(name);
            if (Files.isDirectory(rel) && Files.exists(rel.resolve("level.dat"))) {
                return rel;
            }

            // 3. Absoluter Pfad ohne level.dat-Check (vielleicht level.dat fehlt, Welt ist trotzdem da)
            if (abs.isAbsolute() && Files.isDirectory(abs)) {
                return abs;
            }

            return null;
        }

        /**
         * Erkennt gespeicherte Chunkdaten im Overworld-Ordner oder in einem
         * Unterordner für Dimensionen. Nur level.dat ohne Regiondateien ist kein
         * bewohnter Save und würde sonst als frisch generierte Welt erscheinen.
         */
        public static boolean hasSavedChunks(Path worldDir) {
            // In current MC versions the Overworld lives under
            // dimensions/minecraft/overworld; older layouts use region/ at root.
            // Do not count the stale dimensions/funnymod/multiworld_* cache here.
            return containsRegionFile(worldDir.resolve("dimensions/minecraft/overworld"))
                    || containsRegionFile(worldDir.resolve("region"));
        }

        private static boolean containsRegionFile(Path root) {
            if (!Files.isDirectory(root)) return false;
            try (var paths = Files.walk(root)) {
                return paths.anyMatch(path -> Files.isRegularFile(path)
                        && path.getFileName().toString().endsWith(".mca"));
            } catch (IOException e) {
                LOG.warn("MultiWorld: Konnte Region-Dateien unter {} nicht prüfen: {}", root, e.getMessage());
                return false;
            }
        }
    }
}
