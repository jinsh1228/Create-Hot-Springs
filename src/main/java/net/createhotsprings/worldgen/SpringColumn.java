package net.createhotsprings.worldgen;

import java.util.OptionalInt;

import net.createhotsprings.registry.HSBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** A vent's natural conduit, stopping above the first layer of bedrock. */
public final class SpringColumn {
    private SpringColumn() {
    }

    static OptionalInt bottom(LevelAccessor level, BlockPos vent) {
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

    static void fill(LevelAccessor level, BlockPos vent, int bottom) {
        var column = HSBlocks.SPRING_COLUMN.get().defaultBlockState();
        for (int y = vent.getY() - 1; y >= bottom; y--) {
            level.setBlock(vent.atY(y), column, Block.UPDATE_CLIENTS);
        }
    }
}
