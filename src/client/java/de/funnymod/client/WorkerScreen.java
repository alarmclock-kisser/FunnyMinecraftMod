package de.funnymod.client;

import de.funnymod.miner.MinerMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;

/** Use vanilla inventory artwork and ordinary title text; only paint real slots. */
public final class WorkerScreen extends AbstractContainerScreen<MinerMenu> {
    private static final Identifier CHEST=Identifier.withDefaultNamespace("textures/gui/container/generic_54.png");
    public WorkerScreen(MinerMenu menu,Inventory inventory,Component title){
        super(menu,inventory,title,176,222);
        inventoryLabelY=128;
    }
    @Override public void extractBackground(GuiGraphicsExtractor graphics,int mouseX,int mouseY,float partial){
        super.extractBackground(graphics,mouseX,mouseY,partial);
        graphics.blit(RenderPipelines.GUI_TEXTURED,CHEST,leftPos,topPos,0,0,176,222,256,256);
        graphics.fill(leftPos+7,topPos+17,leftPos+169,topPos+125,0xffc6c6c6);
        graphics.blit(RenderPipelines.GUI_TEXTURED,CHEST,leftPos+43,topPos+17,7,17,90,18,256,256);
        graphics.blit(RenderPipelines.GUI_TEXTURED,CHEST,leftPos+43,topPos+53,7,17,72,72,256,256);
    }
}
