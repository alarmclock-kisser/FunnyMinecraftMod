package de.funnymod.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData$BlockEntityInfo")
interface AbyssBlockEntityInfoAccessor {
    @Accessor("y")
    int funnymod$getY();
}
