package de.funnymod.mixin;

import de.funnymod.abyss.AbyssChunkGenerator;
import de.funnymod.abyss.AbyssChunkSectionPool;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Fills Abyss chunk arrays with shared empty sections instead of allocating 1,251 palettes per chunk. */
@Mixin(ChunkAccess.class)
abstract class AbyssSharedChunkAccessMixin {
    @Shadow @Final protected LevelHeightAccessor levelHeightAccessor;

    @Redirect(method="<init>",at=@At(value="INVOKE",target=
            "Lnet/minecraft/world/level/chunk/ChunkAccess;replaceMissingSections(Lnet/minecraft/world/level/chunk/PalettedContainerFactory;[Lnet/minecraft/world/level/chunk/LevelChunkSection;)V"))
    private void funnymod$shareAbyssEmptySections(PalettedContainerFactory factory,LevelChunkSection[] sections){
        boolean abyss=levelHeightAccessor.getMinY()==AbyssChunkGenerator.WORLD_MIN_Y
                && levelHeightAccessor.getHeight()==AbyssChunkGenerator.WORLD_HEIGHT;
        LevelChunkSection shared=abyss?AbyssChunkSectionPool.sharedEmpty(factory):null;
        for(int i=0;i<sections.length;i++)if(sections[i]==null){
            sections[i]=abyss?shared:new LevelChunkSection(factory);
        }
    }
}
