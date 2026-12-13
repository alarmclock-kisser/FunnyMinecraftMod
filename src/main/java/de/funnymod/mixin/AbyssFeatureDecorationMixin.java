package de.funnymod.mixin;

import de.funnymod.abyss.AbyssChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;
import java.util.function.Supplier;

/** Keeps structure placement but skips vanilla biome-feature passes over 20 km of mostly empty sections. */
@Mixin(ChunkGenerator.class)
abstract class AbyssFeatureDecorationMixin {
    @Redirect(method="applyBiomeDecoration",at=@At(value="INVOKE",target=
            "Ljava/util/function/Supplier;get()Ljava/lang/Object;"))
    private Object funnymod$skipFullHeightAbyssFeaturePass(Supplier<?> featureSteps){
        if((Object)this instanceof AbyssChunkGenerator abyss && abyss.settings().enableStructures()){
            return List.of();
        }
        return featureSteps.get();
    }
}
