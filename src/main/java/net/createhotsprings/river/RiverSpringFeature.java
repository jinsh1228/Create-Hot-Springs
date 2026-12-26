package net.createhotsprings.river;

import java.util.ArrayList;

import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.worldgen.CaveSpring;
import net.createhotsprings.worldgen.SpringPool;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * What can be seen of a patch of hot ground (川湯) before anyone digs: gravel on the bed and the low banks over it, a few places where the
 * water already bubbles up through the river, and now and then a ring of stones that someone once piled up round them. In a sea cave its water
 * glows besides (see {@link SeaCaveGrowth}). It runs once per chunk and writes only inside that chunk.
 */
public final class RiverSpringFeature extends Feature<NoneFeatureConfiguration> {
    /** Share of the patches with an old ring of stones in the water. */
    public static final double RING_CHANCE = 0.5;
    /** What whoever piled the stones was after. */
    private static final double RING_CELSIUS = 42;

    public RiverSpringFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        var level = context.level();
        var chunk = new ChunkPos(context.origin());
        var fields = RiverSprings.covering(level.getLevel(), chunk);
        if (fields.isEmpty()) {
            return false;
        }
        boolean changed = false;
        for (var field : fields) {
            changed |= !built(level, chunk, field) && place(level, chunk, field, context.random());
        }
        return changed;
    }

    /** Whether a structure stands in the chunk; for a cave, only one that reaches into it: mines and villages may lie under or over it. */
    private static boolean built(WorldGenLevel level, ChunkPos chunk, RiverSprings.Field field) {
        if (field.cave() && level instanceof WorldGenRegion region) {
            int sea = field.caveSea();
            return CaveSpring.built(region, chunk.x, chunk.z, new BoundingBox(chunk.getMinBlockX(), sea - 2 * RiverPool.MAX_DEPTH, chunk.getMinBlockZ(),
                chunk.getMaxBlockX(), sea + SeaCaveGrowth.HIGHEST_ROOF, chunk.getMaxBlockZ()));
        }
        var access = level.getChunk(chunk.x, chunk.z);
        return access.getAllReferences().values().stream().anyMatch(refs -> !refs.isEmpty())
            || access.getAllStarts().values().stream().anyMatch(start -> start.isValid());
    }

    public static boolean place(WorldGenLevel level, ChunkPos chunk, RiverSprings.Field field, RandomSource random) {
        boolean changed = false;
        for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++) {
            for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++) {
                if (field.heat(x, z) > 0) {
                    changed |= column(level, field, x, z);
                }
            }
        }
        if (field.x() >> 4 == chunk.x && field.z() >> 4 == chunk.z && random.nextDouble() < RING_CHANCE) {
            changed |= ringSomewhere(level, chunk, field, random);
        }
        if (changed && field.cave()) {
            SeaCaveGrowth.grow(level, chunk, field, random);
        }
        return changed;
    }

    /** Most of a river is too deep or too narrow for a ring five blocks wide, so every place in the chunk is tried, in random order. */
    private static boolean ringSomewhere(WorldGenLevel level, ChunkPos chunk, RiverSprings.Field field, RandomSource random) {
        var places = new ArrayList<BlockPos>();
        for (int x = chunk.getMinBlockX() + 2; x <= chunk.getMaxBlockX() - 2; x++) {
            for (int z = chunk.getMinBlockZ() + 2; z <= chunk.getMaxBlockZ() - 2; z++) {
                if (field.seeps(x, z)) {
                    places.add(new BlockPos(x, 0, z));
                }
            }
        }
        Util.shuffle(places, random);
        for (var place : places) {
            if (ring(level, place, field, random)) {
                return true;
            }
        }
        return false;
    }

    private static boolean column(WorldGenLevel level, RiverSprings.Field field, int x, int z) {
        var bed = bed(level, field, x, z);
        if (bed == null || !SpringPool.ground(level.getBlockState(bed))) {
            return false;
        }
        int depth = depth(level, bed);
        if (depth > 0) {
            if (depth < RiverPool.MAX_DEPTH && field.open(x, z)) {
                level.setBlock(bed, HSBlocks.HOT_SPRING_GRAVEL.get().defaultBlockState(), Block.UPDATE_CLIENTS);
            } else if (field.bare(x, z)) {
                level.setBlock(bed, Blocks.GRAVEL.defaultBlockState(), Block.UPDATE_CLIENTS);
            } else {
                return false;
            }
            return true;
        }
        int sea = field.cave() ? field.caveSea() : level.getSeaLevel();
        if (bed.getY() < sea - 1 || bed.getY() > sea || !field.bare(x, z)) {
            return false;
        }
        for (int up = 2; up >= 1; up--) {
            if (level.getBlockState(bed.above(up)).getBlock() instanceof BushBlock) {
                level.setBlock(bed.above(up), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
        level.setBlock(bed, Blocks.GRAVEL.defaultBlockState(), Block.UPDATE_CLIENTS);
        return true;
    }

    /** Blocks of still water standing on {@code bed}. */
    private static int depth(WorldGenLevel level, BlockPos bed) {
        int depth = 0;
        while (depth < RiverPool.MAX_DEPTH && RiverPool.wet(level.getBlockState(bed.above(depth + 1)))) {
            depth++;
        }
        return depth;
    }

    /** A ring of stones round a bath three blocks across, with one gap for the river to come in. */
    public static boolean ring(WorldGenLevel level, BlockPos middle, RiverSprings.Field field, RandomSource random) {
        int top = Integer.MIN_VALUE;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                var bed = bed(level, field, middle, dx, dz);
                int depth = bed == null ? 0 : depth(level, bed);
                if (depth < 1 || depth > 3 || !SpringPool.ground(level.getBlockState(bed)) && !level.getBlockState(bed).is(HSBlocks.HOT_SPRING_GRAVEL.get())) {
                    return false;
                }
                if (top != Integer.MIN_VALUE && top != bed.getY() + depth) {
                    return false;
                }
                top = bed.getY() + depth;
            }
        }
        var inside = new ArrayList<BlockPos>();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                inside.add(bed(level, field, middle, dx, dz));
            }
        }
        var gap = Direction.from2DDataValue(random.nextInt(4));
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) != 2) {
                    continue;
                }
                // Whoever piled it up was no mason: corners are left out, and stones lie on top here and there.
                if (Math.abs(dx) == 2 && Math.abs(dz) == 2 && random.nextInt(3) > 0) {
                    continue;
                }
                var bed = bed(level, field, middle, dx, dz);
                int stones = dx == gap.getStepX() * 2 && dz == gap.getStepZ() * 2 ? top - 1 : top;
                for (int y = bed.getY() + 1; y <= stones; y++) {
                    level.setBlock(bed.atY(y), stone(random), Block.UPDATE_CLIENTS);
                }
                if (stones == top && random.nextInt(4) == 0 && level.isEmptyBlock(bed.atY(top + 1))) {
                    var slab = random.nextBoolean() ? Blocks.COBBLESTONE_SLAB : Blocks.MOSSY_COBBLESTONE_SLAB;
                    level.setBlock(bed.atY(top + 1), slab.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
        double river = RiverSprings.riverKelvin(level.getBiome(middle.atY(top)).value()) - 273.15;
        int hot = seepsFor(field.spring().sourceKelvin() - 273.15, river, RING_CELSIUS);
        for (var bed : inside) {
            level.setBlock(bed, Blocks.GRAVEL.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        for (int i = 0; i < hot; i++) {
            var seep = inside.remove(random.nextInt(inside.size()));
            level.setBlock(seep, HSBlocks.HOT_SPRING_GRAVEL.get().defaultBlockState(), Block.UPDATE_CLIENTS);
            // The stones have stood in this water for ages; any of the seeps may come to keep the pool.
            if (level.getBlockEntity(seep) instanceof BathSpoutBlockEntity pool) {
                pool.deposit().settle(field.spring());
            }
        }
        return true;
    }

    /** The number of hot gravel blocks, up to six, that brings a pool with one gap closest to {@code wanted}. */
    static int seepsFor(double spring, double river, double wanted) {
        int best = 1;
        double closest = Double.MAX_VALUE;
        for (int seeps = 1; seeps <= 6; seeps++) {
            double hot = seeps * BathSpoutBlockEntity.SEEP_RATE;
            double cold = RiverPool.OPEN_CELL * BathSpoutBlockEntity.INLET_RATE;
            double off = Math.abs((hot * spring + cold * river) / (hot + cold) - wanted);
            if (off < closest) {
                closest = off;
                best = seeps;
            }
        }
        return best;
    }

    private static BlockPos bed(WorldGenLevel level, RiverSprings.Field field, BlockPos middle, int dx, int dz) {
        return bed(level, field, middle.getX() + dx, middle.getZ() + dz);
    }

    /** The bed of the water, or the bank beside it. Null where a cave has none within reach. */
    private static BlockPos bed(WorldGenLevel level, RiverSprings.Field field, int x, int z) {
        return field.cave() ? SeaCaves.bed(level, x, z, field.caveSea()) : bed(level, x, z);
    }

    /** The top of the solid ground. The height map gives a start; what other features dug or piled up since is followed from there. */
    private static BlockPos bed(WorldGenLevel level, int x, int z) {
        var floor = level instanceof ServerLevel ? Heightmap.Types.OCEAN_FLOOR : Heightmap.Types.OCEAN_FLOOR_WG;
        var bed = new BlockPos.MutableBlockPos(x, level.getHeight(floor, x, z) - 1, z);
        for (int i = 0; i < RiverPool.MAX_DEPTH && !level.getBlockState(bed).blocksMotion(); i++) {
            bed.move(Direction.DOWN);
        }
        for (int i = 0; i < RiverPool.MAX_DEPTH && level.getBlockState(bed.above()).blocksMotion() && !level.getBlockState(bed.above()).is(Blocks.ICE); i++) {
            bed.move(Direction.UP);
        }
        return bed.immutable();
    }

    private static BlockState stone(RandomSource random) {
        return (switch (random.nextInt(5)) {
            case 0 -> Blocks.MOSSY_COBBLESTONE;
            case 1 -> Blocks.ANDESITE;
            case 2 -> Blocks.STONE;
            default -> Blocks.COBBLESTONE;
        }).defaultBlockState();
    }
}
