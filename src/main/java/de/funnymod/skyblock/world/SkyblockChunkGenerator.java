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
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.SectionPos;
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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

/**
 * Erzeugt eine SkyBlock-Welt: eine leere Welt, in der alle paar Chunks
 * schwebende Inseln aus den normalen Minecraft-Biomen entstehen.
 *
 * <p>Die Inseln werden deterministisch aus dem Welt-Seed berechnet. Jede
 * Insel bekommt ein echtes Vanilla-Biom (Wüste, Schnee, Dschungel, Pilz,
 * Savanne, ...) und eine eigene Größe/Form. Zwischen den Inseln ist Luft.</p>
 *
 * <p>Zusätzlich werden rund um den Spawn einige Inseln an den Vanilla-
 * Strukturpositionen angelegt, damit Dörfer, Strongholds, Posten usw.
 * natürlich entstehen können. Reguläre Inseln bleiben selten und sind
 * manchmal große, tiefe Minen-Inseln mit Erzen.</p>
 */
public class SkyblockChunkGenerator extends ChunkGenerator {

    private static final Logger LOGGER = LoggerFactory.getLogger("SkyBlockGenerator");

    public static final MapCodec<SkyblockChunkGenerator> CODEC = RecordCodecBuilder.mapCodec(instance ->
            instance.group(
                    // Für das Speichern/Laden bleibt die normale Overworld-Biomquelle
                    // zuständig. Zur Laufzeit ersetzt der Konstruktor das Feld durch
                    // die inselbewusste Sicht.
                    BiomeSource.CODEC.fieldOf("biome_source").forGetter(generator -> generator.baseBiomeSource)
            ).apply(instance, SkyblockChunkGenerator::new)
    );

    /** Abstand der Inselraster in Blöcken (7 Chunks). */
    private static final int REGION_SIZE = 112;
    /** Mindestabstand einer Inselmitte zum Rasterrand. */
    private static final int REGION_MARGIN = 40;
    private static final int REGION_JITTER = REGION_SIZE - REGION_MARGIN * 2;
    /** Größter möglicher Inselradius inklusive Form-Ausbuchtungen. */
    private static final int MAX_ISLAND_RADIUS = 84;

    private static final int SPAWN_TOP = 72;
    // Auch benachbarte Chunks dekorieren die Insel. Ein Plains-Puffer hält
    // deren Deep-Dark-Sculk-Patches und die Biom-Mischung vom Ufer fern.
    private static final int SPAWN_BIOME_MARGIN = 48;
    private static final int SEA_LEVEL = 63;
    private static final int MIN_Y = -64;
    private static final int GEN_DEPTH = 384;
    private static final long FALLBACK_SEED = 0x5EEDB10CL;

    /** Inseln, die für Strukturen reserviert werden, damit diese natürlich entstehen. */
    private static final Set<String> FORCED_STRUCTURE_SETS = Set.of(
            "villages",
            "strongholds",
            "pillager_outposts",
            "desert_pyramids",
            "jungle_temples",
            "swamp_huts",
            "igloos",
            "trail_ruins",
            "ruined_portals"
    );

    /** Strukturen, die überhaupt in der SkyBlock-Welt generiert werden dürfen. */
    private static final Set<String> ALLOWED_STRUCTURE_SETS = Set.of(
            "villages",
            "strongholds",
            "pillager_outposts",
            "desert_pyramids",
            "jungle_temples",
            "swamp_huts",
            "igloos",
            "trail_ruins",
            "ruined_portals",
            "woodland_mansions"
    );

    /** Vanilla-Biome, die auf den Inseln vorkommen dürfen (keine Ozeane/Flüsse). */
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

    /** Felsige Biome für Minen-Inseln. */
    private static final Set<String> MINING_BIOMES = Set.of(
            "stony_peaks", "windswept_hills", "windswept_gravelly_hills",
            "windswept_forest", "jagged_peaks", "frozen_peaks", "grove",
            "snowy_slopes", "taiga", "snowy_taiga"
    );

    private static final Palette SPAWN_PALETTE = new Palette(
            Blocks.GRASS_BLOCK.defaultBlockState(),
            Blocks.DIRT.defaultBlockState(),
            StoneStyle.STONE
    );

    private static final Palette MINING_PALETTE = new Palette(
            Blocks.STONE.defaultBlockState(),
            Blocks.STONE.defaultBlockState(),
            StoneStyle.MINING
    );

    /**
     * Die beim Laden übergebene Vanilla-Biomquelle. Sie wird nur noch zum
     * Serialisieren und als Grundlage der Insel-Biomliste benutzt.
     */
    private final BiomeSource baseBiomeSource;
    /** Wird in {@link #createState} auf den echten Welt-Seed gesetzt. */
    private volatile long layoutSeed = FALLBACK_SEED;
    /** Insel, auf der der Spieler sicher spawnen kann. */
    private volatile Island spawnIsland;
    /** Alle Biome, die für Inseln benutzt werden dürfen. */
    private volatile List<BiomeChoice> biomePool = List.of();
    private volatile List<BiomeChoice> miningBiomePool = List.of();
    private volatile BiomeChoice spawnBiome;
    /** Biom für das Nichts; keine Struktur darf dort einen Start finden. */
    private volatile BiomeChoice voidBiome;

    /**
     * Für Strukturen reservierte Inseln, nach Rasterzelle sortiert.
     * Wird nur während {@link #createState} geschrieben und danach nur gelesen.
     */
    private final Map<Long, List<Island>> forcedIslands = new HashMap<>();
    private final Map<Long, List<Island>> islandCache = new ConcurrentHashMap<>();

    /**
     * Biom-Sicht für Strukturen und Chunks. Sie liefert auf Inseln das
     * Insel-Biom und im Nichts ein neutrales Biom.
     */
    private final BiomeSource islandBiomeSource = new IslandBiomeSource();

    public SkyblockChunkGenerator(BiomeSource biomeSource) {
        super(biomeSource);
        this.baseBiomeSource = biomeSource;

        // Vanilla-Strukturen prüfen intern gegen ChunkGenerator.biomeSource,
        // nicht gegen getBiomeSource(). Deshalb muss das Feld selbst auf die
        // inselbewusste Sicht zeigen.
        ((ChunkGeneratorAccessor) this).funnymod$setBiomeSource(this.islandBiomeSource);
    }

    @Override
    protected MapCodec<? extends ChunkGenerator> codec() {
        return CODEC;
    }

    @Override
    public BiomeSource getBiomeSource() {
        return islandBiomeSource;
    }

    @Override
    public ChunkGeneratorStructureState createState(HolderLookup<StructureSet> structureSetLookup,
                                                    RandomState randomState,
                                                    long seed) {
        FunnyModLogger.logWorldGen("SKYBLOCK", "=== ChunkGenerator createState() gestartet ===");
        FunnyModLogger.logWorldGen("SKYBLOCK", "Seed: " + seed);
        
        this.layoutSeed = seed;
        this.forcedIslands.clear();
        this.islandCache.clear();
        initializeBiomePool();
        
        FunnyModLogger.logWorldGen("SKYBLOCK", "Biome-Pool initialisiert: " + biomePool.size() + " Biome");

        // Die Vanilla-Spawn-Suche fragt den Biom-Sampler nach einer Position.
        // Genau dort legen wir eine sichere Spawn-Insel an.
        BlockPos spawnCandidate = randomState.sampler().findSpawnPosition();
        int centerX = spawnCandidate.getX();
        int centerZ = spawnCandidate.getZ();
        BiomeChoice spawnChoice = spawnBiome != null
                ? spawnBiome
                : (biomePool.isEmpty() ? null : biomePool.get(0));
        if (spawnChoice == null) {
            throw new IllegalStateException("SkyBlock: Keine passenden Vanilla-Biome gefunden");
        }
        this.spawnIsland = new Island(
                centerX, centerZ, 13, 13, SPAWN_TOP, 12, 2,
                seed ^ 0x51A7E5L, true, false, false, spawnChoice.holder(), spawnChoice.path()
        );
        LOGGER.info("SkyBlock: Spawn-Insel bei {},{} (Seed {})", centerX, centerZ, seed);
        FunnyModLogger.logWorldGen("SKYBLOCK", 
            String.format("Spawn-Insel erstellt bei (%d, %d) mit Biom: %s", 
                centerX, centerZ, spawnChoice.path()));

        List<Holder<StructureSet>> allowedSets = structureSetLookup.listElements()
                .map(holder -> (Holder<StructureSet>) holder)
                .filter(this::isAllowedStructureSet)
                .toList();
        
        FunnyModLogger.logWorldGen("SKYBLOCK", 
            allowedSets.size() + " erlaubte Struktur-Sets gefunden");

        // Vanilla-Strukturstatus. createForFlat verhindert, dass der normale
        // Struktur-Raster-Code die Inseln mit Luft-Strukturen flutet.
        ChunkGeneratorStructureState state = ChunkGeneratorStructureState.createForFlat(
                randomState, seed, islandBiomeSource, allowedSets.stream()
        );

        buildStructureIslands(state, centerX, centerZ);
        this.islandCache.clear();
        
        int forcedCount = forcedIslands.values().stream().mapToInt(List::size).sum();
        FunnyModLogger.logWorldGen("SKYBLOCK", 
            forcedCount + " Struktur-Inseln reserviert");

        LOGGER.info("SkyBlock: {} Biome verfügbar, {} Struktur-Inseln reserviert",
                biomePool.size(), forcedCount);
        
        FunnyModLogger.logWorldGen("SKYBLOCK", "=== ChunkGenerator createState() abgeschlossen ===");
        return state;
    }

    @Override
    public CompletableFuture<ChunkAccess> createBiomes(RandomState randomState,
                                                       Blender blender,
                                                       StructureManager structureManager,
                                                       ChunkAccess chunk) {
        // Wichtig: die Insel-Biom-Sicht benutzen, nicht das rohe Multi-Noise-
        // Biom. Sonst wären alle Inseln Wüste und Strukturen würden nicht passen.
        chunk.fillBiomesFromNoise(islandBiomeSource, randomState.sampler());
        return CompletableFuture.completedFuture(chunk);
    }

    @Override
    public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender,
                                                        RandomState randomState,
                                                        StructureManager structureManager,
                                                        ChunkAccess chunk) {
        ChunkPos chunkPos = chunk.getPos();
        FunnyModLogger.logChunkLoad("SKYBLOCK", chunkPos.x(), chunkPos.z(), "fillFromNoise() gestartet");
        
        long startTime = System.currentTimeMillis();
        
        int minX = chunkPos.getMinBlockX();
        int maxX = chunkPos.getMaxBlockX();
        int minZ = chunkPos.getMinBlockZ();
        int maxZ = chunkPos.getMaxBlockZ();

        int minRegionX = regionCoordinate(minX - MAX_ISLAND_RADIUS);
        int maxRegionX = regionCoordinate(maxX + MAX_ISLAND_RADIUS);
        int minRegionZ = regionCoordinate(minZ - MAX_ISLAND_RADIUS);
        int maxRegionZ = regionCoordinate(maxZ + MAX_ISLAND_RADIUS);
        
        int islandsGenerated = 0;

        for (int regionX = minRegionX; regionX <= maxRegionX; regionX++) {
            for (int regionZ = minRegionZ; regionZ <= maxRegionZ; regionZ++) {
                for (Island island : islandsForRegion(regionX, regionZ)) {
                    generateIsland(chunk, island, randomState);
                    islandsGenerated++;
                }
            }
        }
        
        FunnyModLogger.logChunkLoad("SKYBLOCK", chunkPos.x(), chunkPos.z(), 
            islandsGenerated + " Inseln generiert");

        // Spawn-Insel zuletzt, damit sie bei einer seltenen Überschneidung gewinnt.
        Island spawn = this.spawnIsland;
        if (spawn != null) {
            generateIsland(chunk, spawn, randomState);
            generateSpawnTree(chunk, spawn);
            FunnyModLogger.logChunkLoad("SKYBLOCK", chunkPos.x(), chunkPos.z(), 
                "Spawn-Insel und Baum generiert");
        }

        // Ohne diese Höhenkarten würden Bäume, Blumen usw. im Nichts landen.
        Heightmap.primeHeightmaps(chunk, Set.of(
                Heightmap.Types.WORLD_SURFACE_WG,
                Heightmap.Types.OCEAN_FLOOR_WG
        ));
        
        FunnyModLogger.logChunkLoad("SKYBLOCK", chunkPos.x(), chunkPos.z(), 
            "Heightmaps initialisiert");

        long duration = System.currentTimeMillis() - startTime;
        FunnyModLogger.logChunkLoad("SKYBLOCK", chunkPos.x(), chunkPos.z(), 
            String.format("fillFromNoise() abgeschlossen in %dms", duration));

        return CompletableFuture.completedFuture(chunk);
    }

    /**
     * Verhindert Strukturen in reinen Luft-Chunks. Die für Strukturen
     * reservierten Inseln liegen exakt auf den Vanilla-Strukturpositionen,
     * dort darf der normale Generator anschließend arbeiten.
     */
    @Override
    public void createStructures(RegistryAccess registryAccess,
                                 ChunkGeneratorStructureState structureState,
                                 StructureManager structureManager,
                                 ChunkAccess chunk,
                                 StructureTemplateManager templateManager,
                                 ResourceKey<Level> levelKey) {
        if (!hasIslandInChunk(chunk.getPos())) {
            return;
        }
        super.createStructures(registryAccess, structureState, structureManager,
                chunk, templateManager, levelKey);
    }

    /**
     * Wird nach der normalen Biom-Dekoration aufgerufen. Hier kommt die
     * Starter-Truhe auf die Spawn-Insel – erst nach den Bäumen, damit sie
     * nicht von einem Baum überschrieben wird.
     */
    @Override
    public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager structureManager) {
        super.applyBiomeDecoration(level, chunk, structureManager);
        placeStarterChest(chunk);
    }

    private void placeStarterChest(ChunkAccess chunk) {
        Island spawn = this.spawnIsland;
        if (spawn == null) {
            return;
        }

        int chestX = spawn.centerX() + 3;
        int chestZ = spawn.centerZ() + 3;
        BlockPos pos = new BlockPos(chestX, SPAWN_TOP + 1, chestZ);
        if (!chunk.getPos().equals(ChunkPos.containing(pos))) {
            return;
        }

        BlockState state = Blocks.CHEST.defaultBlockState();
        BlockState oldState = chunk.getBlockState(pos);
        if (oldState.is(Blocks.CHEST)) {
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

    /** Erzeugt eine einzelne Insel (nur den Teil, der in diesem Chunk liegt). */
    private void generateIsland(ChunkAccess chunk, Island island, RandomState randomState) {
        ChunkPos chunkPos = chunk.getPos();
        int extentX = (int) Math.ceil(island.radiusX() * 1.3);
        int extentZ = (int) Math.ceil(island.radiusZ() * 1.3);
        int minX = Math.max(chunkPos.getMinBlockX(), island.centerX() - extentX);
        int maxX = Math.min(chunkPos.getMaxBlockX(), island.centerX() + extentX);
        int minZ = Math.max(chunkPos.getMinBlockZ(), island.centerZ() - extentZ);
        int maxZ = Math.min(chunkPos.getMaxBlockZ(), island.centerZ() + extentZ);

        if (minX > maxX || minZ > maxZ) {
            return;
        }

        Palette palette = island.spawn() ? SPAWN_PALETTE
                : (island.mining() ? MINING_PALETTE : paletteFor(island.biomePath()));
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                if (!island.contains(x, z)) {
                    continue;
                }

                int surface = island.surfaceY(x, z);
                int bottom = island.bottomY(x, z);

                for (int y = bottom; y <= surface; y++) {
                    BlockState state = blockStateAt(palette, island, x, y, z, surface);
                    chunk.setBlockState(pos.set(x, y, z), state, 3);
                }
            }
        }
    }

    /** Setzt einen Block nur, wenn er innerhalb dieses Chunks liegt. */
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

    /** Baut einen kleinen Eichenbaum auf die Spawn-Insel (garantiert Holz & Setzlinge). */
    private void generateSpawnTree(ChunkAccess chunk, Island spawn) {
        int baseX = spawn.centerX() - 4;
        int baseZ = spawn.centerZ() - 4;
        int baseY = SPAWN_TOP + 1;
        int trunkHeight = 4;

        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dy = 0; dy < trunkHeight; dy++) {
            placeIfInside(chunk, pos, baseX, baseY + dy, baseZ, Blocks.OAK_LOG.defaultBlockState());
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

    private BlockState blockStateAt(Palette palette, Island island, int x, int y, int z, int surface) {
        if (island.mining()) {
            return miningState(x, y, z, surface);
        }
        if (y == surface) {
            return palette.top();
        }
        if (y >= surface - 2) {
            return palette.filler();
        }
        return stoneState(palette.style(), x, y, z, surface);
    }

    /**
     * Sehr ergiebige Minen-Insel: Stein/Deepslate/Tuff mit echten Erzadern.
     * Die Adern sind grob 2x2x2-Blöcke groß, damit sie beim Abbauen wie
     * natürliche Erzgänge wirken.
     */
    private BlockState miningState(int x, int y, int z, int surface) {
        boolean deep = y < surface - 12;
        long coarse = Math.floorMod(oreHash(x >> 1, y >> 1, z >> 1), 10_000L);

        BlockState ore = null;
        if (coarse < 210) {
            ore = deep ? Blocks.DEEPSLATE_COAL_ORE.defaultBlockState() : Blocks.COAL_ORE.defaultBlockState();
        } else if (coarse < 380) {
            ore = deep ? Blocks.DEEPSLATE_IRON_ORE.defaultBlockState() : Blocks.IRON_ORE.defaultBlockState();
        } else if (coarse < 530) {
            ore = deep ? Blocks.DEEPSLATE_COPPER_ORE.defaultBlockState() : Blocks.COPPER_ORE.defaultBlockState();
        } else if (coarse < 610) {
            ore = deep ? Blocks.DEEPSLATE_REDSTONE_ORE.defaultBlockState() : Blocks.REDSTONE_ORE.defaultBlockState();
        } else if (coarse < 680) {
            ore = deep ? Blocks.DEEPSLATE_GOLD_ORE.defaultBlockState() : Blocks.GOLD_ORE.defaultBlockState();
        } else if (coarse < 730) {
            ore = deep ? Blocks.DEEPSLATE_LAPIS_ORE.defaultBlockState() : Blocks.LAPIS_ORE.defaultBlockState();
        } else if (coarse < 755) {
            ore = deep ? Blocks.DEEPSLATE_DIAMOND_ORE.defaultBlockState() : Blocks.DIAMOND_ORE.defaultBlockState();
        } else if (coarse < 770) {
            ore = deep ? Blocks.DEEPSLATE_EMERALD_ORE.defaultBlockState() : Blocks.EMERALD_ORE.defaultBlockState();
        }
        if (ore != null) {
            return ore;
        }

        long rock = Math.floorMod(oreHash(x, y, z), 100L);
        if (rock < 8) {
            return deep ? Blocks.TUFF.defaultBlockState() : Blocks.ANDESITE.defaultBlockState();
        }
        if (rock < 14) {
            return deep ? Blocks.DEEPSLATE.defaultBlockState() : Blocks.STONE.defaultBlockState();
        }
        return deep ? Blocks.DEEPSLATE.defaultBlockState() : Blocks.STONE.defaultBlockState();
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

        if (style == StoneStyle.TERRACOTTA || style == StoneStyle.GRAVEL || style == StoneStyle.MINING) {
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

    /**
     * Oberflächen-Palette passend zum echten Vanilla-Biom. Damit bekommen
     * Wüste, Schnee, Dschungel, Badlands usw. ihre typischen Blöcke.
     */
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

        List<BiomeChoice> mining = new ArrayList<>();
        for (BiomeChoice choice : pool) {
            if (MINING_BIOMES.contains(choice.path())) {
                mining.add(choice);
            }
        }
        this.miningBiomePool = mining.isEmpty() ? this.biomePool : List.copyOf(mining);
        this.spawnBiome = byPath.get("plains");
        if (this.spawnBiome == null && !pool.isEmpty()) {
            this.spawnBiome = pool.get(0);
        }

        // Das Nichts bekommt ein Biom, das in keiner der erlaubten
        // Strukturen vorkommt. Dadurch können Dörfer & Co. nicht einfach
        // im Luftraum starten und ihre Bewohner fallen ins Leere.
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

    private BiomeChoice biomeByPath(String path) {
        for (BiomeChoice choice : biomePool) {
            if (choice.path().equals(path)) {
                return choice;
            }
        }
        return null;
    }

    private BiomeChoice pickBiome(RandomSource random, boolean mining) {
        List<BiomeChoice> pool = mining ? miningBiomePool : biomePool;
        if (pool.isEmpty()) {
            pool = biomePool;
        }
        if (pool.isEmpty()) {
            return spawnBiome;
        }
        return pool.get(random.nextInt(pool.size()));
    }

    /**
     * Sucht für jede wichtige Struktur eine passende Vanilla-Strukturposition
     * und legt dort eine Insel an. Die eigentliche Struktur wird danach vom
     * normalen Vanilla-Generator gesetzt – inklusive /locate-Unterstützung.
     */
    private void buildStructureIslands(ChunkGeneratorStructureState state, int spawnX, int spawnZ) {
        List<Island> chosen = new ArrayList<>();
        List<Holder<StructureSet>> sets = new ArrayList<>(state.possibleStructureSets());
        sets.sort(Comparator.comparing(holder -> holder.unwrapKey()
                .map(key -> key.identifier().toString()).orElse("")));

        RandomSource random = RandomSource.create(layoutSeed ^ 0x57A0C7L);

        for (Holder<StructureSet> setHolder : sets) {
            Optional<ResourceKey<StructureSet>> key = setHolder.unwrapKey();
            if (key.isEmpty()) {
                continue;
            }
            String setId = key.get().identifier().getPath();
            if (!FORCED_STRUCTURE_SETS.contains(setId)) {
                continue;
            }

            ChunkPos candidate = findCandidateChunk(state, setHolder, spawnX, spawnZ, chosen);
            if (candidate == null) {
                continue;
            }

            BiomeChoice biome = pickStructureBiome(setHolder.value(), random,
                    setId.equals("strongholds"));
            if (biome == null) {
                LOGGER.warn("SkyBlock: Kein passendes Biom für Struktur {} gefunden", setId);
                continue;
            }

            Island island = createStructureIsland(candidate, biome, setId, random);
            chosen.add(island);
            long regionKey = regionKey(
                    regionCoordinate(island.centerX()),
                    regionCoordinate(island.centerZ())
            );
            forcedIslands.computeIfAbsent(regionKey, ignored -> new ArrayList<>()).add(island);
            LOGGER.info("SkyBlock: {} auf Insel bei {},{} (Biom {}, Oberkante {})",
                    setId, island.centerX(), island.centerZ(), biome.path(), island.topY());
        }
    }

    private ChunkPos findCandidateChunk(ChunkGeneratorStructureState state,
                                         Holder<StructureSet> setHolder,
                                         int spawnX, int spawnZ,
                                         List<Island> chosen) {
        StructureSet set = setHolder.value();
        StructurePlacement placement = set.placement();
        long seed = state.getLevelSeed();

        if (placement instanceof RandomSpreadStructurePlacement spread) {
            ChunkPos best = null;
            double bestDistance = Double.MAX_VALUE;
            for (int gridX = -8; gridX <= 8; gridX++) {
                for (int gridZ = -8; gridZ <= 8; gridZ++) {
                    int spacing = spread.spacing();
                    ChunkPos candidate = spread.getPotentialStructureChunk(seed,
                            (Math.floorDiv(spawnX >> 4, spacing) + gridX) * spacing,
                            (Math.floorDiv(spawnZ >> 4, spacing) + gridZ) * spacing);
                    if (!spread.isStructureChunk(state, candidate.x(), candidate.z())) continue;
                    double distance = distanceSquared(candidate, spawnX, spawnZ);
                    if (distance < 160.0 * 160.0 || distance > 6000.0 * 6000.0) {
                        continue;
                    }
                    if (tooClose(candidate, chosen, 180.0)) {
                        continue;
                    }
                    if (distance < bestDistance) {
                        bestDistance = distance;
                        best = candidate;
                    }
                }
            }
            return best;
        }

        if (placement instanceof ConcentricRingsStructurePlacement rings) {
            try {
                state.ensureStructuresGenerated();
                ChunkPos best = null;
                double bestDistance = Double.MAX_VALUE;
                for (ChunkPos candidate : state.getRingPositionsFor(rings)) {
                    double distance = distanceSquared(candidate, spawnX, spawnZ);
                    if (distance < 160.0 * 160.0 || distance > 6000.0 * 6000.0) {
                        continue;
                    }
                    if (tooClose(candidate, chosen, 180.0)) {
                        continue;
                    }
                    if (distance < bestDistance) {
                        bestDistance = distance;
                        best = candidate;
                    }
                }
                return best;
            } catch (RuntimeException exception) {
                LOGGER.warn("SkyBlock: Stronghold-Ringpositionen konnten nicht berechnet werden", exception);
            }
        }

        return null;
    }

    private static boolean tooClose(ChunkPos candidate, List<Island> chosen, double minDistance) {
        double minSquared = minDistance * minDistance;
        int x = candidate.getMiddleBlockX();
        int z = candidate.getMiddleBlockZ();
        for (Island island : chosen) {
            double dx = island.centerX() - x;
            double dz = island.centerZ() - z;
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
            return null;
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

    private Island createStructureIsland(ChunkPos chunkPos, BiomeChoice biome, String setId, RandomSource random) {
        boolean stronghold = setId.equals("strongholds");
        int baseRadius = switch (setId) {
            case "villages" -> 56;
            case "strongholds" -> 60;
            case "woodland_mansions" -> 52;
            case "pillager_outposts" -> 34;
            default -> 32;
        };
        int radiusX = baseRadius + random.nextInt(3);
        int radiusZ = baseRadius + random.nextInt(3);
        int topY = 68 + random.nextInt(5);
        int depth = stronghold ? 64 + random.nextInt(8)
                : setId.equals("villages") ? 22 + random.nextInt(8)
                : 18 + random.nextInt(8);
        return new Island(
                chunkPos.getMiddleBlockX(), chunkPos.getMiddleBlockZ(),
                radiusX, radiusZ, topY, depth, 0, random.nextLong(),
                false, stronghold, true, biome.holder(), biome.path()
        );
    }

    /** Berechnet die Inseln für ein Rasterfeld deterministisch aus dem Seed. */
    private List<Island> islandsForRegion(int regionX, int regionZ) {
        long key = regionKey(regionX, regionZ);
        return islandCache.computeIfAbsent(key, ignored -> {
            List<Island> forced = forcedIslands.get(key);
            if (forced != null && !forced.isEmpty()) {
                return List.copyOf(forced);
            }
            Island island = createNaturalIsland(regionX, regionZ);
            return island == null ? List.of() : List.of(island);
        });
    }

    private Island createNaturalIsland(int regionX, int regionZ) {
        long seed = Mth.getSeed(regionX, 0, regionZ) ^ layoutSeed ^ 0x9E3779B97F4A7C15L;
        RandomSource random = RandomSource.create(seed);

        int centerX = regionX * REGION_SIZE + REGION_MARGIN + random.nextInt(REGION_JITTER);
        int centerZ = regionZ * REGION_SIZE + REGION_MARGIN + random.nextInt(REGION_JITTER);

        boolean mining = random.nextFloat() < 0.125F;
        int radiusX;
        int radiusZ;
        int topY;
        int depth;
        int hill;
        if (mining) {
            radiusX = 25 + random.nextInt(8);
            radiusZ = 25 + random.nextInt(8);
            topY = 52 + random.nextInt(27);
            depth = 26 + random.nextInt(21);
            hill = 3 + random.nextInt(4);
        } else {
            radiusX = 9 + random.nextInt(16);
            radiusZ = 9 + random.nextInt(16);
            topY = 56 + random.nextInt(31);
            depth = 10 + random.nextInt(17);
            hill = 2 + random.nextInt(5);
        }

        BiomeChoice biome = pickBiome(random, mining);
        if (biome == null) {
            return null;
        }

        Island island = new Island(
                centerX, centerZ, radiusX, radiusZ, topY, depth, hill,
                random.nextLong(), false, mining, false, biome.holder(), biome.path()
        );

        // In der Nähe der Spawn-Insel keine zweite Insel erzeugen.
        Island spawn = this.spawnIsland;
        if (spawn != null) {
            long dx = (long) island.centerX() - spawn.centerX();
            long dz = (long) island.centerZ() - spawn.centerZ();
            if (dx * dx + dz * dz < 48L * 48L) {
                return null;
            }
        }

        // Große Struktur-Inseln nicht von einer natürlichen Insel
        // überlappen lassen, sonst verschmilzt die Oberfläche unschön.
        if (overlapsForcedIsland(centerX, centerZ, Math.max(radiusX, radiusZ))) {
            return null;
        }
        return island;
    }

    private boolean overlapsForcedIsland(int x, int z, int radius) {
        for (List<Island> islands : forcedIslands.values()) {
            for (Island forced : islands) {
                double reach = radius + Math.max(forced.radiusX(), forced.radiusZ()) + 12.0;
                double dx = x - forced.centerX();
                double dz = z - forced.centerZ();
                if (dx * dx + dz * dz < reach * reach) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Höchste Insel an einer Position (für Höhenkarten und Biom-Sicht). */
    private Island highestIslandAt(int x, int z) {
        Island best = null;
        int bestSurface = Integer.MIN_VALUE;

        int minRegionX = regionCoordinate(x - MAX_ISLAND_RADIUS);
        int maxRegionX = regionCoordinate(x + MAX_ISLAND_RADIUS);
        int minRegionZ = regionCoordinate(z - MAX_ISLAND_RADIUS);
        int maxRegionZ = regionCoordinate(z + MAX_ISLAND_RADIUS);

        for (int regionX = minRegionX; regionX <= maxRegionX; regionX++) {
            for (int regionZ = minRegionZ; regionZ <= maxRegionZ; regionZ++) {
                for (Island island : islandsForRegion(regionX, regionZ)) {
                    if (island.contains(x, z)) {
                        int surface = island.surfaceY(x, z);
                        if (surface > bestSurface) {
                            bestSurface = surface;
                            best = island;
                        }
                    }
                }
            }
        }

        Island spawn = this.spawnIsland;
        if (spawn != null && spawn.contains(x, z)) {
            int surface = spawn.surfaceY(x, z);
            if (surface > bestSurface) {
                best = spawn;
            }
        }
        return best;
    }

    /**
     * Strukturen starten ausschließlich auf den eigens dafür reservierten,
     * großen Inseln. Natürliche Inseln bleiben strukturell leer, damit
     * kein Dorf oder Tempel über den Rand hinaus in die Luft ragt.
     */
    private boolean hasIslandInChunk(ChunkPos chunkPos) {
        Island island = highestIslandAt(chunkPos.getMiddleBlockX(), chunkPos.getMiddleBlockZ());
        return island != null && island.forced();
    }

    private static int regionCoordinate(int blockCoordinate) {
        return Math.floorDiv(blockCoordinate, REGION_SIZE);
    }

    private static long regionKey(int regionX, int regionZ) {
        return ((long) regionX << 32) ^ (regionZ & 0xFFFFFFFFL);
    }

    @Override
    public void applyCarvers(WorldGenRegion region, long seed, RandomState randomState,
                             net.minecraft.world.level.biome.BiomeManager biomeManager,
                             StructureManager structureManager, ChunkAccess chunk) {
        // Keine Höhlen/Fluid-Carver – die Inseln bleiben kompakt.
    }

    @Override
    public void buildSurface(WorldGenRegion region, StructureManager structureManager,
                             RandomState randomState, ChunkAccess chunk) {
        // Oberfläche wird bereits in fillFromNoise gesetzt.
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
        return Math.max(level.getMinY() + 1, SPAWN_TOP + 1);
    }

    @Override
    public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor level, RandomState randomState) {
        Island island = highestIslandAt(x, z);
        if (island == null) {
            return level.getMinY();
        }
        int surface = island.surfaceY(x, z);
        return Math.min(level.getMaxY() - 1, Math.max(level.getMinY(), surface + 1));
    }

    @Override
    public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor level, RandomState randomState) {
        int minY = level.getMinY();
        BlockState[] column = new BlockState[level.getHeight()];
        BlockState air = Blocks.AIR.defaultBlockState();
        Arrays.fill(column, air);

        Island island = highestIslandAt(x, z);
        if (island != null) {
            Palette palette = island.spawn() ? SPAWN_PALETTE
                    : (island.mining() ? MINING_PALETTE : paletteFor(island.biomePath()));
            int surface = island.surfaceY(x, z);
            int bottom = island.bottomY(x, z);

            for (int y = Math.max(minY, bottom); y <= Math.min(surface, minY + column.length - 1); y++) {
                column[y - minY] = blockStateAt(palette, island, x, y, z, surface);
            }
        }

        return new NoiseColumn(minY, column);
    }

    @Override
    public void addDebugScreenInfo(List<String> info, RandomState randomState, BlockPos pos) {
        Island island = highestIslandAt(pos.getX(), pos.getZ());
        if (island == null) {
            info.add("SkyBlock: Luft");
        } else {
            info.add("SkyBlock: " + island.biomePath()
                    + (island.mining() ? " (Minen-Insel)" : "")
                    + " @ " + island.centerX() + "," + island.centerZ());
        }
        info.add("SkyBlock: Inselraster " + REGION_SIZE + " Blöcke");
    }

    private boolean isAllowedStructureSet(Holder<StructureSet> holder) {
        return holder.unwrapKey()
                .map(key -> key.identifier().getNamespace().equals("minecraft")
                        && ALLOWED_STRUCTURE_SETS.contains(key.identifier().getPath()))
                .orElse(false);
    }

    private final class IslandBiomeSource extends BiomeSource {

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
            int x = quartX << 2, z = quartZ << 2;
            Island island = highestIslandAt(x, z);
            if (island != null) {
                return island.biome();
            }
            Island spawn = spawnIsland;
            if (spawn != null && Math.abs(x - spawn.centerX()) <= spawn.radiusX() + SPAWN_BIOME_MARGIN
                    && Math.abs(z - spawn.centerZ()) <= spawn.radiusZ() + SPAWN_BIOME_MARGIN) {
                return spawn.biome();
            }
            BiomeChoice fallback = voidBiome;
            if (fallback != null) {
                return fallback.holder();
            }
            return baseBiomeSource.getNoiseBiome(quartX, quartY, quartZ, sampler);
        }
    }

    private enum StoneStyle {
        STONE,
        DEEPSLATE_MIX,
        TERRACOTTA,
        GRAVEL,
        MINING
    }

    private record Palette(BlockState top, BlockState filler, StoneStyle style) {
    }

    private record BiomeChoice(Holder<Biome> holder, String path) {
    }

    /**
     * Eine schwebende Insel. Die Oberfläche ist eine leicht verzerrte
     * Ellipse mit Hügeln; nach unten läuft sie kegelförmig zu.
     */
    private record Island(int centerX, int centerZ, int radiusX, int radiusZ,
                          int topY, int depth, int hill, long shapeSeed,
                          boolean spawn, boolean mining, boolean forced,
                          Holder<Biome> biome, String biomePath) {

        boolean contains(int x, int z) {
            double nx = (x - centerX) / (double) radiusX;
            double nz = (z - centerZ) / (double) radiusZ;
            double distance = Math.sqrt(nx * nx + nz * nz);
            if (distance > 1.3) {
                return false;
            }
            double theta = Math.atan2(nz, nx);
            return distance <= radialScale(theta);
        }

        /** Unregelmäßige Inselform über mehrere Sinuswellen. */
        double radialScale(double theta) {
            // Spawn- und Struktur-Inseln bleiben kreisrund und flach, damit
            // Gebäude nicht über den Rand oder in eine Schräge ragen.
            if (spawn || forced) {
                return 1.0;
            }
            double phase1 = ((shapeSeed & 0xFFFFL) / 65535.0) * Math.PI * 2.0;
            double phase2 = (((shapeSeed >>> 16) & 0xFFFFL) / 65535.0) * Math.PI * 2.0;
            double phase3 = (((shapeSeed >>> 32) & 0xFFFFL) / 65535.0) * Math.PI * 2.0;
            return 1.0
                    + 0.14 * Math.sin(3.0 * theta + phase1)
                    + 0.07 * Math.sin(5.0 * theta + phase2)
                    + 0.035 * Math.sin(7.0 * theta + phase3);
        }

        double edge(int x, int z) {
            double nx = (x - centerX) / (double) radiusX;
            double nz = (z - centerZ) / (double) radiusZ;
            double distance = Math.sqrt(nx * nx + nz * nz);
            double scale = radialScale(Math.atan2(nz, nx));
            return Math.max(0.0, 1.0 - distance / scale);
        }

        int surfaceY(int x, int z) {
            if (spawn || forced) {
                return topY;
            }
            double e = edge(x, z);
            double variation = Math.sin((x + (shapeSeed & 31L)) * 0.29)
                    * Math.cos((z - ((shapeSeed >>> 5) & 31L)) * 0.27);
            int lift = (int) Math.round(e * hill + e * e * variation * 2.0);
            return topY + lift;
        }

        int bottomY(int x, int z) {
            return surfaceY(x, z) - (2 + (int) Math.round(edge(x, z) * depth));
        }
    }
}
