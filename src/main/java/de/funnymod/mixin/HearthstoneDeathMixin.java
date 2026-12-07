package de.funnymod.mixin;

import de.funnymod.teleport.DeathBoundHearthstone;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
abstract class HearthstoneDeathMixin {
    @Inject(method="dropEquipment",at=@At("HEAD"))
    private void funnymod$retainStone(ServerLevel level,CallbackInfo ci){
        if((Object)this instanceof ServerPlayer player)DeathBoundHearthstone.capture(player);
    }
}
