package net.createhotsprings.bath;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;

/** A short heat gradient around exposed water. Never load a neighbouring chunk to melt snow. */
public final class SnowMelt {
    private SnowMelt() { }

    public static void around(ServerLevel level, BlockPos pos, double kelvin) {
        int radius = kelvin >= 343.15 ? 3 : kelvin >= 323.15 ? 2 : kelvin >= 313.15 ? 1 : 0;
        within(level, pos, radius);
    }

    /** One layer of the snow within {@code radius} blocks of water at {@code pos}. */
    public static void within(ServerLevel level, BlockPos pos, int radius) {
        if (radius <= 0) {
            return;
        }
        var cursor = new BlockPos.MutableBlockPos();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (dx * dx + dz * dz > radius * radius) {
                    continue;
                }
                cursor.setWithOffset(pos, dx, 1, dz);
                if (!level.hasChunkAt(cursor)) {
                    continue;
                }
                for (int dy = 1; dy >= -1; dy--) {
                    cursor.setY(pos.getY() + dy);
                    var state = level.getBlockState(cursor);
                    if (state.is(Blocks.SNOW) || state.is(Blocks.SNOW_BLOCK) || state.is(Blocks.POWDER_SNOW)) {
                        int layers = state.is(Blocks.SNOW) ? state.getValue(SnowLayerBlock.LAYERS) : 8;
                        level.setBlockAndUpdate(cursor, layers == 1 ? Blocks.AIR.defaultBlockState()
                            : Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, layers - 1));
                        break;
                    }
                }
            }
        }
    }
}
