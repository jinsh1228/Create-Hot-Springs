package net.createhotsprings.river;

import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.worldgen.CaveGrowth;
import net.createhotsprings.worldgen.SpringPool;
import net.createhotsprings.worldgen.YunohanaDeposits;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.SeaPickleBlock;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.shapes.CollisionContext;

/**
 * What tells of the hot ground in a sea cave from afar: the glow of a blue grotto in its water, sea pickles on the bed, and dripping sinter,
 * glow lichen and, by a sulfur spring, crystals on the rock. Like the gravel, it is written inside one chunk only.
 */
final class SeaCaveGrowth {
    static final int HIGHEST_ROOF = 32;
    /** Blocks over the water left free for bathers. */
    private static final int HEADROOM = 3;
    private static final int WALLS = 12;

    private SeaCaveGrowth() { }

    static void grow(WorldGenLevel level, ChunkPos chunk, RiverSprings.Field field, RandomSource random) {
        boolean sulfur = YunohanaDeposits.sulfurSpring(field.spring());
        int sea = field.caveSea();
        for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++) {
            for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++) {
                if (field.heat(x, z) <= 0 || level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) <= sea + HEADROOM) {
                    continue;
                }
                water(level, x, z, sea, random);
                ceiling(level, x, z, sea, random);
                walls(level, x, z, sea, sulfur, random);
            }
        }
    }

    /**
     * Daylight that comes in under the rock and out through the water. Real light cannot take that way here, so unseen light sources stand
     * just under the surface, scattered so that no grid shows in the water.
     */
    private static void water(WorldGenLevel level, int x, int z, int sea, RandomSource random) {
        var under = new BlockPos(x, sea - 2, z);
        if (!level.getBlockState(under.above()).is(Blocks.WATER) || !source(level, under)) {
            return;
        }
        if (random.nextInt(7) == 0) {
            level.setBlock(under, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 15).setValue(LightBlock.WATERLOGGED, true), Block.UPDATE_CLIENTS);
            return;
        }
        if (random.nextInt(7) != 0) {
            return;
        }
        for (var pos = under; pos.getY() > sea - 16 && source(level, pos); pos = pos.below()) {
            var floor = level.getBlockState(pos.below());
            if (floor.is(Blocks.WATER)) {
                continue;
            }
            // Nothing grows where the hot water rises.
            if (!floor.is(HSBlocks.HOT_SPRING_GRAVEL.get()) && Block.isFaceFull(floor.getCollisionShape(level, pos.below(), CollisionContext.empty()), Direction.UP)) {
                level.setBlock(pos, Blocks.SEA_PICKLE.defaultBlockState().setValue(SeaPickleBlock.PICKLES, 1 + random.nextInt(3))
                    .setValue(SeaPickleBlock.WATERLOGGED, true), Block.UPDATE_CLIENTS);
            }
            return;
        }
    }

    private static boolean source(WorldGenLevel level, BlockPos pos) {
        var state = level.getBlockState(pos);
        return state.is(Blocks.WATER) && state.getFluidState().isSource();
    }

    private static void ceiling(WorldGenLevel level, int x, int z, int sea, RandomSource random) {
        if (random.nextInt(9) != 0) {
            return;
        }
        var pos = new BlockPos.MutableBlockPos(x, sea, z);
        while (pos.getY() < sea + HIGHEST_ROOF && level.getBlockState(pos).isAir()) {
            pos.move(Direction.UP);
        }
        int room = pos.getY() - sea;
        if (room <= HEADROOM || !SpringPool.ground(level.getBlockState(pos))) {
            return;
        }
        boolean seeps = random.nextInt(5) < 2;
        level.setBlock(pos, (seeps ? HSBlocks.DRIPPING_SINTER.get() : Blocks.DRIPSTONE_BLOCK).defaultBlockState(), Block.UPDATE_CLIENTS);
        if (!seeps || random.nextInt(3) > 0) {
            CaveGrowth.hang(level, pos.below(), 1 + random.nextInt(Math.min(4, room - HEADROOM)), Direction.DOWN);
        }
    }

    private static void walls(WorldGenLevel level, int x, int z, int sea, boolean sulfur, RandomSource random) {
        for (int y = sea + 1; y <= sea + WALLS; y++) {
            var pos = new BlockPos(x, y, z);
            if (random.nextInt(4) != 0 || !level.getBlockState(pos).isAir()) {
                continue;
            }
            var side = Direction.getRandom(random);
            if (side == Direction.DOWN || !SpringPool.ground(level.getBlockState(pos.relative(side)))) {
                continue;
            }
            if (sulfur && random.nextInt(3) == 0) {
                CaveGrowth.crystal(level, random, pos, side.getOpposite());
            } else {
                CaveGrowth.lichen(level, pos, side);
            }
        }
    }
}
