package net.createhotsprings.bath;

import java.util.ArrayList;
import java.util.List;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.registry.HSBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Trace the upper air layer first. A low doorway does not empty a pocket of warm air. */
public final class SteamRoom {
    /** The panes that fog: the glass of all mods and what a data pack adds. */
    public static final TagKey<Block> FOGGING_GLASS = TagKey.create(Registries.BLOCK, CreateHotSprings.id("fogging_glass"));
    private static final SteamRoom OPEN = new SteamRoom(new LongOpenHashSet(0), 0, List.of(), new long[0]);
    private static final Direction[] AROUND = Direction.values();

    private final LongOpenHashSet lookup;
    private final long[] cells;
    private final int ceiling;
    private final List<Pane> panes;
    private final long[] roofed;

    /** A face of a glass block that looks into the room. */
    public record Pane(BlockPos pos, Direction side) {
    }

    private SteamRoom(LongOpenHashSet lookup, int ceiling, List<Pane> panes, long[] roofed) {
        this.panes = panes;
        this.roofed = roofed;
        this.lookup = lookup;
        this.cells = lookup.toLongArray();
        this.ceiling = ceiling;
    }

    /** The air of the room, as packed positions. Empty when the vapour gets away. */
    public long[] cells() {
        return cells;
    }

    public int ceiling() {
        return ceiling;
    }

    /** The glass around the room, from the inside only: never the far side of a window, nor the windows of the next room. */
    public List<Pane> panes() {
        return panes;
    }

    /** The air right below the ceiling, as packed positions. */
    public long[] roofed() {
        return roofed;
    }

    public boolean contains(BlockPos pos) {
        return lookup.contains(pos.asLong());
    }

    private static boolean air(Level level, BlockPos pos) {
        return air(level, pos, level.getBlockState(pos));
    }

    private static boolean air(Level level, BlockPos pos, BlockState state) {
        return state.getFluidState().isEmpty() && state.getCollisionShape(level, pos).isEmpty();
    }

    public static SteamRoom survey(Level level, BlockPos start) {
        if (!level.hasChunkAt(start) || !air(level, start)) {
            return OPEN;
        }
        var top = start;
        while (air(level, top.above())) {
            top = top.above();
            if (top.getY() - start.getY() >= 16) {
                return OPEN;
            }
        }
        var seen = new LongOpenHashSet();
        var walls = new LongOpenHashSet();
        var glass = new LongOpenHashSet();
        var panes = new ArrayList<Pane>();
        var roofed = new LongArrayList();
        var queue = new LongArrayList();
        queue.add(top.asLong());
        seen.add(top.asLong());
        int ceiling = top.getY();
        var next = new BlockPos.MutableBlockPos();
        for (int head = 0; head < queue.size(); head++) {
            long cell = queue.getLong(head);
            int y = BlockPos.getY(cell);
            for (var direction : AROUND) {
                next.set(cell).move(direction);
                long key = next.asLong();
                if (next.getY() < start.getY() || seen.contains(key)) {
                    continue;
                }
                if (walls.contains(key)) {
                    if (glass.contains(key)) {
                        panes.add(new Pane(next.immutable(), direction.getOpposite()));
                    }
                    if (direction == Direction.UP) {
                        roofed.add(cell);
                    }
                    continue;
                }
                if (!level.hasChunkAt(next)) {
                    return OPEN;
                }
                var state = level.getBlockState(next);
                if (state.is(HSBlocks.VENTILATION_FAN.get()) && state.getValue(DirectionalBlock.FACING) == direction.getOpposite()
                        && y >= top.getY() - 1 && direction != Direction.DOWN) {
                    return OPEN;
                }
                if (!air(level, next, state)) {
                    if (!state.is(HSBlocks.VENTILATION_FAN.get())) {
                        walls.add(key);
                        if (state.is(FOGGING_GLASS)) {
                            glass.add(key);
                            panes.add(new Pane(next.immutable(), direction.getOpposite()));
                        }
                        if (direction == Direction.UP) {
                            roofed.add(cell);
                        }
                    }
                    continue;
                }
                // Below the upper two layers, descend only inside the traced footprint.
                if (next.getY() < top.getY() - 1 && direction != Direction.DOWN) {
                    continue;
                }
                if (seen.size() >= 4096 || next.getY() - start.getY() >= 16
                        || Math.abs(next.getX() - start.getX()) > 32 || Math.abs(next.getZ() - start.getZ()) > 32) {
                    return OPEN;
                }
                ceiling = Math.max(ceiling, next.getY());
                seen.add(key);
                queue.add(key);
            }
        }
        return new SteamRoom(seen, ceiling, List.copyOf(panes), roofed.toLongArray());
    }

    /** The steam that a closed room over water of {@code celsius} ends up with. */
    public static float settled(double celsius) {
        float heat = Mth.clamp((float) (celsius - 25) / 30, 0, 1);
        return heat == 0 ? 0 : .45f + .55f * heat;
    }

    public static float advance(float density, double celsius, boolean vented) {
        float heat = Mth.clamp((float) (celsius - 25) / 30, 0, 1);
        if (vented || heat == 0) {
            return Math.max(0, density - (vented ? .1f : .035f));
        }
        return Mth.approach(density, settled(celsius), .045f * heat);
    }
}
