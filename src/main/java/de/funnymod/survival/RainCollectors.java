package de.funnymod.survival;

import com.mojang.serialization.Codec;
import de.funnymod.FunnyMod;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import java.util.HashMap;
import java.util.Map;

public final class RainCollectors {
    private static final AttachmentType<Map<String,Integer>> WATER = AttachmentRegistry.createPersistent(
            FunnyMod.id("composter_rain"), Codec.unboundedMap(Codec.STRING, Codec.intRange(1, RainBarrel.FULL)));
    private RainCollectors() {}
    public static void initialize() { /* register the attachment before chunks load */ }

    public static boolean emptyComposter(BlockState state) {
        return state.is(Blocks.COMPOSTER) && state.getValue(ComposterBlock.LEVEL) == 0;
    }

    public static int composterWater(LevelChunk chunk, BlockPos pos) {
        return chunk.getAttachedOrElse(WATER, Map.of()).getOrDefault(Long.toString(pos.asLong()), 0);
    }

    public static void setComposterWater(LevelChunk chunk, BlockPos pos, int value) {
        if (composterWater(chunk,pos) == value) return;
        var values = new HashMap<>(chunk.getAttachedOrElse(WATER, Map.of()));
        var key = Long.toString(pos.asLong());
        if (value == 0) values.remove(key); else values.put(key, value);
        if (values.isEmpty()) chunk.removeAttached(WATER); else chunk.setAttached(WATER, Map.copyOf(values));
        chunk.markUnsaved();
        if (chunk.getLevel() instanceof ServerLevel level) RainSurface.update(level,pos,value);
    }

    // Sample all columns within 64 ticking game ticks. After the first shallow layer,
    // two slower passes (1152 ticks each) keep a full bucket below two minutes.
    public static void tick(ServerLevel level, LevelChunk chunk) {
        if (!level.isRaining()) return;
        long clock = level.getGameTime() + chunk.getPos().x()*31L + chunk.getPos().z()*53L;
        int slot = (int)clock & 63;
        boolean advance = Math.floorMod(clock, 1152) < 64;
        for (int col = slot; col < 256; col += 64) sample(level,chunk,col & 15,col >> 4,advance);
    }

    private static void sample(ServerLevel level, LevelChunk chunk, int x, int z, boolean advance) {
        int y = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
        var pos = new BlockPos(chunk.getPos().getMinBlockX()+x, y, chunk.getPos().getMinBlockZ()+z);
        var state = chunk.getBlockState(pos);
        if ((!RainBarrel.upright(state) && !emptyComposter(state)) || !level.isRainingAt(pos.above())) return;
        if (emptyComposter(state)) {
            int amount = composterWater(chunk,pos);
            if (amount == 0 || (advance && amount < RainBarrel.FULL)) setComposterWater(chunk, pos, amount+1);
            else RainSurface.update(level,pos,amount); // includes water saved by the previous version
        } else if (chunk.getBlockEntity(pos) instanceof BarrelBlockEntity barrel && barrel.getLootTable()==null && barrel.isEmpty()) {
            var tank = (RainBarrel)barrel;
            int amount = tank.funnymod$water();
            if (amount == 0 || (advance && amount < RainBarrel.FULL)) tank.funnymod$water(amount+1);
        }
    }
}
