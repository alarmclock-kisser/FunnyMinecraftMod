package de.funnymod.survival;

import com.mojang.math.Transformation;
import de.funnymod.mixin.DisplayBlockAccessor;
import de.funnymod.mixin.DisplayTransformAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import org.joml.Vector3f;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Vanilla display only: the composter remains usable and no flowing fluid is placed. */
final class RainSurface {
    static void update(ServerLevel level, BlockPos pos, int amount) {
        var id = UUID.nameUUIDFromBytes(("funnymod:rain_surface/" + pos.asLong()).getBytes(StandardCharsets.UTF_8));
        var existing = level.getEntity(id);
        if (amount == 0) {
            if (existing instanceof Display.BlockDisplay) existing.discard();
            return;
        }
        double x = pos.getX()+0.126, y = pos.getY()+0.14+(amount-1)*0.32, z = pos.getZ()+0.126;
        if (existing != null) {
            if (existing instanceof Display.BlockDisplay && existing.getY()!=y) existing.setPos(x,y,z);
            return;
        }
        var surface = new Display.BlockDisplay(EntityType.BLOCK_DISPLAY,level);
        surface.setUUID(id);
        surface.setPos(x,y,z);
        ((DisplayBlockAccessor)surface).funnymod$block(Blocks.LIGHT_BLUE_STAINED_GLASS.defaultBlockState());
        ((DisplayTransformAccessor)surface).funnymod$transform(new Transformation(null,null,new Vector3f(0.748f,0.022f,0.748f),null));
        level.addFreshEntity(surface);
    }
}
