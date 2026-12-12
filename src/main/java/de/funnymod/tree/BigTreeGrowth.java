package de.funnymod.tree;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Player-grown trees only: never replace anything except the selected saplings. */
public final class BigTreeGrowth {
    private BigTreeGrowth() {}

    private record Species(Block log, Block leaves, int min, int max, boolean flowering) {}

    /** Returns null when there is no supported 3x3 square, otherwise the growth result. */
    public static Boolean tryGrowThree(ServerLevel world, BlockPos pos, BlockState state, RandomSource random) {
        Species species = species(state.getBlock());
        if (species == null || state.getBlock() instanceof GoldenSaplingBlock) return null;
        BlockPos root = findSquare(world, pos, state.getBlock(), 3);
        return root == null ? null : grow(world, root, state.getBlock(), 3, species, random);
    }

    public static boolean growGolden(ServerLevel world, BlockPos pos, BlockState state,
                                     RandomSource random, boolean birch) {
        BlockPos root = findSquare(world, pos, state.getBlock(), 3);
        int width = 3;
        if (root == null) { root = findSquare(world, pos, state.getBlock(), 2); width = 2; }
        if (root == null) { root = pos; width = 1; }
        int min = width == 1 ? 32 : width == 2 ? 48 : 82;
        int max = width == 1 ? 64 : width == 2 ? 96 : 144;
        Species species = new Species(birch ? Blocks.BIRCH_LOG : Blocks.OAK_LOG,
                birch ? Blocks.BIRCH_LEAVES : Blocks.OAK_LEAVES, min, max, false);
        return grow(world, root, state.getBlock(), width, species, random);
    }

    private static Species species(Block sapling) {
        // Scale the existing 2x2 trunk ranges to 175%, rounded to whole blocks.
        if (sapling == Blocks.OAK_SAPLING) return threeByThree(Blocks.OAK_LOG, Blocks.OAK_LEAVES, 12, 19, false);
        if (sapling == Blocks.BIRCH_SAPLING) return threeByThree(Blocks.BIRCH_LOG, Blocks.BIRCH_LEAVES, 12, 19, false);
        if (sapling == Blocks.ACACIA_SAPLING) return threeByThree(Blocks.ACACIA_LOG, Blocks.ACACIA_LEAVES, 12, 19, false);
        if (sapling == Blocks.CHERRY_SAPLING) return threeByThree(Blocks.CHERRY_LOG, Blocks.CHERRY_LEAVES, 12, 19, false);
        if (sapling == Blocks.MANGROVE_PROPAGULE) return threeByThree(Blocks.MANGROVE_LOG, Blocks.MANGROVE_LEAVES, 12, 19, false);
        if (sapling == Blocks.SPRUCE_SAPLING) return threeByThree(Blocks.SPRUCE_LOG, Blocks.SPRUCE_LEAVES, 13, 29, false);
        if (sapling == Blocks.JUNGLE_SAPLING) return threeByThree(Blocks.JUNGLE_LOG, Blocks.JUNGLE_LEAVES, 10, 31, false);
        if (sapling == Blocks.DARK_OAK_SAPLING) return threeByThree(Blocks.DARK_OAK_LOG, Blocks.DARK_OAK_LEAVES, 6, 9, false);
        if (sapling == Blocks.PALE_OAK_SAPLING) return threeByThree(Blocks.PALE_OAK_LOG, Blocks.PALE_OAK_LEAVES, 6, 9, false);
        if (sapling == Blocks.AZALEA || sapling == Blocks.FLOWERING_AZALEA)
            return threeByThree(Blocks.OAK_LOG, Blocks.AZALEA_LEAVES, 12, 19, sapling == Blocks.FLOWERING_AZALEA);
        return null;
    }

    private static Species threeByThree(Block log, Block leaves, int min2x2, int max2x2, boolean flowering) {
        return new Species(log, leaves, (int) Math.round(min2x2 * 1.75),
                (int) Math.round(max2x2 * 1.75), flowering);
    }

    private static BlockPos findSquare(ServerLevel world, BlockPos pos, Block sapling, int width) {
        for (int dx = 0; dx < width; dx++) for (int dz = 0; dz < width; dz++) {
            BlockPos root = pos.offset(-dx, 0, -dz);
            boolean matches = true;
            for (int x = 0; x < width && matches; x++) for (int z = 0; z < width; z++) {
                BlockPos p = root.offset(x, 0, z);
                if (!world.hasChunkAt(p) || !world.getBlockState(p).is(sapling)) { matches = false; break; }
            }
            if (matches) return root;
        }
        return null;
    }

    private static boolean grow(ServerLevel world, BlockPos root, Block sapling, int width,
                                Species species, RandomSource random) {
        int wanted = species.min() + random.nextInt(species.max() - species.min() + 1);
        int height = 0;
        // Check the whole trunk before changing a single block. A low ceiling
        // shortens the tree; no blocks, fluids or block entities are destroyed.
        for (int y = 0; y < wanted; y++) {
            boolean clear = true;
            for (int x = 0; x < width && clear; x++) for (int z = 0; z < width; z++) {
                BlockPos p = root.offset(x, y, z);
                if (p.getY() > world.getMaxY() || !world.hasChunkAt(p)
                        || !world.getWorldBorder().isWithinBounds(p)
                        || !(y == 0 ? world.getBlockState(p).is(sapling) : world.isEmptyBlock(p))) {
                    clear = false; break;
                }
            }
            if (!clear) break;
            height++;
        }
        if (height < 4) return false;

        BlockState log = species.log().defaultBlockState();
        for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) for (int z = 0; z < width; z++)
            world.setBlock(root.offset(x, y, z), log, 3);

        // Branches support the wider crown. Any obstructed branch or leaf is
        // simply omitted rather than replacing an existing block.
        int radius = Math.min(8, 2 + width + height / 40);
        int center = (width - 1) / 2;
        int branchY = root.getY() + Math.max(2, height - 4);
        for (Direction side : Direction.Plane.HORIZONTAL) {
            int sx = side == Direction.EAST ? width - 1 : side == Direction.WEST ? 0 : center;
            int sz = side == Direction.SOUTH ? width - 1 : side == Direction.NORTH ? 0 : center;
            BlockState branch = log.hasProperty(RotatedPillarBlock.AXIS)
                    ? log.setValue(RotatedPillarBlock.AXIS, side.getAxis()) : log;
            for (int distance = 1; distance <= radius - 1; distance++) {
                BlockPos p = new BlockPos(root.getX() + sx + side.getStepX() * distance,
                        branchY, root.getZ() + sz + side.getStepZ() * distance);
                if (!safeAir(world, p)) break;
                world.setBlock(p, branch, 3);
            }
        }
        double centerX = root.getX() + (width - 1) / 2.0;
        double centerZ = root.getZ() + (width - 1) / 2.0;
        int top = root.getY() + height - 1;
        // A 3x3 trunk needs a leaf cap above its logs, not just leaves around them.
        for (int dy = -4; dy <= (width == 3 ? 1 : 0); dy++) {
            if (top + dy < root.getY()) continue;
            double r = radius - (dy == 1 ? 2.5 : dy == 0 ? 1.5 : dy == -4 ? 1.0 : 0.0);
            for (int x = root.getX() - radius; x <= root.getX() + width - 1 + radius; x++)
                for (int z = root.getZ() - radius; z <= root.getZ() + width - 1 + radius; z++) {
                    double dx = x - centerX, dz = z - centerZ;
                    if (dx * dx + dz * dz > (r + width / 2.0) * (r + width / 2.0)) continue;
                    BlockPos p = new BlockPos(x, top + dy, z);
                    if (!safeAir(world, p)) continue;
                    Block leaves = species.flowering() && random.nextInt(4) == 0
                            ? Blocks.FLOWERING_AZALEA_LEAVES : species.leaves();
                    world.setBlock(p, persistentLeaves(leaves), 3);
                }
        }
        if (sapling instanceof GoldenSaplingBlock) addGoldenBranches(world, root, width, height, species, random);
        return true;
    }

    /** Small, irregular leaf clusters supported by real branches below the crown. */
    private static void addGoldenBranches(ServerLevel world, BlockPos root, int width, int height,
                                          Species species, RandomSource random) {
        Direction[] sides = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
        for (int y = 7 + random.nextInt(6); y < height - 8; y += 10 + random.nextInt(9)) {
            int first = random.nextInt(sides.length);
            addGoldenBranch(world, root, width, y, species, sides[first], random);
            if (random.nextInt(3) == 0) {
                int second = (first + 1 + random.nextInt(3)) % sides.length;
                addGoldenBranch(world, root, width, y, species, sides[second], random);
            }
        }
    }

    private static void addGoldenBranch(ServerLevel world, BlockPos root, int width, int y,
                                        Species species, Direction side, RandomSource random) {
        int along = random.nextInt(width);
        int x = side == Direction.EAST ? width - 1 : side == Direction.WEST ? 0 : along;
        int z = side == Direction.SOUTH ? width - 1 : side == Direction.NORTH ? 0 : along;
        BlockState log = species.log().defaultBlockState();
        BlockState branch = log.hasProperty(RotatedPillarBlock.AXIS)
                ? log.setValue(RotatedPillarBlock.AXIS, side.getAxis()) : log;
        BlockPos tip = null;
        int length = 2 + random.nextInt(2);
        for (int step = 1; step <= length; step++) {
            BlockPos pos = root.offset(x + side.getStepX() * step, y, z + side.getStepZ() * step);
            if (!safeAir(world, pos)) break;
            world.setBlock(pos, branch, 3);
            tip = pos;
        }
        if (tip == null) return;
        for (int dy = -1; dy <= 1; dy++) for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            if (Math.abs(dx) + Math.abs(dy) + Math.abs(dz) > 3 || dx * dx + dz * dz > 4) continue;
            BlockPos pos = tip.offset(dx, dy, dz);
            if (safeAir(world, pos)) world.setBlock(pos, persistentLeaves(species.leaves()), 3);
        }
    }

    private static BlockState persistentLeaves(Block leaves) {
        BlockState state = leaves.defaultBlockState();
        return state.hasProperty(LeavesBlock.PERSISTENT)
                ? state.setValue(LeavesBlock.PERSISTENT, true)
                : state;
    }

    private static boolean safeAir(ServerLevel world, BlockPos pos) {
        return pos.getY() >= world.getMinY() && pos.getY() <= world.getMaxY()
                && world.hasChunkAt(pos) && world.getWorldBorder().isWithinBounds(pos) && world.isEmptyBlock(pos);
    }
}
