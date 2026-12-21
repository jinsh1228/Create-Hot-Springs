package net.createhotsprings.spring;

import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/** Finds a ground-level origin for geothermal surface hints using only a loaded chunk. */
public final class SteamSurface {
    private static final int MAX_DEPTH = 32;
    private static final int SEARCH_RADIUS = 2;

    private SteamSurface() {
    }

    public static Optional<BlockPos> find(Level level, int x, int z) {
        var chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
        if (chunk == null) {
            return Optional.empty();
        }
        var origin = column(chunk, x, z);
        if (origin.isPresent()) {
            return origin;
        }
        // Try the nearest ring first in a fixed order, never moving a hint into another spring's chunk.
        for (int radius = 1; radius <= SEARCH_RADIUS; radius++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != radius
                        || !chunk.getPos().equals(new ChunkPos((x + dx) >> 4, (z + dz) >> 4))) {
                        continue;
                    }
                    origin = column(chunk, x + dx, z + dz);
                    if (origin.isPresent()) {
                        return origin;
                    }
                }
            }
        }
        return Optional.empty();
    }

    private static Optional<BlockPos> column(LevelChunk chunk, int x, int z) {
        // MOTION_BLOCKING is sent to the client. ChunkAccess.getHeight returns the top occupied block.
        int top = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
        int bottom = Math.max(chunk.getMinBuildHeight(), top - MAX_DEPTH + 1);
        for (int y = top; y >= bottom; y--) {
            var ground = new BlockPos(x, y, z);
            var state = chunk.getBlockState(ground);
            if (state.isAir() || state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS) || state.is(Blocks.SNOW)
                || state.is(Blocks.SNOW_BLOCK) && chunk.getBlockState(ground.below()).is(BlockTags.LEAVES)) {
                continue;
            }
            if (!naturalGround(state)) {
                return Optional.empty();
            }
            var origin = ground.above();
            if (chunk.getBlockState(origin).is(Blocks.SNOW)) {
                origin = origin.above();
            }
            // Even the tallest cold-weather wisp starts within these two blocks.
            if (origin.getY() + 1 < chunk.getMaxBuildHeight()
                && free(chunk.getBlockState(origin)) && free(chunk.getBlockState(origin.above()))) {
                return Optional.of(origin);
            }
            return Optional.empty();
        }
        return Optional.empty();
    }

    private static boolean free(BlockState state) {
        // Short grass and other replaceable vegetation do not obstruct a wisp.
        return state.isAir() || (state.is(BlockTags.REPLACEABLE) && state.getFluidState().isEmpty()
            && !state.is(BlockTags.LEAVES) && !state.is(BlockTags.LOGS) && !state.is(Blocks.SNOW));
    }

    private static boolean naturalGround(BlockState state) {
        return state.getFluidState().isEmpty()
            && (state.is(BlockTags.DIRT) || state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.SAND)
                || state.is(BlockTags.TERRACOTTA) || state.is(Blocks.GRAVEL) || state.is(Blocks.CLAY)
                || state.is(Blocks.SNOW_BLOCK) || state.is(Blocks.PACKED_ICE) || state.is(Blocks.CALCITE)
                || state.is(Blocks.SANDSTONE) || state.is(Blocks.RED_SANDSTONE));
    }
}
