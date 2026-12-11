package de.funnymod.teleport;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit-Tests für {@link WorldTeleporterLogic}.
 *
 * Testet die Drop-Logik des WorldTeleporters ohne MC-Abhängigkeiten.
 */
class WorldTeleporterLogicTest {

    // ── shouldDropAsItem ───────────────────────────────────────────────────

    @Test
    void shouldDropAsItem_clientSide_returnsFalse() {
        assertFalse(WorldTeleporterLogic.shouldDropAsItem(true, true, true),
            "Client sollte nicht droppen");
    }

    @Test
    void shouldDropAsItem_noPlayer_returnsFalse() {
        assertFalse(WorldTeleporterLogic.shouldDropAsItem(false, false, true),
            "Ohne Spieler sollte nicht gedroppt werden");
    }

    @Test
    void shouldDropAsItem_blockNotDestroyed_returnsFalse() {
        assertFalse(WorldTeleporterLogic.shouldDropAsItem(false, true, false),
            "Wenn Block nicht destroyed, sollte nicht gedroppt werden");
    }

    @Test
    void shouldDropAsItem_allConditionsMet_returnsTrue() {
        assertTrue(WorldTeleporterLogic.shouldDropAsItem(false, true, true),
            "Server + Spieler + Destroyed = soll droppen");
    }

    @Test
    void shouldDropAsItem_clientSideWithPlayer_returnsFalse() {
        assertFalse(WorldTeleporterLogic.shouldDropAsItem(true, true, true),
            "Client sollte auch mit Spieler nicht droppen");
    }

    // ── canBreakWithTool ───────────────────────────────────────────────────

    @Test
    void canBreakWithTool_negativeHardness_returnsFalse() {
        assertFalse(WorldTeleporterLogic.canBreakWithTool(-1.0f, 4, 0),
            "Negative Hardness = kann nicht brechen");
    }

    @Test
    void canBreakWithTool_noToolRequired_returnsTrue() {
        assertTrue(WorldTeleporterLogic.canBreakWithTool(2.5f, 0, -1),
            "Keine Tool-Anforderung = kann immer brechen");
    }

    @Test
    void canBreakWithTool_toolTierTooLow_returnsFalse() {
        assertFalse(WorldTeleporterLogic.canBreakWithTool(2.5f, 1, 2),
            "Tool-Tier zu niedrig = kann nicht brechen");
    }

    @Test
    void canBreakWithTool_toolTierExact_returnsTrue() {
        assertTrue(WorldTeleporterLogic.canBreakWithTool(2.5f, 2, 2),
            "Tool-Tier exakt = kann brechen");
    }

    @Test
    void canBreakWithTool_toolTierHigher_returnsTrue() {
        assertTrue(WorldTeleporterLogic.canBreakWithTool(2.5f, 3, 2),
            "Tool-Tier höher = kann brechen");
    }

    @ParameterizedTest
    @CsvSource({
        "2.5, 0, -1, true",   // Keine Anforderung
        "2.5, 1, 2, false",   // Zu niedrig
        "2.5, 2, 2, true",    // Exakt
        "2.5, 3, 2, true",    // Höher
        "2.5, 4, 2, true",    // Viel höher
        "-1, 4, 0, false",    // Negative Hardness
    })
    void canBreakWithTool_various(float hardness, int toolTier, int requiredTier, boolean expected) {
        assertEquals(expected, WorldTeleporterLogic.canBreakWithTool(hardness, toolTier, requiredTier),
            "hardness=%s, toolTier=%s, requiredTier=%s: sollte %s sein"
                .formatted(hardness, toolTier, requiredTier, expected));
    }

    // ── calculateDropTier ──────────────────────────────────────────────────

    @Test
    void calculateDropTier_softBlock_returnsHandTier() {
        assertEquals(0, WorldTeleporterLogic.calculateDropTier(0.0f),
            "Weicher Block = Hand-Tier");
    }

    @Test
    void calculateDropTier_woodBlock_returnsWoodTier() {
        assertEquals(1, WorldTeleporterLogic.calculateDropTier(0.5f),
            "Holz-Block = Holz-Tier");
    }

    @Test
    void calculateDropTier_stoneBlock_returnsStoneTier() {
        assertEquals(2, WorldTeleporterLogic.calculateDropTier(1.5f),
            "Stein-Block = Stein-Tier");
    }

    @Test
    void calculateDropTier_ironBlock_returnsIronTier() {
        assertEquals(3, WorldTeleporterLogic.calculateDropTier(3.0f),
            "Eisen-Block = Eisen-Tier");
    }

    @Test
    void calculateDropTier_hardBlock_returnsDiamondTier() {
        assertEquals(4, WorldTeleporterLogic.calculateDropTier(5.0f),
            "Harder Block = Diamant-Tier");
    }

    @ParameterizedTest
    @CsvSource({
        "0.0, 0",
        "0.05, 0",
        "0.1, 1",
        "0.5, 1",
        "0.99, 1",
        "1.0, 2",
        "1.5, 2",
        "1.99, 2",
        "2.0, 3",
        "3.0, 3",
        "3.99, 3",
        "4.0, 4",
        "5.0, 4",
        "10.0, 4",
    })
    void calculateDropTier_various(float hardness, int expectedTier) {
        assertEquals(expectedTier, WorldTeleporterLogic.calculateDropTier(hardness),
            "hardness=%s: sollte Tier %s sein".formatted(hardness, expectedTier));
    }

    // ── Integration: WorldTeleporter Drop ──────────────────────────────────

    @Test
    void worldTeleporter_stoneHardness_canBreakWithStonePickaxe() {
        // WorldTeleporter hat Hardness 2.5 (Stein)
        float hardness = 2.5f;
        int requiredTier = 2; // Stein
        
        assertTrue(WorldTeleporterLogic.canBreakWithTool(hardness, 2, requiredTier),
            "Stein-Spitzhacke sollte WorldTeleporter brechen können");
        assertTrue(WorldTeleporterLogic.canBreakWithTool(hardness, 3, requiredTier),
            "Eisen-Spitzhacke sollte WorldTeleporter brechen können");
        assertFalse(WorldTeleporterLogic.canBreakWithTool(hardness, 1, requiredTier),
            "Holz-Spitzhacke sollte WorldTeleporter NICHT brechen können");
    }

    @Test
    void worldTeleporter_dropsWithCorrectTier() {
        // Hardness 2.5 = Eisen-Tier (2.0 <= hardness < 4.0)
        int tier = WorldTeleporterLogic.calculateDropTier(2.5f);
        
        assertEquals(3, tier, "WorldTeleporter sollte Eisen-Tier Drop haben");
    }
}