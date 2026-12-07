package de.funnymod.client.mixin;

import de.funnymod.teleport.PadMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.screens.dialog.DialogScreen;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
abstract class TeleportMapScrollMixin {
    @Unique private long funnymod$nextWheel;
    @Inject(method="onScroll",at=@At("HEAD"),cancellable=true)
    private void funnymod$mapWheel(long window,double horizontal,double vertical,CallbackInfo ci){
        var client=Minecraft.getInstance();
        if(vertical==0 || !(client.screen instanceof DialogScreen<?> screen) || client.getConnection()==null
                || !(screen.getTitle().getContents() instanceof TranslatableContents title) || !PadMenu.TITLE.equals(title.getKey()))return;
        ci.cancel();long now=System.nanoTime();if(now<funnymod$nextWheel)return;
        funnymod$nextWheel=now+120_000_000L;client.getConnection().sendCommand("funnymap zoom "+(vertical>0?-1:1));
    }
}
