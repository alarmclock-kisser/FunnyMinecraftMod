package de.funnymod.machine;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RedstonePulseClockTest {
    @Test
    void attemptOccursOnPowerRiseAndThenEveryFortyTicks(){
        var clock=new RedstonePulseClock();
        assertFalse(clock.advance(false,0));
        assertTrue(clock.advance(true,1));
        assertFalse(clock.advance(true,40));
        assertTrue(clock.advance(true,41));
    }

    @Test
    void turningPowerOffArmsTheNextRisingEdge(){
        var clock=new RedstonePulseClock();
        assertTrue(clock.advance(true,10));
        assertFalse(clock.advance(false,11));
        assertTrue(clock.advance(true,12));
    }
}
