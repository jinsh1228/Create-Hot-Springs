package net.createhotsprings.bath;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;

/** A short heat gradient around exposed water. Never load a neighbouring chunk to melt snow. */
public final class SnowMelt {
    private SnowMelt() { }

    public static void around(ServerLevel level, BlockPos pos, double kelvin) {
        within(level, pos, radius(kelvin));
    }

    /** How far water of this temperature melts the snow round it. */
    public static int radius(double kelvin) {
        return kelvin >= 343.15 ? 3 : kelvin >= 323.15 ? 2 : kelvin >= 313.15 ? 1 : 0;
    }

    public static boolean snow(BlockState state) {
        return state.is(Blocks.SNOW) || state.is(Blocks.SNOW_BLOCK) || state.is(Blocks.POWDER_SNOW);
    }

    /** One layer of the snow within {@code radius} blocks of water at {@code pos}. */
    public static void within(ServerLevel level, BlockPos pos, int radius) {
        if (radius <= 0) {
            return;
        }
        var blocks = new BlockCache(level);
        int x = pos.getX();
        int y = pos.getY();
        int z = pos.getZ();
        if (blocks.mayHold(x - radius, y - 1, z - radius, x + radius, y + 1, z + radius, SnowMelt::snow)) {
            within(level, blocks, x, y, z, radius);
        }
    }

    static void within(ServerLevel level, BlockCache blocks, int x, int y, int z, int radius) {
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (dx * dx + dz * dz > radius * radius || !blocks.loaded(x + dx, z + dz)) {
                    continue;
                }
                for (int dy = 1; dy >= -1; dy--) {
                    var state = blocks.state(x + dx, y + dy, z + dz);
                    if (snow(state)) {
                        int layers = state.is(Blocks.SNOW) ? state.getValue(SnowLayerBlock.LAYERS) : 8;
                        level.setBlockAndUpdate(new BlockPos(x + dx, y + dy, z + dz), layers == 1 ? Blocks.AIR.defaultBlockState()
                            : Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, layers - 1));
                        break;
                    }
                }
            }
        }
    }
}
