package net.createhotsprings.worldgen;

import net.createhotsprings.registry.HSBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

public final class HydrothermalVentFeature extends Feature<NoneFeatureConfiguration> {
    public HydrothermalVentFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        var level = context.level();
        var chunk = new ChunkPos(context.origin());
        var access = level.getChunk(chunk.x, chunk.z);
        if (access.getAllReferences().values().stream().anyMatch(refs -> !refs.isEmpty())
                || access.getAllStarts().values().stream().anyMatch(start -> start.isValid())) {
            return false;
        }
        var random = context.random();
        int x = chunk.getMinBlockX() + 6 + random.nextInt(4);
        int z = chunk.getMinBlockZ() + 6 + random.nextInt(4);
        var base = level.getHeightmapPos(Heightmap.Types.OCEAN_FLOOR_WG, new BlockPos(x, 0, z));
        if (!level.getBiome(base).is(BiomeTags.IS_OCEAN)) {
            return false;
        }
        return placeGroup(level, base, random);
    }

    /** Base is the first water block. Maximum footprint is five blocks either side. */
    public static boolean placeGroup(WorldGenLevel level, BlockPos base, RandomSource random) {
        int localX = base.getX() & 15;
        int localZ = base.getZ() & 15;
        if (localX < 5 || localX > 10 || localZ < 5 || localZ > 10 || !site(level, base)) {
            return false;
        }
        int main = 6 + random.nextInt(3);
        chimney(level, base, main, random);
        var side = Direction.from2DDataValue(random.nextInt(4));
        int others = 1 + random.nextInt(3);
        for (int i = 0; i < others; i++) {
            var offset = base.relative(side, 3).relative(side.getClockWise(), random.nextInt(3) - 1);
            for (int dy = -1; dy <= 1; dy++) {
                var foot = offset.above(dy);
                if (site(level, foot)) {
                    chimney(level, foot, 3 + random.nextInt(3), random);
                    break;
                }
            }
            side = side.getClockWise();
        }
        return true;
    }

    private static boolean site(WorldGenLevel level, BlockPos base) {
        var floor = level.getBlockState(base.below());
        if (!(floor.is(BlockTags.BASE_STONE_OVERWORLD) || floor.is(BlockTags.SAND) || floor.is(Blocks.GRAVEL)
                || floor.is(Blocks.CLAY) || floor.is(BlockTags.DIRT) || floor.is(Blocks.DEEPSLATE))) {
            return false;
        }
        for (int y = 0; y < 14; y++) {
            if (!level.getBlockState(base.above(y)).is(Blocks.WATER) || !level.getFluidState(base.above(y)).isSource()) {
                return false;
            }
        }
        return true;
    }

    private static Block rock(RandomSource random) {
        return switch (random.nextInt(14)) {
            case 0 -> Blocks.CALCITE;
            case 1, 2 -> Blocks.TUFF;
            case 3, 4, 5 -> Blocks.BLACKSTONE;
            default -> Blocks.BASALT;
        };
    }

    private static void chimney(WorldGenLevel level, BlockPos foot, int height, RandomSource random) {
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                int r2 = x * x + z * z;
                if (r2 > 5 || (r2 == 5 && random.nextBoolean())) {
                    continue;
                }
                var column = foot.offset(x, 0, z);
                int layers = r2 == 0 ? height - 1 : r2 == 1 ? 1 + random.nextInt(height - 2) : 1;
                if (!level.getBlockState(column.below()).isFaceSturdy(level, column.below(), Direction.UP)) {
                    continue;
                }
                for (int y = 0; y < layers; y++) {
                    var pos = column.above(y);
                    if (!level.getBlockState(pos).is(Blocks.WATER)) {
                        break;
                    }
                    level.setBlock(pos, rock(random).defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
        var tip = foot.above(height - 1);
        var block = HSBlocks.HYDROTHERMAL_VENT.get();
        var state = block.defaultBlockState().setValue(HydrothermalVentBlock.HEAT, 1 + random.nextInt(6));
        level.setBlock(tip, state, Block.UPDATE_CLIENTS);
        // ProtoChunks do not run onPlace during feature generation.
        level.scheduleTick(tip, block, 1 + random.nextInt(20));
    }
}
