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
        super(Properties.ofFullCopy(Blocks.STONE)
            .strength(2.5f)
            .setId(ResourceKey.create(Registries.BLOCK, FunnyMod.id("world_teleporter"))));
        
        // Loot Table setzen: droppt den Block als Item
        var lootTableKey = ResourceKey.create(Registries.LOOT_TABLE, FunnyMod.id("blocks/world_teleporter"));
        this.properties().overrideLootTable(java.util.Optional.of(lootTableKey));
        
        model = java.util.Objects.requireNonNull(PolymerBlockResourceUtils.requestBlock(BlockModelType.FULL_BLOCK,
                PolymerBlockModel.of(FunnyMod.id("block/world_teleporter"))), "No free world teleporter model slot");
    }
    public static void initialize() {
        Registry.register(BuiltInRegistries.BLOCK, FunnyMod.id("world_teleporter"), BLOCK);
        
        var item = FunnyItems.register("world_teleporter", 
            p -> new PolymerBlockItem(BLOCK, p, Items.STONE, true), 
            new Item.Properties().useBlockDescriptionPrefix()
        );
        
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(tab -> tab.accept(item));
        
        // Tick-Handler für automatische Menüöffnung wenn Spieler drauf steht
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (var player : server.getPlayerList().getPlayers()) {
                var under = player.blockPosition().below();
                if (standing(player, under) && !WorldTeleporterMenu.hasActiveMenu(player)) {
                    if (!WorldTeleporterMenu.isLocked(player, under)) {
                        WorldTeleporterMenu.open(player, under);
                    }
                } else {
                    WorldTeleporterMenu.clearLock(player.getUUID());
                }
            }
        });
        
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> 
            WorldTeleporterMenu.removeMenu(handler.player.getUUID())
        );
        
        WorldTeleporterMenu.initialize();
    }
    
    @Override public BlockState getPolymerBlockState(BlockState state, PacketContext context) { return model; }
    
    /**
     * Der Loot Table wird über das Properties-System gesetzt.
     * Siehe data/funnymod/loot_table/blocks/world_teleporter.json
     */
    
    static boolean standing(ServerPlayer p, BlockPos pos) {
        return p.isAlive() && !p.isSpectator() && !p.isPassenger()
                && p.blockPosition().below().equals(pos) 
                && Math.abs(p.getY() - pos.getY() - 1) < 0.075 
                && p.level().getBlockState(pos).is(BLOCK);
    }
    
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        return InteractionResult.SUCCESS;
    }
}