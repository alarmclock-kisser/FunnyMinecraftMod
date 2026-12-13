package de.funnymod.mixin;

import de.funnymod.abyss.AbyssChunkSectionPool;
import de.funnymod.skyblock.world.SkylandsAirSectionPool;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.IdentityHashMap;
import java.util.List;

/** Avoids cloning the same immutable all-air section dozens of times during async chunk saves. */
@Mixin(SerializableChunkData.class)
abstract class CompactSharedChunkSectionsSaveMixin {
    @Unique
    private static final ThreadLocal<IdentityHashMap<LevelChunkSection,LevelChunkSection>> SAVE_COPIES=
            new ThreadLocal<>();

    @Inject(method="copyOf",at=@At("HEAD"))
    private static void funnymod$beginSectionSnapshot(ServerLevel level,ChunkAccess chunk,
            CallbackInfoReturnable<SerializableChunkData> cir){
        SAVE_COPIES.set(new IdentityHashMap<>());
    }

    @Redirect(method="copyOf",at=@At(value="INVOKE",target=
            "Lnet/minecraft/world/level/chunk/LevelChunkSection;copy()Lnet/minecraft/world/level/chunk/LevelChunkSection;"))
    private static LevelChunkSection funnymod$copySharedAirOnceForSave(LevelChunkSection section){
        // These are never-generated Abyss sections. Their default air/default biome
        // state is reconstructed when the chunk is read; do not touch the shared palettes.
        if(AbyssChunkSectionPool.isShared(section))return null;
        if(!SkylandsAirSectionPool.isShared(section))return section.copy();
        var copies=SAVE_COPIES.get();
        if(copies==null){synchronized(section){return section.copy();}}
        return copies.computeIfAbsent(section,key->{
            // Abyss intentionally shares one air section across chunks, while
            // chunk snapshots may be prepared concurrently on IO workers.
            synchronized(key){return key.copy();}
        });
    }

    @Redirect(method="copyOf",at=@At(value="INVOKE",target=
            "Ljava/util/List;add(Ljava/lang/Object;)Z",ordinal=0))
    private static boolean funnymod$omitSectionsWithoutData(List<SerializableChunkData.SectionData> sections,
                                                             Object value){
        var section=(SerializableChunkData.SectionData)value;
        if(section.chunkSection()==null && section.blockLight()==null && section.skyLight()==null){
            return true;
        }
        return sections.add(section);
    }

    @Inject(method="copyOf",at=@At("RETURN"))
    private static void funnymod$endSectionSnapshot(ServerLevel level,ChunkAccess chunk,
            CallbackInfoReturnable<SerializableChunkData> cir){
        SAVE_COPIES.remove();
    }
}
