package net.createhotsprings.client;

import java.util.List;

import net.createhotsprings.bath.BathShape;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.bath.BathSpoutBlockEntity.SpillEdge;
import net.createhotsprings.flow.ChannelBlock;
import net.createhotsprings.flow.ChannelEntity;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.river.HotStreamBlock;
import net.minecraft.Util;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

/**
 * What a bath's renderer has looked up around it: the light on each column, the covers over them, the gates beside them and the walls that carry
 * mineral stains. A look holds for {@link ChannelEntity#LOOK_AGAIN} milliseconds instead of being taken anew in every frame, and places that
 * are not drawn are not looked at.
 */
final class BathView {
    private static final Direction[] SIDES = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
    private static final int COVERED = 16;

    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
    private BathShape shape;
    private int[] lights;
    private int[] heights;
    private byte[] marks;
    private long[] looks;
    private byte[] rivers;
    private boolean riversChanged;
    private final RiverMouth mouth = new RiverMouth();

    private List<SpillEdge> edges;
    private Stain[] stains;

    /** One stained wall cell. */
    static final class Stain {
        long looked;
        /** Bit n: the wall is flat n blocks below its top. */
        int flat;
        int topLight;
        int poolLight;
        int depth;
        float left;
        float right;
    }

    static BathView of(BathSpoutBlockEntity bath) {
        if (bath.drawnView instanceof BathView view) {
            return view;
        }
        var view = new BathView();
        bath.drawnView = view;
        return view;
    }

    void begin(BathShape now) {
        if (shape == now) {
            return;
        }
        shape = now;
        int size = now.columns().size();
        lights = new int[size];
        heights = new int[size];
        marks = new byte[size];
        looks = new long[size];
        rivers = new byte[size];
        riversChanged = true;
    }

    /** Looks at column {@code i} again if it is time to; {@code y} is the block its surface lies in. */
    void look(BathSpoutBlockEntity bath, int i, BlockPos column, int y) {
        long now = Util.getMillis();
        if (looks[i] != 0 && now - looks[i] < ChannelEntity.LOOK_AGAIN && heights[i] == y) {
            return;
        }
        looks[i] = now;
        heights[i] = y;
        var level = bath.getLevel();
        int found = bath.covered(column) ? COVERED : 0;
        int river = 0;
        if (found == 0) {
            for (int side = 0; side < SIDES.length; side++) {
                cursor.setWithOffset(column, SIDES[side]);
                var state = level.getBlockState(cursor);
                if (state.getBlock() instanceof ChannelBlock.Gate) {
                    found |= 1 << side;
                } else if (state.is(HSBlocks.HOT_STREAM.get()) && (!state.getValue(HotStreamBlock.FALLING)
                        || !level.getBlockState(cursor.above()).is(HSBlocks.HOT_STREAM.get()))) {
                    river |= 1 << side;
                }
            }
            lights[i] = LevelRenderer.getLightColor(level, cursor.set(column.getX(), y, column.getZ()));
        }
        marks[i] = (byte) found;
        if (rivers[i] != river) {
            rivers[i] = (byte) river;
            riversChanged = true;
        }
    }

    /** The places where the bath runs out into a river, as far as its columns were looked at. */
    RiverMouth mouth(BathSpoutBlockEntity bath) {
        if (riversChanged) {
            riversChanged = false;
            mouth.find(bath.getLevel(), shape, rivers, SIDES);
        }
        return mouth;
    }

    boolean covered(int i) {
        return (marks[i] & COVERED) != 0;
    }

    int light(int i) {
        return lights[i];
    }

    boolean gates(int i) {
        return (marks[i] & 15) != 0;
    }

    boolean gate(int i, Direction side) {
        for (int k = 0; k < SIDES.length; k++) {
            if (SIDES[k] == side) {
                return (marks[i] >> k & 1) != 0;
            }
        }
        return false;
    }

    static Direction[] sides() {
        return SIDES;
    }

    /** The {@code i}th of a bath's stained edges. */
    Stain stain(BathSpoutBlockEntity bath, List<SpillEdge> all, int i) {
        if (edges != all) {
            edges = all;
            stains = new Stain[all.size()];
        }
        var stain = stains[i];
        long now = Util.getMillis();
        if (stain != null && now - stain.looked < ChannelEntity.LOOK_AGAIN) {
            return stain;
        }
        var edge = all.get(i);
        var wall = edge.wall();
        if (stain == null) {
            stain = new Stain();
            stains[i] = stain;
            var left = edge.side().getOpposite().getCounterClockWise();
            double cx = wall.getX() + .5;
            double cz = wall.getZ() + .5;
            stain.left = MineralFilm.uneven(cx + left.getStepX() * .5, wall.getY(), cz + left.getStepZ() * .5);
            stain.right = MineralFilm.uneven(cx - left.getStepX() * .5, wall.getY(), cz - left.getStepZ() * .5);
        }
        stain.looked = now;
        var level = bath.getLevel();
        stain.flat = 0;
        if (!level.hasChunkAt(wall) || !flat(level, wall, 0)) {
            return stain;
        }
        stain.flat = 1;
        stain.topLight = LevelRenderer.getLightColor(level, cursor.setWithOffset(wall, 0, 1, 0));
        if (edge.other() != null) {
            return stain;
        }
        var pool = cursor.setWithOffset(wall, edge.side().getOpposite());
        stain.depth = bath.shape().depthAt(pool.getX(), pool.getZ());
        stain.poolLight = LevelRenderer.getLightColor(level, pool);
        for (int down = 1; down < Math.min(stain.depth, 32); down++) {
            if (flat(level, wall, down)) {
                stain.flat |= 1 << down;
            }
        }
        return stain;
    }

    private boolean flat(Level level, BlockPos wall, int down) {
        return MineralFilm.flat(level, cursor.setWithOffset(wall, 0, -down, 0));
    }
}
