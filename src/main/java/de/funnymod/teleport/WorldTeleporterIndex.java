package de.funnymod.teleport;

import com.mojang.serialization.Codec;
import de.funnymod.FunnyMod;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Persistent, per-world index of WorldTeleporter blocks. */
final class WorldTeleporterIndex {
    private static final AttachmentType<List<Long>> POSITIONS = AttachmentRegistry.createPersistent(
            FunnyMod.id("world_teleporter_positions"), Codec.LONG.listOf());

    private WorldTeleporterIndex() {}

    static void initialize() {
        ServerChunkEvents.CHUNK_LOAD.register((world, chunk, alreadyLoaded) -> indexChunk(world, chunk));
    }

    static void add(ServerLevel world, BlockPos pos) {
        var old = world.getAttachedOrElse(POSITIONS, List.of());
        long packed = pos.asLong();
        if (old.contains(packed)) return;
        var updated = new ArrayList<>(old);
        updated.add(packed);
        world.setAttached(POSITIONS, List.copyOf(updated));
    }

    static void remove(ServerLevel world, BlockPos pos) {
        var old = world.getAttachedOrElse(POSITIONS, List.of());
        if (!old.contains(pos.asLong())) return;
        var updated = new ArrayList<>(old);
        updated.remove(pos.asLong());
        if (updated.isEmpty()) world.removeAttached(POSITIONS);
        else world.setAttached(POSITIONS, List.copyOf(updated));
    }

    static BlockPos nearest(ServerLevel world, BlockPos anchor) {
        var candidates = new ArrayList<>(world.getAttachedOrElse(POSITIONS, List.of()));
        candidates.sort(Comparator.comparingDouble(packed -> BlockPos.of(packed).distSqr(anchor)));
        for (long packed : candidates) {
            BlockPos pos = BlockPos.of(packed);
            if (world.getBlockState(pos).is(WorldTeleporter.BLOCK)) return pos;
            remove(world, pos);
        }
        return null;
    }

    /** True if this world has at least one indexed WorldTeleporter block. */
    static boolean hasAnyTeleporter(ServerLevel world) {
        return !world.getAttachedOrElse(POSITIONS, List.of()).isEmpty();
    }

    private static void indexChunk(ServerLevel world, LevelChunk chunk) {
        ChunkPos chunkPos = chunk.getPos();
        var current = world.getAttachedOrElse(POSITIONS, List.of());
        var updated = new ArrayList<Long>();
        for (long packed : current) {
            BlockPos pos = BlockPos.of(packed);
            if (pos.getX() >> 4 != chunkPos.x() || pos.getZ() >> 4 != chunkPos.z()) updated.add(packed);
        }

        int baseY = world.getMinY();
        var sections = chunk.getSections();
        for (int sectionIndex = 0; sectionIndex < sections.length; sectionIndex++) {
            var section = sections[sectionIndex];
            if (!section.maybeHas(state -> state.is(WorldTeleporter.BLOCK))) continue;
            int sectionY = baseY + (sectionIndex << 4);
            int baseX = chunkPos.getMinBlockX();
            int baseZ = chunkPos.getMinBlockZ();
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        if (section.getBlockState(x, y, z).is(WorldTeleporter.BLOCK)) {
                            updated.add(BlockPos.asLong(baseX + x, sectionY + y, baseZ + z));
                        }
                    }
                }
            }
        }

        if (updated.equals(current)) return;
        if (updated.isEmpty()) world.removeAttached(POSITIONS);
        else world.setAttached(POSITIONS, List.copyOf(updated));
    }
}
