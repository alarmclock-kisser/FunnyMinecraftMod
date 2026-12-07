package de.funnymod.miner;

import de.funnymod.FunnyMod;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.material.Fluids;

/** An already-queued lava tick must not skip the refill interval at a worker's generator. */
public final class WorkerLavaRefill {
    private static final AttachmentType<Long2LongOpenHashMap> OPENINGS = AttachmentRegistry.create(FunnyMod.id("worker_lava_refill"));

    public static void initialize() {
        ServerTickEvents.END_LEVEL_TICK.register(world -> {
            var openings=world.getAttached(OPENINGS);
            if(openings==null)return;
            long now=world.getGameTime();
            openings.values().removeIf((long deadline)->deadline<=now);
            if(openings.isEmpty())world.removeAttached(OPENINGS);
        });
    }

    static void opened(ServerLevel world, BlockPos pos) {
        boolean lava=false,water=false;
        for(var direction:Direction.values()) {
            var at=pos.relative(direction);
            if(!world.hasChunkAt(at))continue;
            var fluid=world.getFluidState(at);
            lava|=fluid.is(FluidTags.LAVA);water|=fluid.is(FluidTags.WATER);
        }
        if(lava && water)world.getAttachedOrCreate(OPENINGS,Long2LongOpenHashMap::new)
                .put(pos.asLong(),world.getGameTime()+Fluids.LAVA.getTickDelay(world));
    }

    public static boolean deferEarlySpread(ServerLevel world,BlockPos dest,Direction flow) {
        var openings=world.getAttached(OPENINGS);
        if(openings==null)return false;
        long delay=openings.getOrDefault(dest.asLong(),world.getGameTime())-world.getGameTime();
        if(delay<=0)return false;
        var from=dest.relative(flow.getOpposite());var source=world.getFluidState(from);
        if(!source.is(FluidTags.LAVA))return false;
        // Retry the real fluid, not a delayed setBlock: walls and removed sources still matter.
        world.scheduleTick(from,source.getType(),(int)delay);
        return true;
    }
    private WorkerLavaRefill() {}
}
