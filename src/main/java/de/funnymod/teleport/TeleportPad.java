package de.funnymod.teleport;

import de.funnymod.FunnyMod;
import de.funnymod.item.FunnyItems;
import eu.pb4.polymer.blocks.api.*;
import eu.pb4.polymer.core.api.item.PolymerBlockItem;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public final class TeleportPad extends Block implements PolymerTexturedBlock {
    public static final TeleportPad BLOCK = new TeleportPad();
    private final BlockState model;
    private TeleportPad() {
        super(Properties.ofFullCopy(Blocks.STONE).setId(ResourceKey.create(Registries.BLOCK, FunnyMod.id("teleporter"))));
        model = java.util.Objects.requireNonNull(PolymerBlockResourceUtils.requestBlock(BlockModelType.FULL_BLOCK,
                PolymerBlockModel.of(FunnyMod.id("block/teleporter"))), "No free teleporter model slot");
    }
    public static void initialize() {
        Registry.register(BuiltInRegistries.BLOCK, FunnyMod.id("teleporter"), BLOCK);
        var item = FunnyItems.register("teleporter", p -> new PolymerBlockItem(BLOCK,p,Items.STONE,true),new Item.Properties().useBlockDescriptionPrefix());
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(tab -> tab.accept(item));
        PadAtlas.initialize();
        PadMenu.initialize();
    }
    @Override public BlockState getPolymerBlockState(BlockState state, PacketContext context) { return model; }
    @Override protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        if (level instanceof ServerLevel world && !old.is(this)) {
            PadAtlas.change(world,pos,true);
            world.scheduleTick(pos,this,1);
        }
    }
    @Override protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel world, BlockPos pos, boolean moving) {
        super.affectNeighborsAfterRemoval(state,world,pos,moving);
        if (!world.getBlockState(pos).is(this)) PadAtlas.change(world,pos,false);
    }
    @Override protected void tick(BlockState state, ServerLevel world, BlockPos pos, RandomSource random) { PadAtlas.record(world,pos); }
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer sp && PadMenu.standing(sp,pos)) PadMenu.open(sp,pos);
        return InteractionResult.SUCCESS;
    }
}
