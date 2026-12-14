package de.funnymod.mixin;

import de.funnymod.abyss.AbyssClientProjection;
import de.funnymod.chunk.VerticalChunkStreaming;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;

import java.util.concurrent.atomic.AtomicBoolean;

/** Sends only the active Abyss section window while preserving an explicit client-side range header. */
@Mixin(ClientboundLevelChunkPacketData.class)
abstract class VerticalChunkPacketMixin {
    private static final int COMPACT_PACKET_MAGIC = 0x46564D31; // FVM1
    private static final Logger LOGGER = LoggerFactory.getLogger("VerticalChunkStreaming");
    private static final AtomicBoolean LOGGED_FIRST_WINDOW = new AtomicBoolean();
    /** @author FunnyMod @reason Keep the encoded packet size consistent with the streamed section window. */
    @Overwrite
    private static int calculateChunkSize(LevelChunk chunk) {
        VerticalChunkStreaming.Window window = VerticalChunkStreaming.serializationWindow();
        boolean vanillaAbyss = AbyssClientProjection.isAbyssLevel(chunk.getLevel());
        if (vanillaAbyss) {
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
        boolean vanillaAbyss = AbyssClientProjection.isAbyssLevel(chunk.getLevel());
        if (vanillaAbyss) {
            writeProjectedAbyssSections(output, chunk);
            return;
        }
        if (window != null && LOGGED_FIRST_WINDOW.compareAndSet(false, true)) {
            LOGGER.info("Vertikales Section-Fenster aktiv: Y {}..{} von {}..{} ({} 16x16x16-Sections/Column)",
                    window.minY(), window.maxY(), chunk.getMinY(), chunk.getMinY() + chunk.getHeight(),
                    chunk.getSections().length);
        }
        LevelChunkSection[] sections = chunk.getSections();
        int firstSectionY = chunk.getMinY() >> 4;
        boolean compact = window != null && VerticalChunkStreaming.isEnabled(chunk.getLevel());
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
        int size = 0;
        for (int sectionY = AbyssClientProjection.FIRST_CLIENT_SECTION;
             sectionY < AbyssClientProjection.FIRST_CLIENT_SECTION
                     + AbyssClientProjection.CLIENT_SECTION_COUNT;
             sectionY++) {
            int index = AbyssClientProjection.sectionIndex(firstSectionY, sectionY);
            if (index < 0 || index >= sections.length) {
                throw new IllegalStateException("Abyss server dimension does not cover the vanilla client range");
            }
            size += sections[index].getSerializedSize();
        }
        return size;
    }

    private static void writeProjectedAbyssSections(FriendlyByteBuf output, LevelChunk chunk) {
        LevelChunkSection[] sections = chunk.getSections();
        int firstSectionY = chunk.getMinY() >> 4;
        for (int sectionY = AbyssClientProjection.FIRST_CLIENT_SECTION;
             sectionY < AbyssClientProjection.FIRST_CLIENT_SECTION
                     + AbyssClientProjection.CLIENT_SECTION_COUNT;
             sectionY++) {
            int index = AbyssClientProjection.sectionIndex(firstSectionY, sectionY);
            if (index < 0 || index >= sections.length) {
                throw new IllegalStateException("Abyss server dimension does not cover the vanilla client range");
            }
            sections[index].write(output);
        }
    }
}
