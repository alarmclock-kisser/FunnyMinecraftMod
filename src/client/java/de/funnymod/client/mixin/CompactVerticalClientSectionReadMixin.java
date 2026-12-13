package de.funnymod.client.mixin;

import de.funnymod.client.ClientVerticalSectionPool;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Avoids allocating palette containers for the 1,234 out-of-window air sections per packet. */
@Mixin(LevelChunkSection.class)
abstract class CompactVerticalClientSectionReadMixin {
    @Inject(method="read",at=@At("HEAD"),cancellable=true)
    private void funnymod$skipOutOfWindowAir(FriendlyByteBuf buffer,CallbackInfo ci){
        if(ClientVerticalSectionPool.skipPacketSection((LevelChunkSection)(Object)this,buffer))ci.cancel();
    }
}
