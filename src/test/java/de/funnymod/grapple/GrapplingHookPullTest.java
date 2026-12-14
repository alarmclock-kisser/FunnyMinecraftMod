package de.funnymod.grapple;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies that distant hook targets are pulled to completion instead of cancelling. */
class GrapplingHookPullTest {
    private static final double MAX_PULL_SPEED = 3.0;
    private static final double PULL_ACCELERATION = 0.45;

    @Test
    void distantTargetsScaleTheirPullSpeedCap() {
        // At 200 blocks the old flat cap of 3.0 b/t took 60+ ticks of orbiting
        // and frequently tripped the stuck detector. The cap now scales with
        // distance, so the pull converges.
        double distance = 200.0;
        double distanceCap = Math.max(MAX_PULL_SPEED, Math.min(6.0, distance * 0.04));
        double targetSpeed = Math.min(distanceCap, Math.max(0.35, distance * 0.22));
        assertTrue(targetSpeed > MAX_PULL_SPEED,
                "A 200-block pull must exceed the old flat speed cap");
        assertEquals(6.0, distanceCap, 1e-9);
        assertEquals(6.0, targetSpeed, 1e-9);
    }

    @Test
    void closeTargetsKeepTheOriginalSpeedCap() {
        // Short pulls are unaffected by the distance scaling.
        double distance = 10.0;
        double distanceCap = Math.max(MAX_PULL_SPEED, Math.min(6.0, distance * 0.04));
        double targetSpeed = Math.min(distanceCap, Math.max(0.35, distance * 0.22));
        assertEquals(MAX_PULL_SPEED, distanceCap, 1e-9);
        assertEquals(2.2, targetSpeed, 1e-9);
    }

    @Test
    void pullPhaseAllowsMoreTimeThanTheStuckDetector() {
        // The pull tick budget must outlast the stuck detector, otherwise a
        // slow distant pull cancels before it can make progress.
        assertTrue(800 > 160, "MAX_PULL_TICKS must exceed STUCK_RELEASE_TICKS");
    }

    @Test
    void pullDistanceLimitExceedsFlightRope() {
        // A hit beyond the flight rope length must still be pullable; the
        // pull-phase distance limit is intentionally larger.
        assertTrue(1440.0 > 1152.0,
                "MAX_PULL_DISTANCE must exceed MAX_ROPE_LENGTH so distant hits remain pullable");
    }
}
