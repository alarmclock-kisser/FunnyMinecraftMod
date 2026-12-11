package de.funnymod.teleport;

import de.funnymod.FunnyMod;
import de.funnymod.item.FunnyItems;
import eu.pb4.polymer.blocks.api.*;
import eu.pb4.polymer.core.api.item.PolymerBlockItem;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.storage.loot.LootTable;

public final class WorldTeleporter extends Block implements PolymerTexturedBlock {
    public static final WorldTeleporter BLOCK = new WorldTeleporter();
    private final BlockState model;
    WorldTeleporter() {
        super(createProperties());
        
        model = java.util.Objects.requireNonNull(PolymerBlockResourceUtils.requestBlock(BlockModelType.FULL_BLOCK,
                PolymerBlockModel.of(FunnyMod.id("block/world_teleporter"))), "No free world teleporter model slot");
    }

    private static Properties createProperties() {
        var lootTableKey = ResourceKey.create(Registries.LOOT_TABLE, FunnyMod.id("blocks/world_teleporter"));
        return Properties.ofFullCopy(Blocks.STONE)
                .strength(2.5f)
                .setId(ResourceKey.create(Registries.BLOCK, FunnyMod.id("world_teleporter")))
                .overrideLootTable(java.util.Optional.of(lootTableKey));
    }
    public static void initialize() {
        Registry.register(BuiltInRegistries.BLOCK, FunnyMod.id("world_teleporter"), BLOCK);
        WorldTeleporterIndex.initialize();
        
        var item = FunnyItems.register("world_teleporter", 
            p -> new PolymerBlockItem(BLOCK, p, Items.STONE, true), 
            new Item.Properties().useBlockDescriptionPrefix()
        );
        
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(tab -> tab.accept(item));

        // Das Menü öffnet beim Betreten des Blocks, wie zuvor vorgesehen.
        ServerTickEvents.END_SERVER_TICK.register(WorldTeleporterMenu::tick);
        
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> 
            WorldTeleporterMenu.removeMenu(handler.player.getUUID())
        );
        
        WorldTeleporterMenu.initialize();
    }
    
    @Override public BlockState getPolymerBlockState(BlockState state, PacketContext context) { return model; }

    @Override protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moving) {
        if (level instanceof net.minecraft.server.level.ServerLevel serverLevel && !oldState.is(this)) {
            WorldTeleporterIndex.add(serverLevel, pos);
        }
    }

    @Override protected void affectNeighborsAfterRemoval(BlockState state,
            net.minecraft.server.level.ServerLevel world, BlockPos pos, boolean moving) {
        super.affectNeighborsAfterRemoval(state, world, pos, moving);
        if (!world.getBlockState(pos).is(this)) WorldTeleporterIndex.remove(world, pos);
    }

    static boolean standing(ServerPlayer player, BlockPos pos) {
        return player.isAlive() && !player.isSpectator() && !player.isPassenger()
                && player.blockPosition().below().equals(pos)
                && Math.abs(player.getY() - pos.getY() - 1) < 0.075
                && player.level().getBlockState(pos).is(BLOCK);
    }
    
    /**
     * Der Loot Table wird über das Properties-System gesetzt.
     * Siehe data/funnymod/loot_table/blocks/world_teleporter.json
     */
    
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide() && player instanceof ServerPlayer serverPlayer) {
            WorldTeleporterMenu.open(serverPlayer, pos);
        }
        return InteractionResult.SUCCESS;
    }
}
