package net.createhotsprings.worldgen;

import java.util.Optional;

import com.mojang.logging.LogUtils;

import net.createhotsprings.config.HSConfig;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.river.HotRivers;
import net.createhotsprings.spring.SpringGenerator;
import net.createhotsprings.spring.SpringRegion;
import net.createhotsprings.spring.SpringSources;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import org.slf4j.Logger;

/**
 * Lets a cold mineral spring run out of a rock face on a few mountainsides without snow (docs/springs.md). It digs no pool: the water only
 * falls from a cleft in the face to the ground below. A spring and all that is changed for it lie in one chunk, the one the feature was called
 * for or one beside it.
 */
public final class ColdSpringFeature extends Feature<NoneFeatureConfiguration> {
    private static final Logger LOG = LogUtils.getLogger();
    /** The step in the ground a cleft needs: a block of rock over it and a block of air under the falling water. */
    static final int LEAST_STEP = 3;
    /** The highest a cleft opens over the ground in front of it. */
    static final int HIGHEST = 4;

    /** The cleft, the way it faces, and the ground its water lands on. */
    public record Site(BlockPos vent, Direction facing, BlockPos ground) { }

    public ColdSpringFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        var level = context.level();
        var chunk = new ChunkPos(context.origin());
        long seed = level.getLevel().getSeed();
        if (level.getLevel().dimension() != Level.OVERWORLD || !SpringGenerator.mountainColdCandidate(seed, chunk, HSConfig.mountainColdChance())) {
            return false;
        }
        var random = RandomSource.create(seed ^ chunk.toLong() * 0x2545F4914F6CDD1DL ^ 0xC01DL);
        // A rock face is not to be had in every chunk, so the chunks around, which a feature may change as well, are looked at after its own.
        for (int i = 0, first = random.nextInt(8); i < 9; i++) {
            int cell = i == 0 ? 4 : (first + i) % 8;
            int around = i == 0 || cell < 4 ? cell : cell + 1;
            var searched = new ChunkPos(chunk.x + around % 3 - 1, chunk.z + around / 3 - 1);
            if (!mountainside(level, level.getHeightmapPos(Heightmap.Types.WORLD_SURFACE_WG, searched.getMiddleBlockPosition(0))) || taken(level, searched)) {
                continue;
            }
            var site = find(level, searched, pos -> mountainside(level, pos), random);
            if (site.isPresent()) {
                build(level, site.get(), random);
                LOG.debug("Cold spring {}", site.get());
                return true;
            }
        }
        return false;
    }

    /** Whether something else of this mod or a structure has the chunk's surface. */
    private static boolean taken(WorldGenLevel level, ChunkPos chunk) {
        var access = level.getChunk(chunk.x, chunk.z);
        if (access.getAllReferences().values().stream().anyMatch(refs -> !refs.isEmpty())
            || access.getAllStarts().values().stream().anyMatch(start -> start.isValid())) {
            return true;
        }
        var server = level.getLevel();
        return HotRivers.valley(server, chunk).isPresent() || AlpinePool.covering(server, chunk).isPresent()
            || !HotRivers.plan(server, chunk).columns(chunk).isEmpty() || HotRivers.rises(server, chunk)
            || SpringSources.generated(server, chunk).filter(source -> source.exposed()).isPresent();
    }

    /** Whether a place lies on a mountain where no snow falls. */
    private static boolean mountainside(WorldGenLevel level, BlockPos pos) {
        var biome = level.getBiome(pos);
        var region = SpringRegion.of(biome).atElevation(pos.getY() - level.getSeaLevel(), SpringSources.tectonic(level.registryAccess()));
        return MountainPool.mountain(region) && !biome.value().coldEnoughToSnow(pos);
    }

    /** The best rock face in the chunk: the higher the water falls the better, and with ground that runs on downhill rather than a hollow under it. */
    public static Optional<Site> find(LevelAccessor level, ChunkPos chunk, java.util.function.Predicate<BlockPos> allowed, RandomSource random) {
        var tops = new int[16][16];
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                tops[x][z] = top(level, chunk.getBlockX(x), chunk.getBlockZ(z));
            }
        }
        Site best = null;
        double bestScore = 0;
        for (int x = 2; x < 14; x++) {
            for (int z = 2; z < 14; z++) {
                for (var facing : Direction.Plane.HORIZONTAL) {
                    int low = tops[x + facing.getStepX()][z + facing.getStepZ()];
                    int step = tops[x][z] - low;
                    if (step < LEAST_STEP) {
                        continue;
                    }
                    int height = Math.min(step - 1, HIGHEST);
                    int beyond = tops[x + 2 * facing.getStepX()][z + 2 * facing.getStepZ()];
                    if (beyond > low) {
                        continue;
                    }
                    // A face seen from the sides as well shows more than one at the back of a notch.
                    int across = 0;
                    for (int side = -1; side <= 1; side += 2) {
                        int sideX = x + facing.getStepX() + side * facing.getStepZ();
                        int sideZ = z + facing.getStepZ() + side * facing.getStepX();
                        across += tops[sideX][sideZ] < low + height ? 1 : 0;
                    }
                    double score = height + across * 1.5 + Math.min(3, low - beyond) * .3 + random.nextDouble();
                    var vent = new BlockPos(chunk.getBlockX(x), low + height, chunk.getBlockZ(z));
                    if (score <= bestScore || !sound(level, vent, facing, low) || !allowed.test(vent)) {
                        continue;
                    }
                    bestScore = score;
                    best = new Site(vent, facing, vent.relative(facing).atY(low));
                }
            }
        }
        return Optional.ofNullable(best);
    }

    /** The height of the ground of a column under plants and trees. */
    private static int top(LevelAccessor level, int x, int z) {
        var pos = new BlockPos.MutableBlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, z);
        // A trunk stands on the ground it grew from.
        while (level.getBlockState(pos).is(BlockTags.LOGS)) {
            pos.move(Direction.DOWN);
        }
        return pos.getY();
    }

    /** Whether the cleft is set in whole ground on all sides but its front, with open air before it down to solid ground. */
    private static boolean sound(LevelAccessor level, BlockPos vent, Direction facing, int low) {
        for (var side : Direction.values()) {
            if (side != facing && !SpringPool.ground(level.getBlockState(vent.relative(side)))) {
                return false;
            }
        }
        if (!SpringPool.ground(level.getBlockState(vent))) {
            return false;
        }
        var front = vent.relative(facing);
        for (int y = low + 1; y <= vent.getY() + 1; y++) {
            if (!open(level.getBlockState(front.atY(y)))) {
                return false;
            }
        }
        return SpringPool.ground(level.getBlockState(front.atY(low)));
    }

    private static boolean open(BlockState state) {
        return state.isAir() || state.canBeReplaced() && state.getFluidState().isEmpty() && !state.is(Blocks.SNOW);
    }

    /** Opens the cleft, wets the rock about it with moss, and leaves the ground under the fall to stones the water has washed. */
    public static void build(LevelAccessor level, Site site, RandomSource random) {
        var vent = site.vent();
        var facing = site.facing();
        var across = facing.getClockWise();
        for (int y = site.ground().getY() + 1; y <= vent.getY() + 1; y++) {
            var cell = site.ground().atY(y);
            if (!level.getBlockState(cell).isAir()) {
                level.setBlock(cell, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
        // The face: bare damp rock right about the cleft, where the water has run since long ago, and less of it farther off.
        for (int side = -2; side <= 2; side++) {
            for (int y = site.ground().getY() + 1; y <= vent.getY() + 1; y++) {
                var cell = vent.relative(across, side).atY(y);
                double damp = Math.abs(side) < 2 ? 1 : .55;
                if (within(vent, cell) && random.nextDouble() < damp && SpringPool.ground(level.getBlockState(cell))
                    && open(level.getBlockState(cell.relative(facing)))) {
                    level.setBlock(cell, washed(random), Block.UPDATE_CLIENTS);
                }
            }
        }
        level.setBlock(vent, HSBlocks.COLD_SPRING.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, facing), Block.UPDATE_CLIENTS);
        // The ground: bare wet stones under the fall and a little way down the slope, thinning out into the grass.
        for (int out = 0; out <= 4; out++) {
            for (int side = -2; side <= 2; side++) {
                var column = site.ground().relative(facing, out).relative(across, side);
                if (!within(vent, column) || random.nextDouble() > 1.1 - .2 * out - .3 * Math.abs(side)) {
                    continue;
                }
                var ground = column.atY(top(level, column.getX(), column.getZ()));
                if (ground.getY() > site.ground().getY() || ground.getY() < site.ground().getY() - 4 || !SpringPool.ground(level.getBlockState(ground))) {
                    continue;
                }
                var above = level.getBlockState(ground.above());
                if (!above.isAir() && (!open(above) || above.is(Blocks.TALL_GRASS) || above.is(Blocks.LARGE_FERN))) {
                    continue;
                }
                if (!above.isAir()) {
                    level.setBlock(ground.above(), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
                level.setBlock(ground, out == 0 && side == 0 ? Blocks.MOSSY_COBBLESTONE.defaultBlockState() : washed(random), Block.UPDATE_CLIENTS);
                if ((out > 0 || side != 0) && random.nextInt(5) == 0) {
                    level.setBlock(ground.above(), Blocks.MOSS_CARPET.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
    }

    private static boolean within(BlockPos vent, BlockPos cell) {
        return SectionPos.blockToSectionCoord(vent.getX()) == SectionPos.blockToSectionCoord(cell.getX())
            && SectionPos.blockToSectionCoord(vent.getZ()) == SectionPos.blockToSectionCoord(cell.getZ());
    }

    private static BlockState washed(RandomSource random) {
        return (switch (random.nextInt(8)) {
            case 0, 1, 2 -> Blocks.MOSSY_COBBLESTONE;
            case 3, 4 -> Blocks.STONE;
            case 5 -> Blocks.COBBLESTONE;
            case 6 -> Blocks.ANDESITE;
            default -> Blocks.MOSS_BLOCK;
        }).defaultBlockState();
    }
}
