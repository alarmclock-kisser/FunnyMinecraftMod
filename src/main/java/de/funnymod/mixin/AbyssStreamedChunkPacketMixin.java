package de.funnymod.mixin;

import de.funnymod.abyss.AbyssChunkGenerator;
import de.funnymod.chunk.VerticalChunkStreaming;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;

@Mixin(ClientboundLevelChunkPacketData.class)
abstract class AbyssStreamedChunkPacketMixin {
    @Shadow @Final @Mutable private List<?> blockEntitiesData;

    @Inject(method = "<init>(Lnet/minecraft/world/level/chunk/LevelChunk;)V", at = @At("RETURN"))
    private void funnymod$limitAbyssBlockEntitiesToStreamedWindow(LevelChunk chunk, CallbackInfo ci) {
        if (!(chunk.getLevel() instanceof ServerLevel serverLevel)
                || !(serverLevel.getChunkSource().getGenerator() instanceof AbyssChunkGenerator)) return;
        VerticalChunkStreaming.Window window = VerticalChunkStreaming.serializationWindow();
        if (window == null) return;

        List<Object> visibleBlockEntities = new ArrayList<>();
        for (Object info : this.blockEntitiesData) {
            if (!(info instanceof AbyssBlockEntityInfoAccessor blockEntityInfo)) {
                throw new IllegalStateException("Unknown block entity info in Abyss chunk packet");
            }
            int y = blockEntityInfo.funnymod$getY();
            if (y >= window.minY() && y < window.maxY()) {
                visibleBlockEntities.add(info);
            }
        }
        this.blockEntitiesData = List.copyOf(visibleBlockEntities);
    }
}
