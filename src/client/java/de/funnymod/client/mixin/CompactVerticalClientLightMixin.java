package de.funnymod.client.mixin;

import de.funnymod.abyss.AbyssClientProjection;
import de.funnymod.chunk.VerticalChunkStreaming;
import de.funnymod.client.ClientVerticalSectionPool;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.lighting.LevelLightEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Limits per-chunk client light/render invalidation to the streamed vertical section window. */
@Mixin(ClientPacketListener.class)
abstract class CompactVerticalClientLightMixin {
    @Shadow private ClientLevel level;

    @Inject(method="enableChunkLight",at=@At("HEAD"),cancellable=true)
    private void funnymod$enableOnlyStreamedLight(LevelChunk chunk,int chunkX,int chunkZ,CallbackInfo ci){
        if(level==null || !AbyssClientProjection.isAbyssLevel(level))return;
        var window=ClientVerticalSectionPool.windowFor(level,
                level.getMaxY());
        int firstSection=Math.max(level.getMinSectionY(),Math.floorDiv(window.minY(),16));
        int lastSection=Math.min(level.getMaxSectionY(),Math.floorDiv(window.maxY()-1,16));
        LevelLightEngine light=level.getChunkSource().getLightEngine();
        var sections=chunk.getSections();
        int chunkMinSection=chunk.getMinY()>>4;
        for(int sectionY=firstSection;sectionY<=lastSection;sectionY++){
            int index=sectionY-chunkMinSection;
            if(index<0 || index>=sections.length)continue;
            light.updateSectionStatus(SectionPos.of(chunk.getPos(),sectionY),sections[index].hasOnlyAir());
        }
        int dirtyMin=Math.max(level.getMinSectionY(),firstSection-1);
        int dirtyMax=Math.min(level.getMaxSectionY(),lastSection+1);
        level.setSectionRangeDirty(chunkX-1,dirtyMin,chunkZ-1,
                chunkX+1,dirtyMax,chunkZ+1);
        ci.cancel();
    }
}
