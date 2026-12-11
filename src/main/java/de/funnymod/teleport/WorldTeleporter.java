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
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public final class WorldTeleporter extends Block implements PolymerTexturedBlock {
    public static final WorldTeleporter BLOCK = new WorldTeleporter();
    private final BlockState model;
    private WorldTeleporter() {
        super(Properties.ofFullCopy(Blocks.STONE).setId(ResourceKey.create(Registries.BLOCK, FunnyMod.id("world_teleporter"))));
        model = java.util.Objects.requireNonNull(PolymerBlockResourceUtils.requestBlock(BlockModelType.FULL_BLOCK,
                PolymerBlockModel.of(FunnyMod.id("block/world_teleporter"))), "No free world teleporter model slot");
    }
    public static void initialize() {
        Registry.register(BuiltInRegistries.BLOCK, FunnyMod.id("world_teleporter"), BLOCK);
        var item = FunnyItems.register("world_teleporter", p -> new PolymerBlockItem(BLOCK,p,Items.STONE,true),new Item.Properties().useBlockDescriptionPrefix());
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(tab -> tab.accept(item));
        WorldTeleporterMenu.initialize();
    }
    @Override public BlockState getPolymerBlockState(BlockState state, PacketContext context) { return model; }
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof net.minecraft.server.level.ServerPlayer sp) {
            WorldTeleporterMenu.open(sp,pos);
        }
        return InteractionResult.SUCCESS;
    }
}