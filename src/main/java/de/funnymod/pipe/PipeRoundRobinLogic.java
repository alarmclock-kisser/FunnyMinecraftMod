package de.funnymod.pipe;

import net.minecraft.core.Direction;

import java.util.function.IntPredicate;

/** Small deterministic pieces of the pipe network's round-robin routing policy. */
final class PipeRoundRobinLogic {
    private PipeRoundRobinLogic() {}

    /** Tries each destination once, starting at the rotating cursor; returns -1 if blocked. */
    static int firstSuccessful(int start,int count,IntPredicate tryDestination){
        if(count<=0)return -1;
        int first=Math.floorMod(start,count);
        for(int offset=0;offset<count;offset++){
            int index=(first+offset)%count;
            if(tryDestination.test(index))return index;
        }
        return -1;
    }

    static int nextAfter(int delivered,int count){
        return count<=0?0:Math.floorMod(delivered+1,count);
    }

    /** An item must not immediately be sent back through the face it entered. */
    static boolean wouldBacktrack(Direction ingress,Direction nextHop){
        return ingress!=null && ingress==nextHop;
    }
}
