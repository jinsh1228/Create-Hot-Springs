package net.createhotsprings.worldgen;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathSpoutBlock;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.spring.SpringGenerator;
import net.createhotsprings.spring.SpringRegion;
import net.createhotsprings.spring.SpringSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

public final class HellValleyFeature extends Feature<NoneFeatureConfiguration> {
    public HellValleyFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    public static boolean valley(LevelAccessor level, BlockPos pos) {
        return level.getBiome(pos).is(CreateHotSprings.id("hell_valley"));
    }

    public static SpringSource source(ServerLevel level, BlockPos pos) {
        var chunk = new ChunkPos(pos);
        return net.createhotsprings.spring.SpringSources.get(level).source(chunk)
                .filter(s -> s.region() == SpringRegion.HELL_VALLEY)
                .orElseGet(() -> SpringGenerator.valleySource(level.getSeed(), level.dimension(), chunk));
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        return sculpt(context.level(), new ChunkPos(context.origin()), context.level().getSeed());
    }

    // Absolute coordinates keep the folded rims and drainage channels aligned across chunk boundaries.
    private static double relief(double x, double z) {
        double axis = x + 13 * Math.sin(z / 19) + 4 * Math.cos((x + z) / 8);
        double rim = Math.abs(Math.sin(axis / 31) * Math.cos(z / 82) + .32 * Math.sin(z / 18));
        return Math.min(1, rim) * 16 - 11 + 1.6 * Math.sin(x / 3 + Math.cos(z / 4)) + Math.cos(z / 3);
    }

    private static Block mineral(double x, double z, int y, RandomSource random) {
        double vein = Math.sin(x / 7 + Math.cos(z / 5) + y * .42) + Math.cos(z / 11 - x / 14 + y * .17);
        double band = vein + random.nextDouble() * .34;
        if (band > 1.75) {
            return random.nextBoolean() ? Blocks.RED_TERRACOTTA : Blocks.TERRACOTTA;
        }
        if (band > 1.32) {
            return random.nextBoolean() ? Blocks.YELLOW_TERRACOTTA : Blocks.PACKED_MUD;
        }
        if (band < -1.13) {
            return random.nextBoolean() ? Blocks.TUFF : Blocks.ANDESITE;
        }
        if (band < -.3) {
            return random.nextBoolean() ? Blocks.DIORITE : Blocks.CALCITE;
        }
        return random.nextInt(4) == 0 ? Blocks.CALCITE : Blocks.SANDSTONE;
    }

    private static boolean sculpt(LevelAccessor level, ChunkPos chunk, long seed) {
        var random = RandomSource.create(seed ^ chunk.toLong() * 0x632BE59BD9B4E019L);
        var center = chunk.getMiddleBlockPosition(0);
        int base = surface(level, center);
        // Do not discard a whole chunk at the biome edge. Fade the relief at the
        // transition so the valley meets the old hillside without a vertical cut.
        boolean core = base >= level.getSeaLevel() && valley(level, center.atY(base));
        int ox = (int) (seed & 1023);
        int oz = (int) (seed >> 12 & 1023);
        int cx = center.getX() + random.nextInt(3) - 1;
        int cz = center.getZ() + random.nextInt(3) - 1;
        double fold = relief(cx + ox, cz + oz);
        int bed = base + (int) Math.round(fold);
        int kind = random.nextInt(10);
        boolean pool = core && kind < 3 && fold < 2;
        boolean jet = kind >= 3 && kind < 5;
        double angle = random.nextDouble() * Math.PI;
        int radius = 3 + random.nextInt(3);
        if (bed < level.getMinBuildHeight() + 4 || bed + 6 >= level.getMaxBuildHeight()) {
            return false;
        }
        // Only the current chunk is surveyed for height or modified.
        int[][] heights = new int[16][16];
        for (int u = 0; u < 16; u++) {
            for (int v = 0; v < 16; v++) {
                var p = chunk.getBlockAt(u, 0, v);
                int top = surface(level, p);
                heights[u][v] = top;
                if (Math.abs(top - base) > 6 || top < level.getSeaLevel() || !level.getFluidState(p.atY(top)).isEmpty()
                        || !valley(level, p.atY(top)) || level.getBlockState(p.atY(top)).hasBlockEntity()) {
                    pool = false;
                }
            }
        }
        for (int u = 0; u < 16; u++) {
            for (int v = 0; v < 16; v++) {
                int top = heights[u][v];
                var p = chunk.getBlockAt(u, top, v);
                if (!valley(level, p) || !level.getFluidState(p).isEmpty()
                        || top < level.getSeaLevel() || level.getBlockState(p).hasBlockEntity()) {
                    continue;
                }
                int dx = p.getX() - cx;
                int dz = p.getZ() - cz;
                double x = p.getX() + ox;
                double z = p.getZ() + oz;
                double r = Math.hypot(dx, dz * 1.18);
                double edge = radius + .65 * Math.cos(3 * Math.atan2(dz, dx) + angle);
                double scale = 1;
                // Biome samples lie within the generation region's one-chunk halo.
                for (var dir : Direction.Plane.HORIZONTAL) {
                    if (!valley(level, p.relative(dir, 3))) {
                        scale = .12;
                        break;
                    }
                    if (!valley(level, p.relative(dir, 8))) {
                        scale = .5;
                    }
                }
                int y = top + (int) Math.round(relief(x, z) * scale);
                if (pool && r < edge + 2) {
                    y = bed;
                }
                if (y < level.getMinBuildHeight() + 3 || y >= level.getMaxBuildHeight() - 2) {
                    continue;
                }
                for (int h = Math.min(top, y) - 2; h <= Math.max(top, y); h++) {
                    if (level.getBlockState(p.atY(h)).hasBlockEntity()) {
                        continue;
                    }
                    var block = h > y ? Blocks.AIR : mineral(x, z, h, random);
                    if (pool && r <= edge + 1.7 && h == bed - 1) {
                        block = SpringGenerator.ironValleyPool(chunk) ? Blocks.RED_TERRACOTTA : Blocks.CYAN_TERRACOTTA;
                    }
                    if (pool && h == bed && r <= edge + 1.7) {
                        block = r < edge ? Blocks.AIR : Blocks.CALCITE;
                    }
                    level.setBlock(p.atY(h), block.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
                if (!pool && (r == 0 || r > 5 && random.nextInt(480) == 0)) {
                    var block = HSBlocks.GEYSER.get();
                    level.setBlock(p.atY(y), block.defaultBlockState().setValue(GeyserBlock.FUMAROLE, !jet || r != 0),
                            Block.UPDATE_CLIENTS);
                    level.scheduleTick(p.atY(y), block, random.nextInt(12) + 1);
                }
            }
        }
        if (pool) {
            int north = (int) Math.ceil((radius + .65 * Math.cos(-1.5 * Math.PI + angle)) / 1.18);
            var vent = new BlockPos(cx, bed, cz - north);
            level.setBlock(vent, HSBlocks.SPRING_VENT.get().defaultBlockState().setValue(BathSpoutBlock.FACING,
                    Direction.SOUTH), Block.UPDATE_CLIENTS);
            SpringColumn.bottom(level, vent).ifPresent(bottom -> SpringColumn.fill(level, vent, bottom));
        }
        return true;
    }

    private static int surface(LevelAccessor level, BlockPos p) {
        return level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, p.getX(), p.getZ()) - 1;
    }
}
