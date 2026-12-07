package de.funnymod.mixin;

import de.funnymod.miner.MinerEntity;
import de.funnymod.crafter.CrafterEntity;
import de.funnymod.pipe.ItemPipeBlock;
import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.Hopper;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(HopperBlockEntity.class)
abstract class PipeHopperMixin {
    @Invoker("tryTakeInItemFromSlot")
    private static boolean funnymod$take(Hopper hopper,Container inventory,int slot,Direction side){throw new AssertionError();}

    @Inject(method="suckInItems",at=@At("RETURN"),cancellable=true)
    private static void funnymod$takeFromBehind(Level level,Hopper hopper,CallbackInfoReturnable<Boolean> cir){
        // Vanilla's inventory/entity above takes precedence. Only ordinary block
        // hoppers feeding a pipe get this additional horizontal input.
        if(cir.getReturnValue() || level.isClientSide() || !(hopper instanceof HopperBlockEntity block))return;
        var pos=block.getBlockPos();var state=level.getBlockState(pos);
        if(!(state.getBlock() instanceof HopperBlock))return;
        var flow=state.getValue(HopperBlock.FACING);if(!flow.getAxis().isHorizontal())return;
        var outlet=pos.relative(flow);var inlet=pos.relative(flow.getOpposite());
        if(!level.hasChunkAt(outlet)||!level.hasChunkAt(inlet)||!(level.getBlockState(outlet).getBlock() instanceof ItemPipeBlock))return;
        var sourceState=level.getBlockState(inlet);Container source=null;
        if(sourceState.getBlock() instanceof ChestBlock chest)source=ChestBlock.getContainer(chest,sourceState,level,inlet,true);
        else if(level.getBlockEntity(inlet) instanceof MinerEntity worker)source=worker;
        else if(level.getBlockEntity(inlet) instanceof CrafterEntity crafter)source=crafter;
        if(source==null)return;
        if(source instanceof WorldlyContainer sided){
            for(int slot:sided.getSlotsForFace(flow))if(funnymod$take(hopper,source,slot,flow)){cir.setReturnValue(true);return;}
        }else for(int slot=0;slot<source.getContainerSize();slot++)if(funnymod$take(hopper,source,slot,flow)){cir.setReturnValue(true);return;}
    }
}
