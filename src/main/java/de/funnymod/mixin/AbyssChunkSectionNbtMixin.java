package de.funnymod.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Makes the chunk-section Y field lossless beyond the vanilla signed-byte range. */
@Mixin(SerializableChunkData.class)
abstract class AbyssChunkSectionNbtMixin {
    @ModifyVariable(method = "parse", at = @At(value = "STORE"), index = 30)
    private static int funnymod$readFullSectionY(int vanillaByteY, @Local(index = 29) CompoundTag sectionTag) {
        return sectionTag.getIntOr("Y", vanillaByteY);
    }

    @Redirect(method = "write", at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/nbt/CompoundTag;putByte(Ljava/lang/String;B)V"
    ))
    private void funnymod$writeFullSectionY(CompoundTag tag, String key, byte vanillaByteY,
                                            @Local(index = 6) SerializableChunkData.SectionData sectionData) {
        if (key.equals("Y") && (sectionData.y() < Byte.MIN_VALUE || sectionData.y() > Byte.MAX_VALUE)) {
            tag.putInt(key, sectionData.y());
        } else {
            tag.putByte(key, vanillaByteY);
        }
    }
}
