package de.funnymod.mixin;

import de.funnymod.abyss.AbyssClientProjection;
import de.funnymod.abyss.AbyssClientCompatibility;
import de.funnymod.chunk.VerticalChunkStreaming;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.SimpleBitStorage;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Mixin(ClientboundLevelChunkPacketData.class)
abstract class AbyssVanillaChunkPacketMixin {
    @Shadow @Final @Mutable private Map<Heightmap.Types, long[]> heightmaps;
    @Shadow @Final @Mutable private List<?> blockEntitiesData;

    @Inject(method = "<init>(Lnet/minecraft/world/level/chunk/LevelChunk;)V", at = @At("RETURN"))
    private void funnymod$projectAbyssChunkDataForVanilla(LevelChunk chunk, CallbackInfo ci) {
        if (!(chunk.getLevel() instanceof ServerLevel serverLevel)
                || !AbyssClientProjection.isAbyssLevel(serverLevel)) return;

        boolean vanillaProjection = AbyssClientCompatibility.shouldProjectVanillaClient();
        int floorY = AbyssClientProjection.vanillaFloorY(serverLevel);
        if (vanillaProjection) this.heightmaps = projectHeightmaps(chunk, this.heightmaps, floorY);
        VerticalChunkStreaming.Window window = VerticalChunkStreaming.serializationWindow();
        List<Object> visibleBlockEntities = new ArrayList<>();
        for (Object info : this.blockEntitiesData) {
            if (!(info instanceof AbyssBlockEntityInfoAccessor blockEntityInfo)) {
                throw new IllegalStateException("Unknown block entity info in Abyss chunk packet");
            }
            int y = blockEntityInfo.funnymod$getY();
            if (vanillaProjection ? y > floorY && AbyssClientProjection.containsY(y)
                    : window == null || (y >= window.minY() && y < window.maxY())) {
                visibleBlockEntities.add(info);
            }
        }
        this.blockEntitiesData = List.copyOf(visibleBlockEntities);
    }

    private static Map<Heightmap.Types, long[]> projectHeightmaps(
            LevelChunk chunk, Map<Heightmap.Types, long[]> packetHeightmaps, int floorY) {
        Map<Heightmap.Types, Heightmap> sourceHeightmaps = new EnumMap<>(Heightmap.Types.class);
        for (Map.Entry<Heightmap.Types, Heightmap> entry : chunk.getHeightmaps()) {
            sourceHeightmaps.put(entry.getKey(), entry.getValue());
        }

        Map<Heightmap.Types, long[]> projected = new EnumMap<>(Heightmap.Types.class);
        for (Heightmap.Types type : packetHeightmaps.keySet()) {
            Heightmap source = sourceHeightmaps.get(type);
            if (source == null) {
                throw new IllegalStateException("Abyss chunk packet is missing heightmap " + type);
            }

            SimpleBitStorage storage = new SimpleBitStorage(
                    AbyssClientProjection.HEIGHTMAP_BITS, 16 * 16);
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    int relativeHeight = Math.max(
                            source.getFirstAvailable(x, z) - AbyssClientProjection.CLIENT_MIN_Y,
                            floorY - AbyssClientProjection.CLIENT_MIN_Y + 1);
                    storage.set(x + z * 16,
                            Mth.clamp(relativeHeight, 1, AbyssClientProjection.CLIENT_HEIGHT));
                }
            }
            projected.put(type, storage.getRaw().clone());
        }
        return projected;
    }
}
