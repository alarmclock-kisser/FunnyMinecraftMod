package de.funnymod.skyblock.generator;

import de.funnymod.skyblock.SkyblockMod;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Erz-Generator für die Vanilla-Lava-Wasser-Reaktionen.
 *
 * Wenn Lava und Wasser Cobblestone oder durch nach unten fließende Lava Stein
 * erzeugen, wird der jeweilige Block mit derselben Chance direkt durch ein Erz
 * ersetzt. Der Spieler baut anschließend das Erz ab und erhält die normalen
 * Erz-Drops; es wird nicht erst beim Abbauen zusätzlich etwas gedroppt.
 *
 * Chancen pro entstehendem Cobblestone- oder Stein-Block:
 *   Kohle:  10 %
 *   Eisen:   5 %
 *   Kupfer:  2 %
 *   Gold:    1 %
 *   Diamant: 0,1 %
 *   Lapislazuli: 0,5 %
 *   Redstone:   0,5 %
 */
public final class CobblestoneOreGenerator {

    private static final Logger LOGGER = LoggerFactory.getLogger("CobblestoneOreGenerator");

    public static final double CHANCE_COAL = 0.10;
    public static final double CHANCE_IRON = 0.05;
    public static final double CHANCE_COPPER = 0.02;
    public static final double CHANCE_GOLD = 0.01;
    public static final double CHANCE_DIAMOND = 0.001;
    public static final double CHANCE_LAPIS = 0.005;
    public static final double CHANCE_REDSTONE = 0.005;

    private static final Block[] ORE_BLOCKS = {
            Blocks.COAL_ORE,
            Blocks.IRON_ORE,
            Blocks.COPPER_ORE,
            Blocks.GOLD_ORE,
            Blocks.DIAMOND_ORE,
            Blocks.LAPIS_ORE,
            Blocks.REDSTONE_ORE,
    };

    private static final double[] ORE_CHANCES = {
            CHANCE_COAL,
            CHANCE_IRON,
            CHANCE_COPPER,
            CHANCE_GOLD,
            CHANCE_DIAMOND,
            CHANCE_LAPIS,
            CHANCE_REDSTONE,
    };

    private CobblestoneOreGenerator() {
    }

    public static void register() {
        LOGGER.info("Lava-Wasser-Erzgenerator aktiv: Cobblestone und Stein können direkt Erz statt Block erzeugen");
    }

    /**
     * Würfelt aus, ob ein durch Lava/Wasser erzeugter Basisblock durch Erz
     * ersetzt wird. Wird für Cobblestone- und Stein-Reaktionen verwendet.
     *
     * @return Der Erz-Blockzustand oder {@code null}, wenn der Basisblock bleiben soll.
     */
    public static BlockState rollOre(RandomSource random) {
        if (!SkyblockMod.isOreGeneratorEnabled()) {
            return null;
        }

        double roll = random.nextDouble();
        double cumulative = 0.0;
        for (int i = 0; i < ORE_BLOCKS.length; i++) {
            cumulative += ORE_CHANCES[i];
            if (roll < cumulative) {
                return ORE_BLOCKS[i].defaultBlockState();
            }
        }

        return null;
    }
}
