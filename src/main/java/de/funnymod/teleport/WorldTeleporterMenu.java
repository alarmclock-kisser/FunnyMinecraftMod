package de.funnymod.teleport;

import de.funnymod.FunnyMod;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.*;
import net.minecraft.network.chat.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dialog.*;
import net.minecraft.server.dialog.action.StaticAction;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.server.level.*;
import net.minecraft.tags.*;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/**
 * Menü für den World Teleporter - zeigt alle verfügbaren Welten an.
 * Ähnlich wie das PadMenu, aber für den Weltwechsel.
 */
public final class WorldTeleporterMenu {
    public static final String TITLE = "dialog.funnymod.world_teleporter";
    private static final String CMD = "funnyworld";
    private static final Map<UUID, Menu> ACTIVE = new HashMap<>();
    private static final Set<UUID> SUPPRESS_UNTIL_LEAVE = new HashSet<>();
    private static int sequence;

    private static final class Menu {
        final ServerPlayer player;
        final BlockPos origin;
        final MinecraftServer server;
        int revision;
        final List<Runnable> actions = new ArrayList<>();

        Menu(ServerPlayer player, BlockPos origin, MinecraftServer server) {
            this.player = player;
            this.origin = origin;
            this.server = server;
            this.revision = ++sequence;
        }

        ClickEvent action(Runnable r) {
            int i = actions.size();
            actions.add(r);
            return new ClickEvent.RunCommand("/" + CMD + " click " + revision + " " + i);
        }

        void refresh() {
            revision = ++sequence;
            actions.clear();
        }
    }

    static void initialize() {
        // Command-Registration für Klick-Events
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, env) -> 
            dispatcher.register(Commands.literal(CMD)
                .then(Commands.literal("click")
                    .then(Commands.argument("revision", IntegerArgumentType.integer())
                        .then(Commands.argument("button", IntegerArgumentType.integer(0))
                            .executes(ctx -> {
                                try {
                                    var p = ctx.getSource().getPlayerOrException();
                                    var m = current(p);
                                    int rev = IntegerArgumentType.getInteger(ctx, "revision");
                                    int i = IntegerArgumentType.getInteger(ctx, "button");
                                    
                                    if (m == null) {
                                        FunnyMod.LOGGER.debug("WorldTeleporterMenu: Kein aktives Menü für {}", p.getName().getString());
                                        return 0;
                                    }
                                    if (m.revision != rev) {
                                        FunnyMod.LOGGER.debug("WorldTeleporterMenu: Revision mismatch: erwartet {}, bekommen {}", m.revision, rev);
                                        return 0;
                                    }
                                    if (i >= m.actions.size()) {
                                        FunnyMod.LOGGER.debug("WorldTeleporterMenu: Button-Index {} >= Actions-Size {}", i, m.actions.size());
                                        return 0;
                                    }
                                    
                                    FunnyMod.LOGGER.debug("WorldTeleporterMenu: Führe Button {} aus (Revision {})", i, rev);
                                    m.actions.get(i).run();
                                    return 1;
                                } catch (Exception e) {
                                    FunnyMod.LOGGER.error("WorldTeleporterMenu: Fehler bei Button-Ausführung", e);
                                    return 0;
                                }
                            })))))
        );
    }

    private static Menu current(ServerPlayer p) {
        var m = ACTIVE.get(p.getUUID());
        if (m != null && (m.server != p.level().getServer() || !m.player.equals(p))) {
            ACTIVE.remove(p.getUUID());
            return null;
        }
        return m;
    }

    static void tick(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            UUID id = player.getUUID();
            BlockPos under = player.blockPosition().below();
            boolean standing = WorldTeleporter.standing(player, under);

            Menu active = ACTIVE.get(id);
            if (active != null && (!standing || !active.origin.equals(under))) {
                ACTIVE.remove(id);
                player.connection.send(net.minecraft.network.protocol.common.ClientboundClearDialogPacket.INSTANCE);
                active = null;
            }

            if (!standing) {
                SUPPRESS_UNTIL_LEAVE.remove(id);
                continue;
            }
            if (active != null || SUPPRESS_UNTIL_LEAVE.contains(id)) continue;
            openAutomatically(player, under);
        }
    }

    /**
     * Öffnet das World Teleporter Menü für einen Spieler.
     */
    public static void open(ServerPlayer p, BlockPos pos) {
        SUPPRESS_UNTIL_LEAVE.remove(p.getUUID());
        openAutomatically(p, pos);
    }

    private static void openAutomatically(ServerPlayer p, BlockPos pos) {
        var menu = new Menu(p, pos, p.level().getServer());
        ACTIVE.put(p.getUUID(), menu);
        render(p, menu);
    }

    private static void suppressUntilLeave(UUID playerId) {
        SUPPRESS_UNTIL_LEAVE.add(playerId);
    }
    
    /**
     * Entfernt das Menü eines Spielers.
     */
    public static void removeMenu(UUID playerId) {
        ACTIVE.remove(playerId);
        SUPPRESS_UNTIL_LEAVE.remove(playerId);
    }

    /**
     * Rendert das Menü mit allen verfügbaren Welten.
     */
    private static void render(ServerPlayer p, Menu m) {
        m.refresh();
        
        var buttons = new ArrayList<ActionButton>();
        var worlds = getAvailableWorlds(p.level().getServer());
        var currentWorldName = p.level().dimension().identifier().getPath();
        
        if (worlds.isEmpty()) {
            // Keine Welten konfiguriert
            var common = new CommonDialogData(
                Component.translatableWithFallback(TITLE, "World Teleporter"),
                Optional.empty(),
                true,
                false,
                DialogAction.CLOSE,
                List.of(new PlainMessage(Component.literal("Keine weiteren Welten gefunden.\n\nKonfiguriere Welten in der Datei:\nconfig/funnymod-worlds.properties"), 300)),
                List.of()
            );
            p.openDialog(Holder.direct(new MultiActionDialog(common, List.of(), Optional.of(closeButton(m, p)), 1)));
            return;
        }

        // Für jede Welt einen Button erstellen
        for (String worldName : worlds) {
            String display = formatWorldName(worldName);
            
            // Markiere die aktuelle Welt
            if (worldName.equals(currentWorldName)) {
                display += " (aktuelle Welt)";
            }
            
            ClickEvent clickEvent = m.action(() -> teleportToWorld(p, m, worldName));
            
            var button = new ActionButton(
                new CommonButtonData(Component.literal(display), 200),
                Optional.of(new StaticAction(clickEvent))
            );
            buttons.add(button);
        }

        var common = new CommonDialogData(
            Component.translatableWithFallback(TITLE, "World Teleporter"),
            Optional.empty(),
            true,
            false,
            DialogAction.CLOSE,
            List.of(new PlainMessage(Component.literal("Wähle eine Welt zum Reisen:"), 300)),
            List.of()
        );
        
        p.openDialog(Holder.direct(new MultiActionDialog(common, buttons, Optional.of(closeButton(m, p)), 1)));
    }

    /**
     * Gibt eine Liste aller verfügbaren Welten zurück.
     * Die Namen werden so angezeigt wie die Save-Ordner heißen.
     * Nutzt MultiWorld für zusätzliche Welten aus server.properties.
     */
    private static List<String> getAvailableWorlds(MinecraftServer server) {
        List<String> worlds = new ArrayList<>();
        
        // MultiWorld: alle Welten (Extras + Server-Levels) auflisten
        List<MultiWorld.WorldEntry> allWorlds = MultiWorld.listAll(server);
        
        for (MultiWorld.WorldEntry entry : allWorlds) {
            if (!worlds.contains(entry.name())) {
                worlds.add(entry.name());
            }
        }
        
        return worlds;
    }

    /**
     * Formatiert den Welt-Namen für die Anzeige.
     */
    private static String formatWorldName(String worldName) {
        // Mache den Namen hübscher
        return worldName.replace('_', ' ').replace('-', ' ');
    }

    /**
     * Teleportiert den Spieler zu einer anderen Welt.
     */
    private static void teleportToWorld(ServerPlayer p, Menu m, String worldName) {
        MinecraftServer server = p.level().getServer();
        
        FunnyMod.LOGGER.info("[WorldTeleporter] {} will zu Welt '{}' teleportieren", p.getName().getString(), worldName);
        
        // Finde das Ziel-Level über MultiWorld (prüft Extras + Server-Levels)
        Optional<ServerLevel> targetOpt = MultiWorld.findByName(server, worldName);
        
        if (targetOpt.isEmpty()) {
            FunnyMod.LOGGER.warn("[WorldTeleporter] Welt '{}' nicht gefunden!", worldName);
            p.sendSystemMessage(Component.literal("Welt '" + worldName + "' nicht gefunden!").withStyle(ChatFormatting.RED));
            return;
        }
        
        ServerLevel targetLevel = targetOpt.get();
        FunnyMod.LOGGER.info("[WorldTeleporter] Ziel-Level gefunden: Dimension {}", targetLevel.dimension());
        
        // Den gespeicherten Spawn verwenden. Eine Vollwelt-Suche würde beim Lesen
        // tausende Chunks synchron laden/generieren und den Server blockieren.
        BlockPos landingPos = findWorldSpawn(targetLevel);
        if (landingPos != null) {
            BlockPos teleporterPos = WorldTeleporterIndex.nearest(targetLevel, landingPos);
            if (teleporterPos != null) {
                FunnyMod.LOGGER.info("[WorldTeleporter] Zielblock gefunden bei {} {} {}",
                        teleporterPos.getX(), teleporterPos.getY(), teleporterPos.getZ());
                landingPos = teleporterPos;
            }
        }
        
        if (landingPos == null) {
            FunnyMod.LOGGER.warn("[WorldTeleporter] Kein sicherer Landepunkt in '{}' gefunden!", worldName);
            p.sendSystemMessage(Component.literal("Kein sicherer Landepunkt in '" + worldName + "' gefunden!").withStyle(ChatFormatting.RED));
            return;
        }
        
        FunnyMod.LOGGER.info("[WorldTeleporter] Landepunkt gefunden: {} {} {}", landingPos.getX(), landingPos.getY(), landingPos.getZ());

        // Prüfe ob der Landepunkt sicher ist (wie beim PadMenu)
        if (!safeLanding(p, targetLevel, landingPos)) {
            FunnyMod.LOGGER.warn("[WorldTeleporter] Landepunkt {} {} {} ist nicht sicher!", landingPos.getX(), landingPos.getY(), landingPos.getZ());
            p.sendSystemMessage(Component.literal("Über dem Zielpunkt ist kein sicherer Platz!").withStyle(ChatFormatting.RED));
            return;
        }

        // Teleportiere den Spieler - genau wie beim PadMenu
        BlockPos feet = landingPos.above();
        
        FunnyMod.LOGGER.info("[WorldTeleporter] Teleportiere {} von {} {} {} nach {} {} {} (Dimension: {})", 
            p.getName().getString(),
            p.getBlockX(), p.getBlockY(), p.getBlockZ(),
            feet.getX(), feet.getY(), feet.getZ(),
            targetLevel.dimension());
        
        boolean success = p.teleportTo(targetLevel, 
                         landingPos.getX() + 0.5,  // X: Mitte des Blocks
                         feet.getY(),                // Y: Oberhalb des Blocks
                         landingPos.getZ() + 0.5,  // Z: Mitte des Blocks
                         Set.of(), p.getYRot(), p.getXRot(), true);
        
        FunnyMod.LOGGER.info("[WorldTeleporter] Teleport {} (success: {})", success ? "erfolgreich" : "fehlgeschlagen", success);
        
        if (success) {
            p.setDeltaMovement(Vec3.ZERO);
            p.fallDistance = 0;
            
            p.sendSystemMessage(Component.literal("Teleportiert zu: " + formatWorldName(worldName) + 
                              " (" + landingPos.getX() + ", " + landingPos.getY() + ", " + landingPos.getZ() + ")")
                              .withStyle(ChatFormatting.GREEN));
            
            p.connection.send(net.minecraft.network.protocol.common.ClientboundClearDialogPacket.INSTANCE);
            ACTIVE.remove(p.getUUID());
            suppressUntilLeave(p.getUUID());
        } else {
            p.sendSystemMessage(Component.literal("Teleport fehlgeschlagen!").withStyle(ChatFormatting.RED));
        }
    }
    
    /**
     * Findet den Welt-Spawn-Punkt der Zielwelt.
     */
    private static BlockPos findWorldSpawn(ServerLevel level) {
        var respawnData = level.getRespawnData();
        return respawnData == null ? null : respawnData.pos();
    }
    
    /**
     * Prüft ob eine Position sicher zum Landen ist (wie beim PadMenu).
     */
    private static boolean safeLanding(ServerPlayer p, ServerLevel world, BlockPos pos) {
        var feet = pos.above();
        var box = p.getBoundingBox().move(pos.getX() + 0.5 - p.getX(), feet.getY() - p.getY(), pos.getZ() + 0.5 - p.getZ());
        
        if (!world.getWorldBorder().isWithinBounds(pos) || 
            !world.noCollision(null, box) || 
            !world.getFluidState(feet).isEmpty() || 
            !world.getFluidState(feet.above()).isEmpty() ||
            world.getBlockState(feet).is(BlockTags.FIRE) || 
            world.getBlockState(feet.above()).is(BlockTags.FIRE)) {
            return false;
        }
        return true;
    }

    /**
     * Erstellt einen "Schließen"-Button.
     */
    private static ActionButton closeButton(Menu m, ServerPlayer p) {
        ClickEvent clickEvent = m.action(() -> {
            p.connection.send(net.minecraft.network.protocol.common.ClientboundClearDialogPacket.INSTANCE);
            ACTIVE.remove(p.getUUID());
            suppressUntilLeave(p.getUUID());
        });
        return new ActionButton(
            new CommonButtonData(Component.literal("Schließen"), 100),
            Optional.of(new StaticAction(clickEvent))
        );
    }
}
