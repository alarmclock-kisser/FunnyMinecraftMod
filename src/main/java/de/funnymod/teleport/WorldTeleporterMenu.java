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
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.AABB;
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
                                var p = ctx.getSource().getPlayerOrException();
                                var m = current(p);
                                int i = IntegerArgumentType.getInteger(ctx, "button");
                                if (m == null || m.revision != IntegerArgumentType.getInteger(ctx, "revision") 
                                    || i >= m.actions.size()) {
                                    return 0;
                                }
                                m.actions.get(i).run();
                                return 1;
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

    /**
     * Öffnet das World Teleporter Menü für einen Spieler.
     */
    public static void open(ServerPlayer p, BlockPos pos) {
        var menu = new Menu(p, pos, p.level().getServer());
        ACTIVE.put(p.getUUID(), menu);
        render(p, menu);
    }
    
    /**
     * Prüft ob ein Spieler bereits ein aktives Menü hat.
     */
    public static boolean hasActiveMenu(ServerPlayer p) {
        return ACTIVE.containsKey(p.getUUID());
    }
    
    /**
     * Entfernt das Menü eines Spielers.
     */
    public static void removeMenu(UUID playerId) {
        ACTIVE.remove(playerId);
    }

    /**
     * Rendert das Menü mit allen verfügbaren Welten.
     */
    private static void render(ServerPlayer p, Menu m) {
        m.refresh();
        
        var buttons = new ArrayList<ActionButton>();
        var worlds = getAvailableWorlds(p.level().getServer());
        
        if (worlds.isEmpty()) {
            // Keine Welten konfiguriert
            var common = new CommonDialogData(
                Component.translatableWithFallback(TITLE, "World Teleporter"),
                Optional.empty(),
                true,
                false,
                DialogAction.NONE,
                List.of(new PlainMessage(Component.literal("Keine weiteren Welten gefunden.\n\nKonfiguriere Welten in der Datei:\nconfig/funnymod-worlds.properties"), 300)),
                List.of()
            );
            p.openDialog(Holder.direct(new MultiActionDialog(common, List.of(), Optional.of(closeButton(m, p)), 1)));
            return;
        }

        // Für jede Welt einen Button erstellen
        for (String worldName : worlds) {
            String display = formatWorldName(worldName);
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
            DialogAction.NONE,
            List.of(new PlainMessage(Component.literal("Wähle eine Welt zum Reisen:"), 300)),
            List.of()
        );
        
        p.openDialog(Holder.direct(new MultiActionDialog(common, buttons, Optional.of(closeButton(m, p)), 1)));
    }

    /**
     * Gibt eine Liste aller verfügbaren Welten zurück.
     */
    private static List<String> getAvailableWorlds(MinecraftServer server) {
        List<String> worlds = new ArrayList<>();
        
        // Konfigurierte Welten aus der Config laden
        List<String> configuredWorlds = WorldConfig.getWorldNames();
        worlds.addAll(configuredWorlds);
        
        // Zusätzlich: Alle echten Level vom Server hinzufügen (falls nicht schon konfiguriert)
        for (ServerLevel level : server.getAllLevels()) {
            String name = level.dimension().identifier().getPath();
            if (!worlds.contains(name) && isTeleportable(level)) {
                worlds.add(name);
            }
        }
        
        return worlds;
    }

    /**
     * Prüft ob ein Level teleportierbar ist (nicht Nether/End für World Teleporter).
     */
    private static boolean isTeleportable(ServerLevel level) {
        // Nur Overworld-artige Dimensionen erlauben
        String dimension = level.dimension().identifier().getPath();
        return dimension.contains("overworld") || dimension.contains("skylands") || 
               dimension.contains("skyblock") || !dimension.equals("the_nether") && !dimension.equals("the_end");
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
        // Finde das Ziel-Level
        ServerLevel targetLevel = null;
        for (ServerLevel level : p.level().getServer().getAllLevels()) {
            if (level.dimension().identifier().getPath().equals(worldName)) {
                targetLevel = level;
                break;
            }
        }

        if (targetLevel == null) {
            p.sendSystemMessage(Component.literal("Welt '" + worldName + "' nicht gefunden!").withStyle(ChatFormatting.RED));
            return;
        }

        // Teleportiere den Spieler
        // Finde einen sicheren Landepunkt (Spawn oder ersten geladenen Chunk)
        BlockPos landingPos = findSafeLanding(targetLevel);
        if (landingPos == null) {
            p.sendSystemMessage(Component.literal("Kein sicherer Landepunkt in '" + worldName + "' gefunden!").withStyle(ChatFormatting.RED));
            return;
        }

        // Teleportiere
        if (p.teleportTo(targetLevel, landingPos.getX() + 0.5, landingPos.getY(), landingPos.getZ() + 0.5, 
                          Set.of(), p.getYRot(), p.getXRot(), true)) {
            p.setDeltaMovement(Vec3.ZERO);
            p.fallDistance = 0;
            p.sendSystemMessage(Component.literal("Teleportiert zu: " + formatWorldName(worldName)).withStyle(ChatFormatting.GREEN));
            
            // Schließe das Dialog-Fenster
            p.connection.send(net.minecraft.network.protocol.common.ClientboundClearDialogPacket.INSTANCE);
            
            // Entferne das Menü
            ACTIVE.remove(p.getUUID());
        } else {
            p.sendSystemMessage(Component.literal("Teleport fehlgeschlagen!").withStyle(ChatFormatting.RED));
        }
    }

    /**
     * Findet einen sicheren Landepunkt in einer Welt.
     */
    private static BlockPos findSafeLanding(ServerLevel level) {
        // Verwende die Welt-Spawn-Position als Standard
        BlockPos spawn = new BlockPos(0, level.getSeaLevel() + 1, 0);
        
        // Prüfe ob die Position sicher ist
        if (isSafePosition(level, spawn)) {
            return spawn;
        }
        
        // Suche in der Nähe nach einem sicheren Punkt
        RandomSource random = level.getRandom();
        for (int attempt = 0; attempt < 20; attempt++) {
            int x = random.nextInt(100) - 50;
            int z = random.nextInt(100) - 50;
            
            // Finde die Oberseite
            int y = level.getMaxY() - 1;
            while (y > level.getMinY()) {
                BlockPos check = new BlockPos(x, y, z);
                var state = level.getBlockState(check);
                if (!state.getShape(level, check).isEmpty()) {
                    break;
                }
                y--;
            }
            
            BlockPos test = new BlockPos(x, y + 1, z);
            if (y > level.getMinY() && isSafePosition(level, test)) {
                return test;
            }
        }

        return null;
    }

    /**
     * Prüft ob eine Position sicher zum Landen ist.
     */
    private static boolean isSafePosition(ServerLevel level, BlockPos pos) {
        BlockPos feet = pos.above();
        var box = new AABB(
            pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5,
            pos.getX() + 1.5, pos.getY() + 2, pos.getZ() + 1.5
        );

        return level.getWorldBorder().isWithinBounds(pos) &&
               level.noCollision(null, box) &&
               level.getFluidState(feet).isEmpty() &&
               level.getFluidState(feet.above()).isEmpty() &&
               !level.getBlockState(feet).is(BlockTags.FIRE) &&
               !level.getBlockState(feet.above()).is(BlockTags.FIRE);
    }

    /**
     * Erstellt einen "Schließen"-Button.
     */
    private static ActionButton closeButton(Menu m, ServerPlayer p) {
        ClickEvent clickEvent = m.action(() -> 
            p.connection.send(net.minecraft.network.protocol.common.ClientboundClearDialogPacket.INSTANCE));
        return new ActionButton(
            new CommonButtonData(Component.literal("Schließen"), 100),
            Optional.of(new StaticAction(clickEvent))
        );
    }
}