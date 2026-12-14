package de.funnymod.client.mixin;

import de.funnymod.abyss.AbyssClientProjection;
import de.funnymod.chunk.VerticalChunkStreaming;
import de.funnymod.chunk.VerticalSectionRing;
import de.funnymod.abyss.AbyssRenderDistanceProfile;
import de.funnymod.client.ClientVerticalSectionPool;
import de.funnymod.logging.FunnyModLogger;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Allocates render sections only for the streamed vertical window, not all 20 km. */
@Mixin(ViewArea.class)
abstract class CompactVerticalViewAreaMixin {
    @Unique private static final Logger FUNNYMOD_LOGGER=LoggerFactory.getLogger("FunnyModVerticalRenderer");
    @Unique private static boolean funnymod$loggedRenderGrid;
    @Unique private boolean funnymod$loggedCameraMapping;
    @Shadow @Final protected LevelRenderer levelRenderer;
    @Shadow @Final protected Level level;
    @Shadow protected int sectionGridSizeY;
    @Shadow protected int sectionGridSizeX;
    @Shadow protected int sectionGridSizeZ;
    @Shadow private int viewDistance;
    @Shadow private SectionPos cameraSectionPos;
    @Shadow public SectionRenderDispatcher.RenderSection[] sections;

    @Unique private int funnymod$minSectionY;
    @Unique private int funnymod$sectionOffsetY;

    @Unique
    private boolean funnymod$isAbyss(){return AbyssClientProjection.isAbyssLevel(level);}

    /** @author FunnyMod @reason Extend Abyss rendering while keeping its vertical render grid sparse. */
    @Overwrite
    protected void setViewDistance(int distance) {
        boolean abyss=funnymod$isAbyss();
        int effectiveDistance=abyss?AbyssRenderDistanceProfile.clientDistance(distance,true):distance;
        funnymod$sectionOffsetY=0;
        int horizontalSize=effectiveDistance*2+1;
        sectionGridSizeX=horizontalSize;
        sectionGridSizeZ=horizontalSize;
        viewDistance=effectiveDistance;
        if(!abyss){
            sectionGridSizeY=level.getSectionsCount();
            funnymod$minSectionY=level.getMinSectionY();
        }else{
            sectionGridSizeY=streamedSectionCount(level);
            // Reserve a render section for the camera itself. In Abyss the
            // player's eyes can be above the dimension's last block section.
            double initialY=level.getMaxY()+1.0;
            var player=net.minecraft.client.Minecraft.getInstance().player;
            if(player!=null && player.level()==level)initialY=player.getY();
            funnymod$minSectionY=desiredMinSectionY(initialY);
        }
    }

    /** @author FunnyMod @reason Avoid millions of empty render-section objects in tall dimensions. */
    @Overwrite
    protected void createSections(SectionRenderDispatcher dispatcher) {
        if(!net.minecraft.client.Minecraft.getInstance().isSameThread()){
            throw new IllegalStateException("Trying to create cloud-chunk sections off-thread");
        }
        funnymod$sectionOffsetY=0;
        int total=sectionGridSizeX*sectionGridSizeY*sectionGridSizeZ;
        sections=new SectionRenderDispatcher.RenderSection[total];
        for(int x=0;x<sectionGridSizeX;x++)for(int y=0;y<sectionGridSizeY;y++)for(int z=0;z<sectionGridSizeZ;z++){
            int worldY=funnymod$minSectionY+y;
            int index=(z*sectionGridSizeY+y)*sectionGridSizeX+x;
            long node=SectionPos.asLong(x,worldY,z);
            sections[index]=dispatcher.new RenderSection(index,node);
        }
        if(funnymod$isAbyss() && !funnymod$loggedRenderGrid){
            funnymod$loggedRenderGrid=true;
            FUNNYMOD_LOGGER.info("Tall-dimension render grid: {}x{}x{} = {} sections, Y {}..{}, horizontal distance {} chunks",
                    sectionGridSizeX,sectionGridSizeY,sectionGridSizeZ,total,
                    funnymod$minSectionY,funnymod$minSectionY+sectionGridSizeY-1,viewDistance);
        }
    }

    /** @author FunnyMod @reason Recycle overlapping render rows as the vertical window slides. */
    @Overwrite
    public void repositionCamera(SectionPos camera) {
        int nextMin=funnymod$isAbyss()
                ?desiredMinSectionY(camera.y()*16.0+8.0)
                :level.getMinSectionY();
        int sectionShift=nextMin-funnymod$minSectionY;
        if(sectionGridSizeY>0 && sectionShift!=0){
            funnymod$sectionOffsetY=VerticalSectionRing.nextOffset(
                    funnymod$sectionOffsetY,sectionShift,sectionGridSizeY);
        }
        funnymod$minSectionY=nextMin;

        for(int x=0;x<sectionGridSizeX;x++){
            int baseX=camera.x()-viewDistance;
            int gridX=baseX+Math.floorMod(x-baseX,sectionGridSizeX);
            for(int z=0;z<sectionGridSizeZ;z++){
                int baseZ=camera.z()-viewDistance;
                int gridZ=baseZ+Math.floorMod(z-baseZ,sectionGridSizeZ);
                for(int physicalY=0;physicalY<sectionGridSizeY;physicalY++){
                    int logicalY=VerticalSectionRing.logicalIndex(
                            physicalY,funnymod$sectionOffsetY,sectionGridSizeY);
                    int worldY=funnymod$minSectionY+logicalY;
                    int index=(z*sectionGridSizeY+physicalY)*sectionGridSizeX+x;
                    var section=sections[index];
                    long node=SectionPos.asLong(gridX,worldY,gridZ);
                    if(section.getSectionNode()!=node)section.setSectionNode(node);
                }
            }
        }
        cameraSectionPos=camera;
        levelRenderer.getSectionOcclusionGraph().invalidate();
        if(funnymod$isAbyss() && !funnymod$loggedCameraMapping){
            funnymod$loggedCameraMapping=true;
            int cameraYIndex=camera.y()-funnymod$minSectionY;
            boolean cameraIncluded=cameraYIndex>=0 && cameraYIndex<sectionGridSizeY;
            long cameraNode=0L;
            if(cameraIncluded){
                int physicalY=VerticalSectionRing.physicalIndex(
                        cameraYIndex,funnymod$sectionOffsetY,sectionGridSizeY);
                int xIndex=Math.floorMod(camera.x(),sectionGridSizeX);
                int zIndex=Math.floorMod(camera.z(),sectionGridSizeZ);
                int index=(zIndex*sectionGridSizeY+physicalY)*sectionGridSizeX+xIndex;
                cameraNode=sections[index].getSectionNode();
            }
            FunnyModLogger.logChunkLoad("ABYSS_RENDER",camera.x(),camera.z(),String.format(
                    "Camera-section=(%d,%d,%d), GridY=%d..%d, yIndex=%d, included=%s, renderNode=(%d,%d,%d), distance=%d",
                    camera.x(),camera.y(),camera.z(),funnymod$minSectionY,
                    funnymod$minSectionY+sectionGridSizeY-1,cameraYIndex,cameraIncluded,
                    cameraIncluded?SectionPos.x(cameraNode):0,
                    cameraIncluded?SectionPos.y(cameraNode):0,
                    cameraIncluded?SectionPos.z(cameraNode):0,viewDistance));
        }
    }

    /** @author FunnyMod @reason Resolve render sections against the moving vertical window. */
    @Overwrite
    private SectionRenderDispatcher.RenderSection getRenderSection(int x,int y,int z) {
        if(!containsSection(x,y,z))return null;
        int yIndex=y-funnymod$minSectionY;
        int physicalY=VerticalSectionRing.physicalIndex(yIndex,funnymod$sectionOffsetY,sectionGridSizeY);
        int xIndex=Math.floorMod(x,sectionGridSizeX);
        int zIndex=Math.floorMod(z,sectionGridSizeZ);
        return sections[(zIndex*sectionGridSizeY+physicalY)*sectionGridSizeX+xIndex];
    }

    /** @author FunnyMod @reason Sections outside the streamed Y window have no render object. */
    @Overwrite
    private boolean containsSection(int x,int y,int z) {
        if(y<funnymod$minSectionY || y>=funnymod$minSectionY+sectionGridSizeY)return false;
        return x>=cameraSectionPos.x()-viewDistance && x<=cameraSectionPos.x()+viewDistance
                && z>=cameraSectionPos.z()-viewDistance && z<=cameraSectionPos.z()+viewDistance;
    }

    @Unique
    private int desiredMinSectionY(double y) {
        VerticalChunkStreaming.Window window=ClientVerticalSectionPool.windowAtCamera(level,y);
        int cameraSection=Math.floorDiv((int)Math.floor(y),16);
        int desired=Math.floorDiv(window.minY(),16);
        // Do not clamp to the dimension's section bounds: at the Abyss
        // surface the camera is legitimately in the air section just above
        // maxY. A grid that omits its camera section makes occlusion traversal
        // start outside the render area and leaves the view blank.
        return Math.max(cameraSection-streamedSectionCount(level)+1,
                Math.min(cameraSection,desired));
    }

    @Unique
    private static int streamedSectionCount(Level level) {
        if(!AbyssClientProjection.isAbyssLevel(level))return level.getSectionsCount();
        return (VerticalChunkStreaming.WINDOW_BELOW_BLOCKS
                +VerticalChunkStreaming.WINDOW_ABOVE_BLOCKS)/16+1;
    }
}
