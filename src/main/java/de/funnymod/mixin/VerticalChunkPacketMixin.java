package de.funnymod.mixin;

import de.funnymod.abyss.AbyssClientProjection;
import de.funnymod.abyss.AbyssClientCompatibility;
import de.funnymod.chunk.VerticalChunkStreaming;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.world.level.block.Blocks;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;

import java.util.concurrent.atomic.AtomicBoolean;

/** Sends vanilla-compatible Abyss sections or a marked window for other tall modded dimensions. */
@Mixin(ClientboundLevelChunkPacketData.class)
abstract class VerticalChunkPacketMixin {
    private static final int COMPACT_PACKET_MAGIC = 0x46564D31; // FVM1
    private static final Logger LOGGER = LoggerFactory.getLogger("VerticalChunkStreaming");
    private static final AtomicBoolean LOGGED_FIRST_WINDOW = new AtomicBoolean();
    private static final AtomicBoolean LOGGED_FIRST_ABYSS_PACKET = new AtomicBoolean();
    /** @author FunnyMod @reason Keep the encoded packet size consistent with the streamed section window. */
    @Overwrite
    private static int calculateChunkSize(LevelChunk chunk) {
        VerticalChunkStreaming.Window window = VerticalChunkStreaming.serializationWindow();
        if (AbyssClientProjection.isAbyssLevel(chunk.getLevel())
                && AbyssClientCompatibility.shouldProjectVanillaClient()) {
            return projectedAbyssSize(chunk);
        }
        boolean compact = window != null && VerticalChunkStreaming.isEnabled(chunk.getLevel());
        LevelChunkSection[] sections = chunk.getSections();
        int firstSectionY = chunk.getMinY() >> 4;
        int size = compact ? Integer.BYTES * 3 : 0;
        for (int index = 0; index < sections.length; index++) {
            if (compact && !window.containsSection(firstSectionY + index)) continue;
            size += sections[index].getSerializedSize();
        }
        return size;
    }
    /** @author FunnyMod @reason Send only the active vertical window with its Y-range header. */
    @Overwrite
    public static void extractChunkData(FriendlyByteBuf output, LevelChunk chunk) {
        VerticalChunkStreaming.Window window = VerticalChunkStreaming.serializationWindow();
        if (AbyssClientProjection.isAbyssLevel(chunk.getLevel())
                && AbyssClientCompatibility.shouldProjectVanillaClient()) {
            if (LOGGED_FIRST_ABYSS_PACKET.compareAndSet(false, true)) {
                LOGGER.info("Abyss vanilla packet projection active: Y {}..{} ({} sections)",
                        AbyssClientProjection.CLIENT_MIN_Y,
                        AbyssClientProjection.CLIENT_MAX_Y_EXCLUSIVE - 1,
                        AbyssClientProjection.CLIENT_SECTION_COUNT);
            }
            writeProjectedAbyssSections(output, chunk);
            if (output.writerIndex() != output.capacity()) {
                throw new IllegalStateException("Abyss projected chunk packet size mismatch: "
                        + output.capacity() + " bytes allocated, " + output.writerIndex() + " bytes written");
            }
            return;
        }
        boolean compact = window != null && VerticalChunkStreaming.isEnabled(chunk.getLevel());
        if (compact && LOGGED_FIRST_WINDOW.compareAndSet(false, true)) {
            LOGGER.info("Vertikales Section-Fenster aktiv: Y {}..{} von {}..{} ({} 16x16x16-Sections/Column)",
                    window.minY(), window.maxY(), chunk.getMinY(), chunk.getMinY() + chunk.getHeight(),
                    chunk.getSections().length);
        }
        LevelChunkSection[] sections = chunk.getSections();
        int firstSectionY = chunk.getMinY() >> 4;
        if (compact) {
            output.writeInt(COMPACT_PACKET_MAGIC);
            output.writeInt(window.minY());
            output.writeInt(window.maxY());
        }
        for (int index = 0; index < sections.length; index++) {
            if (compact && !window.containsSection(firstSectionY + index)) continue;
            sections[index].write(output);
        }

        if (output.writerIndex() != output.capacity()) {
            throw new IllegalStateException("Vertical chunk packet buffer size mismatch: "
                    + output.capacity() + " bytes allocated, " + output.writerIndex() + " bytes written");
        }
    }

    private static int projectedAbyssSize(LevelChunk chunk) {
        LevelChunkSection[] sections = chunk.getSections();
        int firstSectionY = chunk.getMinY() >> 4;
        int floorY = vanillaFloorY(chunk);
        int size = 0;
        for (int sectionY = AbyssClientProjection.FIRST_CLIENT_SECTION;
             sectionY < AbyssClientProjection.FIRST_CLIENT_SECTION
                     + AbyssClientProjection.CLIENT_SECTION_COUNT;
             sectionY++) {
            int index = AbyssClientProjection.sectionIndex(firstSectionY, sectionY);
            if (index < 0 || index >= sections.length) {
                throw new IllegalStateException("Abyss server dimension does not cover the vanilla client range");
            }
            size += sectionForVanilla(sections[index], sectionY, floorY).getSerializedSize();
        }
        return size;
    }

    private static void writeProjectedAbyssSections(FriendlyByteBuf output, LevelChunk chunk) {
        LevelChunkSection[] sections = chunk.getSections();
        int firstSectionY = chunk.getMinY() >> 4;
        int floorY = vanillaFloorY(chunk);
        for (int sectionY = AbyssClientProjection.FIRST_CLIENT_SECTION;
             sectionY < AbyssClientProjection.FIRST_CLIENT_SECTION
                     + AbyssClientProjection.CLIENT_SECTION_COUNT;
             sectionY++) {
            int index = AbyssClientProjection.sectionIndex(firstSectionY, sectionY);
            if (index < 0 || index >= sections.length) {
                throw new IllegalStateException("Abyss server dimension does not cover the vanilla client range");
            }
            sectionForVanilla(sections[index], sectionY, floorY).write(output);
        }
    }

    private static int vanillaFloorY(LevelChunk chunk) {
        ServerLevel level = (ServerLevel) chunk.getLevel();
        return AbyssClientProjection.vanillaFloorY(level);
    }

    /** Adds a client-only floor and clears any server terrain below a shallow world's configured bottom. */
    private static LevelChunkSection sectionForVanilla(LevelChunkSection source, int sectionY, int floorY) {
        int sectionMinY = sectionY << 4;
        if (sectionMinY > floorY) return source;
        if (sectionMinY + 15 < floorY && source.hasOnlyAir()) return source;

        LevelChunkSection projected = source.copy();
        var bedrock = Blocks.BEDROCK.defaultBlockState();
        var air = Blocks.AIR.defaultBlockState();
        int floorLocalY = floorY - sectionMinY;
        for (int y = 0; y <= Math.min(15, floorLocalY); y++) {
            var state = sectionMinY + y == floorY ? bedrock : air;
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    projected.setBlockState(x, y, z, state);
                }
            }
        }
        projected.recalcBlockCounts();
        return projected;
    }

}
