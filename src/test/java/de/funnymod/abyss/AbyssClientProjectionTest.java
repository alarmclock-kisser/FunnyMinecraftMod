package de.funnymod.abyss;

import de.funnymod.FunnyMod;
import net.minecraft.core.RegistrySynchronization;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.BitSet;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AbyssClientProjectionTest {
    @Test
    void abyssWorldKeepsServerDepthAndProjectsA3600BlockVanillaView() {
        assertEquals(-20_000, AbyssChunkGenerator.WORLD_MIN_Y);
        assertEquals(2_031, AbyssChunkGenerator.WORLD_MAX_Y);
        assertEquals(22_032, AbyssChunkGenerator.WORLD_HEIGHT);
        assertEquals(-2_032, AbyssClientProjection.CLIENT_MIN_Y);
        assertEquals(4_064, AbyssClientProjection.CLIENT_HEIGHT);
        assertEquals(1_568, AbyssClientProjection.SURFACE_Y);
        assertEquals(3_600, AbyssClientProjection.SURFACE_Y - AbyssClientProjection.CLIENT_MIN_Y);
    }

    @Test
    void dimensionRegistryProjectionChangesOnlyAbyssAndDoesNotMutateSource() {
        CompoundTag abyssData = dimensionTypeData(-20_000, 22_032);
        RegistrySynchronization.PackedRegistryEntry abyssEntry =
                new RegistrySynchronization.PackedRegistryEntry(
                        FunnyMod.id("abyss"), Optional.of(abyssData));
        RegistrySynchronization.PackedRegistryEntry otherEntry =
                new RegistrySynchronization.PackedRegistryEntry(
                        FunnyMod.id("other"), Optional.of(dimensionTypeData(0, 256)));

        List<RegistrySynchronization.PackedRegistryEntry> projected =
                AbyssClientProjection.projectDimensionTypes(List.of(abyssEntry, otherEntry));

        CompoundTag projectedAbyssData = (CompoundTag) projected.get(0).data().orElseThrow();
        assertEquals(-2_032, projectedAbyssData.getInt("min_y").orElseThrow());
        assertEquals(4_064, projectedAbyssData.getInt("height").orElseThrow());
        assertEquals(4_064, projectedAbyssData.getInt("logical_height").orElseThrow());
        assertEquals(-20_000, abyssData.getInt("min_y").orElseThrow());
        assertEquals(22_032, abyssData.getInt("height").orElseThrow());
        assertSame(otherEntry, projected.get(1));
    }

    @Test
    void lightProjectionCropsOutOfRangeSectionsAndKeepsPayloadOrder() {
        int sourceMinSection = AbyssClientProjection.FIRST_CLIENT_LIGHT_SECTION - 1;
        BitSet sourceMask = new BitSet();
        sourceMask.set(0);
        sourceMask.set(1);
        sourceMask.set(4);
        sourceMask.set(AbyssClientProjection.CLIENT_LIGHT_SECTION_COUNT + 1);
        BitSet sourceEmptyMask = new BitSet();
        sourceEmptyMask.set(0);
        sourceEmptyMask.set(4);
        byte[] visibleLight = {1, 2, 3};
        byte[] croppedLight = {4, 5, 6};

        AbyssClientProjection.ProjectedLightLayer projected = AbyssClientProjection.projectLightLayer(
                sourceMask, sourceEmptyMask, List.of(visibleLight, croppedLight), sourceMinSection);

        assertEquals(2, projected.mask().cardinality());
        assertTrue(projected.mask().get(0));
        assertTrue(projected.mask().get(3));
        assertTrue(projected.emptyMask().get(3));
        assertFalse(projected.emptyMask().get(0));
        assertEquals(1, projected.updates().size());
        assertArrayEquals(visibleLight, projected.updates().get(0));
    }

    private static CompoundTag dimensionTypeData(int minY, int height) {
        CompoundTag data = new CompoundTag();
        data.putInt("min_y", minY);
        data.putInt("height", height);
        data.putInt("logical_height", height);
        return data;
    }
}
