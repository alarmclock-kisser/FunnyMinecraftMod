package de.funnymod.client.mixin;

import de.funnymod.client.PlacerScreen;
import de.funnymod.client.WorkerScreen;
import de.funnymod.crafter.CrafterMenu;
import de.funnymod.crafter.CrafterScreen;
import de.funnymod.miner.MinerMenu;
import de.funnymod.placer.PlacerMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.MenuType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MenuScreens.class)
abstract class MachineScreenMixin {
    @Inject(method="create",at=@At("HEAD"),cancellable=true)
    private static void funnymod$machine(MenuType<?> type,Minecraft client,int id,Component title,CallbackInfo ci){
        if(client.player==null || (type!=MenuType.GENERIC_9x4 && type!=MenuType.GENERIC_9x6))return;
        String text=title.getString();var inv=client.player.getInventory();
        if(type==MenuType.GENERIC_9x6 && text.startsWith(CrafterMenu.SKIN)){
            var menu=CrafterMenu.client(id,inv);client.player.containerMenu=menu;
            client.setScreen(new CrafterScreen(menu,inv,Component.literal(text.substring(CrafterMenu.SKIN.length()))));ci.cancel();
        }else if(type==MenuType.GENERIC_9x6 && text.startsWith(MinerMenu.SKIN)){
            var menu=MinerMenu.client(id,inv);client.player.containerMenu=menu;
            client.setScreen(new WorkerScreen(menu,inv,Component.literal(text.substring(MinerMenu.SKIN.length()))));ci.cancel();
        }else if(type==MenuType.GENERIC_9x4 && text.startsWith(PlacerMenu.SKIN)){
            var menu=PlacerMenu.client(id,inv);client.player.containerMenu=menu;
            client.setScreen(new PlacerScreen(menu,inv,Component.literal(text.substring(PlacerMenu.SKIN.length()))));ci.cancel();
        }
    }
}
