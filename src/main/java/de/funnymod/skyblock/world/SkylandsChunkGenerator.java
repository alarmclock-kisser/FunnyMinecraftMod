package de.funnymod.skyblock.world;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import de.funnymod.item.FunnyItems;
import de.funnymod.logging.FunnyModLogger;
import de.funnymod.mixin.ChunkGeneratorAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.core.QuartPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

/**
 * Erzeugt eine Skylands-Welt: keine kleinen, getrennten Inseln wie im
 * SkyBlock-Welttyp, sondern große, zusammenhängende Himmelslandschaften.
 *
 * <p>Die Landmassen werden aus einer 2D-Kontinentmaske und einer 3D-
 * Oberflächenform aufgebaut. Eine Domänenverzerrung macht die Ränder
 * wellig und fließend. Die Oberfläche kann starke Hügel, Klippen und
 * Überhänge bilden; die Unterseite hängt in wechselnder Dicke nach unten.
 * Zwischen den Landmassen bleibt ein großer Luftabgrund.</p>
 *
 * <p>Die Biome stammen aus der normalen Overworld-Biomverteilung. Ozean-
 * und Flussbiome werden auf passende Landbiome abgebildet, weil es in
 * dieser Welt keine Ozeane gibt. Große Strukturen erhalten flache
 * Plateauflächen, damit Dörfer, Strongholds usw. sicher generieren können.</p>
 */
public class SkylandsChunkGenerator extends ChunkGenerator {

    private static final Logger LOGGER = LoggerFactory.getLogger("SkylandsGenerator");

    public static final MapCodec<SkylandsChunkGenerator> CODEC = RecordCodecBuilder.mapCodec(instance ->
            instance.group(
                    BiomeSource.CODEC.fieldOf("biome_source").forGetter(generator -> generator.baseBiomeSource),
                    SkylandsSettings.CODEC.optionalFieldOf("settings", SkylandsSettings.DEFAULT)
                            .forGetter(SkylandsChunkGenerator::settings)
            ).apply(instance, SkylandsChunkGenerator::new)
    );

    private static final int MIN_Y = -64;
    private static final int GEN_DEPTH = 1024;
    private static final int MAX_Y = MIN_Y + GEN_DEPTH - 1;
    private static final int SEA_LEVEL = 63;
    private static final long FALLBACK_SEED = 0x5EEDB10CL;

    /** Unterhalb dieses Werts ist eine Spalte Luft. */
    private static final double CONTINENT_EDGE = -0.015;
    /** Breite des weichen Übergangs vom Rand zum vollen Kontinent. */
    private static final double CONTINENT_BLEND = 0.22;
    /** Stärke der welligen Koordinatenverzerrung in Blöcken. */
    private static final double WARP_AMPLITUDE = 72.0;
    /** Dünnere Landmassen werden verworfen, damit keine einzelnen Schwebeblöcke entstehen. */
    private static final int MIN_SOLID_THICKNESS = 3;

    /** Feste Biomsammlung für die Oberfläche; Ozeane und Flüsse fehlen hier. */
    private static final Set<String> LAND_BIOMES = Set.of(
            "plains", "sunflower_plains", "snowy_plains", "ice_spikes",
            "desert", "swamp", "mangrove_swamp",
            "forest", "flower_forest", "birch_forest", "dark_forest", "pale_garden",
            "old_growth_birch_forest", "old_growth_pine_taiga", "old_growth_spruce_taiga",
            "taiga", "snowy_taiga",
            "savanna", "savanna_plateau", "windswept_savanna",
            "windswept_hills", "windswept_gravelly_hills", "windswept_forest",
            "jungle", "sparse_jungle", "bamboo_jungle",
            "badlands", "eroded_badlands", "wooded_badlands",
            "meadow", "cherry_grove", "grove",
            "snowy_slopes", "jagged_peaks", "frozen_peaks", "stony_peaks",
            "mushroom_fields", "beach", "snowy_beach", "stony_shore"
    );

    private static final Set<String> MINING_BIOMES = Set.of(
            "stony_peaks", "windswept_hills", "windswept_gravelly_hills",
            "windswept_forest", "jagged_peaks", "frozen_peaks", "grove",
            "snowy_slopes", "taiga", "snowy_taiga"
    );

    /**
     * Contrasting surface palettes are interleaved so nearby anchors do not
     * all become grassy variants simply because their hashes are close.
     */
    private static final List<String> FORCED_BIOME_ORDER = List.of(
            "desert", "snowy_plains", "jungle", "badlands", "mushroom_fields",
            "savanna", "snowy_taiga", "dark_forest", "ice_spikes", "mangrove_swamp",
            "cherry_grove", "eroded_badlands", "taiga", "swamp", "bamboo_jungle",
            "frozen_peaks", "sunflower_plains", "pale_garden", "windswept_savanna",
            "old_growth_pine_taiga", "meadow", "snowy_slopes", "sparse_jungle",
            "old_growth_birch_forest", "stony_peaks", "flower_forest", "wooded_badlands",
            "windswept_gravelly_hills", "grove", "plains", "birch_forest",
            "old_growth_spruce_taiga", "windswept_hills", "beach", "snowy_beach",
            "stony_shore", "windswept_forest", "jagged_peaks", "savanna_plateau", "forest"
    );

    private static final Map<String, Integer> FORCED_STRUCTURE_COUNTS = Map.ofEntries(
            Map.entry("villages", 3),
            Map.entry("strongholds", 2),
            Map.entry("pillager_outposts", 2),
            Map.entry("desert_pyramids", 1),
            Map.entry("jungle_temples", 1),
            Map.entry("swamp_huts", 1),
            Map.entry("igloos", 1),
            Map.entry("trail_ruins", 1),
            Map.entry("ruined_portals", 2),
            Map.entry("woodland_mansions", 1)
    );

    private static final Set<String> ALLOWED_STRUCTURE_SETS = Set.of(
            "villages", "strongholds", "pillager_outposts", "desert_pyramids",
            "jungle_temples", "swamp_huts", "igloos", "trail_ruins", "ruined_portals",
            "woodland_mansions"
    );

    private static final Palette SPAWN_PALETTE = new Palette(
            Blocks.GRASS_BLOCK.defaultBlockState(),
            Blocks.DIRT.defaultBlockState(),
            StoneStyle.STONE
    );

    private final BiomeSource baseBiomeSource;
    private final SkylandsSettings settings;
    private volatile long layoutSeed = FALLBACK_SEED;
    private volatile NoiseSet noises;
    private volatile List<BiomeChoice> biomePool = List.of();
    private volatile List<BiomeChoice> miningBiomePool = List.of();
    private volatile List<BiomeChoice> forcedBiomeSequence = List.of();
    private volatile Map<String, BiomeChoice> allBiomesByPath = Map.of();
    private volatile BiomeChoice spawnBiome;
    private volatile BiomeChoice voidBiome;
    private volatile Platform spawnPlatform;
    private volatile List<Platform> platforms = List.of();
    private volatile Set<Long> structureStartChunks = Set.of();

    /** Biom-Sicht für Chunks und Strukturen. */
    private final BiomeSource skyBiomeSource = new SkyBiomeSource();

    public SkylandsChunkGenerator(BiomeSource biomeSource) {
        this(biomeSource, SkylandsSettings.DEFAULT);
    }

    public SkylandsChunkGenerator(BiomeSource biomeSource, SkylandsSettings settings) {
        super(biomeSource);
        this.baseBiomeSource = biomeSource;
        this.settings = settings == null ? SkylandsSettings.DEFAULT : settings;
        this.noises = createNoises(FALLBACK_SEED);
        ((ChunkGeneratorAccessor) this).funnymod$setBiomeSource(this.skyBiomeSource);
    }

    public SkylandsSettings settings() {
        return settings;
    }

    public BiomeSource baseBiomeSource() {
        return baseBiomeSource;
    }

    public SkylandsChunkGenerator withSettings(SkylandsSettings newSettings) {
        return new SkylandsChunkGenerator(baseBiomeSource, newSettings);
    }

    @Override
    protected MapCodec<? extends ChunkGenerator> codec() {
        return CODEC;
    }

    @Override
    public BiomeSource getBiomeSource() {
        return skyBiomeSource;
    }

    @Override
    public ChunkGeneratorStructureState createState(HolderLookup<StructureSet> structureSetLookup,
                                                    RandomState randomState,
                                                    long seed) {
        FunnyModLogger.logWorldGen("SKYLANDS", "=== ChunkGenerator createState() gestartet ===");
        FunnyModLogger.logWorldGen("SKYLANDS", "Seed: " + seed);
        
        this.layoutSeed = seed;
        this.noises = createNoises(seed);
        initializeBiomePool();
        
        FunnyModLogger.logWorldGen("SKYLANDS", "Biome-Pool initialisiert: " + biomePool.size() + " Landbiome");

        BlockPos candidate = randomState.sampler().findSpawnPosition();
        int spawnX = candidate.getX();
        int spawnZ = candidate.getZ();
        BiomeChoice spawn = spawnBiome != null ? spawnBiome : firstPoolBiome();
        if (spawn == null) {
            throw new IllegalStateException("Skylands: Keine passenden Vanilla-Biome gefunden");
        }
        int spawnTop = Mth.clamp((int) Math.round(surfaceAt(spawnX, spawnZ)), 160, 480);
        this.spawnPlatform = new Platform(
                spawnX, spawnZ, 40.0, 18.0, spawnTop, 72,
                false, "spawn", spawn.holder(), spawn.path()
        );
        
        FunnyModLogger.logWorldGen("SKYLANDS", 
            String.format("Spawn-Plateau erstellt bei (%d, %d) mit Oberkante Y=%d, Biom: %s",
                spawnX, spawnZ, spawnTop, spawn.path()));

        List<Platform> built = new ArrayList<>();
        built.add(this.spawnPlatform);

        List<Holder<StructureSet>> allowedSets = structureSetLookup.listElements()
                .map(holder -> (Holder<StructureSet>) holder)
                .filter(this::isAllowedStructureSet)
                .toList();
        
        FunnyModLogger.logWorldGen("SKYLANDS", 
            allowedSets.size() + " erlaubte Struktur-Sets gefunden");

        ChunkGeneratorStructureState state = ChunkGeneratorStructureState.createForFlat(
                randomState, seed, skyBiomeSource, allowedSets.stream()
        );

        buildStructurePlatforms(state, spawnX, spawnZ, built);

        this.platforms = List.copyOf(built);
        
        int structureCount = built.size() - 1;
        FunnyModLogger.logWorldGen("SKYLANDS", 
            structureCount + " Struktur-Plateaus reserviert");

        LOGGER.info("Skylands: Spawn-Plateau bei {},{} (Oberkante {}, Seed {})",
                spawnX, spawnZ, spawnTop, seed);
        LOGGER.info("Skylands: {} Landbiome verfügbar, Force Different Biomes={}, Biome-Größe={} Chunks, {} Struktur-Plateaus reserviert",
                biomePool.size(), settings.forceDifferentBiome(), settings.biomeSizeChunks(),
                structureCount);
        
        FunnyModLogger.logWorldGen("SKYLANDS", "=== ChunkGenerator createState() abgeschlossen ===");
        return state;
    }

    @Override
    public CompletableFuture<ChunkAccess> createBiomes(RandomState randomState,
                                                       Blender blender,
                                                       StructureManager structureManager,
                                                       ChunkAccess chunk) {
        chunk.fillBiomesFromNoise(skyBiomeSource, randomState.sampler());
        return CompletableFuture.completedFuture(chunk);
    }

    @Override
    public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender,
                                                        RandomState randomState,
                                                        StructureManager structureManager,
                                                        ChunkAccess chunk) {
        ChunkPos chunkPos = chunk.getPos();
        FunnyModLogger.logChunkLoad("SKYLANDS", chunkPos.x(), chunkPos.z(), "fillFromNoise() gestartet");
        
        long startTime = System.currentTimeMillis();
        
        int minX = chunkPos.getMinBlockX();
        int maxX = chunkPos.getMaxBlockX();
        int minZ = chunkPos.getMinBlockZ();
        int maxZ = chunkPos.getMaxBlockZ();
        int[] columnTops=new int[256];
        java.util.Arrays.fill(columnTops,MIN_Y-1);
        
        int columnsGenerated = 0;

        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                String chunkBiome = pathOf(chunk.getNoiseBiome(x >> 2, 24, z >> 2));
                columnTops[(x-minX)*16+(z-minZ)]=fillColumn(chunk,x,z,chunkBiome);
                columnsGenerated++;
            }
        }
        
        FunnyModLogger.logChunkLoad("SKYLANDS", chunkPos.x(), chunkPos.z(), 
            columnsGenerated + " Spalten gefüllt");

        generateSpawnTree(chunk);
        FunnyModLogger.logChunkLoad("SKYLANDS", chunkPos.x(), chunkPos.z(), 
            "Spawn-Baum generiert");
            
        primeHeightmapsFromColumnTops(chunk,columnTops);
        FunnyModLogger.logChunkLoad("SKYLANDS", chunkPos.x(), chunkPos.z(), 
            "Heightmaps initialisiert");

        long duration = System.currentTimeMillis() - startTime;
        FunnyModLogger.logChunkLoad("SKYLANDS", chunkPos.x(), chunkPos.z(), 
            String.format("fillFromNoise() abgeschlossen in %dms", duration));
            
        return CompletableFuture.completedFuture(chunk);
    }

    private int fillColumn(ChunkAccess chunk, int x, int z, String chunkBiome) {
        ColumnInfo column = columnAt(x, z);
        if (column == null) {
            return MIN_Y-1;
        }

        String biomePath = column.platform() != null
                ? column.platform().biomePath()
                : chunkBiome;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        fillColumnInto(column, x, z, biomePath,
                (bx, by, bz, state) -> chunk.setBlockState(pos.set(bx, by, bz), state, 3));
        return column.top();
    }

    /** Avoid a 1,024-block downward scan for every empty column in every chunk. */
    private void primeHeightmapsFromColumnTops(ChunkAccess chunk,int[] columnTops){
        var surface=chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
        var oceanFloor=chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);
        int minX=chunk.getPos().getMinBlockX();
        int minZ=chunk.getPos().getMinBlockZ();
        int minY=chunk.getMinY();
        int maxY=chunk.getMaxY();
        var spawn=spawnPlatform;
        int treeMinX=spawn==null?Integer.MAX_VALUE:spawn.centerX()-6;
        int treeMaxX=spawn==null?Integer.MIN_VALUE:spawn.centerX()-2;
        int treeMinZ=spawn==null?Integer.MAX_VALUE:spawn.centerZ()-6;
        int treeMaxZ=spawn==null?Integer.MIN_VALUE:spawn.centerZ()-2;
        var pos=new BlockPos.MutableBlockPos();

        for(int localX=0;localX<16;localX++)for(int localZ=0;localZ<16;localZ++){
            int top=columnTops[localX*16+localZ];
            int x=minX+localX;
            int z=minZ+localZ;
            if(x>=treeMinX && x<=treeMaxX && z>=treeMinZ && z<=treeMaxZ && spawn!=null){
                top=Math.max(top,spawn.topY()+4);
            }
            if(top<minY)continue;
            int startY=Math.min(maxY-1,top+2);
            boolean surfaceFound=surface.getFirstAvailable(localX,localZ)>minY;
            boolean floorFound=oceanFloor.getFirstAvailable(localX,localZ)>minY;
            for(int y=startY;y>=minY && (!surfaceFound || !floorFound);y--){
                var state=chunk.getBlockState(pos.set(x,y,z));
                if(!surfaceFound){
                    surface.update(localX,y,localZ,state);
                    surfaceFound=surface.getFirstAvailable(localX,localZ)>minY;
                }
                if(!floorFound){
                    oceanFloor.update(localX,y,localZ,state);
                    floorFound=oceanFloor.getFirstAvailable(localX,localZ)>minY;
                }
            }
        }
    }

    private void fillColumnInto(ColumnInfo column, int x, int z, String biomePath,
                                BlockSetter setter) {
        Palette palette = paletteFor(biomePath);
        int top = column.top();
        int bottom = column.bottom();
        boolean[] solidAt = new boolean[top - bottom + 1];
        for (int y = bottom; y <= top; y++) {
            for (Band candidate : column.bands()) {
                if (candidate.contains(y)
                        && (column.flat() || !candidate.holes() || !isHole(candidate, y))) {
                    solidAt[y - bottom] = true;
                    break;
                }
            }
        }

        // Close tiny enclosed holes, then remove tiny solid fragments. This
        // also applies where independently generated layers almost touch.
        if (!column.flat()) {
            filterShortRuns(solidAt, false, true);
            filterShortRuns(solidAt, true, false);
        }
        boolean aboveSolid = false;
        int layer = -1;
        Band activeBand = null;

        for (int y = top; y >= bottom; y--) {
            if (!solidAt[y - bottom]) {
                layer = -1;
                aboveSolid = false;
                activeBand = null;
                continue;
            }

            boolean newSurface = !aboveSolid;
            if (newSurface) {
                layer = 0;
                for (Band candidate : column.bands()) {
                    if (candidate.contains(y)
                            && (activeBand == null || candidate.top() > activeBand.top())) {
                        activeBand = candidate;
                    }
                }
            } else {
                layer++;
            }

            int surfaceTop = activeBand != null ? activeBand.top() : top;
            BlockState state;
            if (newSurface && y >= surfaceTop - 6) {
                state = palette.top();
            } else if (layer <= 2) {
                state = palette.filler();
            } else {
                state = stoneState(palette.style(), x, y, z, surfaceTop);
            }

            setter.set(x, y, z, state);
            aboveSolid = true;
        }
    }

    private static void filterShortRuns(boolean[] solids, boolean target, boolean replacement) {
        int start = 0;
        while (start < solids.length) {
            if (solids[start] != target) {
                start++;
                continue;
            }
            int end = start + 1;
            while (end < solids.length && solids[end] == target) {
                end++;
            }
            // Air at either edge is not an enclosed hole.
            if (end - start < MIN_SOLID_THICKNESS
                    && (target || (start > 0 && end < solids.length))) {
                Arrays.fill(solids, start, end, replacement);
            }
            start = end;
        }
    }

    /**
     * Höhlen werden nur in dicken Landmassen und nur als zusammenhängende
     * Öffnungen geschnitten. Dadurch entstehen keine einzelnen Schwebeblöcke
     * an dünnen Landmassenspitzen.
     */
    private boolean isHole(Band band, int y) {
        if (!settings.caveHoles()) {
            return false;
        }
        if (band.top() - band.bottom() < 18) {
            return false;
        }
        if (y <= band.bottom() + 6 || y >= band.top() - 6) {
            return false;
        }

        NoiseSet n = noises;
        double hole = n.holes().getValue(band.warpX(), y * 0.8, band.warpZ());
        if (hole <= 0.32) {
            return false;
        }
        double below = n.holes().getValue(band.warpX(), (y - 2) * 0.8, band.warpZ());
        double above = n.holes().getValue(band.warpX(), (y + 2) * 0.8, band.warpZ());
        return below > 0.27 && above > 0.27;
    }

    private ColumnInfo columnAt(int x, int z) {
        NoiseSet n = noises;
        Platform platform = platformAt(x, z);
        double influence = platform == null ? 0.0 : platform.influence(x, z);

        double warpAmplitude = warpAmplitude();
        double wx = x + n.warpX().getValue(x, 0.0, z) * warpAmplitude;
        double wz = z + n.warpZ().getValue(x, 0.0, z) * warpAmplitude;

        double landFactor = landFactorAt(n, wx, wz);
        boolean natural = landFactor > 0.0;

        double mainH = naturalSurface(n, wx, wz, landFactor);
        double mainB = mainH - naturalThickness(n, wx, wz, landFactor);
        double topAmp = (5.0 + 20.0 * landFactor) * settings.overhang();
        double bottomAmp = (6.0 + 18.0 * landFactor) * settings.overhang();

        boolean flat = false;
        if (platform != null && influence > 0.0) {
            double platformTop = platform.topY();
            double platformBottom = platformTop - platform.depth();
            mainH = mainH + (platformTop - mainH) * influence;
            mainB = mainB + (platformBottom - mainB) * influence;
            topAmp *= (1.0 - influence);
            bottomAmp *= (1.0 - influence);

            if (influence > 0.999) {
                flat = true;
                mainH = platformTop;
                mainB = platformBottom;
            }
        }

        List<Band> bands = new ArrayList<>(settings.layers());

        if (natural || (platform != null && influence > 0.001)) {
            int top = Math.min(MAX_Y - 8, findTop(n, wx, wz, mainH, topAmp));
            int bottom = Math.max(MIN_Y + 8, findBottom(n, wx, wz, mainB, bottomAmp));
            if (flat) {
                top = platform.topY();
                bottom = platform.topY() - platform.depth();
            }

            int minThickness = MIN_SOLID_THICKNESS
                    + (int) Math.round((1.0 - landFactor) * 4.0);
            if (flat || top - bottom + 1 >= minThickness) {
                boolean holes = settings.caveHoles() && !flat && platform == null;
                bands.add(new Band(top, bottom, mainH, mainB, topAmp, bottomAmp,
                        holes, wx, wz, true));
            }
        }

        // Zusätzliche Ebenen über und unter der Hauptebene. Sie werden in der
        // Nähe von Struktur- und Spawn-Plateaus ausgeblendet, damit diese frei
        // bleiben. Die Nebenebenen sind bewusst etwas kleiner und dünner.
        if (platform == null || influence <= 0.001) {
            for (int i = 1; i < settings.layers(); i++) {
                double layerFactor = layerFactorAt(n, wx, wz, i);
                if (layerFactor <= 0.02) {
                    continue;
                }

                int ring = (i + 1) / 2;
                double sign = (i % 2 == 1) ? 1.0 : -1.0;
                double offset = sign * ring * settings.layerSpacing();
                double h = layerHeight(n, wx, wz, mainH, i, offset);
                double b = h - layerThickness(n, wx, wz, layerFactor, i);
                double layerTopAmp = (3.0 + 9.0 * layerFactor)
                        * settings.overhang() * 0.7;
                double layerBottomAmp = (4.0 + 9.0 * layerFactor)
                        * settings.overhang() * 0.7;

                int top = (int) Math.round(h + n.top().getValue(
                        wx + i * 311.0, 0.0, wz - i * 173.0) * layerTopAmp);
                int bottom = (int) Math.round(b + n.bottom().getValue(
                        wx - i * 211.0, 0.0, wz + i * 257.0) * layerBottomAmp);
                top = Mth.clamp(top, MIN_Y + 8, MAX_Y - 8);
                bottom = Mth.clamp(bottom, MIN_Y + 8, MAX_Y - 8);

                int minThickness = MIN_SOLID_THICKNESS
                        + (int) Math.round((1.0 - layerFactor) * 3.0);
                if (top - bottom + 1 >= minThickness) {
                    bands.add(new Band(top, bottom, h, b,
                            layerTopAmp, layerBottomAmp, false, wx, wz, false));
                }
            }
        }

        if (bands.isEmpty()) {
            return null;
        }
        return new ColumnInfo(List.copyOf(bands), flat, platform, mainH);
    }

    private static int findTop(NoiseSet n, double wx, double wz, double h, double topAmp) {
        int upper = (int) Math.ceil(h + topAmp);
        int lower = (int) Math.floor(h - topAmp);
        for (int y = upper; y >= lower; y--) {
            double bulge = n.top().getValue(wx, y * 0.72, wz) * topAmp;
            if (y <= h + bulge) {
                return y;
            }
        }
        return lower - 1;
    }

    private static int findBottom(NoiseSet n, double wx, double wz, double b, double bottomAmp) {
        int lower = (int) Math.floor(b - bottomAmp);
        int upper = (int) Math.ceil(b + bottomAmp);
        for (int y = lower; y <= upper; y++) {
            double bulge = n.bottom().getValue(wx, y * 0.85, wz) * bottomAmp;
            if (y >= b + bulge) {
                return y;
            }
        }
        return upper + 1;
    }

    private double naturalSurface(NoiseSet n, double wx, double wz, double landFactor) {
        double amplitude = settings.heightAmplitude();
        double macro = n.heightMacro().getValue(wx, 0.0, wz);
        double ridgeNoise = n.heightRidge().getValue(wx, 0.0, wz);
        double ridge = Math.max(0.0, 1.0 - Math.abs(ridgeNoise) * 3.2);
        double detail = n.heightDetail().getValue(wx, 0.0, wz);

        double continuous = 180.0
                + macro * 135.0 * amplitude
                + detail * 18.0 * amplitude
                + ridge * ridge * 85.0 * amplitude * landFactor;

        double banded = continuous;
        double bandStrength = settings.heightBandStrength();
        if (bandStrength > 0.0) {
            double levelNoise = n.heightLevel().getValue(wx * 0.45, 0.0, wz * 0.45);
            int levelIndex = Mth.clamp(
                    (int) Math.floor((levelNoise + 1.0) * 0.5 * 5.0), 0, 4);
            double level = 140.0 + levelIndex * 90.0;
            banded = level
                    + detail * 18.0 * amplitude
                    + ridge * ridge * 55.0 * amplitude * landFactor
                    + macro * 20.0 * amplitude;
        }

        double h = continuous + (banded - continuous) * bandStrength;
        return Mth.clamp(h, 96.0, 620.0);
    }

    private double naturalThickness(NoiseSet n, double wx, double wz, double landFactor) {
        double thicknessNoise = n.thickness().getValue(wx, 0.0, wz);
        double thickness = 14.0 + landFactor * (55.0 + (thicknessNoise + 0.5) * 95.0);
        return Mth.clamp(thickness * settings.thickness(), 12.0, 260.0);
    }

    private double layerHeight(NoiseSet n, double wx, double wz,
                               double mainH, int layerIndex, double offset) {
        double variation = n.heightDetail().getValue(
                wx + layerIndex * 173.0, 0.0, wz - layerIndex * 257.0);
        double drift = n.heightLevel().getValue(wx * 0.2, 0.0, wz * 0.2)
                * settings.layerSpacing() * 0.18;
        double h = mainH + offset + drift + variation * 28.0 * settings.layerVariation();
        return Mth.clamp(h, 96.0, 860.0);
    }

    private double layerThickness(NoiseSet n, double wx, double wz,
                                  double landFactor, int layerIndex) {
        double thicknessNoise = n.thickness().getValue(
                wx + layerIndex * 311.0, 0.0, wz - layerIndex * 211.0);
        double thickness = 12.0 + landFactor * (28.0 + (thicknessNoise + 0.5) * 42.0);
        return Mth.clamp(thickness * settings.thickness() * 0.8, 10.0, 110.0);
    }

    private double warpAmplitude() {
        return WARP_AMPLITUDE * (0.5 + 0.5 * settings.landmassSize());
    }

    private double continentAt(NoiseSet n, double wx, double wz) {
        double size = settings.landmassSize();
        double sx = wx / size;
        double sz = wz / size;
        double base = n.continentBase().getValue(sx, 0.0, sz);
        double detail = n.continentDetail().getValue(sx, 0.0, sz);
        double bridge = n.continentBridge().getValue(sx * 0.55, 0.0, sz * 0.55);
        double bridgeRidge = 1.0 - Mth.clamp(Math.abs(bridge) * 3.0, 0.0, 1.0);
        return base + 0.18 * detail
                + (settings.connectivity() - 0.5) * 0.16 * bridgeRidge;
    }

    private double edgeThreshold() {
        return CONTINENT_EDGE + (0.5 - settings.density()) * 0.30;
    }

    private double blendWidth() {
        return CONTINENT_BLEND + settings.connectivity() * 0.18;
    }

    private double landFactorAt(NoiseSet n, double wx, double wz) {
        return smoothFactor(continentAt(n, wx, wz), edgeThreshold(), blendWidth());
    }

    private double layerFactorAt(NoiseSet n, double wx, double wz, int layerIndex) {
        double size = settings.landmassSize();
        double sx = wx / size;
        double sz = wz / size;
        double offset = layerIndex * 173.0;
        double mask = n.layerMask().getValue(
                sx * 1.35 + offset, 0.0, sz * 1.35 - offset);
        double detail = n.layerDetail().getValue(
                sx * 2.2 - offset, 0.0, sz * 2.2 + offset);
        double value = mask + 0.16 * detail;
        double threshold = edgeThreshold() + 0.055 + layerIndex * 0.012;
        return smoothFactor(value, threshold, blendWidth());
    }

    private static double smoothFactor(double value, double threshold, double blend) {
        double t = Mth.clamp((value - threshold) / blend, 0.0, 1.0);
        return t * t * (3.0 - 2.0 * t);
    }

    private double surfaceAt(int x, int z) {
        NoiseSet n = noises;
        double warpAmplitude = warpAmplitude();
        double wx = x + n.warpX().getValue(x, 0.0, z) * warpAmplitude;
        double wz = z + n.warpZ().getValue(x, 0.0, z) * warpAmplitude;
        return naturalSurface(n, wx, wz, landFactorAt(n, wx, wz));
    }

    private boolean hasLandAt(int x, int z) {
        NoiseSet n = noises;
        double warpAmplitude = warpAmplitude();
        double wx = x + n.warpX().getValue(x, 0.0, z) * warpAmplitude;
        double wz = z + n.warpZ().getValue(x, 0.0, z) * warpAmplitude;
        if (landFactorAt(n, wx, wz) > 0.0) {
            return true;
        }
        for (int i = 1; i < settings.layers(); i++) {
            if (layerFactorAt(n, wx, wz, i) > 0.02) {
                return true;
            }
        }
        return false;
    }

    private Platform platformAt(int x, int z) {
        Platform best = null;
        double bestInfluence = 0.0;
        for (Platform platform : platforms) {
            double influence = platform.influence(x, z);
            if (influence > bestInfluence) {
                bestInfluence = influence;
                best = platform;
            }
        }
        return best;
    }

    private void initializeBiomePool() {
        Map<String, BiomeChoice> allByPath = new HashMap<>();
        for (Holder<Biome> holder : baseBiomeSource.possibleBiomes()) {
            Optional<ResourceKey<Biome>> key = holder.unwrapKey();
            if (key.isEmpty()) {
                continue;
            }
            String path = key.get().identifier().getPath();
            if (key.get().identifier().getNamespace().equals("minecraft")) {
                allByPath.put(path, new BiomeChoice(holder, path));
            }
        }

        Map<String, BiomeChoice> byPath = new HashMap<>();
        for (Map.Entry<String, BiomeChoice> entry : allByPath.entrySet()) {
            if (LAND_BIOMES.contains(entry.getKey())) {
                byPath.put(entry.getKey(), entry.getValue());
            }
        }

        List<BiomeChoice> pool = new ArrayList<>(byPath.values());
        pool.sort(Comparator.comparing(BiomeChoice::path));
        this.biomePool = List.copyOf(pool);
        this.allBiomesByPath = Map.copyOf(allByPath);

        List<BiomeChoice> mining = new ArrayList<>();
        for (BiomeChoice choice : pool) {
            if (MINING_BIOMES.contains(choice.path())) {
                mining.add(choice);
            }
        }
        this.miningBiomePool = mining.isEmpty() ? this.biomePool : List.copyOf(mining);

        List<BiomeChoice> forced = new ArrayList<>(FORCED_BIOME_ORDER.size());
        for (String path : FORCED_BIOME_ORDER) {
            BiomeChoice choice = byPath.get(path);
            if (choice != null) {
                forced.add(choice);
            }
        }
        // Landbiome, die nicht in der festen Reihenfolge stehen, anhängen,
        // damit nichts verloren geht.
        for (BiomeChoice choice : pool) {
            if (!FORCED_BIOME_ORDER.contains(choice.path())) {
                forced.add(choice);
            }
        }
        this.forcedBiomeSequence = List.copyOf(forced);

        this.spawnBiome = byPath.get("plains");
        if (this.spawnBiome == null && !pool.isEmpty()) {
            this.spawnBiome = pool.get(0);
        }

        this.voidBiome = allByPath.get("deep_dark");
        if (this.voidBiome == null) {
            this.voidBiome = allByPath.get("dripstone_caves");
        }
        if (this.voidBiome == null) {
            this.voidBiome = allByPath.get("lush_caves");
        }
        if (this.voidBiome == null) {
            this.voidBiome = this.spawnBiome;
        }
    }

    private BiomeChoice firstPoolBiome() {
        return biomePool.isEmpty() ? null : biomePool.get(0);
    }

    private BiomeChoice biomeByPath(String path) {
        for (BiomeChoice choice : biomePool) {
            if (choice.path().equals(path)) {
                return choice;
            }
        }
        return null;
    }

    /** Returns the stable biome assigned to this deterministic region of the sky map. */
    private BiomeChoice forcedBiomeChoiceAt(int x, int z) {
        if (!settings.forceDifferentBiome()) {
            return null;
        }
        List<BiomeChoice> sequence = forcedBiomeSequence;
        if (sequence.isEmpty()) {
            return null;
        }
        int index = LandmassBiomeAssigner.biomeIndexAt(
                x, z, settings.biomeSizeChunks(), sequence.size(), layoutSeed);
        return sequence.get(index);
    }

    /** Bildet Ozean- und Flussbiome auf passende Landbiome ab. */
    private BiomeChoice landBiomeFor(BiomeChoice base, int x, int z) {
        if (base == null) {
            return spawnBiome;
        }
        String path = base.path();
        if (LAND_BIOMES.contains(path)) {
            return base;
        }

        if (path.contains("ocean")) {
            if (path.contains("frozen")) {
                return chooseBiome(x, z, "snowy_plains", "snowy_taiga", "ice_spikes");
            }
            if (path.contains("cold")) {
                return chooseBiome(x, z, "taiga", "old_growth_pine_taiga",
                        "windswept_hills", "snowy_taiga");
            }
            if (path.contains("lukewarm")) {
                return chooseBiome(x, z, "forest", "sparse_jungle",
                        "jungle", "cherry_grove");
            }
            if (path.contains("warm")) {
                return chooseBiome(x, z, "savanna", "jungle", "bamboo_jungle", "desert");
            }
            return chooseBiome(x, z, "plains", "forest", "meadow",
                    "sunflower_plains", "birch_forest");
        }

        if (path.contains("river")) {
            if (path.contains("frozen")) {
                return chooseBiome(x, z, "snowy_plains", "snowy_taiga");
            }
            return chooseBiome(x, z, "plains", "forest", "taiga");
        }

        return chooseBiome(x, z, "plains", "forest", "meadow");
    }

    private BiomeChoice chooseBiome(int x, int z, String... paths) {
        List<BiomeChoice> choices = new ArrayList<>(paths.length);
        for (String path : paths) {
            BiomeChoice choice = biomeByPath(path);
            if (choice != null) {
                choices.add(choice);
            }
        }
        if (choices.isEmpty()) {
            return spawnBiome;
        }
        NoiseSet n = noises;
        double variation = n.biomeVariation().getValue(x, 0.0, z);
        double u = Mth.clamp((variation + 0.55) / 1.1, 0.0, 0.9999);
        return choices.get((int) (u * choices.size()));
    }

    private String landBiomePathAt(int x, int z, Climate.Sampler sampler, int qx, int qz) {
        Holder<Biome> holder = baseBiomeSource.getNoiseBiome(qx, 24, qz, sampler);
        BiomeChoice base = new BiomeChoice(holder, pathOf(holder));
        BiomeChoice land = landBiomeFor(base, x, z);
        return land == null ? "plains" : land.path();
    }

    private void buildStructurePlatforms(ChunkGeneratorStructureState state,
                                         int spawnX, int spawnZ,
                                         List<Platform> built) {
        if (!settings.structurePlatforms()) {
            this.structureStartChunks = Set.of();
            LOGGER.info("Skylands: Struktur-Plateaus sind deaktiviert");
            return;
        }

        List<Holder<StructureSet>> sets = new ArrayList<>(state.possibleStructureSets());
        sets.sort(Comparator.comparing(holder -> holder.unwrapKey()
                .map(key -> key.identifier().toString()).orElse("")));

        RandomSource random = RandomSource.create(layoutSeed ^ 0x57A0C7L);
        Set<Long> startChunks = new HashSet<>();

        for (Holder<StructureSet> setHolder : sets) {
            Optional<ResourceKey<StructureSet>> key = setHolder.unwrapKey();
            if (key.isEmpty()) {
                continue;
            }
            String setId = key.get().identifier().getPath();
            Integer target = FORCED_STRUCTURE_COUNTS.get(setId);
            if (target == null) {
                continue;
            }

            List<ChunkPos> candidates = findCandidateChunks(state, setHolder, spawnX, spawnZ);
            int placed = 0;
            for (ChunkPos candidate : candidates) {
                if (placed >= target) {
                    break;
                }
                if (tooClose(candidate, built, 220.0)) {
                    continue;
                }

                BiomeChoice biome = pickStructureBiome(setHolder.value(), random,
                        setId.equals("strongholds"));
                if (biome == null) {
                    LOGGER.warn("Skylands: Kein passendes Biom für Struktur {} gefunden", setId);
                    continue;
                }

                Platform platform = createStructurePlatform(candidate, biome, setId, random);
                built.add(platform);
                startChunks.add(ChunkPos.pack(candidate.x(), candidate.z()));
                placed++;
                LOGGER.info("Skylands: {} #{} auf Plateau bei {},{} (Biom {}, Oberkante {})",
                        setId, placed, platform.centerX(), platform.centerZ(),
                        biome.path(), platform.topY());
            }
        }

        this.structureStartChunks = Set.copyOf(startChunks);
    }

    private List<ChunkPos> findCandidateChunks(ChunkGeneratorStructureState state,
                                               Holder<StructureSet> setHolder,
                                               int spawnX, int spawnZ) {
        StructureSet set = setHolder.value();
        StructurePlacement placement = set.placement();
        long seed = state.getLevelSeed();

        if (placement instanceof RandomSpreadStructurePlacement spread) {
            List<ChunkPos> candidates = new ArrayList<>();
            Set<Long> seen = new HashSet<>();
            for (int gridX = -8; gridX <= 8; gridX++) {
                for (int gridZ = -8; gridZ <= 8; gridZ++) {
                    int spacing = spread.spacing();
                    ChunkPos candidate = spread.getPotentialStructureChunk(seed,
                            (Math.floorDiv(spawnX >> 4, spacing) + gridX) * spacing,
                            (Math.floorDiv(spawnZ >> 4, spacing) + gridZ) * spacing);
                    if (!spread.isStructureChunk(state, candidate.x(), candidate.z())) {
                        continue;
                    }
                    double distance = distanceSquared(candidate, spawnX, spawnZ);
                    if (distance < 160.0 * 160.0 || distance > 6000.0 * 6000.0) {
                        continue;
                    }
                    if (seen.add(ChunkPos.pack(candidate.x(), candidate.z()))) {
                        candidates.add(candidate);
                    }
                }
            }
            candidates.sort(Comparator.comparingDouble(candidate ->
                    distanceSquared(candidate, spawnX, spawnZ)));
            return candidates;
        }

        if (placement instanceof ConcentricRingsStructurePlacement rings) {
            try {
                state.ensureStructuresGenerated();
                List<ChunkPos> candidates = new ArrayList<>();
                for (ChunkPos candidate : state.getRingPositionsFor(rings)) {
                    double distance = distanceSquared(candidate, spawnX, spawnZ);
                    if (distance < 160.0 * 160.0 || distance > 6000.0 * 6000.0) {
                        continue;
                    }
                    candidates.add(candidate);
                }
                candidates.sort(Comparator.comparingDouble(candidate ->
                        distanceSquared(candidate, spawnX, spawnZ)));
                return candidates;
            } catch (RuntimeException exception) {
                LOGGER.warn("Skylands: Stronghold-Ringpositionen konnten nicht berechnet werden", exception);
            }
        }

        return List.of();
    }

    private static boolean tooClose(ChunkPos candidate, List<Platform> chosen, double minDistance) {
        double minSquared = minDistance * minDistance;
        int x = candidate.getMiddleBlockX();
        int z = candidate.getMiddleBlockZ();
        for (Platform platform : chosen) {
            double dx = platform.centerX() - x;
            double dz = platform.centerZ() - z;
            if (dx * dx + dz * dz < minSquared) {
                return true;
            }
        }
        return false;
    }

    private static double distanceSquared(ChunkPos candidate, int x, int z) {
        double dx = candidate.getMiddleBlockX() - x;
        double dz = candidate.getMiddleBlockZ() - z;
        return dx * dx + dz * dz;
    }

    private BiomeChoice pickStructureBiome(StructureSet set, RandomSource random, boolean preferMining) {
        List<BiomeChoice> valid = new ArrayList<>();
        for (StructureSet.StructureSelectionEntry entry : set.structures()) {
            HolderSet<Biome> biomes = entry.structure().value().biomes();
            for (int i = 0; i < biomes.size(); i++) {
                Optional<ResourceKey<Biome>> key = biomes.get(i).unwrapKey();
                if (key.isEmpty()) {
                    continue;
                }
                BiomeChoice choice = biomeByPath(key.get().identifier().getPath());
                if (choice != null && !valid.contains(choice)) {
                    valid.add(choice);
                }
            }
        }
        if (valid.isEmpty()) {
            return spawnBiome;
        }

        if (preferMining) {
            List<BiomeChoice> mining = new ArrayList<>();
            for (BiomeChoice choice : valid) {
                if (MINING_BIOMES.contains(choice.path())) {
                    mining.add(choice);
                }
            }
            if (!mining.isEmpty()) {
                valid = mining;
            }
        }
        return valid.get(random.nextInt(valid.size()));
    }

    private Platform createStructurePlatform(ChunkPos chunkPos, BiomeChoice biome,
                                             String setId, RandomSource random) {
        boolean stronghold = setId.equals("strongholds");
        double flatRadius = switch (setId) {
            case "villages" -> 64.0;
            case "strongholds" -> 72.0;
            case "woodland_mansions" -> 60.0;
            case "pillager_outposts" -> 44.0;
            default -> 40.0;
        };
        double blendRadius = 16.0 + random.nextInt(8);
        int topY;
        int depth;
        if (stronghold) {
            // Das Stronghold wird von Vanilla unterhalb des Meeresspiegels
            // eingegraben. Das Plateau reicht deshalb bis zum Weltboden,
            // damit die gesamte Anlage in massivem Fels liegt.
            topY = Mth.clamp((int) Math.round(surfaceAt(
                    chunkPos.getMiddleBlockX(), chunkPos.getMiddleBlockZ())), 120, 480);
            depth = topY - (MIN_Y + 1);
        } else {
            topY = Mth.clamp((int) Math.round(surfaceAt(
                    chunkPos.getMiddleBlockX(), chunkPos.getMiddleBlockZ())), 120, 520);
            depth = switch (setId) {
                case "villages" -> 64;
                case "woodland_mansions" -> 56;
                default -> 44;
            };
        }

        return new Platform(
                chunkPos.getMiddleBlockX(), chunkPos.getMiddleBlockZ(),
                flatRadius, blendRadius, topY, depth,
                true, setId, biome.holder(), biome.path()
        );
    }

    @Override
    public void createStructures(RegistryAccess registryAccess,
                                 ChunkGeneratorStructureState structureState,
                                 StructureManager structureManager,
                                 ChunkAccess chunk,
                                 StructureTemplateManager templateManager,
                                 ResourceKey<Level> levelKey) {
        if (settings.structurePlatforms()
                && !structureStartChunks.contains(ChunkPos.pack(chunk.getPos().x(), chunk.getPos().z()))) {
            return;
        }
        super.createStructures(registryAccess, structureState, structureManager,
                chunk, templateManager, levelKey);
    }

    @Override
    public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager structureManager) {
        super.applyBiomeDecoration(level, chunk, structureManager);
        placeStarterChest(chunk);
    }

    private void placeStarterChest(ChunkAccess chunk) {
        Platform spawn = spawnPlatform;
        if (spawn == null) {
            return;
        }

        int chestX = spawn.centerX() + 3;
        int chestZ = spawn.centerZ() + 3;
        BlockPos pos = new BlockPos(chestX, spawn.topY() + 1, chestZ);
        if (!chunk.getPos().equals(ChunkPos.containing(pos))) {
            return;
        }

        BlockState state = Blocks.CHEST.defaultBlockState();
        if (chunk.getBlockState(pos).is(Blocks.CHEST)) {
            return;
        }

        chunk.setBlockState(pos, state, 3);

        ChestBlockEntity chest = new ChestBlockEntity(pos, state);
        chest.setItem(0, new ItemStack(Items.WATER_BUCKET));
        chest.setItem(1, new ItemStack(Items.LAVA_BUCKET));
        chest.setItem(2, new ItemStack(Items.OAK_SAPLING, 4));
        chest.setItem(3, new ItemStack(Items.BONE_MEAL, 4));
        chest.setItem(4, new ItemStack(Items.WHEAT_SEEDS, 2));
        chest.setItem(5, new ItemStack(Items.BREAD, 1));
        chest.setItem(6, new ItemStack(FunnyItems.BANANA, 2));
        chest.setItem(7, new ItemStack(FunnyItems.BANANA_COOKIE, 1));
        chunk.setBlockEntity(chest);

        int localX = pos.getX() & 15;
        int localZ = pos.getZ() & 15;
        chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG)
                .update(localX, pos.getY(), localZ, state);
        chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG)
                .update(localX, pos.getY(), localZ, state);
    }

    private void generateSpawnTree(ChunkAccess chunk) {
        Platform spawn = spawnPlatform;
        if (spawn == null) {
            return;
        }
        int baseX = spawn.centerX() - 4;
        int baseZ = spawn.centerZ() - 4;
        int baseY = spawn.topY() + 1;
        int trunkHeight = 4;

        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dy = 0; dy < trunkHeight; dy++) {
            placeIfInside(chunk, pos, baseX, baseY + dy, baseZ,
                    Blocks.OAK_LOG.defaultBlockState());
        }

        for (int dy = 2; dy <= 4; dy++) {
            int radius = dy == 4 ? 1 : 2;
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (dx == 0 && dz == 0) {
                        continue;
                    }
                    if (Math.abs(dx) == radius && Math.abs(dz) == radius) {
                        continue;
                    }
                    int x = baseX + dx;
                    int y = baseY + dy;
                    int z = baseZ + dz;
                    ChunkPos chunkPos = chunk.getPos();
                    if (x < chunkPos.getMinBlockX() || x > chunkPos.getMaxBlockX()
                            || z < chunkPos.getMinBlockZ() || z > chunkPos.getMaxBlockZ()) {
                        continue;
                    }
                    if (chunk.getBlockState(pos.set(x, y, z)).isAir()) {
                        chunk.setBlockState(pos, Blocks.OAK_LEAVES.defaultBlockState(), 3);
                    }
                }
            }
        }
    }

    private static void placeIfInside(ChunkAccess chunk, BlockPos.MutableBlockPos pos,
                                      int x, int y, int z, BlockState state) {
        ChunkPos chunkPos = chunk.getPos();
        if (x < chunkPos.getMinBlockX() || x > chunkPos.getMaxBlockX()
                || z < chunkPos.getMinBlockZ() || z > chunkPos.getMaxBlockZ()
                || y < chunk.getMinY() || y >= chunk.getMaxY()) {
            return;
        }
        chunk.setBlockState(pos.set(x, y, z), state, 3);
    }

    private Palette paletteFor(String path) {
        boolean cold = path.contains("snow")
                || path.contains("frozen")
                || path.contains("ice")
                || path.equals("grove")
                || path.equals("jagged_peaks")
                || path.equals("snowy_slopes");

        if (path.contains("badlands")) {
            return new Palette(Blocks.RED_SAND.defaultBlockState(),
                    Blocks.TERRACOTTA.defaultBlockState(), StoneStyle.TERRACOTTA);
        }
        if (path.equals("stony_shore") || path.equals("windswept_gravelly_hills")) {
            return new Palette(Blocks.GRAVEL.defaultBlockState(),
                    Blocks.STONE.defaultBlockState(), StoneStyle.GRAVEL);
        }
        if (path.equals("stony_peaks") || path.equals("windswept_hills")) {
            return new Palette(Blocks.STONE.defaultBlockState(),
                    Blocks.STONE.defaultBlockState(), StoneStyle.STONE);
        }
        if (path.equals("desert") || path.equals("beach")) {
            return new Palette(Blocks.SAND.defaultBlockState(),
                    Blocks.SANDSTONE.defaultBlockState(), StoneStyle.STONE);
        }
        if (path.equals("snowy_beach")) {
            return new Palette(Blocks.SNOW_BLOCK.defaultBlockState(),
                    Blocks.SAND.defaultBlockState(), StoneStyle.STONE);
        }
        if (path.equals("mushroom_fields")) {
            return new Palette(Blocks.MYCELIUM.defaultBlockState(),
                    Blocks.DIRT.defaultBlockState(), StoneStyle.STONE);
        }
        if (path.equals("mangrove_swamp") || path.equals("swamp")) {
            return new Palette(Blocks.GRASS_BLOCK.defaultBlockState(),
                    Blocks.MUD.defaultBlockState(), StoneStyle.STONE);
        }
        if (path.equals("pale_garden")) {
            return new Palette(Blocks.PALE_MOSS_BLOCK.defaultBlockState(),
                    Blocks.DIRT.defaultBlockState(), StoneStyle.STONE);
        }
        if (path.equals("savanna") || path.equals("savanna_plateau")
                || path.equals("windswept_savanna")) {
            return new Palette(Blocks.GRASS_BLOCK.defaultBlockState(),
                    Blocks.COARSE_DIRT.defaultBlockState(), StoneStyle.STONE);
        }
        if (path.equals("jungle") || path.equals("sparse_jungle") || path.equals("bamboo_jungle")) {
            return new Palette(Blocks.GRASS_BLOCK.defaultBlockState(),
                    Blocks.DIRT.defaultBlockState(), StoneStyle.STONE);
        }
        if (cold) {
            if (path.equals("ice_spikes")) {
                return new Palette(Blocks.PACKED_ICE.defaultBlockState(),
                        Blocks.SNOW_BLOCK.defaultBlockState(), StoneStyle.DEEPSLATE_MIX);
            }
            if (path.equals("snowy_slopes") || path.equals("jagged_peaks") || path.equals("frozen_peaks")) {
                return new Palette(Blocks.SNOW_BLOCK.defaultBlockState(),
                        Blocks.STONE.defaultBlockState(), StoneStyle.DEEPSLATE_MIX);
            }
            return new Palette(
                    Blocks.GRASS_BLOCK.defaultBlockState().setValue(BlockStateProperties.SNOWY, true),
                    Blocks.DIRT.defaultBlockState(),
                    StoneStyle.DEEPSLATE_MIX
            );
        }
        return new Palette(Blocks.GRASS_BLOCK.defaultBlockState(),
                Blocks.DIRT.defaultBlockState(), StoneStyle.STONE);
    }

    private BlockState stoneState(StoneStyle style, int x, int y, int z, int surface) {
        boolean deep = y < surface - 10;
        BlockState base = switch (style) {
            case TERRACOTTA -> terracottaAt(y);
            case GRAVEL -> oreHash(x, y, z) % 7 == 0
                    ? Blocks.GRAVEL.defaultBlockState()
                    : (deep ? Blocks.DEEPSLATE.defaultBlockState() : Blocks.STONE.defaultBlockState());
            case STONE, DEEPSLATE_MIX, MINING -> deep
                    ? Blocks.DEEPSLATE.defaultBlockState()
                    : Blocks.STONE.defaultBlockState();
        };

        if (style == StoneStyle.TERRACOTTA || style == StoneStyle.GRAVEL) {
            return base;
        }

        long roll = Math.floorMod(oreHash(x, y, z), 10_000L);
        BlockState ore = null;
        if (roll < 50) {
            ore = deep ? Blocks.DEEPSLATE_COAL_ORE.defaultBlockState() : Blocks.COAL_ORE.defaultBlockState();
        } else if (roll < 80) {
            ore = deep ? Blocks.DEEPSLATE_IRON_ORE.defaultBlockState() : Blocks.IRON_ORE.defaultBlockState();
        } else if (roll < 100) {
            ore = deep ? Blocks.DEEPSLATE_COPPER_ORE.defaultBlockState() : Blocks.COPPER_ORE.defaultBlockState();
        } else if (roll < 110) {
            ore = deep ? Blocks.DEEPSLATE_GOLD_ORE.defaultBlockState() : Blocks.GOLD_ORE.defaultBlockState();
        } else if (roll < 115) {
            ore = deep ? Blocks.DEEPSLATE_REDSTONE_ORE.defaultBlockState() : Blocks.REDSTONE_ORE.defaultBlockState();
        } else if (roll < 120) {
            ore = deep ? Blocks.DEEPSLATE_LAPIS_ORE.defaultBlockState() : Blocks.LAPIS_ORE.defaultBlockState();
        } else if (roll < 122) {
            ore = deep ? Blocks.DEEPSLATE_DIAMOND_ORE.defaultBlockState() : Blocks.DIAMOND_ORE.defaultBlockState();
        }
        return ore != null ? ore : base;
    }

    private static BlockState terracottaAt(int y) {
        return switch (Math.floorMod(Math.floorDiv(y, 3), 4)) {
            case 0 -> Blocks.TERRACOTTA.defaultBlockState();
            case 1 -> Blocks.ORANGE_TERRACOTTA.defaultBlockState();
            case 2 -> Blocks.BROWN_TERRACOTTA.defaultBlockState();
            default -> Blocks.RED_TERRACOTTA.defaultBlockState();
        };
    }

    private long oreHash(int x, int y, int z) {
        return Mth.getSeed(x, y, z) ^ layoutSeed;
    }

    @Override
    public void applyCarvers(WorldGenRegion region, long seed, RandomState randomState,
                             net.minecraft.world.level.biome.BiomeManager biomeManager,
                             StructureManager structureManager, ChunkAccess chunk) {
        // Eigene Überhänge und Hohlräume ersetzen die Vanilla-Höhlen.
    }

    @Override
    public void buildSurface(WorldGenRegion region, StructureManager structureManager,
                             RandomState randomState, ChunkAccess chunk) {
        // Oberfläche ist bereits in fillFromNoise gesetzt.
    }

    @Override
    public void spawnOriginalMobs(WorldGenRegion region) {
        // Natürliches Mob-Spawning übernimmt das Spiel später.
    }

    @Override
    public int getSeaLevel() {
        return SEA_LEVEL;
    }

    @Override
    public int getMinY() {
        return MIN_Y;
    }

    @Override
    public int getGenDepth() {
        return GEN_DEPTH;
    }

    @Override
    public int getSpawnHeight(LevelHeightAccessor level) {
        Platform spawn = spawnPlatform;
        int y = spawn != null ? spawn.topY() + 1 : 200;
        return Mth.clamp(y, level.getMinY() + 1, level.getMaxY() - 1);
    }

    @Override
    public int getBaseHeight(int x, int z, Heightmap.Types type,
                             LevelHeightAccessor level, RandomState randomState) {
        ColumnInfo column = columnAt(x, z);
        if (column == null) {
            return level.getMinY();
        }
        return Mth.clamp(column.top() + 1, level.getMinY(), level.getMaxY() - 1);
    }

    @Override
    public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor level, RandomState randomState) {
        int minY = level.getMinY();
        BlockState[] columnStates = new BlockState[level.getHeight()];
        Arrays.fill(columnStates, Blocks.AIR.defaultBlockState());

        ColumnInfo column = columnAt(x, z);
        if (column != null) {
            String biomePath;
            if (column.platform() != null) {
                biomePath = column.platform().biomePath();
            } else {
                BiomeChoice forced = forcedBiomeChoiceAt(x, z);
                biomePath = forced != null ? forced.path()
                        : landBiomePathAt(x, z, randomState.sampler(),
                                QuartPos.fromBlock(x), QuartPos.fromBlock(z));
            }
            fillColumnInto(column, x, z, biomePath, (bx, by, bz, state) -> {
                int index = by - minY;
                if (index >= 0 && index < columnStates.length) {
                    columnStates[index] = state;
                }
            });
        }

        return new NoiseColumn(minY, columnStates);
    }

    @Override
    public void addDebugScreenInfo(List<String> info, RandomState randomState, BlockPos pos) {
        ColumnInfo column = columnAt(pos.getX(), pos.getZ());
        if (column == null) {
            info.add("Skylands: Luft");
        } else if (column.platform() != null) {
            info.add("Skylands: " + column.platform().biomePath()
                    + " (" + column.platform().label() + ")");
        } else {
            info.add("Skylands: Biom am Himmel");
        }
        info.add("Skylands: Kontinent-Höhe " + Math.round(column == null ? 0 : column.h()));
        info.add("Skylands: " + (column == null ? 0 : column.bands().size())
                + " Ebene(n), Größe " + String.format(java.util.Locale.ROOT, "%.2f", settings.landmassSize())
                + ", Dichte " + String.format(java.util.Locale.ROOT, "%.0f%%", settings.density() * 100.0));
    }

    private boolean isAllowedStructureSet(Holder<StructureSet> holder) {
        return holder.unwrapKey()
                .map(key -> key.identifier().getNamespace().equals("minecraft")
                        && ALLOWED_STRUCTURE_SETS.contains(key.identifier().getPath()))
                .orElse(false);
    }

    private static String pathOf(Holder<Biome> holder) {
        return holder.unwrapKey()
                .map(key -> key.identifier().getPath())
                .orElse("");
    }

    private final class SkyBiomeSource extends BiomeSource {

        @Override
        protected MapCodec<? extends BiomeSource> codec() {
            return MapCodec.unit(this);
        }

        @Override
        protected Stream<Holder<Biome>> collectPossibleBiomes() {
            return baseBiomeSource.possibleBiomes().stream();
        }

        @Override
        public Holder<Biome> getNoiseBiome(int quartX, int quartY, int quartZ, Climate.Sampler sampler) {
            int x = quartX << 2;
            int z = quartZ << 2;

            Platform platform = platformAt(x, z);
            if (platform != null) {
                return platform.biome();
            }

            if (!hasLandAt(x, z)) {
                return voidBiome != null ? voidBiome.holder() : spawnBiome.holder();
            }

            BiomeChoice forced = forcedBiomeChoiceAt(x, z);
            if (forced != null) {
                return forced.holder();
            }

            Holder<Biome> baseHolder = baseBiomeSource.getNoiseBiome(quartX, 24, quartZ, sampler);
            BiomeChoice land = landBiomeFor(
                    new BiomeChoice(baseHolder, pathOf(baseHolder)), x, z
            );
            return land != null ? land.holder() : spawnBiome.holder();
        }
    }

    private record NoiseSet(
            NormalNoise warpX,
            NormalNoise warpZ,
            NormalNoise continentBase,
            NormalNoise continentDetail,
            NormalNoise continentBridge,
            NormalNoise heightMacro,
            NormalNoise heightRidge,
            NormalNoise heightDetail,
            NormalNoise heightLevel,
            NormalNoise thickness,
            NormalNoise top,
            NormalNoise bottom,
            NormalNoise holes,
            NormalNoise biomeVariation,
            NormalNoise layerMask,
            NormalNoise layerDetail
    ) {
    }

    private static NoiseSet createNoises(long seed) {
        return new NoiseSet(
                noise(seed, 0x11111111L, -8, 1.0, 0.5),
                noise(seed, 0x22222222L, -8, 1.0, 0.5),
                noise(seed, 0x33333333L, -8, 1.0, 0.55, 0.3),
                noise(seed, 0x44444444L, -6, 1.0, 0.5),
                noise(seed, 0xDDDDDDDDDDDDDDDDL, -9, 1.0, 0.5),
                noise(seed, 0x55555555L, -7, 1.0, 0.55, 0.3),
                noise(seed, 0x66666666L, -7, 1.0, 0.5),
                noise(seed, 0x77777777L, -5, 1.0, 0.5, 0.25),
                noise(seed, 0xEEEEEEEEEEEEEEEEL, -8, 1.0, 0.5),
                noise(seed, 0x88888888L, -6, 1.0, 0.55, 0.25),
                noise(seed, 0x99999999L, -6, 1.0, 0.5, 0.25),
                noise(seed, 0xAAAAAAAAAAAAAAAAL, -5, 1.0, 0.5),
                noise(seed, 0xBBBBBBBBBBBBBBBBL, -5, 1.0, 0.5, 0.25),
                noise(seed, 0xCCCCCCCCCCCCCCCCL, -6, 1.0, 0.5),
                noise(seed, 0xFFFFFFFFFFFFFFFFL, -7, 1.0, 0.55, 0.25),
                noise(seed, 0x1234567890ABCDEFL, -6, 1.0, 0.5)
        );
    }

    private static NormalNoise noise(long seed, long salt, int firstOctave, double... amplitudes) {
        return NormalNoise.create(RandomSource.create(seed ^ salt), firstOctave, amplitudes);
    }

    private record BiomeChoice(Holder<Biome> holder, String path) {
    }

    private record Palette(BlockState top, BlockState filler, StoneStyle style) {
    }

    @FunctionalInterface
    private interface BlockSetter {
        void set(int x, int y, int z, BlockState state);
    }

    /**
     * Eine zusammenhängende solide Schicht einer Säule. Die Hauptebene nutzt
     * 3D-Rauschen für Überhänge; die Nebenebenen sind einfacher aufgebaut.
     */
    private record Band(
            int top, int bottom,
            double h, double b,
            double topAmp, double bottomAmp,
            boolean holes,
            double warpX, double warpZ,
            boolean detailed
    ) {
        boolean contains(int y) {
            return y >= bottom && y <= top;
        }
    }

    private record ColumnInfo(
            List<Band> bands,
            boolean flat,
            Platform platform,
            double h
    ) {
        int top() {
            int top = MIN_Y;
            for (Band band : bands) {
                top = Math.max(top, band.top());
            }
            return top;
        }

        int bottom() {
            int bottom = MAX_Y;
            for (Band band : bands) {
                bottom = Math.min(bottom, band.bottom());
            }
            return bottom;
        }
    }

    private enum StoneStyle {
        STONE,
        DEEPSLATE_MIX,
        TERRACOTTA,
        GRAVEL,
        MINING
    }

    /**
     * Ein flaches Plateau für Spawn oder eine große Struktur. Innerhalb von
     * {@code flatRadius} ist die Oberfläche exakt flach; danach blendet sie
     * über {@code blendRadius} in die natürliche Himmelslandschaft über.
     */
    private record Platform(
            int centerX, int centerZ,
            double flatRadius, double blendRadius,
            int topY, int depth,
            boolean structure, String label,
            Holder<Biome> biome, String biomePath
    ) {

        double influence(int x, int z) {
            double dx = x - centerX;
            double dz = z - centerZ;
            double distance = Math.sqrt(dx * dx + dz * dz);
            double outer = flatRadius + blendRadius;
            if (distance >= outer) {
                return 0.0;
            }
            if (distance <= flatRadius) {
                return 1.0;
            }
            double t = (outer - distance) / blendRadius;
            return t * t * (3.0 - 2.0 * t);
        }

        boolean inBiomeArea(int x, int z) {
            double dx = x - centerX;
            double dz = z - centerZ;
            return dx * dx + dz * dz <= (flatRadius + 8.0) * (flatRadius + 8.0);
        }
    }
}
