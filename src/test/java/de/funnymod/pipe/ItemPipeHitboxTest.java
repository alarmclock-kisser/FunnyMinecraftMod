package de.funnymod.pipe;

import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ItemPipeHitboxTest {
    private static final double SIXTEENTH=1.0/16.0;

    @Test
    void everyConnectionMaskContainsTheFullTexturedPipeProfile(){
        for(int mask=0;mask<64;mask++){
            AABB bounds=ItemPipeBlock.shapeForLinks(mask).bounds();
            assertEquals((mask& (1<<4))!=0?0:4*SIXTEENTH,bounds.minX,1e-9,"minX mask="+mask);
            assertEquals((mask& (1<<5))!=0?1:12*SIXTEENTH,bounds.maxX,1e-9,"maxX mask="+mask);
            assertEquals((mask&1)!=0?0:4*SIXTEENTH,bounds.minY,1e-9,"minY mask="+mask);
            assertEquals((mask&2)!=0?1:12*SIXTEENTH,bounds.maxY,1e-9,"maxY mask="+mask);
            assertEquals((mask& (1<<2))!=0?0:4*SIXTEENTH,bounds.minZ,1e-9,"minZ mask="+mask);
            assertEquals((mask& (1<<3))!=0?1:12*SIXTEENTH,bounds.maxZ,1e-9,"maxZ mask="+mask);
        }
    }
}
