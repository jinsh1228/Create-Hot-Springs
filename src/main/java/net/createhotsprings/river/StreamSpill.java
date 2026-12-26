package net.createhotsprings.river;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;

import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.flow.Landing;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.fluids.FluidInteractionRegistry;

/**
 * How the water of a hot river runs on where someone has dug into its bed or its banks. It keeps the rules of ordinary water: it falls down holes,
 * spreads seven blocks over level ground, looks for the nearest edge, dries up where nothing feeds it and stands full between two full blocks.
 * The river as it was generated never moves, and it runs only into places that were opened later. Nothing is worked out until a block changes.
 * Water poured from a bucket runs on by the same rules, except that it never makes more of itself: when it is taken up, all of it is gone.
 */
public final class StreamSpill {
    /** Ticks between the steps of the water, as many as ordinary water takes. */
    public static final int STEP = 5;
    /** How far water on level ground looks for an edge to run to. */
    private static final int SLOPE = 4;
    private static final int NO_SLOPE = 1000;
    /** Ticks for which the baths near a chunk are remembered. */
    private static final int LOOK_AGAIN = 20;

    private record Baths(long until, List<BathSpoutBlockEntity> near) { }

    private static final Map<ServerLevel, Long2ObjectOpenHashMap<Baths>> BATHS = new WeakHashMap<>();

    private StreamSpill() { }

    /** Lava turns to stone where hot spring water touches it, as with ordinary water. */
    public static void registerInteractions() {
        for (var fluid : HSFluids.all()) {
            FluidInteractionRegistry.addInteraction(NeoForgeMod.LAVA_TYPE.value(), new FluidInteractionRegistry.InteractionInformation(fluid.type().get(),
                lava -> (lava.isSource() ? Blocks.OBSIDIAN : Blocks.COBBLESTONE).defaultBlockState()));
        }
    }

    private static boolean water(BlockState state) {
        return state.is(HSBlocks.HOT_STREAM.get());
    }

    private static BlockState spilled(int amount, boolean falling) {
        return HSBlocks.HOT_STREAM.get().defaultBlockState().setValue(HotStreamBlock.SPILLED, true).setValue(HotStreamBlock.AMOUNT, amount)
            .setValue(HotStreamBlock.FALLING, falling);
    }

    /** Whether water can run into a place that has none. That of a bath or a natural pool is no block, so it is asked for. */
    static boolean open(ServerLevel level, BlockPos pos) {
        if (level.isOutsideBuildHeight(pos) || !level.isLoaded(pos)) {
            return false;
        }
        var state = level.getBlockState(pos);
        return washable(state) && !bath(level, pos);
    }

    private static boolean washable(BlockState state) {
        if (state.isAir()) {
            return true;
        }
        return state.getFluidState().isEmpty() && !state.blocksMotion() && !state.hasBlockEntity()
            && !(state.getBlock() instanceof LiquidBlockContainer) && !(state.getBlock() instanceof DoorBlock) && !state.is(BlockTags.SIGNS)
            && !state.is(BlockTags.PORTALS) && !state.is(Blocks.LADDER) && !state.is(Blocks.SUGAR_CANE) && !state.is(Blocks.STRUCTURE_VOID);
    }

    private static boolean bath(ServerLevel level, BlockPos pos) {
        var known = BATHS.computeIfAbsent(level, ignored -> new Long2ObjectOpenHashMap<>());
        long now = level.getGameTime();
        long key = ChunkPos.asLong(pos);
        var baths = known.get(key);
        if (baths == null || baths.until() < now || baths.until() > now + LOOK_AGAIN) {
            known.values().removeIf(old -> old.until() < now);
            baths = new Baths(now + LOOK_AGAIN, Landing.around(level, new ChunkPos(key)));
            known.put(key, baths);
        }
        for (var bath : baths.near()) {
            if (Landing.contains(level, bath, pos)) {
                return true;
            }
        }
        return false;
    }

    /**
     * What the water around a place makes of the water in it, or null where it dries up.
     *
     * @param reach the water in it. What was poured is not fed by the river, which runs only into what was opened.
     */
    private static BlockState next(ServerLevel level, BlockPos pos, StreamChunk.Reach reach) {
        boolean poured = reach != null && reach.poured();
        int most = 0;
        int full = 0;
        for (var side : Direction.Plane.HORIZONTAL) {
            var beside = level.getBlockState(pos.relative(side));
            if (feeds(beside, poured)) {
                most = Math.max(most, HotStreamBlock.amount(beside));
                full += HotStreamBlock.full(beside) && !HotStreamBlock.poured(beside) ? 1 : 0;
            }
        }
        if (full >= 2 && level.getGameRules().getBoolean(GameRules.RULE_WATER_SOURCE_CONVERSION)) {
            var below = level.getBlockState(pos.below());
            if (below.isSolid() || HotStreamBlock.full(below)) {
                return spilled(8, false);
            }
        }
        if (feeds(level.getBlockState(pos.above()), poured)) {
            return spilled(8, true);
        }
        return most > 1 ? spilled(most - 1, false) : null;
    }

    private static boolean feeds(BlockState water, boolean poured) {
        return water(water) && !(poured && HotStreamBlock.river(water));
    }

    /** Whether a bucketful of hot spring water can be put at a place, unless it lies in a bath. */
    public static boolean takes(Level level, BlockPos pos) {
        if (level.isOutsideBuildHeight(pos) || !level.isLoaded(pos) || recorded(level, pos) != null) {
            return false;
        }
        var state = level.getBlockState(pos);
        if (water(state)) {
            return !HotStreamBlock.full(state);
        }
        return washable(state) || state.getBlock() instanceof LiquidBlock && !state.getFluidState().isSource();
    }

    /** Puts a bucketful of water at a place that {@link #takes} it. */
    public static void pour(ServerLevel level, BlockPos pos, StreamChunk.Reach water) {
        wash(level, pos);
        // The clients have to know the water before they see it.
        SpillChunk.pour(level, pos, water);
        level.setBlockAndUpdate(pos, spilled(8, false).setValue(HotStreamBlock.POURED, true));
    }

    /** Takes up the water that was poured at a place, and with it all that has run from there. */
    public static Optional<StreamChunk.Reach> take(ServerLevel level, BlockPos pos) {
        var water = HotStreamBlock.poured(level.getBlockState(pos)) ? HotStreams.reach(level, pos) : Optional.<StreamChunk.Reach>empty();
        if (water.isPresent()) {
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        }
        return water;
    }

    private static void wash(ServerLevel level, BlockPos pos) {
        var washed = level.getBlockState(pos);
        if (!washed.isAir()) {
            Block.dropResources(washed, level, pos);
        }
    }

    /**
     * A block beside or under the river as it was generated has gone. Where a plant or snow went there was a gap already, and the river was
     * generated so that it does not run out of it.
     *
     * @param gone what was there, or air where a command has cleared the place and nobody knows
     */
    static void opened(ServerLevel level, BlockPos river, BlockPos at, Block gone) {
        if (gone == HSBlocks.HOT_STREAM.get()) {
            // It was open before. Where the river ran there it is marked already.
            return;
        }
        var before = gone.defaultBlockState();
        if (at.getY() > river.getY() || !before.isAir() && washable(before) || !open(level, at) || recorded(level, at) != null) {
            return;
        }
        // The mark is saved, so that the river finds the place again however often it is closed.
        StreamChunk.at(level, river).flatMap(water -> water.reach(river)).ifPresent(reach -> SpillChunk.mark(level, at, reach));
    }

    /** What of the river belongs at a place, or null. */
    static BlockState recorded(Level level, BlockPos pos) {
        return StreamChunk.at(level, pos).flatMap(water -> water.column(pos.getX(), pos.getZ())).flatMap(column -> column.state(pos.getY())).orElse(null);
    }

    /** The river itself: runs into what was opened beside and below it. */
    static void leave(ServerLevel level, BlockPos river, BlockState state) {
        if (state.getValue(HotStreamBlock.FALLING)) {
            return;
        }
        var reach = StreamChunk.at(level, river).flatMap(water -> water.reach(river)).orElse(null);
        if (reach == null) {
            return;
        }
        for (var side : Direction.values()) {
            var beside = river.relative(side);
            if (side != Direction.UP && open(level, beside) && SpillChunk.at(level, beside).flatMap(spill -> spill.reach(beside))
                .filter(mark -> !mark.poured()).isPresent()) {
                flow(level, beside, side == Direction.DOWN ? spilled(8, true) : next(level, beside, reach), reach);
            }
        }
    }

    /** One step of water that has left the river. */
    static void step(ServerLevel level, BlockPos pos, BlockState state) {
        var reach = HotStreams.reach(level, pos).orElse(null);
        if (!HotStreamBlock.full(state)) {
            var now = next(level, pos, reach);
            if (now == null) {
                level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
                return;
            }
            if (now != state) {
                state = now;
                level.setBlockAndUpdate(pos, now);
            }
        }
        if (reach == null) {
            return;
        }
        var below = pos.below();
        if (open(level, below)) {
            flow(level, below, spilled(8, true), reach);
            int full = 0;
            for (var side : Direction.Plane.HORIZONTAL) {
                full += HotStreamBlock.full(level.getBlockState(pos.relative(side))) ? 1 : 0;
            }
            if (full >= 3) {
                spread(level, pos, state, reach);
            }
        } else if (HotStreamBlock.full(state) || !water(level.getBlockState(below))) {
            spread(level, pos, state, reach);
        }
    }

    private static void spread(ServerLevel level, BlockPos pos, BlockState state, StreamChunk.Reach reach) {
        if (HotStreamBlock.amount(state) < 2) {
            return;
        }
        int nearest = NO_SLOPE;
        var ways = new java.util.EnumMap<Direction, BlockPos>(Direction.class);
        var known = new Long2ByteOpenHashMap();
        for (var side : Direction.Plane.HORIZONTAL) {
            var beside = pos.relative(side);
            if (!passable(level, beside, known)) {
                continue;
            }
            int away = hole(level, beside, known) ? 0 : slope(level, beside, 1, side.getOpposite(), known);
            if (away < nearest) {
                ways.clear();
                nearest = away;
            }
            if (away <= nearest) {
                ways.put(side, beside);
            }
        }
        for (var beside : ways.values()) {
            if (open(level, beside)) {
                var water = next(level, beside, reach);
                if (water != null) {
                    flow(level, beside, water, reach);
                }
            }
        }
    }

    private static int slope(ServerLevel level, BlockPos pos, int gone, Direction back, Long2ByteOpenHashMap known) {
        int nearest = NO_SLOPE;
        for (var side : Direction.Plane.HORIZONTAL) {
            if (side == back) {
                continue;
            }
            var beside = pos.relative(side);
            if (!passable(level, beside, known)) {
                continue;
            }
            if (hole(level, beside, known)) {
                return gone;
            }
            if (gone < SLOPE) {
                nearest = Math.min(nearest, slope(level, beside, gone + 1, side.getOpposite(), known));
            }
        }
        return nearest;
    }

    /** Bits of what is known of a place: that it was looked at and what came of it, for running through it and for falling into it. */
    private static boolean passable(ServerLevel level, BlockPos pos, Long2ByteOpenHashMap known) {
        byte found = known.get(pos.asLong());
        if ((found & 1) == 0) {
            var state = level.getBlockState(pos);
            found |= (byte) (water(state) ? HotStreamBlock.full(state) ? 1 : 3 : open(level, pos) ? 3 : 1);
            known.put(pos.asLong(), found);
        }
        return (found & 2) != 0;
    }

    private static boolean hole(ServerLevel level, BlockPos pos, Long2ByteOpenHashMap known) {
        byte found = known.get(pos.asLong());
        if ((found & 4) == 0) {
            var below = pos.below();
            found |= (byte) (water(level.getBlockState(below)) || open(level, below) ? 12 : 4);
            known.put(pos.asLong(), found);
        }
        return (found & 8) != 0;
    }

    private static void flow(ServerLevel level, BlockPos pos, BlockState water, StreamChunk.Reach reach) {
        if (water == null) {
            return;
        }
        wash(level, pos);
        var river = recorded(level, pos);
        if (river != null) {
            restore(level, pos, river);
            return;
        }
        SpillChunk.mark(level, pos, reach);
        level.setBlockAndUpdate(pos, water);
    }

    /** Puts the river back where it was generated, from where it finds the places that were opened beside it. */
    static void restore(ServerLevel level, BlockPos pos, BlockState river) {
        level.setBlockAndUpdate(pos, river);
        level.scheduleTick(pos, river.getBlock(), STEP);
    }
}
