package de.funnymod.abyss;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mojang.serialization.Codec;
import de.funnymod.FunnyMod;
import de.funnymod.abyss.layers.AbyssLayers;
import de.funnymod.chunk.VerticalChunkStreaming;
import de.funnymod.chunk.VerticalSectionGenerator;
import de.funnymod.logging.FunnyModLogger;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

/** Full-height Abyss terrain: a mountainous central island, open shaft and ocean to the world border. */
public final class AbyssChunkGenerator extends ChunkGenerator implements VerticalSectionGenerator {
    private static final Logger LOGGER = LoggerFactory.getLogger("AbyssGenerator");
    public static final int WORLD_MIN_Y = -20_000;
    public static final int WORLD_MAX_Y = 2_031;
    public static final int WORLD_HEIGHT = WORLD_MAX_Y - WORLD_MIN_Y + 1;
    public static final double WORLD_BORDER_SIZE = 64_000.0;
    public static final int SURFACE_Y = AbyssWorldLayout.SURFACE_Y;
    private static final int SEA_LEVEL = SURFACE_Y - 111;
    private static final int OCEAN_FLOOR_Y = SURFACE_Y - 159;
    private static final int SHAFT_PROFILE_STEP = 32;
    private static final Set<String> ALLOWED_STRUCTURE_SETS=Set.of(
             "villages","strongholds","mineshafts","pillager_outposts","ruined_portals",
             "desert_pyramids","jungle_temples","swamp_huts","igloos","trail_ruins","woodland_mansions",
             "ancient_cities","ocean_monuments","ocean_ruins","shipwrecks","buried_treasures",
             "trial_chambers");
    /** Sections with non-air data or edits; empty processed ranges are tracked separately below. */
    public static final AttachmentType<List<Integer>> GENERATED_SECTIONS = AttachmentRegistry.createPersistent(
            FunnyMod.id("abyss_generated_sections"), Codec.INT.listOf());
    /** Terrain-generation bookkeeping includes sections that were correctly generated as air. */
    public static final AttachmentType<List<Integer>> PROCESSED_SECTION_RANGES = AttachmentRegistry.createPersistent(
            FunnyMod.id("abyss_processed_section_ranges"), Codec.INT.listOf());
    private static final ThreadLocal<VerticalChunkStreaming.Window> GENERATION_WINDOW = new ThreadLocal<>();
    private static final ThreadLocal<Map<Integer, List<OreVein>>> ORE_VEINS = new ThreadLocal<>();

    public static final MapCodec<AbyssChunkGenerator> CODEC = RecordCodecBuilder.mapCodec(instance ->
            instance.group(
                    BiomeSource.CODEC.fieldOf("biome_source").forGetter(generator -> generator.baseBiomeSource),
                    AbyssSettings.CODEC.optionalFieldOf("settings", AbyssSettings.DEFAULT)
                            .forGetter(generator -> generator.settings)
            ).apply(instance, AbyssChunkGenerator::new)
    );

    private final BiomeSource baseBiomeSource;
    private final AbyssSettings settings;
    private final AbyssBiomeSource abyssBiomeSource;
    private volatile long layoutSeed;
    private volatile NormalNoise islandMacroNoise = noise(0L, 0xA66151L, -7, 1.0, 0.5, 0.25);
    private volatile NormalNoise islandDetailNoise = noise(0L, 0xA66152L, -5, 1.0, 0.45, 0.2);
    private volatile NormalNoise islandRidgeNoise = noise(0L, 0xA66153L, -6, 1.0, 0.5, 0.25);
    private volatile List<OceanIsland> oceanIslands = List.of();
    private volatile Climate.Sampler biomeSampler;
    private volatile int campCenterX;
    private volatile int campCenterZ;
    private volatile int waterfallX;
    private volatile int waterfallZ;
    private volatile double[] streamAngles = new double[0];

    public AbyssChunkGenerator(BiomeSource baseBiomeSource, AbyssSettings settings) {
        super(baseBiomeSource);
        this.baseBiomeSource = baseBiomeSource;
        this.settings = settings == null ? AbyssSettings.DEFAULT : settings;
        this.abyssBiomeSource = new AbyssBiomeSource(baseBiomeSource, this.settings, this);
    }

    public AbyssSettings settings() {
        return settings;
    }

    /** Used by the coarse teleporter map; it must show the mouth even when its chunks are not cached. */
    public boolean surfaceOpeningMapSample(int x, int z, int sampleSpacing) {
        return AbyssTerrainProfile.surfaceOpeningMapSample(x, z, sampleSpacing,
                settings.baseRadius(), settings.surfaceNoise(), settings.islandRadius(), settings.wallThickness());
    }

    public AbyssChunkGenerator withSettings(AbyssSettings newSettings) {
        return new AbyssChunkGenerator(baseBiomeSource, newSettings);
    }

    /** Safe player start on the natural island slope outside the crater wall. */
    public BlockPos spawnPosition() {
        int x = spawnCenterX();
        int y = islandSurfaceY(x, 0) + 1;
        BlockPos pos = new BlockPos(x, y, 0);

        FunnyModLogger.logWorldGen("ABYSS",
            String.format("spawnPosition(): x=%d, y=%d, z=0 (spawnCenterX=%d, islandSurfaceY=%d, spawnPadRadius=%d)",
                x, y, x, islandSurfaceY(x, 0), spawnPadRadius()));
        
        return pos;
    }

    @Override
    protected MapCodec<? extends ChunkGenerator> codec() {
        return CODEC;
    }

    @Override
    public BiomeSource getBiomeSource() {
        return abyssBiomeSource;
    }

    @Override
    public ChunkGeneratorStructureState createState(HolderLookup<StructureSet> structureSetLookup,
                                                    RandomState randomState, long seed) {
        FunnyModLogger.logWorldGen("ABYSS", "=== ChunkGenerator createState() gestartet ===");
        FunnyModLogger.logWorldGen("ABYSS", "Seed: " + seed);
        
        layoutSeed = seed;

        // Seeker Camp (Giant Porta Tree) and Heaven's Waterfall anchor points,
        // placed at seeded angles on the 2nd-layer shelf.
        var layer2 = AbyssLayers.ALL.get(1);
        int layer2MidDepth = (layer2.startDepth(settings.maxDepth())
                + layer2.endDepth(settings.maxDepth())) / 2;
        int shelfBand = settings.wallThickness();
        double campAngle = Math.floorMod(seed ^ 0xCA19L, 6283L) / 1000.0;
        int campRadius = openingRadius(layer2MidDepth) + shelfBand + 70;
        campCenterX = (int) Math.round(Math.cos(campAngle) * campRadius);
        campCenterZ = (int) Math.round(Math.sin(campAngle) * campRadius);
        double waterfallAngle = campAngle + 2.4;
        int waterfallRadius = openingRadius(layer2MidDepth) + shelfBand + 120;
        waterfallX = (int) Math.round(Math.cos(waterfallAngle) * waterfallRadius);
        waterfallZ = (int) Math.round(Math.sin(waterfallAngle) * waterfallRadius);
        streamAngles = new double[]{
                Math.floorMod(seed ^ 0x57EA1L, 6283L) / 1000.0,
                Math.floorMod(seed ^ 0x57EA2L, 6283L) / 1000.0,
                Math.floorMod(seed ^ 0x57EA3L, 6283L) / 1000.0};

        biomeSampler = randomState.sampler();
        islandMacroNoise = noise(seed, 0xA66151L, -7, 1.0, 0.5, 0.25);
        islandDetailNoise = noise(seed, 0xA66152L, -5, 1.0, 0.45, 0.2);
        islandRidgeNoise = noise(seed, 0xA66153L, -6, 1.0, 0.5, 0.25);
        
        FunnyModLogger.logWorldGen("ABYSS", "Noise-Generatoren initialisiert");
        
        oceanIslands = createOceanIslands(seed);
        FunnyModLogger.logWorldGen("ABYSS", "Ozeaninseln erstellt: " + oceanIslands.size());
        
        if (settings.generateOceanIslands()) {
            LOGGER.info("Abyss: {} von {} optionalen Ozeaninseln platziert (Radius {}–{}, Abstand {})",
                    oceanIslands.size(), settings.oceanIslandCount(), settings.oceanIslandMinRadius(),
                    settings.oceanIslandMaxRadius(), settings.oceanIslandSpacing());
            LOGGER.info("Abyss: Ozeaninseln (x,z,r): {}", oceanIslands);
            FunnyModLogger.logWorldGen("ABYSS", String.format(
                "Ozeaninseln: %d von %d platziert (Radius %d-%d, Abstand %d)",
                oceanIslands.size(), settings.oceanIslandCount(),
                settings.oceanIslandMinRadius(), settings.oceanIslandMaxRadius(),
                settings.oceanIslandSpacing()));
        }
        
        abyssBiomeSource.layerBiomes();
        FunnyModLogger.logWorldGen("ABYSS", "Biome-Layer initialisiert");
        
        Stream<Holder<StructureSet>> sets = settings.enableStructures()
                ? structureSetLookup.listElements()
                    .filter(holder->holder.unwrapKey().map(key->key.identifier().getNamespace().equals("minecraft")
                            && ALLOWED_STRUCTURE_SETS.contains(key.identifier().getPath())).orElse(false))
                    .map(holder -> (Holder<StructureSet>) holder)
                : Stream.empty();
        
        FunnyModLogger.logWorldGen("ABYSS", "Strukturen: " + (settings.enableStructures() ? "aktiviert" : "deaktiviert"));
        
        ChunkGeneratorStructureState result = ChunkGeneratorStructureState.createForFlat(randomState, seed, abyssBiomeSource, sets);
        
        FunnyModLogger.logWorldGen("ABYSS", "=== ChunkGenerator createState() abgeschlossen ===");
        return result;
    }

    @Override
    public CompletableFuture<ChunkAccess> createBiomes(RandomState randomState, Blender blender,
                                                       StructureManager structureManager, ChunkAccess chunk) {
        ChunkPos pos = chunk.getPos();
        FunnyModLogger.logChunkLoad("ABYSS", pos.x(), pos.z(), "createBiomes() gestartet");
        
        VerticalChunkStreaming.Window initialWindow = initialWindow(chunk);
        fillBiomesInWindow(chunk, initialWindow, randomState.sampler());
        
        FunnyModLogger.logChunkLoad("ABYSS", pos.x(), pos.z(), "createBiomes() abgeschlossen");
        return CompletableFuture.completedFuture(chunk);
    }

    @Override
    public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender, RandomState randomState,
                                                        StructureManager structureManager, ChunkAccess chunk) {
        ChunkPos pos = chunk.getPos();
        FunnyModLogger.logChunkLoad("ABYSS", pos.x(), pos.z(), "fillFromNoise() gestartet");
        FunnyModLogger.logChunkLoad("ABYSS", pos.x(), pos.z(), 
            String.format("Chunk MinY: %d, MaxY: %d", chunk.getMinY(), chunk.getMaxY()));
        
        long startTime = System.currentTimeMillis();
        
        VerticalChunkStreaming.Window initialWindow = initialWindow(chunk);
        FunnyModLogger.logChunkLoad("ABYSS", pos.x(), pos.z(), 
            String.format("Initial Window: Y [%d, %d] (Höhe: %d Blöcke)", 
                initialWindow.minY(), initialWindow.maxY(), 
                initialWindow.maxY() - initialWindow.minY()));
        
        int sectionsGenerated = sectionIndices(chunk, initialWindow).size();
        FunnyModLogger.logChunkLoad("ABYSS", pos.x(), pos.z(), 
            "Generiere " + sectionsGenerated + " Initial-Sections");
        
        generateTerrainWindow(chunk, initialWindow);
        FunnyModLogger.logChunkLoad("ABYSS", pos.x(), pos.z(), "Terrain generiert");
        
        // Nur Sections markieren, die tatsächlich Terrain haben (nicht Luft)
        List<Integer> materializedSections = new ArrayList<>();
        int firstSectionY = chunk.getMinY() >> 4;
        for (int index = 0; index < chunk.getSections().length; index++) {
            if (!chunk.getSections()[index].hasOnlyAir()) {
                materializedSections.add(index);
            }
        }
        
        chunk.setAttached(GENERATED_SECTIONS, materializedSections);
        chunk.setAttached(PROCESSED_SECTION_RANGES,
                ProcessedSectionRanges.add(List.of(), firstSectionIndex(chunk, initialWindow),
                        endSectionIndex(chunk, initialWindow)));
        FunnyModLogger.logChunkLoad("ABYSS", pos.x(), pos.z(), 
            String.format("Generierte Sections gespeichert (%d von %d haben Terrain)", 
                materializedSections.size(), chunk.getSections().length));
        
        primeHeightmapsInWindow(chunk, initialWindow, randomState);
        FunnyModLogger.logChunkLoad("ABYSS", pos.x(), pos.z(), "Heightmaps initialisiert");
        
        long duration = System.currentTimeMillis() - startTime;
        FunnyModLogger.logChunkLoad("ABYSS", pos.x(), pos.z(), 
            String.format("fillFromNoise() abgeschlossen in %dms", duration));
        
        return CompletableFuture.completedFuture(chunk);
    }
    
    @Override
    public void prepareChunkWindow(net.minecraft.world.level.chunk.LevelChunk chunk,
                                   VerticalChunkStreaming.Window requestedWindow) {
        ChunkPos pos = chunk.getPos();
        FunnyModLogger.logChunkLoad("ABYSS", pos.x(), pos.z(), 
            String.format("prepareChunkWindow() - Requested Window Y [%d, %d]", 
                requestedWindow.minY(), requestedWindow.maxY()));
        
        FunnyModLogger.logChunkLoad("ABYSS", pos.x(), pos.z(), 
            String.format("Chunk MinY: %d, MaxY: %d (Dimension-Werte)", 
                chunk.getMinY(), chunk.getMaxY()));
        
        List<Integer> saved = chunk.getAttached(GENERATED_SECTIONS);
        if (saved == null) {
            // Legacy chunks were generated as full-height columns. Never overwrite player edits in them.
            FunnyModLogger.logChunkLoad("ABYSS", pos.x(), pos.z(), 
                "Legacy chunk erkannt - alle Sections werden als generiert markiert");
            List<Integer> allSections = java.util.stream.IntStream.range(0, chunk.getSections().length)
                    .boxed().toList();
            chunk.setAttached(GENERATED_SECTIONS, allSections);
            chunk.setAttached(PROCESSED_SECTION_RANGES,
                    ProcessedSectionRanges.add(List.of(), 0, chunk.getSections().length));
            chunk.markUnsaved();
            return;
        }

        Set<Integer> materialized = new HashSet<>(saved);
        List<Integer> savedRanges = chunk.getAttached(PROCESSED_SECTION_RANGES);
        boolean changed = false;
        if (savedRanges == null) {
            // Older versions only recorded sections containing blocks. The full
            // initial window was already evaluated, including sections that
            // correctly contained air; remember that range instead of rebuilding
            // dozens of empty sections on the first vertical window roll.
            VerticalChunkStreaming.Window initial = initialWindow(chunk);
            savedRanges = ProcessedSectionRanges.add(List.of(), firstSectionIndex(chunk, initial),
                    endSectionIndex(chunk, initial));
            for (int section : saved) {
                savedRanges = ProcessedSectionRanges.add(savedRanges, section, section + 1);
            }
            // Older versions also put processed-air sections in GENERATED_SECTIONS.
            // Keep their range marker, but allow off-window air sections to be pooled again.
            materialized.removeIf(index -> index < 0 || index >= chunk.getSections().length
                    || chunk.getSection(index).hasOnlyAir());
            chunk.setAttached(PROCESSED_SECTION_RANGES, savedRanges);
            chunk.setAttached(GENERATED_SECTIONS, materialized.stream().sorted().toList());
            changed = true;
        }
        List<Integer> processedRanges = new ArrayList<>(savedRanges);
        int firstSectionY = chunk.getMinY() >> 4;
        int sectionsGenerated = 0;
        VerticalChunkStreaming.Window terrainWindow = terrainWindow(chunk, requestedWindow);
        
        FunnyModLogger.logChunkLoad("ABYSS", pos.x(), pos.z(), 
            String.format("Bereits materialisierte Sections: %d", materialized.size()));
        
        int windowFirst = firstSectionIndex(chunk, terrainWindow);
        int windowEnd = terrainWindow.maxY() > terrainWindow.minY()
                ? endSectionIndex(chunk, terrainWindow) : windowFirst;
            FunnyModLogger.logChunkLoad("ABYSS", pos.x(), pos.z(),
                String.format("Window-Sections [%d, %d), materialisiert: %d",
                    windowFirst, windowEnd, materialized.size()));
        
        for (int index = windowFirst; index < windowEnd; index++) {
            if (ProcessedSectionRanges.contains(processedRanges, index)) {
                if (AbyssChunkSectionPool.isShared(chunk.getSection(index))) {
                    Climate.Sampler sampler = biomeSampler;
                    if (sampler != null) {
                        int sectionY = firstSectionY + index;
                        var oneSection = new VerticalChunkStreaming.Window(sectionY << 4, (sectionY + 1) << 4);
                        fillBiomesInWindow(chunk, oneSection, sampler);
                        changed = true;
                    }
                }
                continue;
            }

            int sectionY = firstSectionY + index;
            
            AbyssChunkSectionPool.detachSection(chunk,index);
            int sectionMinY = sectionY << 4;
            var oneSection = new VerticalChunkStreaming.Window(sectionMinY, sectionMinY + 16);
            generateTerrainWindow(chunk, oneSection);
            Climate.Sampler sampler = biomeSampler;
            if (sampler != null) {
                fillBiomesInWindow(chunk, oneSection, sampler);
            }
            processedRanges = new ArrayList<>(ProcessedSectionRanges.add(processedRanges, index, index + 1));
            if (!chunk.getSection(index).hasOnlyAir()) materialized.add(index);
            changed = true;
            sectionsGenerated++;
        }
        
        if (changed) {
            chunk.setAttached(GENERATED_SECTIONS, materialized.stream().sorted().toList());
            chunk.setAttached(PROCESSED_SECTION_RANGES, List.copyOf(processedRanges));
            chunk.markUnsaved();
            FunnyModLogger.logChunkLoad("ABYSS", pos.x(), pos.z(), 
                String.format("%d neue Sections generiert und gespeichert", sectionsGenerated));
        } else {
            FunnyModLogger.logChunkLoad("ABYSS", pos.x(), pos.z(), 
                "Alle Sections im Window bereits generiert");
        }
        
        AbyssChunkSectionPool.compressUnmaterialized(chunk, materialized, terrainWindow);
        FunnyModLogger.logChunkLoad("ABYSS", pos.x(), pos.z(), "Unmaterialized sections komprimiert");
    }

    private VerticalChunkStreaming.Window terrainWindow(ChunkAccess chunk,
                                                         VerticalChunkStreaming.Window requested) {
        int minY = Math.max(requested.minY(), Math.max(chunk.getMinY(), SURFACE_Y - settings.maxDepth() - 2));
        int maxY = Math.min(requested.maxY(), Math.min(chunk.getMaxY() + 1, maxTerrainY() + 1));
        return new VerticalChunkStreaming.Window(minY, Math.max(minY, maxY));
    }

    /** Prime heightmaps only across sections materialized for this chunk's current window. */
    private void primeHeightmapsInWindow(ChunkAccess chunk, VerticalChunkStreaming.Window window,
                                         RandomState randomState) {
        var surface = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
        var oceanFloor = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);
        var pos = new BlockPos.MutableBlockPos();
        int minY = Math.max(chunk.getMinY(),window.minY());
        int maxY = Math.min(chunk.getMaxY(),window.maxY());
        int minX = chunk.getPos().getMinBlockX();
        int minZ = chunk.getPos().getMinBlockZ();
        int searchMargin=32+(int)Math.ceil(settings.layerTransitionWidth()*settings.surfaceNoise());
        for (int localX = 0; localX < 16; localX++) {
            for (int localZ = 0; localZ < 16; localZ++) {
                int x=minX+localX;
                int z=minZ+localZ;
                if(surface.getFirstAvailable(localX,localZ)<=chunk.getMinY()){
                    int top=getBaseHeight(x,z,Heightmap.Types.WORLD_SURFACE_WG,chunk,randomState)-1;
                    if(top+searchMargin>=minY){
                        for(int y=Math.min(maxY-1,top+searchMargin);y>=minY;y--){
                            var state=chunk.getBlockState(pos.set(x,y,z));
                            surface.update(localX,y,localZ,state);
                            if(surface.getFirstAvailable(localX,localZ)>chunk.getMinY())break;
                        }
                    }
                }
                if(oceanFloor.getFirstAvailable(localX,localZ)<=chunk.getMinY()){
                    int top=getBaseHeight(x,z,Heightmap.Types.OCEAN_FLOOR_WG,chunk,randomState)-1;
                    if(top+searchMargin>=minY){
                        for(int y=Math.min(maxY-1,top+searchMargin);y>=minY;y--){
                            var state=chunk.getBlockState(pos.set(x,y,z));
                            oceanFloor.update(localX,y,localZ,state);
                            if(oceanFloor.getFirstAvailable(localX,localZ)>chunk.getMinY())break;
                        }
                    }
                }
            }
        }
    }

    private VerticalChunkStreaming.Window initialWindow(ChunkAccess chunk) {
        // Generate the spawn band, but don't materialize empty depth below a
        // user-configured shallow Abyss or empty height above the terrain cap.
        int terrainMinY = SURFACE_Y - settings.maxDepth() - 2;
        int minY = Math.max(chunk.getMinY(), Math.max(SURFACE_Y - 128, terrainMinY));
        int maxY = Math.min(chunk.getMaxY() + 1, maxTerrainY() + 1);
        return new VerticalChunkStreaming.Window(minY, maxY);
    }

    private static List<Integer> sectionIndices(ChunkAccess chunk, VerticalChunkStreaming.Window window) {
        int firstIndex = firstSectionIndex(chunk, window);
        int endIndex = endSectionIndex(chunk, window);
        int firstSectionY = chunk.getMinY() >> 4;
        var sections = new ArrayList<Integer>();
        for (int index = firstIndex; index < endIndex; index++) sections.add(index);
        return List.copyOf(sections);
    }

    private static int firstSectionIndex(ChunkAccess chunk, VerticalChunkStreaming.Window window) {
        return Mth.clamp(Math.floorDiv(window.minY() - chunk.getMinY(), 16), 0, chunk.getSections().length);
    }

    static void markProcessedSection(ChunkAccess chunk, int sectionIndex) {
        if (sectionIndex < 0 || sectionIndex >= chunk.getSections().length) return;
        List<Integer> ranges = chunk.getAttached(PROCESSED_SECTION_RANGES);
        List<Integer> updated = ProcessedSectionRanges.add(ranges, sectionIndex, sectionIndex + 1);
        if (updated.equals(ranges)) return;
        chunk.setAttached(PROCESSED_SECTION_RANGES, updated);
        chunk.markUnsaved();
    }

    private static int endSectionIndex(ChunkAccess chunk, VerticalChunkStreaming.Window window) {
        int lastBlock = window.maxY() - 1;
        return Mth.clamp(Math.floorDiv(lastBlock - chunk.getMinY(), 16) + 1, 0, chunk.getSections().length);
    }

    private void fillBiomesInWindow(ChunkAccess chunk, VerticalChunkStreaming.Window window,
                                    Climate.Sampler sampler) {
        int firstSectionY = chunk.getMinY() >> 4;
        int quartX = chunk.getPos().getMinBlockX() >> 2;
        int quartZ = chunk.getPos().getMinBlockZ() >> 2;
        for (int index = firstSectionIndex(chunk, window); index < endSectionIndex(chunk, window); index++) {
            AbyssChunkSectionPool.detachSection(chunk,index);
            int sectionY = firstSectionY + index;
            chunk.getSection(index).fillBiomesFromNoise(abyssBiomeSource, sampler,
                    quartX, sectionY * 4, quartZ);
        }
    }

    private void generateTerrainWindow(ChunkAccess chunk, VerticalChunkStreaming.Window window) {
        for(int index=firstSectionIndex(chunk,window);index<endSectionIndex(chunk,window);index++){
            AbyssChunkSectionPool.detachSection(chunk,index);
        }
        VerticalChunkStreaming.Window previous = GENERATION_WINDOW.get();
        Map<Integer, List<OreVein>> previousOrePlan = ORE_VEINS.get();
        GENERATION_WINDOW.set(window);
        try {
            ORE_VEINS.set(createOreVeins(chunk.getPos(), window));
            ChunkPos chunkPos = chunk.getPos();
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            
            for (int x = chunkPos.getMinBlockX(); x <= chunkPos.getMaxBlockX(); x++) {
                for (int z = chunkPos.getMinBlockZ(); z <= chunkPos.getMaxBlockZ(); z++) {
                    generateColumn(chunk, pos, x, z);
                }
            }
        } finally {
            if (previous == null) GENERATION_WINDOW.remove();
            else GENERATION_WINDOW.set(previous);
            if (previousOrePlan == null) ORE_VEINS.remove();
            else ORE_VEINS.set(previousOrePlan);
        }
    }

    /** Seeded ore veins for the sections materialized by this chunk-window task. */
    private Map<Integer, List<OreVein>> createOreVeins(ChunkPos chunkPos,
                                                        VerticalChunkStreaming.Window window) {
        Map<Integer, List<OreVein>> veinsBySection = new HashMap<>();
        int firstSection = Math.floorDiv(window.minY(), 16);
        int endSection = Math.floorDiv(window.maxY() - 1, 16) + 1;
        for (int sectionY = firstSection; sectionY < endSection; sectionY++) {
            int sectionMinY = sectionY << 4;
            int depth = SURFACE_Y - (sectionMinY + 8);
            if (depth < -32) continue;

            long salt = Mth.getSeed(chunkPos.x() * 37 + sectionY * 3,
                    chunkPos.z() * 71 - sectionY * 5, (int) 0x0A3E5L);
            RandomSource random = RandomSource.create(layoutSeed ^ salt);
            int attempts = 1 + random.nextInt(2);
            List<OreVein> veins = new ArrayList<>(attempts);
            for (int attempt = 0; attempt < attempts; attempt++) {
                OreKind ore = chooseOre(depth, random);
                double length = 3.0 + random.nextDouble() * 5.0;
                double angle = random.nextDouble() * Math.PI * 2.0;
                double dx = Math.cos(angle) * length * 0.5;
                double dz = Math.sin(angle) * length * 0.5;
                double dy = (random.nextDouble() - 0.5) * length * 0.35;
                double centerX = chunkPos.getMinBlockX() + random.nextInt(16);
                double centerY = sectionMinY + random.nextInt(16);
                double centerZ = chunkPos.getMinBlockZ() + random.nextInt(16);
                double radius = 1.1 + random.nextDouble() * 1.4;
                veins.add(new OreVein(ore,
                        centerX - dx, centerY - dy, centerZ - dz,
                        centerX + dx, centerY + dy, centerZ + dz,
                        radius));
            }
            veinsBySection.put(sectionY, List.copyOf(veins));
        }
        return veinsBySection;
    }

    private OreKind chooseOre(int depth, RandomSource random) {
        int roll = random.nextInt(100);
        if (depth < 1_000) {
            if (roll < 34) return OreKind.COAL;
            if (roll < 59) return OreKind.IRON;
            if (roll < 79) return OreKind.COPPER;
            if (roll < 91) return OreKind.GOLD;
            if (roll < 97) return OreKind.LAPIS;
            return OreKind.REDSTONE;
        }
        if (depth < 7_000) {
            if (roll < 12) return OreKind.COAL;
            if (roll < 32) return OreKind.IRON;
            if (roll < 45) return OreKind.COPPER;
            if (roll < 57) return OreKind.GOLD;
            if (roll < 71) return OreKind.LAPIS;
            if (roll < 88) return OreKind.REDSTONE;
            if (roll < 98) return OreKind.DIAMOND;
            return OreKind.EMERALD;
        }
        if (roll < 8) return OreKind.COAL;
        if (roll < 22) return OreKind.IRON;
        if (roll < 33) return OreKind.COPPER;
        if (roll < 48) return OreKind.GOLD;
        if (roll < 61) return OreKind.LAPIS;
        if (roll < 79) return OreKind.REDSTONE;
        if (roll < 97) return OreKind.DIAMOND;
        return OreKind.EMERALD;
    }

    private BlockState oreReplacement(BlockState host, int x, int y, int z) {
        if (y > SURFACE_Y - 4 || !(host.is(Blocks.STONE) || host.is(Blocks.DEEPSLATE)
                || host.is(Blocks.GRANITE) || host.is(Blocks.DIORITE) || host.is(Blocks.ANDESITE)
                || host.is(Blocks.TUFF) || host.is(Blocks.MOSSY_COBBLESTONE))) {
            return host;
        }
        Map<Integer, List<OreVein>> veinsBySection = ORE_VEINS.get();
        if (veinsBySection == null) return host;
        List<OreVein> veins = veinsBySection.get(Math.floorDiv(y, 16));
        if (veins == null) return host;

        for (OreVein vein : veins) {
            double vx = vein.endX() - vein.startX();
            double vy = vein.endY() - vein.startY();
            double vz = vein.endZ() - vein.startZ();
            double lengthSquared = vx * vx + vy * vy + vz * vz;
            double progress = lengthSquared <= 1.0e-6 ? 0.0
                    : Mth.clamp(((x - vein.startX()) * vx + (y - vein.startY()) * vy
                            + (z - vein.startZ()) * vz) / lengthSquared, 0.0, 1.0);
            double dx = x - (vein.startX() + vx * progress);
            double dy = y - (vein.startY() + vy * progress);
            double dz = z - (vein.startZ() + vz * progress);
            if (dx * dx + dy * dy + dz * dz <= vein.radius() * vein.radius()) {
                return oreBlock(vein.kind(), host.is(Blocks.DEEPSLATE));
            }
        }
        return host;
    }

    private static BlockState oreBlock(OreKind kind, boolean deepslateHost) {
        return switch (kind) {
            case COAL -> (deepslateHost ? Blocks.DEEPSLATE_COAL_ORE : Blocks.COAL_ORE).defaultBlockState();
            case IRON -> (deepslateHost ? Blocks.DEEPSLATE_IRON_ORE : Blocks.IRON_ORE).defaultBlockState();
            case COPPER -> (deepslateHost ? Blocks.DEEPSLATE_COPPER_ORE : Blocks.COPPER_ORE).defaultBlockState();
            case GOLD -> (deepslateHost ? Blocks.DEEPSLATE_GOLD_ORE : Blocks.GOLD_ORE).defaultBlockState();
            case LAPIS -> (deepslateHost ? Blocks.DEEPSLATE_LAPIS_ORE : Blocks.LAPIS_ORE).defaultBlockState();
            case REDSTONE -> (deepslateHost ? Blocks.DEEPSLATE_REDSTONE_ORE : Blocks.REDSTONE_ORE).defaultBlockState();
            case DIAMOND -> (deepslateHost ? Blocks.DEEPSLATE_DIAMOND_ORE : Blocks.DIAMOND_ORE).defaultBlockState();
            case EMERALD -> (deepslateHost ? Blocks.DEEPSLATE_EMERALD_ORE : Blocks.EMERALD_ORE).defaultBlockState();
        };
    }

    private boolean isCavePocket(int x, int y, int z) {
        double density = settings.caveDensity();
        if (density <= 0.0) return false;
        return islandRidgeNoise.getValue(x * 0.45, y * 0.45, z * 0.45)
                > AbyssTerrainProfile.caveThreshold(density);
    }

    private BlockState naturalUndergroundState(int x, int y, int z) {
        double geology = islandRidgeNoise.getValue(x * 0.12, y * 0.12, z * 0.12);
        if (y <= 0) return geology > 0.58
                ? Blocks.TUFF.defaultBlockState()
                : Blocks.DEEPSLATE.defaultBlockState();
        if (geology > 0.68) return Blocks.GRANITE.defaultBlockState();
        if (geology < -0.68) return Blocks.DIORITE.defaultBlockState();
        if (islandDetailNoise.getValue(x * 0.18, y * 0.18, z * 0.18) > 0.58) {
            return Blocks.ANDESITE.defaultBlockState();
        }
        return Blocks.STONE.defaultBlockState();
    }

    private void fillIslandSubsoil(ChunkAccess chunk, BlockPos.MutableBlockPos pos, int x, int z,
                                   double radius, int top, int bottom) {
        int from = Math.max(Math.min(top, bottom), chunk.getMinY());
        int to = Math.min(Math.max(top, bottom), chunk.getMaxY() - 1);
        VerticalChunkStreaming.Window active = GENERATION_WINDOW.get();
        if (active != null) {
            from = Math.max(from, active.minY());
            to = Math.min(to, active.maxY() - 1);
        }
        if (from > to) return;

        int mode = landBandMode(radius, from, to);
        if (mode == 0) return;
        for (int y = from; y <= to; y++) {
            int depth = Mth.clamp(SURFACE_Y - y, 0, settings.maxDepth());
            if (mode == 2 && radius < openingRadiusAt(x, z, depth)) continue;
            if (isCavePocket(x, y, z)) continue;
            BlockState host = naturalUndergroundState(x, y, z);
            setIfInChunk(chunk, pos, x, y, z, oreReplacement(host, x, y, z));
        }
    }

    private void fillIslandSubsoil(ArrayColumnWriter writer, int x, int z, double radius,
                                   int top, int bottom) {
        int from = Math.max(Math.min(top, bottom), writer.minY);
        int to = Math.min(Math.max(top, bottom), writer.minY + writer.states.length - 1);
        if (from > to) return;

        int mode = landBandMode(radius, from, to);
        if (mode == 0) return;
        for (int y = from; y <= to; y++) {
            int depth = Mth.clamp(SURFACE_Y - y, 0, settings.maxDepth());
            if (mode == 2 && radius < openingRadiusAt(x, z, depth)) continue;
            if (isCavePocket(x, y, z)) continue;
            writer.set(y, oreReplacement(naturalUndergroundState(x, y, z), x, y, z));
        }
    }

    private void generateColumn(ChunkAccess chunk, BlockPos.MutableBlockPos pos, int x, int z) {
        VerticalChunkStreaming.Window activeWindow = GENERATION_WINDOW.get();
        double radius = Math.sqrt((double) x * x + (double) z * z);
        
        if (radius > maxWorldRadius()) return;

        if (radius > settings.islandRadius()) {
            OceanIsland island = oceanIslandAt(x, z);
            if (island != null) {
                fillOceanIslandColumn(chunk, pos, x, z, island);
                return;
            }
            fillOceanColumn(chunk, pos, x, z);
            return;
        }

        int top = islandSurfaceY(x, z);
        int mountainThickness = 48 + Math.max(0, (top - SEA_LEVEL) / 3);
        double opening = openingRadiusAt(x, z, 0);
        if (radius >= opening || onSpawnPad(x, z)) {
            BlockState surface = surfaceBlockFor(top, x, z);
            fillLandBand(chunk, pos, x, z, radius, top, top - 3, surface, false);
            fillLandBand(chunk, pos, x, z, radius, top - 4, top - 10, palette(0).filler(), false);
            fillLandBand(chunk, pos, x, z, radius, top - 11, top - mountainThickness,
                    palette(0).deep(), true);

            // Shallow lakes/ponds in the lowlands, seeded by slow macro noise.
            if (top < 4 && islandMacroNoise.getValue(x * 0.05, 8.8, z * 0.05) > 0.55) {
                fillBand(chunk, pos, x, z, top + 2, top + 1, Blocks.WATER.defaultBlockState());
            }

            // Surface landmarks (anime layer 1): giant mushrooms and petrified
            // dead trees rising from the grassland.
            if (top > SEA_LEVEL + 24 && settings.enableStructures()) {
                double shroomNoise = islandDetailNoise.getValue(x * 0.55, 7.7, z * 0.55);
                if (shroomNoise > 0.72) {
                    int stemH = 4 + Math.floorMod(x * 17 + z * 31, 5);
                    int capR = 3 + Math.floorMod(x * 7 - z * 11, 2);
                    BlockState cap = Math.floorMod(x + z, 2) == 0
                            ? Blocks.BROWN_MUSHROOM_BLOCK.defaultBlockState()
                            : Blocks.RED_MUSHROOM_BLOCK.defaultBlockState();
                    fillBand(chunk, pos, x, z, top + 1, top + stemH,
                            Blocks.MUSHROOM_STEM.defaultBlockState());
                    for (int dx = -capR; dx <= capR; dx++) {
                        for (int dz = -capR; dz <= capR; dz++) {
                            if (dx * dx + dz * dz > capR * capR) continue;
                            setLocal(chunk, pos, x + dx, top + stemH + 1, z + dz, cap);
                            setLocal(chunk, pos, x + dx, top + stemH + 2, z + dz, cap);
                        }
                    }
                } else if (islandDetailNoise.getValue(x * 0.8, 3.9, z * 0.8) > 0.82) {
                    int trunkH = 7 + Math.floorMod(x * 13 - z * 19, 9);
                    fillBand(chunk, pos, x, z, top + 1, top + trunkH,
                            Blocks.PALE_OAK_LOG.defaultBlockState());
                    setLocal(chunk, pos, x + 1, top + trunkH - 2, z,
                            Blocks.PALE_OAK_LOG.defaultBlockState());
                    setLocal(chunk, pos, x - 1, top + trunkH - 4, z,
                            Blocks.PALE_OAK_LOG.defaultBlockState());
                    setLocal(chunk, pos, x, top + trunkH - 1, z + 1,
                            Blocks.PALE_OAK_LOG.defaultBlockState());
                }
            }

        }

        // The surface mountain is only the cap. The island's natural rock mass
        // continues to the configured Abyss floor; wall_thickness controls the
        // shaft-facing wall, not the depth of the island substrate.
        fillIslandSubsoil(chunk, pos, x, z, radius,
                top - mountainThickness - 1,
                AbyssTerrainProfile.islandSubsoilBottomY(SURFACE_Y, settings.maxDepth()));

        for (int i = 0; i < AbyssLayers.ALL.size(); i++) {
            var layer = AbyssLayers.ALL.get(i);
            int startDepth = layer.startDepth(settings.maxDepth());
            int endDepth = layer.endDepth(settings.maxDepth());
            int layerTopY = SURFACE_Y - startDepth;
            int layerBottomY = SURFACE_Y - endDepth;
            int roughness = Math.max(0, (int) Math.round(settings.layerTransitionWidth()
                    * settings.surfaceNoise()));
            if (activeWindow != null && (activeWindow.maxY() <= layerBottomY - roughness - 40
                    || activeWindow.minY() > layerTopY)) continue;
            double innerRadius = openingRadiusAt(x, z, (startDepth + endDepth) / 2);
            Palette palette = palette(i);

            // Follow the same smoothly widening, organic opening at every height
            // instead of extruding one mid-layer radius into a straight pipe.
            int cliffBand = settings.wallThickness();
            double wallOuter = innerRadius + cliffBand + Math.max(0.0,
                    islandDetailNoise.getValue(x * 0.3, (startDepth + endDepth) * 0.05, z * 0.3)) * 3.0;
            fillShaftWall(chunk, pos, x, z, radius, startDepth, endDepth, palette);

            // Rim streams: thin waterfalls spill from the crater lip down the wall.
            if (i == 0 && radius >= innerRadius - 2.0 && radius <= wallOuter + 2.0) {
                double angle = Math.atan2(z, x);
                for (double streamAngle : streamAngles) {
                    double diff = Math.abs(Math.atan2(Math.sin(angle - streamAngle),
                            Math.cos(angle - streamAngle)));
                    if (diff < 0.015) {
                        fillBand(chunk, pos, x, z, SURFACE_Y - 6, SURFACE_Y - 150,
                                Blocks.WATER.defaultBlockState());
                        break;
                    }
                }
            }

            // Goblets of Giants: concave moss discs on stems gather water, and
            // Eternal Fortune flowers carpet the shelf in white patches. Tall
            // waterfalls pour off the cliff face between the goblet discs.
            if (i == 3 && radius >= innerRadius - 2.0 && radius <= wallOuter + 2.0) {
                double angle = Math.atan2(z, x);
                for (double streamAngle : streamAngles) {
                    double diff = Math.abs(Math.atan2(Math.sin(angle - streamAngle - 1.7),
                            Math.cos(angle - streamAngle - 1.7)));
                    if (diff < 0.015) {
                        fillBand(chunk, pos, x, z, layerTopY - 10, layerBottomY + 60,
                                Blocks.WATER.defaultBlockState());
                        break;
                    }
                }
            }
            if (i == 3 && radius > innerRadius + cliffBand
                    && radius <= innerRadius + cliffBand + 340.0) {
                int shelfFloorY = layerBottomY + surfaceOffset(x, z, i + 1, roughness);
                double shelfOuterLocal = innerRadius + cliffBand + 256.0
                        + islandDetailNoise.getValue(x * 0.3, i * 9.1, z * 0.3) * 48.0;
                if (radius <= shelfOuterLocal) {
                    CellDisc goblet = gobletDiscAt(x, z, layerBottomY, roughness);
                    if (goblet != null) {
                        double gdx = x - goblet.centerX();
                        double gdz = z - goblet.centerZ();
                        double gdist = Math.sqrt(gdx * gdx + gdz * gdz);
                        if (gdist < 2.2) {
                            fillBand(chunk, pos, x, z, goblet.y() - 2, shelfFloorY + 1,
                                    Blocks.MUSHROOM_STEM.defaultBlockState());
                        }
                        if (gdist <= goblet.radius) {
                            double t = gdist / goblet.radius;
                            int discY = goblet.y() + (int) (t * t * 5.0);
                            fillBand(chunk, pos, x, z, discY, discY - 1,
                                    Blocks.MOSS_BLOCK.defaultBlockState());
                            fillBand(chunk, pos, x, z, discY - 2, discY - 3,
                                    Blocks.DIRT.defaultBlockState());
                            if (gdist < goblet.radius * 0.45) {
                                setIfInChunk(chunk, pos, x, discY + 1, z,
                                        Blocks.WATER.defaultBlockState());
                            }
                        }
                    }
                    if (islandDetailNoise.getValue(x * 1.1, 3.3, z * 1.1) > 0.5) {
                        BlockState flower = islandDetailNoise.getValue(x * 2.0, 8.8, z * 2.0) > 0.3
                                ? Blocks.OXEYE_DAISY.defaultBlockState()
                                : Blocks.WHITE_TULIP.defaultBlockState();
                        setIfInChunk(chunk, pos, x, shelfFloorY + 1, z, flower);
                    }
                }
            }

            // Capital of the Unreturned: snapped ruin pillars and amethyst
            // crystal clusters litter the shelf among the golden ruins.
            if (i == 5 && radius > innerRadius + cliffBand
                    && radius <= innerRadius + cliffBand + 340.0) {
                int shelfFloorY = layerBottomY + surfaceOffset(x, z, i + 1, roughness);
                double shelfOuterLocal = innerRadius + cliffBand + 256.0
                        + islandDetailNoise.getValue(x * 0.3, i * 9.1, z * 0.3) * 48.0;
                if (radius <= shelfOuterLocal) {
                    if (islandDetailNoise.getValue(x * 0.55, 8.8, z * 0.55) > 0.68) {
                        int pillarH = 6 + Math.floorMod(x * 23 + z * 41, 15);
                        fillBand(chunk, pos, x, z, shelfFloorY + 1, shelfFloorY + pillarH,
                                Blocks.DEEPSLATE_BRICKS.defaultBlockState());
                        if (Math.floorMod(x * 7 - z * 13, 5L) == 0) {
                            setIfInChunk(chunk, pos, x, shelfFloorY + pillarH + 1, z,
                                    Blocks.GOLD_BLOCK.defaultBlockState());
                        }
                    } else if (islandDetailNoise.getValue(x * 1.9, 5.5, z * 1.9) > 0.82) {
                        setIfInChunk(chunk, pos, x, shelfFloorY + 1, z,
                                Blocks.BUDDING_AMETHYST.defaultBlockState());
                        setIfInChunk(chunk, pos, x, shelfFloorY + 2, z,
                                Blocks.AMETHYST_CLUSTER.defaultBlockState());
                    }
                }
            }

            // A broad shelf marks the bottom of each canon layer; its centre
            // remains open and its outer edge crumbles away organically.
            int floorY = layerBottomY + surfaceOffset(x, z, i + 1, roughness);
            double shelfOuterRadius = innerRadius + cliffBand + 256.0
                    + islandDetailNoise.getValue(x * 0.3, i * 9.1, z * 0.3) * 48.0;
            if (radius > innerRadius + cliffBand && radius <= shelfOuterRadius) {
                double shelfEdgeDist = shelfOuterRadius - radius;
                fillBand(chunk, pos, x, z, floorY, floorY - 5, palette.surface());
                if (shelfEdgeDist > 3.0) {
                    fillBand(chunk, pos, x, z, floorY - 6, floorY - 24, palette.filler());
                }
                if (shelfEdgeDist > 7.0) {
                    fillBand(chunk, pos, x, z, floorY - 25, floorY - 40, palette.deep());
                }
            }

            // Forest of Temptation shelf life: Amagiri sprouts (they point the way
            // back to the centre) and Eternal Fortune flower patches.
            if (i == 1 && radius > innerRadius + cliffBand && radius <= shelfOuterRadius) {
                if (islandDetailNoise.getValue(x * 2.2, 1.7, z * 2.2) > 0.78) {
                    setIfInChunk(chunk, pos, x, floorY + 1, z, Blocks.SHORT_GRASS.defaultBlockState());
                }
                if (islandDetailNoise.getValue(x * 1.7, 9.9, z * 1.7) > 0.80) {
                    setIfInChunk(chunk, pos, x, floorY + 1, z,
                            Math.floorMod(x + z, 2) == 0
                                    ? Blocks.POPPY.defaultBlockState()
                                    : Blocks.OXEYE_DAISY.defaultBlockState());
                }
            }

            // Inverted Forest (canon): upside-down platforms hang beneath the
            // 2nd-layer shelf — grassy-bottomed rock discs on root struts that
            // Delvers jump across in the updraft-flipped zone.
            if (i == 1 && radius > innerRadius + cliffBand && radius <= shelfOuterRadius) {
                CellDisc hang = hangingDiscAt(x, z, layerBottomY, roughness, 2);
                if (hang != null) {
                    double ddx = x - hang.centerX();
                    double ddz = z - hang.centerZ();
                    double dist = Math.sqrt(ddx * ddx + ddz * ddz);
                    int drop = 24 + (int) Math.floorMod(
                            Mth.getSeed(hang.centerX(), hang.centerZ(), 77), 30L);
                    int centerY = hang.y() - drop;
                    if (dist < 2.2) {
                        fillBand(chunk, pos, x, z, hang.y(), centerY + 3,
                                Blocks.DARK_OAK_LOG.defaultBlockState());
                    }
                    if (dist <= hang.radius) {
                        int rimLift = (int) (dist / hang.radius * 4.0);
                        int discY = centerY + rimLift;
                        fillBand(chunk, pos, x, z, discY + 2, discY + 2,
                                Blocks.DIRT.defaultBlockState());
                        fillBand(chunk, pos, x, z, discY + 1, discY + 1,
                                Blocks.DIRT.defaultBlockState());
                        fillBand(chunk, pos, x, z, discY, discY,
                                Blocks.GRASS_BLOCK.defaultBlockState());
                    }
                }
            }

            // Deep below the Sea of Corpses shelf: gloomy inverted trees hang
            // crown-down through the dark (the true inverted trees of the deep).
            if (i == 4 && radius > innerRadius + cliffBand && radius <= shelfOuterRadius) {
                CellDisc hang = hangingDiscAt(x, z, layerBottomY, roughness, 5);
                if (hang != null) {
                    double ddx = x - hang.centerX();
                    double ddz = z - hang.centerZ();
                    double dist = Math.sqrt(ddx * ddx + ddz * ddz);
                    int attachY = hang.y();
                    int trunkLen = 16 + (int) Math.floorMod(
                            Mth.getSeed(hang.centerX(), hang.centerZ(), 131), 18L);
                    int crownCenterY = attachY - trunkLen - 3;
                    int crownR = Math.max(5, hang.radius * 3 / 4);
                    if (dist < 2.4) {
                        fillBand(chunk, pos, x, z, attachY, crownCenterY + 2,
                                Blocks.DARK_OAK_LOG.defaultBlockState());
                    }
                    if (dist <= crownR) {
                        int dyMax = (int) Math.round(Math.sqrt(Math.max(0.0,
                                (double) crownR * crownR - dist * dist)) * 0.6);
                        BlockState leaves = islandDetailNoise.getValue(x * 0.5, 2.2, z * 0.5) > 0.4
                                ? Blocks.SPRUCE_LEAVES.defaultBlockState()
                                : Blocks.DARK_OAK_LEAVES.defaultBlockState();
                        fillBand(chunk, pos, x, z, crownCenterY + dyMax, crownCenterY - dyMax,
                                persistentLeaves(leaves));
                        if (dist > crownR - 2
                                && islandDetailNoise.getValue(x * 0.7, 6.6, z * 0.7) > 0.62) {
                            fillBand(chunk, pos, x, z, crownCenterY - dyMax - 1,
                                    crownCenterY - dyMax - 5,
                                    Blocks.ROOTED_DIRT.defaultBlockState());
                        }
                    }
                }
            }

            // Seeker Camp around the Giant Porta Tree (wiki: ~2,540 m, deepest
            // part of the layer) plus Heaven's Waterfall at the layer boundary.
            if (i == 1) {
                placeSeekerCamp(chunk, pos, x, z, layerBottomY, roughness);
                int wdx = x - waterfallX;
                int wdz = z - waterfallZ;
                if (wdx * wdx + wdz * wdz <= 6) {
                    fillBand(chunk, pos, x, z, layerBottomY + 30, layerBottomY - 280,
                            Blocks.WATER.defaultBlockState());
                }
            }

            // 2nd layer, Forest of Temptation (wiki): the upper half is a forest
            // of massive lily-pad-like plants on stems spanning the shaft. They
            // break the fall and hide the landscape; Amagiri sprouts on them
            // always point the way back toward the centre.
            if (i == 1 && radius < innerRadius + 48.0) {
                int layerThickness = endDepth - startDepth;
                CellDisc disc = lilyDiscAt(x, z, layerTopY, layerThickness);
                if (disc != null) {
                    double ddx = x - disc.centerX();
                    double ddz = z - disc.centerZ();
                    double dist = Math.sqrt(ddx * ddx + ddz * ddz);
                    if (dist <= disc.radius) {
                        int droop = (int) (dist / disc.radius * 4.0);
                        int discY = disc.y() - droop;
                        fillBand(chunk, pos, x, z, discY, discY - 1, disc.leaves());
                        if (lilyBranchAt(ddx, ddz, disc.radius())) {
                            fillBand(chunk, pos, x, z, discY - 2, discY - 3,
                                    Blocks.DARK_OAK_LOG.defaultBlockState());
                        }
                        if (islandDetailNoise.getValue(x * 2.2, 1.7, z * 2.2) > 0.78) {
                            setIfInChunk(chunk, pos, x, discY + 1, z,
                                    Blocks.SHORT_GRASS.defaultBlockState());
                        }
                    }
                    if (dist < 2.5) {
                        int stemLength = lilyStemLength(disc, layerThickness);
                        fillBand(chunk, pos, x, z, disc.y() - 2, disc.y() - stemLength,
                                Blocks.DARK_OAK_LOG.defaultBlockState());
                    }
                }
            }

            // Layers 1-2: grassy ledges and hanging banks jut from the crater
            // wall into the shaft at several heights, in noise-defined patches.
            // In the Forest of Temptation, giant trees root on these ledges.
            if (i == 0 || i == 1) {
                int layerThickness = endDepth - startDepth;
                for (int step = 1; step <= 4; step++) {
                    int ledgeDepth = startDepth + layerThickness * step / 5;
                    int ledgeY = SURFACE_Y - ledgeDepth + surfaceOffset(x, z, 20 + step, roughness);
                    double patch = ledgePatchSignal(x, z, step);
                    int ledgeIn = AbyssTerrainProfile.capLedgeReach(ledgeReach(patch), innerRadius);
                    if (ledgeIn == 0) continue;
                    double ledgeOuter = innerRadius + cliffBand + 160.0
                            + islandDetailNoise.getValue(x * 0.3, step * 7.7, z * 0.3) * 40.0;
                    if (radius >= innerRadius - ledgeIn && radius <= ledgeOuter) {
                        fillGrassyLedge(chunk, pos, x, z, ledgeY, palette);
                        if (i == 1 && islandDetailNoise.getValue(x * 0.9, step * 5.3, z * 0.9) > 0.62) {
                            int localX = x - chunk.getPos().getMinBlockX();
                            int localZ = z - chunk.getPos().getMinBlockZ();
                            if (localX >= 7 && localX <= 8 && localZ >= 7 && localZ <= 8) {
                                int trunkH = 10 + Math.floorMod(x * 13 + z * 29, 9);
                                placeCanopyTree(chunk, pos, x, z, ledgeY, trunkH, 6,
                                        Blocks.DARK_OAK_LOG.defaultBlockState(),
                                        islandDetailNoise.getValue(x * 0.5, 2.2, z * 0.5) > 0.35
                                                ? Blocks.AZALEA_LEAVES.defaultBlockState()
                                                : Blocks.DARK_OAK_LEAVES.defaultBlockState());
                            }
                        }
                        // Hanging moss strands and bird nests cling to the ledge.
                        if (islandDetailNoise.getValue(x * 1.6, step * 4.9, z * 1.6) > 0.66) {
                            int mossTop = ledgeY - settings.ledgeThickness() - 1;
                            fillBand(chunk, pos, x, z, mossTop, mossTop - 6,
                                    Blocks.ROOTED_DIRT.defaultBlockState());
                        }
                        if (islandDetailNoise.getValue(x * 0.9, step * 6.1, z * 0.9) > 0.80) {
                            int nestLocalX = x - chunk.getPos().getMinBlockX();
                            int nestLocalZ = z - chunk.getPos().getMinBlockZ();
                            if (nestLocalX >= 1 && nestLocalX <= 14
                                    && nestLocalZ >= 1 && nestLocalZ <= 14) {
                                for (int dx = -1; dx <= 1; dx++) {
                                    for (int dz = -1; dz <= 1; dz++) {
                                        setLocal(chunk, pos, x + dx, ledgeY + 1, z + dz,
                                                Blocks.BROWN_MUSHROOM_BLOCK.defaultBlockState());
                                    }
                                }
                                setLocal(chunk, pos, x, ledgeY + 2, z,
                                        Blocks.WHITE_WOOL.defaultBlockState());
                            }
                        }
                    }
                    // Small upside-down platforms hang from this ledge's underside.
                    if (i == 1 && radius >= innerRadius - 12.0 && radius <= ledgeOuter + 24.0) {
                        CellDisc lt = ledgeTreeAt(x, z);
                        if (lt != null) {
                            double ldx = x - lt.centerX();
                            double ldz = z - lt.centerZ();
                            double ldist = Math.sqrt(ldx * ldx + ldz * ldz);
                            int attachY = SURFACE_Y - ledgeDepth
                                    + surfaceOffset(lt.centerX(), lt.centerZ(), 20 + step, roughness)
                                    - settings.ledgeThickness() - 1;
                            int drop = 8 + (int) Math.floorMod(
                                    Mth.getSeed(lt.centerX() * 3, lt.centerZ() * 3, 55), 14L);
                            int centerY = attachY - drop;
                            if (ldist < 1.8) {
                                fillBand(chunk, pos, x, z, attachY, centerY + 2,
                                        Blocks.DARK_OAK_LOG.defaultBlockState());
                            }
                            if (ldist <= lt.radius) {
                                int rimLift = (int) (ldist / lt.radius * 3.0);
                                int discY = centerY + rimLift;
                                fillBand(chunk, pos, x, z, discY + 1, discY + 1,
                                        Blocks.DIRT.defaultBlockState());
                                fillBand(chunk, pos, x, z, discY, discY,
                                        Blocks.GRASS_BLOCK.defaultBlockState());
                            }
                        }
                    }
                }
            }

            // Giant mushrooms rise from the 2nd layer's shelf.
            if (i == 1 && radius > innerRadius + cliffBand && radius <= shelfOuterRadius
                    && islandDetailNoise.getValue(x * 0.9, 4.4, z * 0.9) > 0.55) {
                int stem = 5 + Math.floorMod(x * 31 + z * 17, 7);
                fillBand(chunk, pos, x, z, floorY + 1, floorY + stem,
                        Blocks.MUSHROOM_STEM.defaultBlockState());
                fillBand(chunk, pos, x, z, floorY + stem + 1, floorY + stem + 2,
                        Blocks.BROWN_MUSHROOM_BLOCK.defaultBlockState());
            }

            // 5th layer, Sea of Corpses: the shaft itself is flooded in this band.
            if (i == 4 && radius < innerRadius) {
                fillBand(chunk, pos, x, z, layerTopY - 24, layerBottomY + 120,
                        Blocks.WATER.defaultBlockState());
            }
        }

        // A non-removable base gives the final layer a visible, safe endpoint.
        int bottomY = SURFACE_Y - settings.maxDepth();
        if (radius <= settings.islandRadius()) {
            fillBand(chunk, pos, x, z, bottomY, bottomY - 2, Blocks.BEDROCK.defaultBlockState());
        }
    }

    private int openingRadius(int depth) {
        return (int) Math.round(openingBaseRadius(depth));
    }

    private double openingBaseRadius(int depth) {
        return AbyssTerrainProfile.openingBaseRadius(settings.baseRadius(), depth, settings.maxDepth(),
                settings.islandRadius(), settings.wallThickness());
    }

    /**
     * Organic shaft radius at a column. The base widens continuously with depth;
     * bounded angular noise deforms it without creating an oversized tube.
     */
    private double openingRadiusAt(int x, int z, int depth) {
        double base = openingBaseRadius(depth);
        double angle = Math.atan2(z, x);
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        // The fields provide broad bends, slow depth drift, and a little edge
        // roughness. Clamp their combined signal so every seed stays inside
        // the same bounded radial envelope.
        double drift = islandMacroNoise.getValue(cos * 256.0, depth * 0.32, sin * 256.0);
        double driftFine = islandMacroNoise.getValue(cos * 520.0, depth * 0.7, sin * 520.0);
        double jagged = islandDetailNoise.getValue(cos * 90.0, depth * 1.2, sin * 90.0);
        double organic = Mth.clamp(drift * 0.72 + driftFine * 0.20 + jagged * 0.08, -1.0, 1.0);
        double amplitude = AbyssTerrainProfile.openingDeviation(settings.baseRadius(), settings.surfaceNoise(),
                settings.islandRadius(), settings.wallThickness());
        return AbyssTerrainProfile.deformedOpeningRadius(base, organic, amplitude);
    }

    private double ledgePatchSignal(int x, int z, int step) {
        double fine = islandDetailNoise.getValue(x * 0.35, step * 3.7, z * 0.35);
        double broad = islandDetailNoise.getValue(x * 0.09, step * 1.1, z * 0.09);
        return AbyssTerrainProfile.ledgePatchSignal(fine, broad, settings.ledgeConnectivity());
    }

    private int ledgeReach(double patchSignal) {
        return AbyssTerrainProfile.ledgeReach(
                settings.ledgeReach(), patchSignal, settings.ledgeConnectivity());
    }

    private void fillGrassyLedge(ChunkAccess chunk, BlockPos.MutableBlockPos pos, int x, int z,
                                 int topY, Palette palette) {
        int thickness = settings.ledgeThickness();
        int surfaceDepth = Math.min(4, thickness);
        int fillerDepth = Math.min(8, thickness - surfaceDepth);
        int deepDepth = thickness - surfaceDepth - fillerDepth;
        fillBand(chunk, pos, x, z, topY, topY - surfaceDepth + 1, palette.surface());
        if (fillerDepth > 0) {
            int fillerTop = topY - surfaceDepth;
            fillBand(chunk, pos, x, z, fillerTop, fillerTop - fillerDepth + 1, palette.filler());
        }
        if (deepDepth > 0) {
            int deepTop = topY - surfaceDepth - fillerDepth;
            fillBand(chunk, pos, x, z, deepTop, topY - thickness + 1, palette.deep());
        }
    }

    private void fillGrassyLedge(ArrayColumnWriter writer, int topY, Palette palette) {
        int thickness = settings.ledgeThickness();
        int surfaceDepth = Math.min(4, thickness);
        int fillerDepth = Math.min(8, thickness - surfaceDepth);
        int deepDepth = thickness - surfaceDepth - fillerDepth;
        writer.fill(topY, topY - surfaceDepth + 1, palette.surface());
        if (fillerDepth > 0) {
            int fillerTop = topY - surfaceDepth;
            writer.fill(fillerTop, fillerTop - fillerDepth + 1, palette.filler());
        }
        if (deepDepth > 0) {
            int deepTop = topY - surfaceDepth - fillerDepth;
            writer.fill(deepTop, topY - thickness + 1, palette.deep());
        }
    }

    private enum OreKind { COAL, IRON, COPPER, GOLD, LAPIS, REDSTONE, DIAMOND, EMERALD }

    private record OreVein(OreKind kind, double startX, double startY, double startZ,
                           double endX, double endY, double endZ, double radius) {}

    private record CellDisc(int centerX, int centerZ, int y, int radius, BlockState leaves) {}

    /** Giant goblet disc anchored in a 56-block cell on the 4th-layer shelf. */
    private CellDisc gobletDiscAt(int x, int z, int layerBottomY, int roughness) {
        int cell = 56;
        int cellX = Math.floorDiv(x, cell);
        int cellZ = Math.floorDiv(z, cell);
        long h = Mth.getSeed(cellX * 43 + 19, cellZ * 67 - 13, (int) (0x60B1L ^ layoutSeed));
        if (Math.floorMod(h, 100L) >= 48) return null;
        int centerX = cellX * cell + 10 + (int) Math.floorMod(h >> 8, 36L);
        int centerZ = cellZ * cell + 10 + (int) Math.floorMod(h >> 16, 36L);
        int radius = 9 + (int) Math.floorMod(h >> 24, 8L);
        int shelfY = layerBottomY + surfaceOffset(centerX, centerZ, 4, roughness);
        int discY = shelfY + 10 + (int) Math.floorMod(h >> 4, 8L);
        return new CellDisc(centerX, centerZ, discY, radius, null);
    }

    /** Giant lily-pad disc anchored in a 48-block cell (deterministic per column). */
    private CellDisc lilyDiscAt(int x, int z, int layerTopY, int layerThickness) {
        if (layerThickness < 96) return null;
        int cell = 48;
        int cellX = Math.floorDiv(x, cell);
        int cellZ = Math.floorDiv(z, cell);
        long h = Mth.getSeed(cellX * 31 + 7, cellZ * 57 - 3, (int) (0x51F1L ^ layoutSeed));
        if (Math.floorMod(h, 100L) >= 62) return null;
        int centerX = cellX * cell + 8 + (int) Math.floorMod(h >> 8, 32L);
        int centerZ = cellZ * cell + 8 + (int) Math.floorMod(h >> 16, 32L);
        int radius = 12 + (int) Math.floorMod(h >> 24, 13L);
        double frac = Math.floorMod(h >> 8, 1000L) / 1000.0;
        int discY = layerTopY - 40 - (int) (layerThickness * 0.30 * frac);
        BlockState leaves = Math.floorMod(h >> 4, 3L) == 0
                ? Blocks.AZALEA_LEAVES.defaultBlockState()
                : Blocks.DARK_OAK_LEAVES.defaultBlockState();
        return new CellDisc(centerX, centerZ, discY, radius, persistentLeaves(leaves));
    }

    /**
     * Hanging anchor beneath a layer shelf (used for the 2nd layer's upside-down
     * platforms and the 5th layer's inverted trees): y is the shelf underside
     * at the anchor centre, radius is the hanging body's radius.
     */
    private CellDisc hangingDiscAt(int x, int z, int layerBottomY, int roughness, int shelfSalt) {
        int cell = 56;
        int cellX = Math.floorDiv(x, cell);
        int cellZ = Math.floorDiv(z, cell);
        long h = Mth.getSeed(cellX * 71 - 5, cellZ * 97 + 11, (int) (0x1A7EL ^ layoutSeed));
        if (Math.floorMod(h, 100L) >= 45) return null;
        int centerX = cellX * cell + 10 + (int) Math.floorMod(h >> 8, 36L);
        int centerZ = cellZ * cell + 10 + (int) Math.floorMod(h >> 16, 36L);
        int radius = 9 + (int) Math.floorMod(h >> 24, 10L);
        int shelfTopY = layerBottomY + surfaceOffset(centerX, centerZ, shelfSalt, roughness);
        int attachY = AbyssTerrainProfile.shelfUndersideAttachmentY(shelfTopY, 6);
        return new CellDisc(centerX, centerZ, attachY, radius, null);
    }

    /** Small inverted-tree anchor beneath a 2nd-layer wall ledge. */
    private CellDisc ledgeTreeAt(int x, int z) {
        int cell = 40;
        int cellX = Math.floorDiv(x, cell);
        int cellZ = Math.floorDiv(z, cell);
        long h = Mth.getSeed(cellX * 13 + 3, cellZ * 29 - 7, (int) (0x7EE5L ^ layoutSeed));
        if (Math.floorMod(h, 100L) >= 42) return null;
        int centerX = cellX * cell + 6 + (int) Math.floorMod(h >> 8, 28L);
        int centerZ = cellZ * cell + 6 + (int) Math.floorMod(h >> 16, 28L);
        int radius = 4 + (int) Math.floorMod(h >> 24, 4L);
        return new CellDisc(centerX, centerZ, 0, radius, null);
    }

    private static void setLocal(ChunkAccess chunk, BlockPos.MutableBlockPos pos,
                                 int x, int y, int z, BlockState state) {
        ChunkPos cp = chunk.getPos();
        if (x < cp.getMinBlockX() || x > cp.getMaxBlockX()
                || z < cp.getMinBlockZ() || z > cp.getMaxBlockZ()) return;
        setIfInChunk(chunk, pos, x, y, z, state);
    }

    private static BlockState persistentLeaves(BlockState leaves) {
        return leaves.hasProperty(LeavesBlock.PERSISTENT)
                ? leaves.setValue(LeavesBlock.PERSISTENT, true)
                : leaves;
    }

    private int lilyStemLength(CellDisc disc, int layerThickness) {
        int maxLength = Math.max(24, Math.min(192, layerThickness / 3));
        int minLength = Math.max(16, Math.min(maxLength, layerThickness / 8));
        long seed = Mth.getSeed(disc.centerX() * 31 + 17, disc.centerZ() * 47 - 9,
                (int) (layoutSeed ^ 0x11_1E5L));
        return minLength + (int) Math.floorMod(seed, (long) maxLength - minLength + 1L);
    }

    /** Support spokes directly under lily-pad canopies; the persistent leaves are a safety net. */
    private static boolean lilyBranchAt(double dx, double dz, int radius) {
        int ax = (int) Math.round(Math.abs(dx));
        int az = (int) Math.round(Math.abs(dz));
        double distance = Math.hypot(dx, dz);
        boolean cardinal = (ax <= 1 && az >= 2 && az <= radius - 1)
                || (az <= 1 && ax >= 2 && ax <= radius - 1);
        boolean diagonal = Math.abs(ax - az) <= 1 && ax >= 2 && distance <= radius - 1.0;
        return cardinal || diagonal;
    }

    /** Radial branches tying the Giant Porta Tree's very wide crown to its 3x3 trunk. */
    private static boolean portaBranchAt(double dx, double dz) {
        int ax = (int) Math.round(Math.abs(dx));
        int az = (int) Math.round(Math.abs(dz));
        double distance = Math.hypot(dx, dz);
        boolean cardinal = (ax <= 1 && az >= 2 && az <= 22)
                || (az <= 1 && ax >= 2 && ax <= 22);
        boolean diagonal = Math.abs(ax - az) <= 1 && ax >= 2 && distance <= 22.0;
        return cardinal || diagonal;
    }

    private void placeCanopyTree(ChunkAccess chunk, BlockPos.MutableBlockPos pos,
                                 int x, int z, int baseY, int trunkH, int canopyR,
                                 BlockState trunk, BlockState leaves) {
        leaves = persistentLeaves(leaves);
        for (int y = baseY + 1; y <= baseY + trunkH; y++) setLocal(chunk, pos, x, y, z, trunk);
        int topY = baseY + trunkH;
        for (int distance = 1; distance < canopyR; distance++) {
            setLocal(chunk, pos, x + distance, topY - 1, z, trunk);
            setLocal(chunk, pos, x - distance, topY - 1, z, trunk);
            setLocal(chunk, pos, x, topY - 1, z + distance, trunk);
            setLocal(chunk, pos, x, topY - 1, z - distance, trunk);
        }
        for (int layer = 0; layer <= 3; layer++) {
            int r = canopyR - (layer == 3 ? 2 : layer == 2 ? 1 : 0);
            int ly = topY + layer;
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    double d = Math.sqrt((double) dx * dx + (double) dz * dz);
                    if (d > r) continue;
                    if (layer == 0 && d > r - 1.5) continue;
                    setLocal(chunk, pos, x + dx, ly, z + dz, leaves);
                }
            }
        }
    }

    /** Seeker Camp: platform, tents, campfire and the Giant Porta Tree crown. */
    private void placeSeekerCamp(ChunkAccess chunk, BlockPos.MutableBlockPos pos,
                                 int x, int z, int layerBottomY, int roughness) {
        int cx = campCenterX;
        int cz = campCenterZ;
        double dx = x - cx;
        double dz = z - cz;
        double dist = Math.sqrt(dx * dx + dz * dz);
        if (dist > 26) return;

        int campFloorY = layerBottomY + surfaceOffset(cx, cz, 2, roughness);

        if (Math.abs(x - cx) <= 1 && Math.abs(z - cz) <= 1) {
            fillBand(chunk, pos, x, z, campFloorY + 1, campFloorY + 56,
                    Blocks.DARK_OAK_LOG.defaultBlockState());
        }
        if (dist <= 24) {
            int droop = (int) (dist / 24.0 * 5.0);
            int crownY = campFloorY + 58 - droop;
            BlockState leaves = islandDetailNoise.getValue(x * 0.5, 2.2, z * 0.5) > 0.35
                    ? Blocks.AZALEA_LEAVES.defaultBlockState()
                    : Blocks.DARK_OAK_LEAVES.defaultBlockState();
            fillBand(chunk, pos, x, z, crownY, crownY - 1, persistentLeaves(leaves));
            if (portaBranchAt(dx, dz)) {
                fillBand(chunk, pos, x, z, crownY - 2, crownY - 3,
                        Blocks.DARK_OAK_LOG.defaultBlockState());
            }
        }
        if (dist < 20) {
            fillBand(chunk, pos, x, z, campFloorY, campFloorY - 1,
                    Blocks.OAK_PLANKS.defaultBlockState());
        }
        double tentA = Math.hypot(x - (cx + 10), z - (cz + 6));
        if (tentA < 6) {
            int h = 1 + (int) Math.round(4 * (1 - tentA / 6));
            fillBand(chunk, pos, x, z, campFloorY + 1, campFloorY + h,
                    Blocks.RED_WOOL.defaultBlockState());
        }
        double tentB = Math.hypot(x - (cx - 9), z - (cz - 5));
        if (tentB < 6) {
            int h = 1 + (int) Math.round(4 * (1 - tentB / 6));
            fillBand(chunk, pos, x, z, campFloorY + 1, campFloorY + h,
                    Blocks.WHITE_WOOL.defaultBlockState());
        }
        if (dist < 1.6) {
            setIfInChunk(chunk, pos, x, campFloorY + 1, z, Blocks.CAMPFIRE.defaultBlockState());
        } else if (dist < 3.2) {
            setIfInChunk(chunk, pos, x, campFloorY + 1, z, Blocks.OAK_LOG.defaultBlockState());
        }
        if (x == cx + 3 && z == cz + 3) {
            setIfInChunk(chunk, pos, x, campFloorY + 1, z, Blocks.CHEST.defaultBlockState());
        }
        if (dist >= 18.5 && dist < 20 && Math.floorMod(x * 3 + z * 5, 4) == 0) {
            setIfInChunk(chunk, pos, x, campFloorY + 1, z, Blocks.OAK_FENCE.defaultBlockState());
        }
    }

    private int spawnCenterX() {
        double largestMouth = settings.baseRadius() + AbyssTerrainProfile.openingDeviation(
                settings.baseRadius(), settings.surfaceNoise(), settings.islandRadius(), settings.wallThickness());
        return (int) Math.ceil(largestMouth + settings.wallThickness() + spawnPadRadius() + 16.0);
    }

    /** Radius of the small spawn safety area; derived from the configured wall thickness. */
    private int spawnPadRadius() {
        return Mth.clamp(settings.wallThickness(), 24, 64);
    }

    private boolean onSpawnPad(int x, int z) {
        int dx = x - spawnCenterX();
        int pad = spawnPadRadius();
        return (double) dx * dx + (double) z * z <= (double) pad * pad;
    }

    private List<OceanIsland> createOceanIslands(long seed) {
        if (!settings.generateOceanIslands() || settings.oceanIslandCount() <= 0) return List.of();

        RandomSource random = RandomSource.create(seed ^ 0x0CE4A51A9L);
        List<OceanIsland> placed = new ArrayList<>(settings.oceanIslandCount());
        int outerLimit = (int) (WORLD_BORDER_SIZE / 2.0) - settings.oceanIslandMaxRadius() - 16;
        int attempts = Math.max(256, settings.oceanIslandCount() * 256);
        for (int attempt = 0; attempt < attempts && placed.size() < settings.oceanIslandCount(); attempt++) {
            int radius = settings.oceanIslandMinRadius()
                    + random.nextInt(settings.oceanIslandMaxRadius() - settings.oceanIslandMinRadius() + 1);
            int x = random.nextInt(outerLimit * 2 + 1) - outerLimit;
            int z = random.nextInt(outerLimit * 2 + 1) - outerLimit;
            double centerDistance = Math.sqrt((double) x * x + (double) z * z);
            if (centerDistance < settings.islandRadius() + settings.oceanIslandMinDistance() + radius) continue;

            boolean overlaps = false;
            for (OceanIsland other : placed) {
                double dx = (double) x - other.x();
                double dz = (double) z - other.z();
                double minDistance = radius + other.radius() + settings.oceanIslandSpacing();
                if (dx * dx + dz * dz < minDistance * minDistance) {
                    overlaps = true;
                    break;
                }
            }
            if (!overlaps) placed.add(new OceanIsland(x, z, radius));
        }
        if (placed.size() < settings.oceanIslandCount()) {
            LOGGER.warn("Abyss: Nur {} von {} Ozeaninseln passten mit den eingestellten Größen/Abständen in die WorldBorder",
                    placed.size(), settings.oceanIslandCount());
        }
        return List.copyOf(placed);
    }

    private OceanIsland oceanIslandAt(int x, int z) {
        for (OceanIsland island : oceanIslands) {
            long dx = (long) x - island.x();
            long dz = (long) z - island.z();
            if (dx * dx + dz * dz <= (long) island.radius() * island.radius()) return island;
        }
        return null;
    }

    private double maxWorldRadius() {
        return WORLD_BORDER_SIZE / Math.sqrt(2.0);
    }

    /** Leave a little sky above the highest generated island peaks for clouds/building. */
    private static int maxTerrainY() {
        return WORLD_MAX_Y - 32;
    }

    private int islandSurfaceY(int x, int z) {
        double radius = Math.sqrt((double) x * x + (double) z * z);
        double variation = 0.55 + settings.surfaceNoise();
        // Input scales account for NormalNoise's internal 2^firstOctave scaling:
        // macro (-7) ~230-block features, detail (-5) ~90 blocks, ridge (-6) ~60.
        double macro = islandMacroNoise.getValue(x * 0.55, 0.0, z * 0.55);
        double detail = islandDetailNoise.getValue(x * 0.35, 0.0, z * 0.35);
        double ridgeSample = islandRidgeNoise.getValue(x * 1.1, 0.0, z * 1.1);
        double ridge = Math.max(0.0, 1.0 - Math.abs(ridgeSample) * 1.6);
        ridge *= ridge;
        double mountainY = AbyssTerrainProfile.mountainHeight(
                SURFACE_Y, settings.baseRadius(), variation, macro, detail, ridge);

        double coastWidth = Mth.clamp(settings.islandRadius() * 0.18, 256.0, 1600.0);
        double coastRadius = radius + islandDetailNoise.getValue(x * 0.06, 0.0, z * 0.06) * 70.0;
        double coast = Mth.clamp((settings.islandRadius() - coastRadius) / coastWidth, 0.0, 1.0);
        coast = coast * coast * (3.0 - 2.0 * coast);
        double coastY = SEA_LEVEL + 1.0;
        int terrainY = (int) Math.round(coastY + (mountainY - coastY) * coast);
        terrainY = Mth.clamp(terrainY, SEA_LEVEL + 1, maxTerrainY());

        // Break up flat clamp plateaus with small-scale surface roughness.
        terrainY += (int) Math.round(islandDetailNoise.getValue(x * 2.2, 4.4, z * 2.2) * 4.0);
        terrainY = Mth.clamp(terrainY, SEA_LEVEL + 1, maxTerrainY());

        // Depress only the local terrain next to the mouth. The earlier radial
        // Gaussian added a raised donut ridge, while this bounded blend returns
        // to each column's actual terrain without creating a fixed-height ring.
        double rimOpening = openingRadiusAt(x, z, 0);
        double rimDist = radius - rimOpening;
        double craterBlendWidth = AbyssTerrainProfile.craterBlendWidth(settings.baseRadius());
        if (rimDist < craterBlendWidth) {
            double lipNoise = macro * 14.0 * variation + detail * 5.0 * variation;
            double lipY = Math.min(terrainY, SURFACE_Y + 18.0 + lipNoise);
            terrainY = (int) Math.round(AbyssTerrainProfile.craterSurfaceY(
                    terrainY, lipY, rimDist, craterBlendWidth));
        }
        // No artificial spawn plateau: the player starts on the real, gently
        // rolling island surface (onSpawnPad only guarantees terrain exists).
        return terrainY;
    }

    /** Surface block by elevation: gravel beach, grassland, bare rock only on high peaks. */
    private BlockState surfaceBlockFor(int top, int x, int z) {
        if (top <= SEA_LEVEL + 2) return Blocks.GRAVEL.defaultBlockState();
        int rockyLine = SURFACE_Y + 70 + (int) Math.round(settings.surfaceNoise() * 40.0);
        if (top >= rockyLine) return Blocks.STONE.defaultBlockState();
        if (islandDetailNoise.getValue(x * 0.8, 3.3, z * 0.8) > 0.45) {
            return Blocks.DIRT.defaultBlockState();
        }
        return palette(0).surface();
    }

    private int oceanFloorY(int x, int z) {
        return OCEAN_FLOOR_Y
                + (int) Math.round(islandDetailNoise.getValue(x * 0.55, 9.1, z * 0.55) * 5.0);
    }

    private void fillOceanColumn(ChunkAccess chunk, BlockPos.MutableBlockPos pos, int x, int z) {
        int floorY = oceanFloorY(x, z);
        fillBand(chunk, pos, x, z, SEA_LEVEL, floorY + 1, Blocks.WATER.defaultBlockState());
        fillBand(chunk, pos, x, z, floorY, floorY - 12, Blocks.GRAVEL.defaultBlockState());
        fillBand(chunk, pos, x, z, floorY - 13, floorY - 13,
                Blocks.BEDROCK.defaultBlockState());
    }

    private void fillOceanIslandColumn(ChunkAccess chunk, BlockPos.MutableBlockPos pos,
                                       int x, int z, OceanIsland island) {
        int top = oceanIslandSurfaceY(x, z, island);
        double dx = (double) x - island.x();
        double dz = (double) z - island.z();
        double interior = Mth.clamp(1.0 - Math.sqrt(dx * dx + dz * dz) / island.radius(), 0.0, 1.0);
        int thickness = 18 + (int) Math.round(interior * 42.0);
        BlockState surface = surfaceBlockFor(top, x, z);
        fillBand(chunk, pos, x, z, top, top - 3, surface);
        fillBand(chunk, pos, x, z, top - 4, top - 9, palette(0).filler());
        fillBand(chunk, pos, x, z, top - 10, Math.min(top - thickness, OCEAN_FLOOR_Y - 12),
                palette(0).deep());
    }

    private int oceanIslandSurfaceY(int x, int z, OceanIsland island) {
        double dx = (double) x - island.x();
        double dz = (double) z - island.z();
        double interior = Mth.clamp(1.0 - Math.sqrt(dx * dx + dz * dz) / island.radius(), 0.0, 1.0);
        double macro = islandMacroNoise.getValue((x + island.x()) * 0.55, 0.0, (z + island.z()) * 0.55);
        double detail = islandDetailNoise.getValue(x * 0.35, 0.0, z * 0.35);
        double ridgeSample = islandRidgeNoise.getValue(x * 1.1, 0.0, z * 1.1);
        double ridge = Math.max(0.0, 1.0 - Math.abs(ridgeSample) * 2.2);
        double uplift = interior * (42.0 + macro * 16.0 + detail * 8.0 + ridge * 54.0);
        return Mth.clamp((int) Math.round(SEA_LEVEL + 1.0 + uplift), SEA_LEVEL + 1, SURFACE_Y - 1);
    }

    private record OceanIsland(int x, int z, int radius) {}

    private static NormalNoise noise(long seed, long salt, int firstOctave, double... amplitudes) {
        return NormalNoise.create(RandomSource.create(seed ^ salt), firstOctave, amplitudes);
    }

    private int surfaceOffset(int x, int z, int salt, int amplitude) {
        if (amplitude <= 0) return 0;
        double n = islandDetailNoise.getValue(x * 0.8, salt * 7.31, z * 0.8);
        return (int) Math.round(n * amplitude);
    }

    /**
     * Fill the island's near-surface mass, clipping it against the shaft profile
     * at depth. Without this cut, the shallow mountain core can project into a
     * wider part of the opening and look like a shelf cut through the landscape.
     */
    private void fillLandBand(ChunkAccess chunk, BlockPos.MutableBlockPos pos, int x, int z,
                              double radius, int top, int bottom, BlockState state, boolean caves) {
        int from = Math.max(Math.min(top, bottom), chunk.getMinY());
        int to = Math.min(Math.max(top, bottom), chunk.getMaxY() - 1);
        VerticalChunkStreaming.Window active = GENERATION_WINDOW.get();
        if (active != null) {
            from = Math.max(from, active.minY());
            to = Math.min(to, active.maxY() - 1);
        }
        if (from > to) return;

        int mode = landBandMode(radius, from, to);
        if (mode == 0) return;
        if (mode == 1) {
            if (caves) fillBandCaves(chunk, pos, x, z, from, to, state);
            else fillBand(chunk, pos, x, z, from, to, state);
            return;
        }

        for (int y = from; y <= to; y++) {
            int depth = Mth.clamp(SURFACE_Y - y, 0, settings.maxDepth());
            if (radius < openingRadiusAt(x, z, depth)) continue;
            if (caves && isCavePocket(x, y, z)) continue;
            setIfInChunk(chunk, pos, x, y, z, oreReplacement(state, x, y, z));
        }
    }

    private void fillLandBand(ArrayColumnWriter writer, int x, int z, double radius,
                              int top, int bottom, BlockState state, boolean caves) {
        int from = Math.max(Math.min(top, bottom), writer.minY);
        int to = Math.min(Math.max(top, bottom), writer.minY + writer.states.length - 1);
        if (from > to) return;

        int mode = landBandMode(radius, from, to);
        if (mode == 0) return;
        if (mode == 1) {
            if (caves) writer.fillCaves(x, z, from, to, state, this);
            else writer.fill(from, to, state);
            return;
        }

        for (int y = from; y <= to; y++) {
            int depth = Mth.clamp(SURFACE_Y - y, 0, settings.maxDepth());
            if (radius < openingRadiusAt(x, z, depth)) continue;
            if (caves && isCavePocket(x, y, z)) continue;
            writer.set(y, oreReplacement(state, x, y, z));
        }
    }

    /** 0 = entirely inside the shaft, 1 = safely outside it, 2 = test per block. */
    private int landBandMode(double radius, int fromY, int toY) {
        int shallowDepth = Mth.clamp(SURFACE_Y - toY, 0, settings.maxDepth());
        int deepDepth = Mth.clamp(SURFACE_Y - fromY, 0, settings.maxDepth());
        double shallowBase = openingBaseRadius(shallowDepth);
        double deepBase = openingBaseRadius(deepDepth);
        double deviation = AbyssTerrainProfile.openingDeviation(settings.baseRadius(), settings.surfaceNoise(),
                settings.islandRadius(), settings.wallThickness());
        double minimumOpening = Math.min(shallowBase, deepBase) - deviation;
        double maximumOpening = Math.max(shallowBase, deepBase) + deviation;
        if (radius < minimumOpening) return 0;
        if (radius >= maximumOpening) return 1;
        return 2;
    }

    private void fillShaftWall(ChunkAccess chunk, BlockPos.MutableBlockPos pos, int x, int z,
                               double radius, int startDepth, int endDepth, Palette palette) {
        int layerTopY = SURFACE_Y - startDepth;
        int layerBottomY = SURFACE_Y - endDepth;
        int from = Math.max(layerBottomY, chunk.getMinY());
        int to = Math.min(layerTopY, chunk.getMaxY() - 1);
        VerticalChunkStreaming.Window active = GENERATION_WINDOW.get();
        if (active != null) {
            from = Math.max(from, active.minY());
            to = Math.min(to, active.maxY() - 1);
        }
        if (from > to) return;

        int thickness = settings.wallThickness();
        int maxRoughness = Math.min(3, thickness / 10);
        double maximumShoulder = startDepth == 0
                ? AbyssTerrainProfile.craterBlendWidth(settings.baseRadius()) : 0.0;
        double deviation = AbyssTerrainProfile.openingDeviation(settings.baseRadius(), settings.surfaceNoise(),
                settings.islandRadius(), thickness);
        double baseAtTop = openingBaseRadius(startDepth);
        double baseAtBottom = openingBaseRadius(endDepth);
        if (radius < Math.min(baseAtTop, baseAtBottom) - deviation
                || radius > Math.max(baseAtTop, baseAtBottom) + deviation
                + thickness + maxRoughness + maximumShoulder) return;
        int firstSegment = Math.floorDiv(from, SHAFT_PROFILE_STEP) * SHAFT_PROFILE_STEP;
        for (int segment = firstSegment; segment <= to; segment += SHAFT_PROFILE_STEP) {
            int lowY = Math.max(from, segment);
            int highY = Math.min(to, segment + SHAFT_PROFILE_STEP - 1);
            int lowDepth = Mth.clamp(SURFACE_Y - lowY, startDepth, endDepth);
            int highDepth = Mth.clamp(SURFACE_Y - highY, startDepth, endDepth);
            double lowInner = openingRadiusAt(x, z, lowDepth);
            double highInner = openingRadiusAt(x, z, highDepth);
            double minInner = Math.min(lowInner, highInner);
            double maxInner = Math.max(lowInner, highInner);
            double shoulderProgress = (Math.min(lowDepth, highDepth) - startDepth)
                    / (double) Math.max(1, endDepth - startDepth);
            double segmentShoulder = startDepth == 0
                    ? AbyssTerrainProfile.taperedCraterShoulder(settings.baseRadius(), shoulderProgress) : 0.0;
            if (radius < minInner || radius > maxInner + thickness + maxRoughness + segmentShoulder) continue;

            int middleDepth = (lowDepth + highDepth) / 2;
            double roughness = Math.max(0.0,
                    islandDetailNoise.getValue(x * 0.3, middleDepth * 0.05, z * 0.3)) * maxRoughness;
            for (int y = lowY; y <= highY; y++) {
                double progress = highY == lowY ? 0.5 : (y - lowY) / (double) (highY - lowY);
                double inner = AbyssTerrainProfile.lerp(lowInner, highInner, progress);
                double depthProgress = (Mth.clamp(SURFACE_Y - y, startDepth, endDepth) - startDepth)
                        / (double) Math.max(1, endDepth - startDepth);
                double shoulder = startDepth == 0
                        ? AbyssTerrainProfile.taperedCraterShoulder(settings.baseRadius(), depthProgress) : 0.0;
                if (radius < inner || radius > inner + thickness + shoulder + roughness) continue;
                if (y != layerTopY && isCavePocket(x, y, z)) continue;
                BlockState rock = y == layerTopY ? palette.surface() : palette.deep();
                setIfInChunk(chunk, pos, x, y, z, oreReplacement(rock, x, y, z));
            }
        }
    }

    private void fillShaftWall(ArrayColumnWriter writer, int x, int z, double radius,
                               int startDepth, int endDepth, Palette palette) {
        int layerTopY = SURFACE_Y - startDepth;
        int layerBottomY = SURFACE_Y - endDepth;
        int from = Math.max(layerBottomY, writer.minY);
        int to = Math.min(layerTopY, writer.minY + writer.states.length - 1);
        if (from > to) return;

        int thickness = settings.wallThickness();
        int maxRoughness = Math.min(3, thickness / 10);
        double maximumShoulder = startDepth == 0
                ? AbyssTerrainProfile.craterBlendWidth(settings.baseRadius()) : 0.0;
        double deviation = AbyssTerrainProfile.openingDeviation(settings.baseRadius(), settings.surfaceNoise(),
                settings.islandRadius(), thickness);
        double baseAtTop = openingBaseRadius(startDepth);
        double baseAtBottom = openingBaseRadius(endDepth);
        if (radius < Math.min(baseAtTop, baseAtBottom) - deviation
                || radius > Math.max(baseAtTop, baseAtBottom) + deviation
                + thickness + maxRoughness + maximumShoulder) return;
        int firstSegment = Math.floorDiv(from, SHAFT_PROFILE_STEP) * SHAFT_PROFILE_STEP;
        for (int segment = firstSegment; segment <= to; segment += SHAFT_PROFILE_STEP) {
            int lowY = Math.max(from, segment);
            int highY = Math.min(to, segment + SHAFT_PROFILE_STEP - 1);
            int lowDepth = Mth.clamp(SURFACE_Y - lowY, startDepth, endDepth);
            int highDepth = Mth.clamp(SURFACE_Y - highY, startDepth, endDepth);
            double lowInner = openingRadiusAt(x, z, lowDepth);
            double highInner = openingRadiusAt(x, z, highDepth);
            double minInner = Math.min(lowInner, highInner);
            double maxInner = Math.max(lowInner, highInner);
            double shoulderProgress = (Math.min(lowDepth, highDepth) - startDepth)
                    / (double) Math.max(1, endDepth - startDepth);
            double segmentShoulder = startDepth == 0
                    ? AbyssTerrainProfile.taperedCraterShoulder(settings.baseRadius(), shoulderProgress) : 0.0;
            if (radius < minInner || radius > maxInner + thickness + maxRoughness + segmentShoulder) continue;

            int middleDepth = (lowDepth + highDepth) / 2;
            double roughness = Math.max(0.0,
                    islandDetailNoise.getValue(x * 0.3, middleDepth * 0.05, z * 0.3)) * maxRoughness;
            for (int y = lowY; y <= highY; y++) {
                double progress = highY == lowY ? 0.5 : (y - lowY) / (double) (highY - lowY);
                double inner = AbyssTerrainProfile.lerp(lowInner, highInner, progress);
                double depthProgress = (Mth.clamp(SURFACE_Y - y, startDepth, endDepth) - startDepth)
                        / (double) Math.max(1, endDepth - startDepth);
                double shoulder = startDepth == 0
                        ? AbyssTerrainProfile.taperedCraterShoulder(settings.baseRadius(), depthProgress) : 0.0;
                if (radius < inner || radius > inner + thickness + shoulder + roughness) continue;
                if (y != layerTopY && isCavePocket(x, y, z)) continue;
                writer.set(y, y == layerTopY ? palette.surface() : palette.deep());
            }
        }
    }

    /** Like fillBand, but skips cave pockets carved by ridge noise (density from settings). */
    private void fillBandCaves(ChunkAccess chunk, BlockPos.MutableBlockPos pos, int x, int z,
                               int top, int bottom, BlockState state) {
        int from = Math.min(top, bottom);
        int to = Math.max(top, bottom);
        from = Math.max(from, chunk.getMinY());
        to = Math.min(to, chunk.getMaxY() - 1);
        VerticalChunkStreaming.Window active = GENERATION_WINDOW.get();
        if (active != null) {
            from = Math.max(from, active.minY());
            to = Math.min(to, active.maxY() - 1);
        }
        if (from > to) return;
        for (int y = from; y <= to; y++) {
            if (isCavePocket(x, y, z)) continue;
            setIfInChunk(chunk, pos, x, y, z, oreReplacement(state, x, y, z));
        }
    }

    private void fillBand(ChunkAccess chunk, BlockPos.MutableBlockPos pos, int x, int z,
                          int top, int bottom, BlockState state) {
        int from = Math.min(top, bottom);
        int to = Math.max(top, bottom);
        from = Math.max(from, chunk.getMinY());
        to = Math.min(to, chunk.getMaxY() - 1);
        VerticalChunkStreaming.Window active = GENERATION_WINDOW.get();
        if (active != null) {
            from = Math.max(from, active.minY());
            to = Math.min(to, active.maxY() - 1);
        }
        if (from > to) return;
        for (int y = from; y <= to; y++) {
            setIfInChunk(chunk, pos, x, y, z, oreReplacement(state, x, y, z));
        }
    }

    private static void setIfInChunk(ChunkAccess chunk, BlockPos.MutableBlockPos pos,
                                     int x, int y, int z, BlockState state) {
        VerticalChunkStreaming.Window active = GENERATION_WINDOW.get();
        if (active != null && (y < active.minY() || y >= active.maxY())) return;
        chunk.setBlockState(pos.set(x, y, z), state, 3);
    }

    private static Palette palette(int layer) {
        return switch (layer) {
            case 0 -> new Palette(Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.DIRT.defaultBlockState(), Blocks.STONE.defaultBlockState());
            case 1 -> new Palette(Blocks.PODZOL.defaultBlockState(), Blocks.ROOTED_DIRT.defaultBlockState(), Blocks.MOSSY_COBBLESTONE.defaultBlockState());
            case 2 -> new Palette(Blocks.STONE.defaultBlockState(), Blocks.ANDESITE.defaultBlockState(), Blocks.DEEPSLATE.defaultBlockState());
            case 3 -> new Palette(Blocks.MOSS_BLOCK.defaultBlockState(), Blocks.MUD.defaultBlockState(), Blocks.TUFF.defaultBlockState());
            case 4 -> new Palette(Blocks.GRAVEL.defaultBlockState(), Blocks.CLAY.defaultBlockState(), Blocks.DEEPSLATE.defaultBlockState());
            case 5 -> new Palette(Blocks.POLISHED_DEEPSLATE.defaultBlockState(), Blocks.DEEPSLATE_BRICKS.defaultBlockState(), Blocks.DEEPSLATE.defaultBlockState());
            default -> new Palette(Blocks.OBSIDIAN.defaultBlockState(), Blocks.BLACKSTONE.defaultBlockState(), Blocks.CRYING_OBSIDIAN.defaultBlockState());
        };
    }

    @Override
    public void applyCarvers(WorldGenRegion region, long seed, RandomState randomState,
                             net.minecraft.world.level.biome.BiomeManager biomeManager,
                             StructureManager structureManager, ChunkAccess chunk) {
        // Abyss caves are authored per layer; do not run the ordinary full-height carver set.
    }

    @Override
    public void buildSurface(WorldGenRegion region, StructureManager structureManager,
                             RandomState randomState, ChunkAccess chunk) {
        // Layer shelves already have their surface blocks.
    }

    @Override
    public void createStructures(RegistryAccess registryAccess, ChunkGeneratorStructureState structureState,
                                 StructureManager structureManager, ChunkAccess chunk,
                                 StructureTemplateManager templateManager, ResourceKey<Level> levelKey) {
        ChunkPos chunkPos = chunk.getPos();
        FunnyModLogger.logChunkLoad("ABYSS", chunkPos.x(), chunkPos.z(), "createStructures() gestartet");
        
        if (settings.enableStructures()) {
            super.createStructures(registryAccess, structureState, structureManager, chunk, templateManager, levelKey);
            FunnyModLogger.logChunkLoad("ABYSS", chunkPos.x(), chunkPos.z(), "Strukturen generiert");
        } else {
            FunnyModLogger.logChunkLoad("ABYSS", chunkPos.x(), chunkPos.z(), "Strukturen deaktiviert");
        }
    }

    @Override
    public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager structureManager) {
        ChunkPos chunkPos = chunk.getPos();
        FunnyModLogger.logChunkLoad("ABYSS", chunkPos.x(), chunkPos.z(), "applyBiomeDecoration() gestartet");
        
        if (settings.enableStructures()) super.applyBiomeDecoration(level, chunk, structureManager);
        
        FunnyModLogger.logChunkLoad("ABYSS", chunkPos.x(), chunkPos.z(), "Biome Dekoration abgeschlossen");
    }

    @Override
    public void spawnOriginalMobs(WorldGenRegion region) {
        // Natural mob spawning uses the mapped biome after chunk generation.
    }

    @Override
    public int getSeaLevel() {
        return SEA_LEVEL;
    }

    @Override
    public int getMinY() {
        return WORLD_MIN_Y;
    }

    @Override
    public int getGenDepth() {
        return WORLD_HEIGHT;
    }

    @Override
    public int getSpawnHeight(LevelHeightAccessor level) {
        return Mth.clamp(spawnPosition().getY(), level.getMinY() + 1, level.getMaxY() - 1);
    }

    @Override
    public int getBaseHeight(int x, int z, Heightmap.Types type,
                             LevelHeightAccessor level, RandomState randomState) {
        double radius = Math.sqrt((double) x * x + (double) z * z);
        if (radius > settings.islandRadius()) {
            OceanIsland island = oceanIslandAt(x, z);
            if (island != null) {
                return Mth.clamp(oceanIslandSurfaceY(x, z, island) + 1,
                        level.getMinY(), level.getMaxY() - 1);
            }
            if (radius <= maxWorldRadius()) {
                boolean oceanFloor = type == Heightmap.Types.OCEAN_FLOOR_WG
                        || type == Heightmap.Types.OCEAN_FLOOR;
                int y = oceanFloor ? OCEAN_FLOOR_Y + 1 : SEA_LEVEL + 1;
                return Mth.clamp(y, level.getMinY(), level.getMaxY() - 1);
            }
            return level.getMinY();
        }
        if (radius >= openingRadiusAt(x, z, 0) || onSpawnPad(x, z)) {
            return Mth.clamp(islandSurfaceY(x, z) + 1, level.getMinY(), level.getMaxY() - 1);
        }
        for (var layer : AbyssLayers.ALL) {
            int depth = layer.endDepth(settings.maxDepth());
            if (radius > openingRadiusAt(x, z, depth) + settings.wallThickness() + 256.0) {
                return Mth.clamp(SURFACE_Y - depth + 1, level.getMinY(), level.getMaxY() - 1);
            }
        }
        return level.getMinY();
    }

    @Override
    public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor level, RandomState randomState) {
        int minY = level.getMinY();
        BlockState[] states = new BlockState[level.getHeight()];
        Arrays.fill(states, Blocks.AIR.defaultBlockState());
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        generateColumn(new ArrayColumnWriter(states, minY), pos, x, z);
        return new NoiseColumn(minY, states);
    }

    private void generateColumn(ArrayColumnWriter writer, BlockPos.MutableBlockPos pos, int x, int z) {
        // This path is kept intentionally separate from ChunkAccess writes; height queries are uncommon.
        double radius = Math.sqrt((double) x * x + (double) z * z);
        if (radius > maxWorldRadius()) return;
        if (radius > settings.islandRadius()) {
            OceanIsland island = oceanIslandAt(x, z);
            if (island != null) {
                int top = oceanIslandSurfaceY(x, z, island);
                double dx = (double) x - island.x();
                double dz = (double) z - island.z();
                double interior = Mth.clamp(1.0 - Math.sqrt(dx * dx + dz * dz) / island.radius(), 0.0, 1.0);
                int thickness = 18 + (int) Math.round(interior * 42.0);
                BlockState surface = surfaceBlockFor(top, x, z);
        writer.fill(top, top - 3, surface);
        writer.fill(top - 4, top - 9, palette(0).filler());
        writer.fill(top - 10, Math.min(top - thickness, OCEAN_FLOOR_Y - 12), palette(0).deep());
                return;
            }
            int oceanFloor = oceanFloorY(x, z);
            writer.fill(SEA_LEVEL, oceanFloor + 1, Blocks.WATER.defaultBlockState());
            writer.fill(oceanFloor, oceanFloor - 12, Blocks.GRAVEL.defaultBlockState());
            writer.fill(oceanFloor - 13, oceanFloor - 13, Blocks.BEDROCK.defaultBlockState());
            return;
        }
        int top = islandSurfaceY(x, z);
        int mountainThickness = 48 + Math.max(0, (top - SEA_LEVEL) / 3);
        if (radius >= openingRadiusAt(x, z, 0) || onSpawnPad(x, z)) {
            BlockState surface = surfaceBlockFor(top, x, z);
            fillLandBand(writer, x, z, radius, top, top - 3, surface, false);
            fillLandBand(writer, x, z, radius, top - 4, top - 10, palette(0).filler(), false);
            fillLandBand(writer, x, z, radius, top - 11, top - mountainThickness,
                    palette(0).deep(), true);
            if (top < 4 && islandMacroNoise.getValue(x * 0.05, 8.8, z * 0.05) > 0.55) {
                writer.fill(top + 2, top + 1, Blocks.WATER.defaultBlockState());
            }
        }
        fillIslandSubsoil(writer, x, z, radius,
                top - mountainThickness - 1,
                AbyssTerrainProfile.islandSubsoilBottomY(SURFACE_Y, settings.maxDepth()));
        for (int i = 0; i < AbyssLayers.ALL.size(); i++) {
            var layer = AbyssLayers.ALL.get(i);
            int start = layer.startDepth(settings.maxDepth());
            int end = layer.endDepth(settings.maxDepth());
            double inner = openingRadiusAt(x, z, (start + end) / 2);
            int cliffBand = settings.wallThickness();
            double wallOuter = inner + cliffBand + Math.max(0.0,
                    islandDetailNoise.getValue(x * 0.3, (start + end) * 0.05, z * 0.3)) * 3.0;
            fillShaftWall(writer, x, z, radius, start, end, palette(i));
            if (i == 0 && radius >= inner - 2.0 && radius <= wallOuter + 2.0) {
                double angle = Math.atan2(z, x);
                for (double streamAngle : streamAngles) {
                    double diff = Math.abs(Math.atan2(Math.sin(angle - streamAngle),
                            Math.cos(angle - streamAngle)));
                    if (diff < 0.015) {
                        writer.fill(SURFACE_Y - 6, SURFACE_Y - 150,
                                Blocks.WATER.defaultBlockState());
                        break;
                    }
                }
            }
            if (i == 3 && radius >= inner - 2.0 && radius <= wallOuter + 2.0) {
                double angle = Math.atan2(z, x);
                for (double streamAngle : streamAngles) {
                    double diff = Math.abs(Math.atan2(Math.sin(angle - streamAngle - 1.7),
                            Math.cos(angle - streamAngle - 1.7)));
                    if (diff < 0.015) {
                        writer.fill(SURFACE_Y - start - 10, SURFACE_Y - end + 60,
                                Blocks.WATER.defaultBlockState());
                        break;
                    }
                }
            }
            if (i == 3 && radius > inner + cliffBand && radius <= inner + cliffBand + 340.0) {
                int shelfRoughness = Math.max(0, (int) Math.round(settings.layerTransitionWidth()
                        * settings.surfaceNoise()));
                int shelfFloorY = SURFACE_Y - end + surfaceOffset(x, z, i + 1, shelfRoughness);
                double shelfOuterLocal = inner + cliffBand + 256.0
                        + islandDetailNoise.getValue(x * 0.3, i * 9.1, z * 0.3) * 48.0;
                if (radius <= shelfOuterLocal) {
                    CellDisc goblet = gobletDiscAt(x, z, SURFACE_Y - end, shelfRoughness);
                    if (goblet != null) {
                        double gdx = x - goblet.centerX();
                        double gdz = z - goblet.centerZ();
                        double gdist = Math.sqrt(gdx * gdx + gdz * gdz);
                        if (gdist < 2.2) {
                            writer.fill(goblet.y() - 2, shelfFloorY + 1,
                                    Blocks.MUSHROOM_STEM.defaultBlockState());
                        }
                        if (gdist <= goblet.radius) {
                            double t = gdist / goblet.radius;
                            int discY = goblet.y() + (int) (t * t * 5.0);
                            writer.fill(discY, discY - 1, Blocks.MOSS_BLOCK.defaultBlockState());
                            writer.fill(discY - 2, discY - 3, Blocks.DIRT.defaultBlockState());
                            if (gdist < goblet.radius * 0.45) {
                                writer.fill(discY + 1, discY + 1, Blocks.WATER.defaultBlockState());
                            }
                        }
                    }
                    if (islandDetailNoise.getValue(x * 1.1, 3.3, z * 1.1) > 0.5) {
                        writer.fill(shelfFloorY + 1, shelfFloorY + 1, Blocks.OXEYE_DAISY.defaultBlockState());
                    }
                }
            }
            if (i == 5 && radius > inner + cliffBand && radius <= inner + cliffBand + 340.0) {
                int shelfRoughness = Math.max(0, (int) Math.round(settings.layerTransitionWidth()
                        * settings.surfaceNoise()));
                int shelfFloorY = SURFACE_Y - end + surfaceOffset(x, z, i + 1, shelfRoughness);
                double shelfOuterLocal = inner + cliffBand + 256.0
                        + islandDetailNoise.getValue(x * 0.3, i * 9.1, z * 0.3) * 48.0;
                if (radius <= shelfOuterLocal) {
                    if (islandDetailNoise.getValue(x * 0.55, 8.8, z * 0.55) > 0.68) {
                        int pillarH = 6 + Math.floorMod(x * 23 + z * 41, 15);
                        writer.fill(shelfFloorY + 1, shelfFloorY + pillarH,
                                Blocks.DEEPSLATE_BRICKS.defaultBlockState());
                    } else if (islandDetailNoise.getValue(x * 1.9, 5.5, z * 1.9) > 0.82) {
                        writer.fill(shelfFloorY + 1, shelfFloorY + 2, Blocks.BUDDING_AMETHYST.defaultBlockState());
                    }
                }
            }
            int floorY = SURFACE_Y - end + surfaceOffset(x, z, i + 1,
                    Math.max(0, (int) Math.round(settings.layerTransitionWidth() * settings.surfaceNoise())));
            double shelfOuter = inner + cliffBand + 256.0
                    + islandDetailNoise.getValue(x * 0.3, i * 9.1, z * 0.3) * 48.0;
            if (radius > inner + cliffBand && radius <= shelfOuter) {
                double shelfEdgeDist = shelfOuter - radius;
                writer.fill(floorY, floorY - 5, palette(i).surface());
                if (shelfEdgeDist > 3.0) {
                    writer.fill(floorY - 6, floorY - 24, palette(i).filler());
                }
                if (shelfEdgeDist > 7.0) {
                    writer.fill(floorY - 25, floorY - 40, palette(i).deep());
                }
            }
            if (i == 0 || i == 1) {
                int layerThickness = end - start;
                for (int step = 1; step <= 4; step++) {
                    int ledgeDepth = start + layerThickness * step / 5;
                    int ledgeY = SURFACE_Y - ledgeDepth + surfaceOffset(x, z, 20 + step,
                            Math.max(0, (int) Math.round(settings.layerTransitionWidth()
                                    * settings.surfaceNoise())));
                    double patch = ledgePatchSignal(x, z, step);
                    int ledgeIn = AbyssTerrainProfile.capLedgeReach(ledgeReach(patch), inner);
                    if (ledgeIn == 0) continue;
                    double ledgeOuter = inner + cliffBand + 160.0
                            + islandDetailNoise.getValue(x * 0.3, step * 7.7, z * 0.3) * 40.0;
                    if (radius >= inner - ledgeIn && radius <= ledgeOuter) {
                        fillGrassyLedge(writer, ledgeY, palette(i));
                    }
                    if (i == 1 && radius >= inner - 12.0 && radius <= ledgeOuter + 24.0) {
                        CellDisc lt = ledgeTreeAt(x, z);
                        if (lt != null) {
                            double ldx = x - lt.centerX();
                            double ldz = z - lt.centerZ();
                            double ldist = Math.sqrt(ldx * ldx + ldz * ldz);
                            int ledgeRoughness = Math.max(0, (int) Math.round(
                                    settings.layerTransitionWidth() * settings.surfaceNoise()));
                            int attachY = SURFACE_Y - ledgeDepth
                                    + surfaceOffset(lt.centerX(), lt.centerZ(), 20 + step, ledgeRoughness)
                                    - settings.ledgeThickness() - 1;
                            int drop = 8 + (int) Math.floorMod(
                                    Mth.getSeed(lt.centerX() * 3, lt.centerZ() * 3, 55), 14L);
                            int centerY = attachY - drop;
                            if (ldist < 1.8) {
                                writer.fill(attachY, centerY + 2,
                                        Blocks.DARK_OAK_LOG.defaultBlockState());
                            }
                            if (ldist <= lt.radius) {
                                int rimLift = (int) (ldist / lt.radius * 3.0);
                                int discY = centerY + rimLift;
                                writer.fill(discY + 1, discY + 1, Blocks.DIRT.defaultBlockState());
                                writer.fill(discY, discY, Blocks.GRASS_BLOCK.defaultBlockState());
                            }
                        }
                    }
                }
            }
            if (i == 1 && radius < inner + 48.0) {
                CellDisc disc = lilyDiscAt(x, z, SURFACE_Y - start, end - start);
                if (disc != null) {
                    double ddx = x - disc.centerX();
                    double ddz = z - disc.centerZ();
                    double dist = Math.sqrt(ddx * ddx + ddz * ddz);
                    if (dist <= disc.radius) {
                        int droop = (int) (dist / disc.radius * 4.0);
                        int discY = disc.y() - droop;
                        writer.fill(discY, discY - 1, disc.leaves());
                        if (lilyBranchAt(ddx, ddz, disc.radius())) {
                            writer.fill(discY - 2, discY - 3, Blocks.DARK_OAK_LOG.defaultBlockState());
                        }
                    }
                    if (dist < 2.5) {
                        int stemLength = lilyStemLength(disc, end - start);
                        writer.fill(disc.y() - 2, disc.y() - stemLength,
                                Blocks.DARK_OAK_LOG.defaultBlockState());
                    }
                }
            }
            if (i == 1 && radius > inner + cliffBand && radius <= shelfOuter) {
                int shelfRoughness = Math.max(0, (int) Math.round(settings.layerTransitionWidth()
                        * settings.surfaceNoise()));
                CellDisc hang = hangingDiscAt(x, z, SURFACE_Y - end, shelfRoughness, 2);
                if (hang != null) {
                    double ddx = x - hang.centerX();
                    double ddz = z - hang.centerZ();
                    double dist = Math.sqrt(ddx * ddx + ddz * ddz);
                    int drop = 24 + (int) Math.floorMod(
                            Mth.getSeed(hang.centerX(), hang.centerZ(), 77), 30L);
                    int centerY = hang.y() - drop;
                    if (dist < 2.2) {
                        writer.fill(hang.y(), centerY + 3,
                                Blocks.DARK_OAK_LOG.defaultBlockState());
                    }
                    if (dist <= hang.radius) {
                        int rimLift = (int) (dist / hang.radius * 4.0);
                        int discY = centerY + rimLift;
                        writer.fill(discY + 2, discY + 2, Blocks.DIRT.defaultBlockState());
                        writer.fill(discY + 1, discY + 1, Blocks.DIRT.defaultBlockState());
                        writer.fill(discY, discY, Blocks.GRASS_BLOCK.defaultBlockState());
                    }
                }
                // Seeker Camp footprint (platform + Porta trunk; details in main path)
                double campDist = Math.hypot(x - campCenterX, z - campCenterZ);
                if (campDist < 20) {
                    int campFloorY = SURFACE_Y - end + surfaceOffset(campCenterX, campCenterZ, 2, shelfRoughness);
                    writer.fill(campFloorY, campFloorY - 1, Blocks.OAK_PLANKS.defaultBlockState());
                    if (Math.abs(x - campCenterX) <= 1 && Math.abs(z - campCenterZ) <= 1) {
                        writer.fill(campFloorY + 1, campFloorY + 56, Blocks.DARK_OAK_LOG.defaultBlockState());
                    }
                }
                if (campDist <= 24.0) {
                    int campFloorY = SURFACE_Y - end + surfaceOffset(campCenterX, campCenterZ, 2, shelfRoughness);
                    int droop = (int) (campDist / 24.0 * 5.0);
                    int crownY = campFloorY + 58 - droop;
                    BlockState leaves = persistentLeaves(
                            islandDetailNoise.getValue(x * 0.5, 2.2, z * 0.5) > 0.35
                                    ? Blocks.AZALEA_LEAVES.defaultBlockState()
                                    : Blocks.DARK_OAK_LEAVES.defaultBlockState());
                    writer.fill(crownY, crownY - 1, leaves);
                    if (portaBranchAt(x - campCenterX, z - campCenterZ)) {
                        writer.fill(crownY - 2, crownY - 3, Blocks.DARK_OAK_LOG.defaultBlockState());
                    }
                }
                int wdx = x - waterfallX;
                int wdz = z - waterfallZ;
                if (wdx * wdx + wdz * wdz <= 6) {
                    writer.fill(SURFACE_Y - end + 30, SURFACE_Y - end - 280,
                            Blocks.WATER.defaultBlockState());
                }
            }
            if (i == 1 && radius > inner + cliffBand && radius <= inner + cliffBand + 256.0
                    && islandDetailNoise.getValue(x * 0.9, 4.4, z * 0.9) > 0.55) {
                int stem = 5 + Math.floorMod(x * 31 + z * 17, 7);
                writer.fill(floorY + 1, floorY + stem, Blocks.MUSHROOM_STEM.defaultBlockState());
                writer.fill(floorY + stem + 1, floorY + stem + 2,
                        Blocks.BROWN_MUSHROOM_BLOCK.defaultBlockState());
            }
            if (i == 4 && radius < inner) {
                writer.fill(SURFACE_Y - start - 24, SURFACE_Y - end + 120,
                        Blocks.WATER.defaultBlockState());
            }
            if (i == 4 && radius > inner + cliffBand && radius <= shelfOuter) {
                int shelfRoughness = Math.max(0, (int) Math.round(settings.layerTransitionWidth()
                        * settings.surfaceNoise()));
                CellDisc hang = hangingDiscAt(x, z, SURFACE_Y - end, shelfRoughness, 5);
                if (hang != null) {
                    double ddx = x - hang.centerX();
                    double ddz = z - hang.centerZ();
                    double dist = Math.sqrt(ddx * ddx + ddz * ddz);
                    int attachY = hang.y();
                    int trunkLen = 16 + (int) Math.floorMod(
                            Mth.getSeed(hang.centerX(), hang.centerZ(), 131), 18L);
                    int crownCenterY = attachY - trunkLen - 3;
                    int crownR = Math.max(5, hang.radius * 3 / 4);
                    if (dist < 2.4) {
                        writer.fill(attachY, crownCenterY + 2,
                                Blocks.DARK_OAK_LOG.defaultBlockState());
                    }
                    if (dist <= crownR) {
                        int dyMax = (int) Math.round(Math.sqrt(Math.max(0.0,
                                (double) crownR * crownR - dist * dist)) * 0.6);
                        BlockState leaves = islandDetailNoise.getValue(x * 0.5, 2.2, z * 0.5) > 0.4
                                ? Blocks.SPRUCE_LEAVES.defaultBlockState()
                                : Blocks.DARK_OAK_LEAVES.defaultBlockState();
                        writer.fill(crownCenterY + dyMax, crownCenterY - dyMax,
                                persistentLeaves(leaves));
                    }
                }
            }
        }
        int bottomY = SURFACE_Y - settings.maxDepth();
        if (radius <= settings.islandRadius()) {
            writer.fill(bottomY, bottomY - 2, Blocks.BEDROCK.defaultBlockState());
        }
    }

    @Override
    public void addDebugScreenInfo(List<String> info, RandomState randomState, BlockPos pos) {
        int depth = Mth.clamp(SURFACE_Y - pos.getY(), 0, settings.maxDepth());
        int layer = AbyssLayers.indexAtDepth(depth, settings.maxDepth());
        info.add("Abyss: " + AbyssLayers.ALL.get(layer).name());
        info.add("Abyss depth: " + depth + " / " + settings.maxDepth());
    }

    private record Palette(BlockState surface, BlockState filler, BlockState deep) {}

    private static final class ArrayColumnWriter {
        private final BlockState[] states;
        private final int minY;

        private ArrayColumnWriter(BlockState[] states, int minY) {
            this.states = states;
            this.minY = minY;
        }

        private void fill(int top, int bottom, BlockState state) {
            int from = Math.max(Math.min(top, bottom), minY);
            int to = Math.min(Math.max(top, bottom), minY + states.length - 1);
            for (int y = from; y <= to; y++) states[y - minY] = state;
        }

        private void set(int y, BlockState state) {
            if (y >= minY && y < minY + states.length) states[y - minY] = state;
        }

        private void fillCaves(int x, int z, int top, int bottom, BlockState state,
                               AbyssChunkGenerator generator) {
            int from = Math.max(Math.min(top, bottom), minY);
            int to = Math.min(Math.max(top, bottom), minY + states.length - 1);
            for (int y = from; y <= to; y++) {
                if (generator.isCavePocket(x, y, z)) continue;
                states[y - minY] = state;
            }
        }
    }

    private static final class AbyssBiomeSource extends BiomeSource {
        private final BiomeSource base;
        private final AbyssSettings settings;
        private final AbyssChunkGenerator generator;
        private volatile List<Holder<Biome>> layerBiomes;
        private volatile Holder<Biome> oceanBiome;

        private AbyssBiomeSource(BiomeSource base, AbyssSettings settings, AbyssChunkGenerator generator) {
            this.base = base;
            this.settings = settings;
            this.generator = generator;
        }

        private List<Holder<Biome>> layerBiomes() {
            List<Holder<Biome>> current = layerBiomes;
            if (current != null) return current;
            synchronized (this) {
                current = layerBiomes;
                if (current == null) {
                    List<Holder<Biome>> possible = base.possibleBiomes().stream().toList();
                    if (possible.isEmpty()) throw new IllegalStateException("Abyss: Basis-BiomeSource hat keine Biome");
                    current = AbyssLayers.ALL.stream()
                            .map(layer -> findBiome(possible, layer.biomePath())).toList();
                    layerBiomes = current;
                    oceanBiome = findBiome(possible, "deep_ocean");
                }
            }
            return current;
        }

        private static Holder<Biome> findBiome(List<Holder<Biome>> possible, String path) {
            Optional<Holder<Biome>> match = possible.stream().filter(holder -> holder.unwrapKey()
                    .map(key -> key.identifier().getPath().equals(path)).orElse(false)).findFirst();
            if (match.isPresent()) return match.get();
            return possible.stream().filter(holder -> holder.unwrapKey()
                    .map(key -> key.identifier().getPath().equals("plains")).orElse(false)).findFirst()
                    .orElse(possible.getFirst());
        }

        @Override
        protected MapCodec<? extends BiomeSource> codec() {
            return MapCodec.unit(this);
        }

        @Override
        protected Stream<Holder<Biome>> collectPossibleBiomes() {
            return Stream.concat(layerBiomes().stream(), Stream.of(oceanBiome)).distinct();
        }

        @Override
        public Holder<Biome> getNoiseBiome(int quartX, int quartY, int quartZ, Climate.Sampler sampler) {
            int x = quartX * 4;
            int z = quartZ * 4;
            if (Math.sqrt((double) x * x + (double) z * z) > settings.islandRadius()) {
                layerBiomes();
                return generator.oceanIslandAt(x, z) == null ? oceanBiome : layerBiomes.getFirst();
            }
            int depth = Mth.clamp(SURFACE_Y - quartY * 4, 0, settings.maxDepth());
            return layerBiomes().get(AbyssLayers.indexAtDepth(depth, settings.maxDepth()));
        }
    }
}
