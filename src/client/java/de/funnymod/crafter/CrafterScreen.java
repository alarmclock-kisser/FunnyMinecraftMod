package de.funnymod.crafter;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;

/** Draws only the V1 layout's real slots instead of the generic 9x6 chest grid. */
public final class CrafterScreen extends AbstractContainerScreen<CrafterMenu> {
    private static final Identifier GENERIC=Identifier.withDefaultNamespace("textures/gui/container/generic_54.png");

    public CrafterScreen(CrafterMenu menu,Inventory inventory,Component title){
        super(menu,inventory,title,CrafterMenu.PANEL_WIDTH,CrafterMenu.PANEL_HEIGHT);
        inventoryLabelY=CrafterMenu.INVENTORY_LABEL_Y;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics,int mouseX,int mouseY,float partialTick){
        super.extractBackground(graphics,mouseX,mouseY,partialTick);
        graphics.blit(RenderPipelines.GUI_TEXTURED,GENERIC,leftPos,topPos,0,0,
                CrafterMenu.PANEL_WIDTH,CrafterMenu.PANEL_HEIGHT,256,256);

        // Hide the vanilla 9x6 slot wells; V1's groups are positioned independently.
        graphics.fill(leftPos+7,topPos+17,leftPos+169,topPos+221,0xffc6c6c6);

        drawSlot(graphics,CrafterMenu.REFERENCE_X,CrafterMenu.REFERENCE_Y);
        for(int row=0;row<3;row++)for(int col=0;col<3;col++)
            drawSlot(graphics,CrafterMenu.INPUT_X+col*CrafterMenu.SLOT_STEP,
                    CrafterMenu.INPUT_Y+row*CrafterMenu.SLOT_STEP);
        for(int row=0;row<3;row++)for(int col=0;col<CrafterMenu.OUTPUT_COLUMNS;col++)
            drawSlot(graphics,CrafterMenu.OUTPUT_X+col*CrafterMenu.SLOT_STEP,
                    CrafterMenu.OUTPUT_Y+row*CrafterMenu.SLOT_STEP);

        for(int row=0;row<3;row++)for(int col=0;col<9;col++)
            drawSlot(graphics, CrafterMenu.INVENTORY_X+col*CrafterMenu.SLOT_STEP,
                    CrafterMenu.INVENTORY_Y+row*CrafterMenu.SLOT_STEP);
        for(int col=0;col<9;col++)
            drawSlot(graphics,CrafterMenu.INVENTORY_X+col*CrafterMenu.SLOT_STEP,
                    CrafterMenu.INVENTORY_Y+58);
    }

    private void drawSlot(GuiGraphicsExtractor graphics,int x,int y){
        graphics.blit(RenderPipelines.GUI_TEXTURED,GENERIC,leftPos+x-1,topPos+y-1,
                7,17,18,18,256,256);
    }
}
