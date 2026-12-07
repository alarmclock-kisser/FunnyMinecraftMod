package de.funnymod.machine;

import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** One attempt per rising edge; a continuously powered machine repeats every 40 ticks. */
public final class RedstonePulseClock {
    private boolean powered;
    private long lastAttempt;

    public boolean powered(){return powered;}
    public boolean advance(boolean signal,long now){
        if(!signal){powered=false;return false;}
        if(!powered || now<lastAttempt || now-lastAttempt>=40){powered=true;lastAttempt=now;return true;}
        return false;
    }
    public void save(ValueOutput out){out.putBoolean("funnymod:clock_powered",powered);out.putLong("funnymod:clock_last",lastAttempt);}
    public void load(ValueInput in){powered=in.getBooleanOr("funnymod:clock_powered",false);lastAttempt=in.getLongOr("funnymod:clock_last",0);}
}
