package net.createhotsprings.worldgen;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

import net.createhotsprings.bath.CloudyMineral;
import net.createhotsprings.bath.MineralMix;
import net.createhotsprings.bath.SpringVentBlock;
import net.createhotsprings.block.YunohanaClusterBlock;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.spring.SpringClassification;
import net.createhotsprings.spring.SpringData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The yunohana a spring leaves round its pool: some of the ground just outside the rim becomes yunohana blocks, and clusters of yunohana
 * stand on them. The spring types of the water decide the kinds ({@link MineralMix}); where there are several, each kind lies in patches of
 * its own, as many as its share. They stay outside the pool and its rim, and they stay inside the chunk. They are drawn from the generator's own random source and read nothing
 * saved, so a world generates the same way every time.
 */
public final class YunohanaDeposits {
    /** How far from the spring vent, in blocks, the deposits reach. */
    public static final int RADIUS = 6;
    private static final int BASIN_LIMIT = 90;

    private YunohanaDeposits() { }

    /** Whether the spring's water is a sulfur spring by its analysis. */
    public static boolean sulfurSpring(SpringData spring) {
        return SpringClassification.of(spring).totalSulfur() >= SpringClassification.SULFUR_MILLIGRAMS;
    }

    /** Scatters deposits round every spring vent of the chunk. Returns how many yunohana blocks were placed. */
    public static int scatter(LevelAccessor level, ChunkPos chunk, RandomSource random, MineralMix mix) {
        if (mix.isEmpty()) {
            return 0;
        }
        int placed = 0;
        for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++) {
            for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++) {
                int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                for (int y = top; y >= top - 6; y--) {
                    var pos = new BlockPos(x, y, z);
                    var state = level.getBlockState(pos);
                    if (state.getBlock() instanceof SpringVentBlock vent) {
                        placed += around(level, chunk, pos, vent.mouth(state), random, mix);
                    }
                }
            }
        }
        return placed;
    }

    /** Deposits round one vent, outside the pool basin (the water cells, found by flooding from the vent's front) and the rim round it. */
    public static int around(LevelAccessor level, ChunkPos chunk, BlockPos vent, Direction front, RandomSource random, MineralMix mix) {
        Set<BlockPos> basin = new HashSet<>();
        var queue = new ArrayDeque<BlockPos>();
        var start = vent.relative(front);
        basin.add(vent);
        basin.add(start);
        queue.add(start);
        while (!queue.isEmpty() && basin.size() < BASIN_LIMIT) {
            var at = queue.poll();
            for (var side : Direction.Plane.HORIZONTAL) {
                var next = at.relative(side);
                if (basin.contains(next) || !inChunk(chunk, next)) {
                    continue;
                }
                var state = level.getBlockState(next);
                if (state.isAir() || !state.getFluidState().isEmpty() || state.canBeReplaced()) {
                    basin.add(next);
                    queue.add(next);
                }
            }
        }
        Set<Long> keep = new HashSet<>();
        for (var cell : basin) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    keep.add(BlockPos.asLong(cell.getX() + dx, 0, cell.getZ() + dz));
                }
            }
        }
        int placed = 0;
        for (int dx = -RADIUS; dx <= RADIUS; dx++) {
            for (int dz = -RADIUS; dz <= RADIUS; dz++) {
                int x = vent.getX() + dx;
                int z = vent.getZ() + dz;
                var column = new BlockPos(x, 0, z);
                if (!inChunk(chunk, column) || keep.contains(BlockPos.asLong(x, 0, z))) {
                    continue;
                }
                int distance = Math.max(Math.abs(dx), Math.abs(dz));
                if (random.nextFloat() >= (distance <= 2 ? .5f : distance <= 4 ? .35f : .15f)) {
                    continue;
                }
                var ground = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, z);
                if (Math.abs(ground.getY() - vent.getY()) > 3 || !SpringPool.ground(level.getBlockState(ground))
                    || !level.getBlockState(ground.above()).isAir()) {
                    continue;
                }
                var mineral = kind(mix, ground);
                level.setBlock(ground, HSBlocks.YUNOHANA_BLOCKS.get(mineral).get().defaultBlockState(), Block.UPDATE_CLIENTS);
                placed++;
                if (random.nextFloat() < .7f) {
                    cluster(level, ground.above(), Direction.UP, random, mineral);
                }
                for (var side : Direction.Plane.HORIZONTAL) {
                    var beside = ground.relative(side);
                    if (random.nextFloat() < .2f && inChunk(chunk, beside) && !keep.contains(BlockPos.asLong(beside.getX(), 0, beside.getZ()))) {
                        cluster(level, beside, side, random, mineral);
                    }
                }
            }
        }
        return placed;
    }

    /** Blocks across the patches one kind lies in. */
    private static final int PATCH = 3;

    /**
     * The kind that lies at a place, from the place alone. The ground is divided among points strewn over it, one to a square, and all of what
     * is nearest to one point is of one kind.
     */
    public static CloudyMineral kind(MineralMix mix, BlockPos pos) {
        if (mix.strengths().size() == 1) {
            return mix.strengths().keySet().iterator().next();
        }
        int squareX = Math.floorDiv(pos.getX(), PATCH);
        int squareZ = Math.floorDiv(pos.getZ(), PATCH);
        double nearest = Double.MAX_VALUE;
        double roll = 0;
        for (int x = squareX - 1; x <= squareX + 1; x++) {
            for (int z = squareZ - 1; z <= squareZ + 1; z++) {
                long mixed = BlockPos.asLong(x, 29, z) * 0x9E3779B97F4A7C15L;
                mixed = (mixed ^ mixed >>> 29) * 0xBF58476D1CE4E5B9L;
                mixed ^= mixed >>> 32;
                double dx = (x + (mixed & 1023) / 1024.0) * PATCH - pos.getX();
                double dz = (z + (mixed >>> 10 & 1023) / 1024.0) * PATCH - pos.getZ();
                if (dx * dx + dz * dz < nearest) {
                    nearest = dx * dx + dz * dz;
                    roll = (mixed >>> 20 & 1023) / 1024.0;
                }
            }
        }
        return mix.pick(roll);
    }

    /** One yunohana block in place of {@code ground}, and perhaps a cluster standing on it. There must be a kind in {@code mix}. */
    public static void deposit(LevelAccessor level, BlockPos ground, RandomSource random, MineralMix mix) {
        deposit(level, ground, random, kind(mix, ground));
    }

    public static void deposit(LevelAccessor level, BlockPos ground, RandomSource random, CloudyMineral mineral) {
        level.setBlock(ground, HSBlocks.YUNOHANA_BLOCKS.get(mineral).get().defaultBlockState(), Block.UPDATE_CLIENTS);
        if (random.nextFloat() < .6f) {
            cluster(level, ground.above(), Direction.UP, random, mineral);
        }
    }

    static void cluster(LevelAccessor level, BlockPos pos, Direction face, RandomSource random, CloudyMineral mineral) {
        if (!level.getBlockState(pos).isAir()) {
            return;
        }
        int roll = random.nextInt(8);
        int age = roll < 1 ? 0 : roll < 3 ? 1 : roll < 6 ? 2 : 3;
        level.setBlock(pos, HSBlocks.YUNOHANA_CLUSTERS.get(mineral).get().defaultBlockState().setValue(YunohanaClusterBlock.AGE, age)
            .setValue(YunohanaClusterBlock.FACING, face), Block.UPDATE_CLIENTS);
    }

    private static boolean inChunk(ChunkPos chunk, BlockPos pos) {
        return pos.getX() >= chunk.getMinBlockX() && pos.getX() <= chunk.getMaxBlockX()
            && pos.getZ() >= chunk.getMinBlockZ() && pos.getZ() <= chunk.getMaxBlockZ();
    }
}
