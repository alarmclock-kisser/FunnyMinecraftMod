package de.funnymod.pipe;

import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PipeRoundRobinLogicTest {
    @Test
    void startsAtTheCursorSkipsBlockedOutputsAndWraps(){
        var attempted=new AtomicInteger();
        int selected=PipeRoundRobinLogic.firstSuccessful(2,4,index->{
            attempted.incrementAndGet();return index==0;
        });
        assertEquals(0,selected);
        assertEquals(3,attempted.get());
        assertEquals(1,PipeRoundRobinLogic.nextAfter(selected,4));
    }

    @Test
    void successiveDeliveriesRotateAcrossAvailableSinks(){
        int cursor=0;var delivered=new java.util.ArrayList<Integer>();
        for(int item=0;item<6;item++){
            int selected=PipeRoundRobinLogic.firstSuccessful(cursor,3,index->true);
            delivered.add(selected);
            cursor=PipeRoundRobinLogic.nextAfter(selected,3);
        }
        assertEquals(java.util.List.of(0,1,2,0,1,2),delivered);
    }

    @Test
    void reportsWhenEveryDestinationIsBlocked(){
        assertEquals(-1,PipeRoundRobinLogic.firstSuccessful(0,3,index->false));
        assertEquals(-1,PipeRoundRobinLogic.firstSuccessful(0,0,index->true));
    }

    @Test
    void neverRoutesImmediatelyBackThroughIngress(){
        assertTrue(PipeRoundRobinLogic.wouldBacktrack(Direction.WEST,Direction.WEST));
        assertFalse(PipeRoundRobinLogic.wouldBacktrack(Direction.WEST,Direction.EAST));
        assertFalse(PipeRoundRobinLogic.wouldBacktrack(null,Direction.WEST));
    }
}
