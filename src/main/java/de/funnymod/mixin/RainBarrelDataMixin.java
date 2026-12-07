package de.funnymod.mixin;

import de.funnymod.survival.RainBarrel;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BarrelBlockEntity.class)
abstract class RainBarrelDataMixin implements RainBarrel {
    @Unique private int funnymod$rain;
    public int funnymod$water() { return funnymod$rain; }
    public void funnymod$water(int value) {
        funnymod$rain = value;
        ((BarrelBlockEntity)(Object)this).setChanged();
    }
    @Inject(method = "saveAdditional", at = @At("TAIL"))
    private void funnymod$save(ValueOutput out, CallbackInfo ci) {
        if (funnymod$rain > 0) out.putInt("funnymod:rain", funnymod$rain);
    }
    @Inject(method = "loadAdditional", at = @At("TAIL"))
    private void funnymod$load(ValueInput in, CallbackInfo ci) {
        funnymod$rain = Math.clamp(in.getIntOr("funnymod:rain", 0), 0, FULL);
    }
}
