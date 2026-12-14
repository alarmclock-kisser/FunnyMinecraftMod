package de.funnymod.abyss;

import de.funnymod.FunnyMod;
import net.minecraft.core.RegistrySynchronization;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Optional;

/** Projects the full server-side Abyss into the vanilla client's supported Y range. */
public final class AbyssClientProjection {
    private static final Logger LOGGER = LoggerFactory.getLogger("AbyssVanillaProjection");

    public static final int CLIENT_MIN_Y = -2_032;
    public static final int CLIENT_HEIGHT = 4_064;
    public static final int CLIENT_MAX_Y_EXCLUSIVE = CLIENT_MIN_Y + CLIENT_HEIGHT;
    public static final int MAX_VISIBLE_DEPTH = AbyssWorldLayout.MAX_VISIBLE_DEPTH;
    public static final int SURFACE_Y = AbyssWorldLayout.SURFACE_Y;
    public static final int FIRST_CLIENT_SECTION = CLIENT_MIN_Y >> 4;
    public static final int CLIENT_SECTION_COUNT = CLIENT_HEIGHT >> 4;
    public static final int FIRST_CLIENT_LIGHT_SECTION = FIRST_CLIENT_SECTION - 1;
    public static final int CLIENT_LIGHT_SECTION_COUNT = CLIENT_SECTION_COUNT + 2;
    public static final int HEIGHTMAP_BITS = 12;

    private AbyssClientProjection() {}

    public static boolean isAbyssLevel(Level level) {
        int minY = level.getMinY();
        if (minY != AbyssChunkGenerator.WORLD_MIN_Y && minY != CLIENT_MIN_Y) return false;
        if (level instanceof ServerLevel serverLevel) {
            var chunkSource = serverLevel.getChunkSource();
            return chunkSource != null
                    && chunkSource.getGenerator() instanceof AbyssChunkGenerator;
        }
        return level.dimensionTypeRegistration().unwrapKey()
                .map(key -> key.identifier().equals(FunnyMod.id("abyss")))
                .orElse(false);
    }

    public static boolean containsY(int y) {
        return y >= CLIENT_MIN_Y && y < CLIENT_MAX_Y_EXCLUSIVE;
    }

    public static boolean containsSectionY(int sectionY) {
        return sectionY >= FIRST_CLIENT_SECTION
                && sectionY < FIRST_CLIENT_SECTION + CLIENT_SECTION_COUNT;
    }

    /** Keeps shallow worlds at their configured bottom and clips deeper worlds at the vanilla boundary. */
    public static int vanillaFloorY(int configuredDepth) {
        return Math.max(CLIENT_MIN_Y, SURFACE_Y - configuredDepth);
    }

    public static int vanillaFloorY(ServerLevel level) {
        AbyssChunkGenerator generator = (AbyssChunkGenerator) level.getChunkSource().getGenerator();
        return vanillaFloorY(generator.settings().maxDepth());
    }

    public static boolean containsBlockUpdateY(int y, int floorY) {
        return y > floorY && containsY(y);
    }

    public static int sectionIndex(int firstSectionY, int sectionY) {
        return sectionY - firstSectionY;
    }

    public static List<RegistrySynchronization.PackedRegistryEntry> projectDimensionTypes(
            List<RegistrySynchronization.PackedRegistryEntry> entries) {
        List<RegistrySynchronization.PackedRegistryEntry> projected = new ArrayList<>(entries.size());
        for (RegistrySynchronization.PackedRegistryEntry entry : entries) {
            if (!entry.id().equals(FunnyMod.id("abyss"))) {
                projected.add(entry);
                continue;
            }
            if (entry.data().isEmpty()) {
                throw new IllegalStateException("Abyss dimension type has no data in outgoing registry sync");
            }
            if (!(entry.data().get() instanceof CompoundTag dimensionType)) {
                throw new IllegalStateException("Abyss dimension type registry data is not a compound tag");
            }

            int serverMinY = dimensionType.getInt("min_y").orElse(Integer.MIN_VALUE);
            int serverHeight = dimensionType.getInt("height").orElse(-1);
            LOGGER.info("Projecting Abyss DimensionType for vanilla client: server Y {}..{} (height {}), "
                            + "client Y {}..{} (height {})",
                    serverMinY, serverMinY + serverHeight - 1, serverHeight,
                    CLIENT_MIN_Y, CLIENT_MAX_Y_EXCLUSIVE - 1, CLIENT_HEIGHT);

            CompoundTag vanillaDimensionType = dimensionType.copy();
            vanillaDimensionType.putInt("min_y", CLIENT_MIN_Y);
            vanillaDimensionType.putInt("height", CLIENT_HEIGHT);
            vanillaDimensionType.putInt("logical_height", CLIENT_HEIGHT);
            projected.add(new RegistrySynchronization.PackedRegistryEntry(
                    entry.id(), Optional.of(vanillaDimensionType)));
        }
        return List.copyOf(projected);
    }

    public static ProjectedLightLayer projectLightLayer(BitSet sourceMask, BitSet sourceEmptyMask,
                                                         List<byte[]> sourceUpdates, int sourceMinSection) {
        BitSet mask = new BitSet(CLIENT_LIGHT_SECTION_COUNT);
        BitSet emptyMask = new BitSet(CLIENT_LIGHT_SECTION_COUNT);
        List<byte[]> updates = new ArrayList<>();
        int dataIndex = 0;

        for (int sourceIndex = sourceMask.nextSetBit(0);
             sourceIndex >= 0;
             sourceIndex = sourceMask.nextSetBit(sourceIndex + 1)) {
            boolean empty = sourceEmptyMask.get(sourceIndex);
            byte[] data = null;
            if (!empty) {
                if (dataIndex >= sourceUpdates.size()) {
                    throw new IllegalStateException("Light update mask has more data sections than payloads");
                }
                data = sourceUpdates.get(dataIndex++);
            }

            int sectionY = sourceMinSection + sourceIndex;
            int projectedIndex = sectionY - FIRST_CLIENT_LIGHT_SECTION;
            if (projectedIndex < 0 || projectedIndex >= CLIENT_LIGHT_SECTION_COUNT) continue;

            mask.set(projectedIndex);
            if (empty) {
                emptyMask.set(projectedIndex);
            } else {
                updates.add(data);
            }
        }

        if (dataIndex != sourceUpdates.size()) {
            throw new IllegalStateException("Light update payload count does not match its mask");
        }
        return new ProjectedLightLayer(mask, emptyMask, List.copyOf(updates));
    }

    public record ProjectedLightLayer(BitSet mask, BitSet emptyMask, List<byte[]> updates) {}
}
