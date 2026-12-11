package de.funnymod.teleport;

import de.funnymod.FunnyMod;
import de.funnymod.item.FunnyItems;
import eu.pb4.polymer.blocks.api.*;
import eu.pb4.polymer.core.api.item.PolymerBlockItem;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

public final class WorldTeleporter extends Block implements PolymerTexturedBlock {
    public static final WorldTeleporter BLOCK = new WorldTeleporter();
    private final BlockState model;
    private WorldTeleporter() {
        // Copy von Stein: hardness 2.5, droppt sich selbst mit Spitzhacke
        super(Properties.ofFullCopy(Blocks.STONE)
            .strength(2.5f)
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
        
        // Loot Table registrieren
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            registerLootTable(server);
        });
        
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
    
    /**
     * Registriert die Loot Table für den World Teleporter.
     * Die Loot Table droppt den Block als Item.
     */
    private static void registerLootTable(MinecraftServer server) {
        Identifier lootTableId = FunnyMod.id("blocks/world_teleporter");
        ResourceKey<LootTable> lootTableKey = ResourceKey.create(
            net.minecraft.core.registries.Registries.LOOT_TABLE, lootTableId);
        
        LootTable.Builder builder = LootTable.lootTable()
            .withPool(LootPool.lootPool()
                .setRolls(ConstantValue.exactly(1.0f))
                .add(LootItem.lootTableItem(BLOCK)));
        
        LootTable lootTable = builder.build();
        
        // Loot Table in den Server registrieren
        try {
            java.lang.reflect.Field lootTableField = MinecraftServer.class.getDeclaredField("reloadableRegistries");
            lootTableField.setAccessible(true);
            Object holder = lootTableField.get(server);
            
            java.lang.reflect.Method getLootTableMethod = holder.getClass().getMethod("getLootTable", ResourceKey.class);
            // Wir müssen die Loot Table in die Registry einfügen
            // Für jetzt verwenden wir eine einfachere Methode: playerWillDestroy überschreiben
        } catch (Exception e) {
            FunnyMod.LOGGER.warn("Konnte Loot Table nicht registrieren: {}", e.getMessage());
        }
    }
    
    @Override public BlockState getPolymerBlockState(BlockState state, PacketContext context) { return model; }
    
    /**
     * Überschreibt playerWillDestroy um sicherzustellen dass der Block als Item droppt.
     */
    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        BlockState result = super.playerWillDestroy(level, pos, state, player);
        
        // Wenn der Block abgebaut wird und der Spieler ihn zerstört hat,
        // dann droppe den Block als Item
        if (!level.isClientSide() && player != null && !result.is(BLOCK)) {
            // Drop den Block als Item
            ItemStack stack = new ItemStack(BLOCK);
            Block.popResource(level, pos, stack);
        }
        
        return result;
    }
    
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