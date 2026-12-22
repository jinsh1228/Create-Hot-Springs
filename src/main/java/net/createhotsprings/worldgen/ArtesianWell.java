package net.createhotsprings.worldgen;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.mojang.logging.LogUtils;

import net.createhotsprings.registry.HSAttachments;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.river.HotStreamBlock;
import net.createhotsprings.river.StreamChunk;
import net.createhotsprings.spring.SpringSource;
import net.createhotsprings.well.ArtesianWellBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * An old artesian well (自噴井戸) over a spring under pressure: water wells up through a stone head, runs over its brim on all sides into a
 * shallow basin, and leaves it as a rill that seeps away. The water is that of a hot river, recorded with the chunk, and never stops.
 */
public final class ArtesianWell {
    /** Blocks from the head to the shore of the basin, and to the far side of its paving. */
    private static final double BASIN = 2.6;
    private static final double PAVING = 3.7;
    private static final int REACH = 4;
    private static final int CLEARANCE = 5;
    private static final int TRIES = 48;
    /** How much cooler the rill is than the well, in kelvin. */
    private static final double COOLING = 4;

    /** {@code head} is the stone head, two blocks above the water of the basin; the rill leaves to the side {@code out}. */
    public record Site(BlockPos head, Direction out) { }

    private ArtesianWell() { }

    /** Builds a well in the chunk where there is level ground for one. */
    public static Optional<Site> place(LevelAccessor level, ChunkPos chunk, SpringSource source, RandomSource random) {
        var site = find(level, chunk, random);
        if (site.isEmpty() || level.getChunk(chunk.x, chunk.z).getExistingDataOrNull(HSAttachments.STREAM.get()) != null) {
            return Optional.empty();
        }
        var bottom = SpringColumn.bottom(level, site.get().head().below());
        if (bottom.isEmpty()) {
            return Optional.empty();
        }
        build(level, site.get(), source, random);
        SpringColumn.fill(level, site.get().head().below(), bottom.getAsInt());
        LogUtils.getLogger().debug("Artesian well at {}", site.get());
        return site;
    }

    private static int top(LevelAccessor level, int x, int z) {
        int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
        return level.getBlockState(new BlockPos(x, top, z)).is(Blocks.SNOW) ? top - 1 : top;
    }

    /** The most level place in the chunk. The well and its rill stay inside the chunk that keeps the record of the water. */
    static Optional<Site> find(LevelAccessor level, ChunkPos chunk, RandomSource random) {
        Site best = null;
        int least = Integer.MAX_VALUE;
        for (int attempt = 0; attempt < TRIES && least > 0; attempt++) {
            int x = chunk.getMinBlockX() + REACH + random.nextInt(16 - 2 * REACH);
            int z = chunk.getMinBlockZ() + REACH + random.nextInt(16 - 2 * REACH);
            int low = Integer.MAX_VALUE;
            int high = Integer.MIN_VALUE;
            boolean free = true;
            for (int dx = -REACH; dx <= REACH && free; dx++) {
                for (int dz = -REACH; dz <= REACH && free; dz++) {
                    if (Math.hypot(dx, dz) > PAVING) {
                        continue;
                    }
                    int top = top(level, x + dx, z + dz);
                    free = SpringPool.ground(level.getBlockState(new BlockPos(x + dx, top, z + dz)));
                    low = Math.min(low, top);
                    high = Math.max(high, top);
                }
            }
            if (!free || high - low > SpringPool.MAX_SPREAD || high - low >= least || low <= level.getMinBuildHeight() + 2
                || high + CLEARANCE >= level.getMaxBuildHeight()) {
                continue;
            }
            // The rill runs to the side where the ground falls away, or else to the farther edge of the chunk.
            Direction out = null;
            double bestScore = Double.NEGATIVE_INFINITY;
            for (var side : Direction.Plane.HORIZONTAL) {
                int room = side.getAxis() == Direction.Axis.X ? side.getStepX() > 0 ? chunk.getMaxBlockX() - x : x - chunk.getMinBlockX()
                    : side.getStepZ() > 0 ? chunk.getMaxBlockZ() - z : z - chunk.getMinBlockZ();
                double score = Math.min(room, 9) + 2.0 * (low - top(level, x + side.getStepX() * Math.min(room, 6), z + side.getStepZ() * Math.min(room, 6)));
                if (score > bestScore) {
                    bestScore = score;
                    out = side;
                }
            }
            best = new Site(new BlockPos(x, low + 2, z), out);
            least = high - low;
        }
        return Optional.ofNullable(best);
    }

    private static void set(LevelAccessor level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state, Block.UPDATE_CLIENTS);
    }

    private static void clear(LevelAccessor level, BlockPos pos) {
        for (int up = 1; up <= CLEARANCE; up++) {
            var above = pos.above(up);
            var state = level.getBlockState(above);
            if (state.isAir()) {
                continue;
            }
            if (up > 1 && !SpringPool.ground(state) && !state.canBeReplaced() && !state.is(BlockTags.LEAVES) && !state.is(BlockTags.FLOWERS)) {
                break;
            }
            set(level, above, Blocks.AIR.defaultBlockState());
        }
    }

    private static BlockState stone(RandomSource random) {
        return (switch (random.nextInt(8)) {
            case 0, 1, 2 -> Blocks.MOSSY_STONE_BRICKS;
            case 3, 4 -> Blocks.STONE_BRICKS;
            case 5 -> Blocks.CRACKED_STONE_BRICKS;
            case 6 -> Blocks.MOSSY_COBBLESTONE;
            default -> Blocks.COBBLESTONE;
        }).defaultBlockState();
    }

    private static BlockState bed(RandomSource random) {
        return (switch (random.nextInt(5)) {
            case 0, 1 -> Blocks.GRAVEL;
            case 2 -> Blocks.COBBLESTONE;
            case 3 -> Blocks.MOSSY_COBBLESTONE;
            default -> Blocks.STONE;
        }).defaultBlockState();
    }

    private static int eighth(double dx, double dz) {
        return Math.floorMod((int) Math.round(Math.atan2(dz, dx) / (Math.PI / 4)), 8);
    }

    /** Lays the paving, the basin and the rill, stands the head in the middle and leaves the record of the water with the chunk. */
    static StreamChunk build(LevelAccessor level, Site site, SpringSource source, RandomSource random) {
        var head = site.head();
        var chunk = new ChunkPos(head);
        int surface = head.getY() - 2;
        Map<Long, StreamChunk.Water> water = new HashMap<>();
        for (int dx = -REACH; dx <= REACH; dx++) {
            for (int dz = -REACH; dz <= REACH; dz++) {
                double distance = Math.hypot(dx, dz);
                if (distance > PAVING) {
                    continue;
                }
                var pos = new BlockPos(head.getX() + dx, surface, head.getZ() + dz);
                clear(level, pos);
                if (distance >= BASIN) {
                    var ground = level.getBlockState(pos);
                    if (!(SpringPool.ground(ground) && random.nextInt(4) == 0)) {
                        set(level, pos, stone(random));
                    }
                    continue;
                }
                set(level, pos.below(), stone(random));
                boolean beside = Math.abs(dx) + Math.abs(dz) == 1;
                if (dx != 0 || dz != 0) {
                    add(water, new StreamChunk.Water(pos.getX() & 15, pos.getZ() & 15, surface - 1, surface, beside ? head.getY() : surface,
                        eighth(dx, dz), 8, 0));
                }
            }
        }
        rill(level, chunk, site, surface, water, random);
        set(level, head.below(), Blocks.MOSSY_COBBLESTONE.defaultBlockState());
        set(level, head.below(2), Blocks.STONE_BRICKS.defaultBlockState());
        add(water, new StreamChunk.Water(head.getX() & 15, head.getZ() & 15, head.getY() - 1, head.getY(), head.getY(), HotStreamBlock.STILL, 8, 0));
        for (var column : water.values()) {
            for (int y = column.floor() + 1; y <= column.top(); y++) {
                var pos = new BlockPos(chunk.getMinBlockX() + column.x(), y, chunk.getMinBlockZ() + column.z());
                if (!pos.equals(head)) {
                    set(level, pos, column.state(y).orElseThrow());
                }
            }
        }
        set(level, head, HSBlocks.ARTESIAN_WELL.get().defaultBlockState().setValue(ArtesianWellBlock.FLOWING, true));
        double kelvin = source.data().sourceKelvin();
        int flow = source.artesianFlow();
        var record = new StreamChunk(List.of(new StreamChunk.Reach(kelvin, flow, source.data()),
            new StreamChunk.Reach(Math.max(kelvin - COOLING, Math.min(kelvin, 298.15)), flow, source.data())),
            water.values().stream().mapToLong(StreamChunk.Water::packed).sorted().toArray());
        level.getChunk(chunk.x, chunk.z).setData(HSAttachments.STREAM.get(), record);
        return record;
    }

    private static void add(Map<Long, StreamChunk.Water> water, StreamChunk.Water column) {
        water.put(ChunkPos.asLong(column.x(), column.z()), column);
    }

    /** A narrow stream from the basin down the ground, as far as the chunk goes, ending in wet gravel. */
    private static void rill(LevelAccessor level, ChunkPos chunk, Site site, int surface, Map<Long, StreamChunk.Water> water, RandomSource random) {
        var out = site.out();
        var across = out.getClockWise();
        var course = new ArrayList<BlockPos>();
        double phase = random.nextDouble() * Math.PI * 2;
        int level0 = surface;
        int sideways = 0;
        for (int step = 3; step <= 11; step++) {
            int wanted = (int) Math.round(1.3 * Math.sin(phase + step * .7) * Mth.clamp((step - 3) / 3.0, 0, 1));
            int next = sideways + Integer.signum(wanted - sideways);
            var pos = site.head().relative(out, step).relative(across, next).atY(level0);
            if (!inside(chunk, pos.relative(out)) || !inside(chunk, pos.relative(across)) || !inside(chunk, pos.relative(across, -1))) {
                break;
            }
            int ground = top(level, pos.getX(), pos.getZ());
            if (!SpringPool.ground(level.getBlockState(pos.atY(ground))) || ground > level0 + 2 || ground < level0 - 2) {
                break;
            }
            int fall = Math.max(0, level0 - ground);
            if (next != sideways) {
                // Keep the bed joined where it steps aside.
                var joint = site.head().relative(out, step).relative(across, sideways).atY(level0);
                if (!inside(chunk, joint)) {
                    break;
                }
                course.add(joint);
                flow(level, water, joint, level0, level0, eighth(across.getStepX() * (next - sideways), across.getStepZ() * (next - sideways)), random);
            }
            sideways = next;
            flow(level, water, pos, level0 - fall, level0, eighth(out.getStepX(), out.getStepZ()), random);
            course.add(pos.atY(level0 - fall));
            level0 -= fall;
        }
        for (var pos : course) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    var bank = pos.offset(dx, 0, dz);
                    if (inside(chunk, bank) && !water.containsKey(ChunkPos.asLong(bank.getX() & 15, bank.getZ() & 15))) {
                        bank(level, bank, random);
                    }
                }
            }
        }
    }

    private static void flow(LevelAccessor level, Map<Long, StreamChunk.Water> water, BlockPos pos, int surface, int top, int direction, RandomSource random) {
        clear(level, pos.atY(surface));
        set(level, pos.atY(surface - 1), bed(random));
        add(water, new StreamChunk.Water(pos.getX() & 15, pos.getZ() & 15, surface - 1, surface, top, direction, 7, 1));
    }

    private static void bank(LevelAccessor level, BlockPos bank, RandomSource random) {
        if (!level.getBlockState(bank).blocksMotion()) {
            set(level, bank, bed(random));
            if (!level.getBlockState(bank.below()).blocksMotion()) {
                set(level, bank.below(), Blocks.STONE.defaultBlockState());
            }
        } else if (random.nextInt(3) == 0 && SpringPool.ground(level.getBlockState(bank)) && level.getBlockState(bank.above()).isAir()) {
            set(level, bank, bed(random));
        }
    }

    private static boolean inside(ChunkPos chunk, BlockPos pos) {
        return new ChunkPos(pos).equals(chunk);
    }
}
