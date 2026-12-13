package de.funnymod.chunk;

import net.minecraft.world.level.chunk.LevelChunk;

/** Implemented by tall-dimension generators that materialize vertical sections on demand. */
public interface VerticalSectionGenerator {
    void prepareChunkWindow(LevelChunk chunk, VerticalChunkStreaming.Window window);
}
