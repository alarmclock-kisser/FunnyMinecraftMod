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
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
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
        // Copy von Stein: hardness 2.5, droppt sich selbst mit Spitzhacke
        super(Properties.ofFullCopy(Blocks.STONE)
            .setId(ResourceKey.create(Registries.BLOCK, FunnyMod.id("world_teleporter"))));
        model = java.util.Objects.requireNonNull(PolymerBlockResourceUtils.requestBlock(BlockModelType.FULL_BLOCK,
                PolymerBlockModel.of(FunnyMod.id("block/world_teleporter"))), "No free world teleporter model slot");
    }
    public static void initialize() {
        Registry.register(BuiltInRegistries.BLOCK, FunnyMod.id("world_teleporter"), BLOCK);
        
        // Item erstellen - PolymerBlockItem verwendet automatisch das Block-Model
        // Wir müssen das Item-Model explizit über die Resource Location setzen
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
                    // Prüfen ob Menü kürzlich vom Nutzer geschlossen wurde
                    if (!WorldTeleporterMenu.isLocked(player, under)) {
                        WorldTeleporterMenu.open(player, under);
                    }
                } else {
                    // Spieler hat Block verlassen → Lock zurücksetzen
                    WorldTeleporterMenu.clearLock(player.getUUID());
                }
            }
        });
        
        // Cleanup wenn Spieler disconnectet
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> 
            WorldTeleporterMenu.removeMenu(handler.player.getUUID())
        );
        
        WorldTeleporterMenu.initialize();
    }
    @Override public BlockState getPolymerBlockState(BlockState state, PacketContext context) { return model; }
    
    /**
     * Prüft ob ein Spieler auf dem World Teleporter steht (ähnlich wie beim Teleporter Pad).
     */
    static boolean standing(ServerPlayer p, BlockPos pos) {
        return p.isAlive() && !p.isSpectator() && !p.isPassenger()
                && p.blockPosition().below().equals(pos) 
                && Math.abs(p.getY() - pos.getY() - 1) < 0.075 
                && p.level().getBlockState(pos).is(BLOCK);
    }
    
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        // Menü wird jetzt automatisch über den Tick-Handler geöffnet
        // Diese Methode wird nicht mehr benötigt für die Menüöffnung
        return InteractionResult.SUCCESS;
    }
}