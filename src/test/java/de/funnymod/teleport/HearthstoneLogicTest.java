package de.funnymod.teleport;

import de.funnymod.teleport.HearthstoneLogic.Target;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit-Tests für {@link HearthstoneLogic}.
 *
 * Testet die weltgebundene Hearthstone-Logik ohne MC-Abhängigkeiten.
 */
class HearthstoneLogicTest {

    // ── resolveTarget ──────────────────────────────────────────────────────

    @Test
    void resolveTarget_noRespawnPoint_returnsNoRespawnPoint() {
        Target target = HearthstoneLogic.resolveTarget("world", "world", false);
        
        assertFalse(target.hasRespawnPoint(), "Sollte keinen Respawn-Punkt haben");
        assertFalse(target.sameWorld(), "Sollte nicht sameWorld sein");
        assertFalse(target.useCurrentWorldSpawn(), "Sollte nicht Welt-Spawn verwenden");
        assertNull(target.worldName(), "Welt-Name sollte null sein");
    }

    @Test
    void resolveTarget_sameWorld_returnsSameWorld() {
        Target target = HearthstoneLogic.resolveTarget("Overworld", "Overworld", true);
        
        assertTrue(target.hasRespawnPoint(), "Sollte Respawn-Punkt haben");
        assertTrue(target.sameWorld(), "Sollte sameWorld sein");
        assertFalse(target.useCurrentWorldSpawn(), "Sollte nicht Welt-Spawn verwenden");
        assertEquals("Overworld", target.worldName(), "Welt-Name sollte stimmen");
    }

    @Test
    void resolveTarget_differentWorld_returnsFallbackToCurrentWorldSpawn() {
        Target target = HearthstoneLogic.resolveTarget("Nether", "Overworld", true);
        
        assertTrue(target.hasRespawnPoint(), "Sollte Respawn-Punkt haben");
        assertFalse(target.sameWorld(), "Sollte nicht sameWorld sein");
        assertTrue(target.useCurrentWorldSpawn(), "Sollte Welt-Spawn verwenden");
        assertNull(target.worldName(), "Welt-Name sollte null sein");
    }

    @Test
    void resolveTarget_nullRespawnWorld_fallsBackToWorldSpawn() {
        Target target = HearthstoneLogic.resolveTarget(null, "Overworld", true);
        
        assertTrue(target.hasRespawnPoint(), "Sollte Respawn-Punkt haben");
        assertFalse(target.sameWorld(), "Sollte nicht sameWorld sein");
        assertTrue(target.useCurrentWorldSpawn(), "Sollte Welt-Spawn verwenden");
    }

    @Test
    void resolveTarget_nullCurrentWorld_fallsBackToWorldSpawn() {
        Target target = HearthstoneLogic.resolveTarget("Nether", null, true);
        
        assertTrue(target.hasRespawnPoint(), "Sollte Respawn-Punkt haben");
        assertFalse(target.sameWorld(), "Sollte nicht sameWorld sein");
        assertTrue(target.useCurrentWorldSpawn(), "Sollte Welt-Spawn verwenden");
    }

    @Test
    void resolveTarget_bothNull_fallsBackToWorldSpawn() {
        Target target = HearthstoneLogic.resolveTarget(null, null, true);
        
        assertTrue(target.hasRespawnPoint(), "Sollte Respawn-Punkt haben");
        assertFalse(target.sameWorld(), "Sollte nicht sameWorld sein");
        assertTrue(target.useCurrentWorldSpawn(), "Sollte Welt-Spawn verwenden");
    }

    // ── Parameterized Test ─────────────────────────────────────────────────

    @ParameterizedTest
    @CsvSource({
        "Overworld, Overworld, true",
        "Nether, Nether, true",
        "End, End, true",
        "Skyland, Skyland, true",
        "Nether, Overworld, false",
        "Overworld, Nether, false",
        "End, Skyland, false",
    })
    void resolveTarget_variousWorlds(String respawnWorld, String currentWorld, boolean expectedSameWorld) {
        Target target = HearthstoneLogic.resolveTarget(respawnWorld, currentWorld, true);
        
        assertEquals(expectedSameWorld, target.sameWorld(),
            "respawnWorld=%s, currentWorld=%s: sameWorld sollte %s sein"
                .formatted(respawnWorld, currentWorld, expectedSameWorld));
        
        if (expectedSameWorld) {
            assertEquals(respawnWorld, target.worldName());
        } else {
            assertTrue(target.useCurrentWorldSpawn());
        }
    }

    // ── Target-Factory-Methoden ────────────────────────────────────────────

    @Test
    void target_sameWorld_createsCorrectTarget() {
        Target target = Target.sameWorld("Overworld");
        
        assertTrue(target.sameWorld());
        assertFalse(target.useCurrentWorldSpawn());
        assertTrue(target.hasRespawnPoint());
        assertEquals("Overworld", target.worldName());
    }

    @Test
    void target_fallbackToCurrentWorldSpawn_createsCorrectTarget() {
        Target target = Target.fallbackToCurrentWorldSpawn();
        
        assertFalse(target.sameWorld());
        assertTrue(target.useCurrentWorldSpawn());
        assertTrue(target.hasRespawnPoint());
        assertNull(target.worldName());
    }

    @Test
    void target_noRespawnPoint_createsCorrectTarget() {
        Target target = Target.noRespawnPoint();
        
        assertFalse(target.sameWorld());
        assertFalse(target.useCurrentWorldSpawn());
        assertFalse(target.hasRespawnPoint());
        assertNull(target.worldName());
    }

    // ── Integration: Weltgebundener Hearthstone ────────────────────────────

    @Test
    void hearthstone_inOverworld_staysInOverworld() {
        // Spieler ist im Overworld, Respawn-Punkt ist auch im Overworld
        Target target = HearthstoneLogic.resolveTarget("Overworld", "Overworld", true);
        
        assertTrue(target.sameWorld(), "Hearthstone sollte im Overworld bleiben");
        assertEquals("Overworld", target.worldName());
    }

    @Test
    void hearthstone_inNether_withOverworldRespawn_fallsBackToWorldSpawn() {
        // Spieler ist im Nether, aber Respawn-Punkt ist im Overworld
        Target target = HearthstoneLogic.resolveTarget("Overworld", "Nether", true);
        
        assertFalse(target.sameWorld(), "Hearthstone sollte nicht zum Overworld");
        assertTrue(target.useCurrentWorldSpawn(), "Hearthstone sollte zum Nether-Spawn");
    }

    @Test
    void hearthstone_inSkyland_withOverworldRespawn_fallsBackToWorldSpawn() {
        // Spieler ist in einer Custom-World, Respawn-Punkt ist im Overworld
        Target target = HearthstoneLogic.resolveTarget("Overworld", "Skyland", true);
        
        assertFalse(target.sameWorld(), "Hearthstone sollte nicht zum Overworld");
        assertTrue(target.useCurrentWorldSpawn(), "Hearthstone sollte zum Skyland-Spawn");
    }

    @Test
    void hearthstone_inCustomWorld_withSameWorldRespawn_staysInCustomWorld() {
        // Spieler ist in einer Custom-World, Respawn-Punkt ist auch dort
        Target target = HearthstoneLogic.resolveTarget("Second-Skyland", "Second-Skyland", true);
        
        assertTrue(target.sameWorld(), "Hearthstone sollte in der Custom-World bleiben");
        assertEquals("Second-Skyland", target.worldName());
    }
}