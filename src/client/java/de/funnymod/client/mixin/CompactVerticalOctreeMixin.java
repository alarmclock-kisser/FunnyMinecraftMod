package de.funnymod.client.mixin;

import de.funnymod.abyss.AbyssChunkGenerator;
import de.funnymod.chunk.VerticalChunkStreaming;
import de.funnymod.abyss.AbyssRenderDistanceProfile;
import net.minecraft.core.SectionPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Vanilla builds the render Octree from the dimension's minimum Y, which only
 * spans 2048 blocks. In the sliding Abyss window every section lives far above
 * that root box, so frustum traversal finds nothing and nothing ever compiles.
 * Rebase the tree on the streamed window's minimum section instead.
 */
@Mixin(targets = "net.minecraft.client.renderer.SectionOcclusionGraph$GraphStorage")
abstract class CompactVerticalOctreeMixin {

    @ModifyArg(
            method = "<init>",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/Octree;<init>(Lnet/minecraft/core/SectionPos;III)V"),
            index = 1)
    private int funnymod$extendAbyssHorizontalOctree(
            SectionPos cameraSection, int viewDistance, int sectionGridSizeY, int dimensionMinY) {
        if (dimensionMinY != AbyssChunkGenerator.WORLD_MIN_Y) return viewDistance;
        return AbyssRenderDistanceProfile.clientDistance(viewDistance, true);
    }

    @ModifyArg(
            method = "<init>",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/Octree;<init>(Lnet/minecraft/core/SectionPos;III)V"),
            index = 3)
    private int funnymod$octreeBaseOnStreamedWindow(
            SectionPos cameraSection, int viewDistance, int sectionGridSizeY, int dimensionMinY) {
        // Only the very tall Abyss dimension (minY -20000) has a sliding grid
        // that can leave the vanilla 2048-block octree root behind.
        if (dimensionMinY != AbyssChunkGenerator.WORLD_MIN_Y) return dimensionMinY;

        int cameraSectionY = cameraSection.y();
        int windowHeight = VerticalChunkStreaming.WINDOW_BELOW_BLOCKS
                + VerticalChunkStreaming.WINDOW_ABOVE_BLOCKS;
        int streamedSections = windowHeight / 16 + 1;
        int dimensionMaxYExclusive = dimensionMinY + AbyssChunkGenerator.WORLD_HEIGHT;

        // Mirror VerticalChunkStreaming.windowAt() including its edge clamps.
        int cameraY = cameraSectionY * 16 + 8;
        int minY = Math.floorDiv(cameraY - VerticalChunkStreaming.WINDOW_BELOW_BLOCKS
                        + VerticalChunkStreaming.WINDOW_STEP_BLOCKS / 2,
                VerticalChunkStreaming.WINDOW_STEP_BLOCKS)
                * VerticalChunkStreaming.WINDOW_STEP_BLOCKS;
        int maxY = minY + windowHeight;
        if (minY < dimensionMinY) {
            minY = dimensionMinY;
            maxY = Math.min(dimensionMaxYExclusive, minY + windowHeight);
        } else if (maxY > dimensionMaxYExclusive) {
            maxY = dimensionMaxYExclusive;
            minY = Math.max(dimensionMinY, maxY - windowHeight);
        }

        int windowMinSection = Math.floorDiv(minY, 16);
        int gridMinSection = Math.max(cameraSectionY - streamedSections + 1,
                Math.min(cameraSectionY, windowMinSection));
        return gridMinSection << 4;
    }
}
