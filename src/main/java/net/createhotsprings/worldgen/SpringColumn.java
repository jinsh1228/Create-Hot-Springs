package net.createhotsprings.worldgen;

import java.util.OptionalInt;

import net.createhotsprings.registry.HSBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DripstoneThickness;

/** A vent's natural conduit, stopping above the first layer of bedrock. */
public final class SpringColumn {
    private SpringColumn() {
    }

    public static OptionalInt bottom(LevelAccessor level, BlockPos vent) {
        for (int y = vent.getY() - 1; y >= level.getMinBuildHeight(); y--) {
            var state = level.getBlockState(vent.atY(y));
            if (state.is(Blocks.BEDROCK)) {
                return OptionalInt.of(y + 1);
            }
            if (state.hasBlockEntity()) {
                return OptionalInt.empty();
            }
        }
        return OptionalInt.empty();
    }

    /** As {@link #bottom}, for a vent that has to stand there in any case: a shaft that meets a chest or a spawner ends above it. */
    public static int reach(LevelAccessor level, BlockPos vent) {
        int y = vent.getY() - 1;
        while (y > level.getMinBuildHeight() && !level.getBlockState(vent.atY(y)).is(Blocks.BEDROCK)
                && !level.getBlockState(vent.atY(y)).hasBlockEntity()) {
            y--;
        }
        return y + 1;
    }

    /**
     * Fills the shaft with still hot water where it runs through rock. Wherever the shaft would meet a cave, the water does not show:
     * the cells that touch open space become mineral deposits instead, and a few stalactites hang from a cave ceiling at the spot.
     * Open cells are left as they are, so the shaft never stands as a pillar of water through a cavern.
     */
    public static void fill(LevelAccessor level, BlockPos vent, int bottom) {
        var column = HSBlocks.SPRING_COLUMN.get().defaultBlockState();
        for (int y = vent.getY() - 1; y >= bottom; y--) {
            var pos = vent.atY(y);
            if (open(level.getBlockState(pos))) {
                continue;
            }
            if (!exposed(level, pos)) {
                level.setBlock(pos, column, Block.UPDATE_CLIENTS);
                continue;
            }
            var random = RandomSource.create(pos.asLong());
            level.setBlock(pos, (random.nextInt(3) == 0 ? Blocks.TUFF : Blocks.CALCITE).defaultBlockState(), Block.UPDATE_CLIENTS);
            if (y > bottom && open(level.getBlockState(pos.below()))) {
                hang(level, pos.below(), random);
            }
        }
    }

    /** Air, water, lava, plants and anything else a player could walk or swim through: the inside of a cave. */
    private static boolean open(BlockState state) {
        return !state.is(HSBlocks.SPRING_COLUMN.get()) && !state.is(HSBlocks.HOT_STREAM.get()) && (state.isAir() || state.is(Blocks.POINTED_DRIPSTONE) || !state.blocksMotion());
    }

    /** True when a shaft cell borders a cave, the shaft's own cells excepted. */
    private static boolean exposed(LevelAccessor level, BlockPos pos) {
        for (var direction : Direction.values()) {
            var next = pos.relative(direction);
            if (open(level.getBlockState(next))) {
                return true;
            }
        }
        return false;
    }

    /** One to three dripstones under the sealed ceiling cell, only into plain air. */
    private static void hang(LevelAccessor level, BlockPos first, RandomSource random) {
        int length = 1 + random.nextInt(3);
        for (int i = 0; i < length; i++) {
            if (!level.getBlockState(first.below(i)).isAir()) {
                length = i;
                break;
            }
        }
        for (int i = 0; i < length; i++) {
            var thickness = i == length - 1 ? DripstoneThickness.TIP : i == length - 2 ? DripstoneThickness.FRUSTUM : DripstoneThickness.BASE;
            level.setBlock(first.below(i), Blocks.POINTED_DRIPSTONE.defaultBlockState()
                .setValue(PointedDripstoneBlock.TIP_DIRECTION, Direction.DOWN).setValue(PointedDripstoneBlock.THICKNESS, thickness)
                .setValue(PointedDripstoneBlock.WATERLOGGED, false), Block.UPDATE_CLIENTS);
        }
    }
}
