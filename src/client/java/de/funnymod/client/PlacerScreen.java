package de.funnymod.client;

import de.funnymod.FunnyMod;
import de.funnymod.placer.PlacerMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;

public final class PlacerScreen extends AbstractContainerScreen<PlacerMenu> {
    private static final Identifier TOP=FunnyMod.id("textures/gui/placer.png");
    private static final Identifier CHEST=Identifier.withDefaultNamespace("textures/gui/container/generic_54.png");
    public PlacerScreen(PlacerMenu menu, Inventory inv, Component title){
        super(menu,inv,title,176,186);
        titleLabelX=52; inventoryLabelY=92;
    }
    @Override public void extractBackground(GuiGraphicsExtractor graphics,int mouseX,int mouseY,float partial){
        super.extractBackground(graphics,mouseX,mouseY,partial);
        graphics.blit(RenderPipelines.GUI_TEXTURED,TOP,leftPos+45,topPos,0,0,86,90,86,90);
        graphics.blit(RenderPipelines.GUI_TEXTURED,CHEST,leftPos,topPos+89,0,126,176,96,256,256);
    }
}
