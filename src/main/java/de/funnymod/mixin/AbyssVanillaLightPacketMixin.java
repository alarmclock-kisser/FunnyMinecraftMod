package de.funnymod.mixin;

import de.funnymod.abyss.AbyssClientProjection;
import de.funnymod.abyss.AbyssClientCompatibility;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacketData;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.lighting.LevelLightEngine;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.BitSet;
import java.util.List;

@Mixin(ClientboundLightUpdatePacketData.class)
abstract class AbyssVanillaLightPacketMixin {
    @Shadow @Final @Mutable private BitSet skyYMask;
    @Shadow @Final @Mutable private BitSet blockYMask;
    @Shadow @Final @Mutable private BitSet emptySkyYMask;
    @Shadow @Final @Mutable private BitSet emptyBlockYMask;
    @Shadow @Final @Mutable private List<byte[]> skyUpdates;
    @Shadow @Final @Mutable private List<byte[]> blockUpdates;

    @Inject(
            method = "<init>(Lnet/minecraft/world/level/ChunkPos;Lnet/minecraft/world/level/lighting/LevelLightEngine;Ljava/util/BitSet;Ljava/util/BitSet;)V",
            at = @At("RETURN")
    )
    private void funnymod$projectTallLightDataForVanilla(ChunkPos chunkPos, LevelLightEngine lightEngine,
                                                          BitSet skySources, BitSet blockSources,
                                                          CallbackInfo ci) {
        if (!AbyssClientCompatibility.shouldProjectVanillaClient()
                || lightEngine.getLightSectionCount() <= AbyssClientProjection.CLIENT_LIGHT_SECTION_COUNT) return;

        var sky = AbyssClientProjection.projectLightLayer(
                this.skyYMask, this.emptySkyYMask, this.skyUpdates, lightEngine.getMinLightSection());
        this.skyYMask = sky.mask();
        this.emptySkyYMask = sky.emptyMask();
        this.skyUpdates = sky.updates();

        var block = AbyssClientProjection.projectLightLayer(
                this.blockYMask, this.emptyBlockYMask, this.blockUpdates, lightEngine.getMinLightSection());
        this.blockYMask = block.mask();
        this.emptyBlockYMask = block.emptyMask();
        this.blockUpdates = block.updates();
    }
}
