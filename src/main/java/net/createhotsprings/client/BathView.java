package net.createhotsprings.client;

import java.util.List;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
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
import net.minecraft.world.level.ChunkPos;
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
    /** Which column stands where, once that was asked for. */
    private Long2IntOpenHashMap places;
    private final RiverMouth mouth = new RiverMouth();
    private float climate = Float.NaN;

    /** What of the bath stays on the graphics card. */
    final MineralFilm.Kept crust = new MineralFilm.Kept();
    final BathSpoutRenderer.Kept water = new BathSpoutRenderer.Kept();
    final Mesh frothMesh = new Mesh();
    long frothStep = Long.MIN_VALUE;
    float frothY = Float.NaN;
    int frothSubdiv;
    int frothHash;
    Object frothSprite;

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
        /** Whether the block has water on its other sides too, seen from the pool, and whether an outside corner is covered from a side. */
        boolean topLeft;
        boolean topRight;
        boolean topBehind;
        boolean topCovered;
        /** Whether another stained wall meets this one there, so that the crusts on the floor below would lie over each other. */
        boolean floorLeft;
        boolean floorRight;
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
        places = null;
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
                } else if (HotStreamBlock.river(state) && (!state.getValue(HotStreamBlock.FALLING)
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

    float climate(BathSpoutBlockEntity bath) {
        if (Float.isNaN(climate)) {
            climate = bath.getLevel().getBiome(bath.getBlockPos()).value().getBaseTemperature();
        }
        return climate;
    }

    /** The light at a corner of the blocks: that of all the columns meeting there, as far as they were looked at. */
    int cornerLight(int x, int z, int own) {
        if (places == null) {
            var columns = shape.columns();
            places = new Long2IntOpenHashMap(columns.size());
            places.defaultReturnValue(-1);
            for (int i = 0; i < columns.size(); i++) {
                places.put(ChunkPos.asLong(columns.get(i).getX(), columns.get(i).getZ()), i);
            }
        }
        int block = 0;
        int sky = 0;
        int count = 0;
        for (int dx = -1; dx <= 0; dx++) {
            for (int dz = -1; dz <= 0; dz++) {
                int i = places.get(ChunkPos.asLong(x + dx, z + dz));
                if (i >= 0 && looks[i] != 0 && !covered(i)) {
                    block += lights[i] & 0xFFFF;
                    sky += lights[i] >>> 16;
                    count++;
                }
            }
        }
        return count == 0 ? own : block / count | sky / count << 16;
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
        var shape = bath.shape();
        if (edge.other() != null) {
            stain.topCovered = false;
            for (var side : SIDES) {
                stain.topCovered |= wet(shape, wall, side);
            }
            return stain;
        }
        var left = edge.side().getOpposite().getCounterClockWise();
        stain.topLeft = wet(shape, wall, left);
        stain.topRight = wet(shape, wall, left.getOpposite());
        stain.topBehind = wet(shape, wall, edge.side());
        stain.floorLeft = meets(level, shape, wall, edge.side(), left);
        stain.floorRight = meets(level, shape, wall, edge.side(), left.getOpposite());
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

    private static boolean wet(BathShape shape, BlockPos wall, Direction side) {
        return shape.contains(wall.getX() + side.getStepX(), wall.getZ() + side.getStepZ());
    }

    private boolean meets(Level level, BathShape shape, BlockPos wall, Direction side, Direction end) {
        cursor.setWithOffset(wall, end.getStepX() - side.getStepX(), 0, end.getStepZ() - side.getStepZ());
        return !shape.contains(cursor.getX(), cursor.getZ()) && level.hasChunkAt(cursor) && MineralFilm.flat(level, cursor);
    }

    private boolean flat(Level level, BlockPos wall, int down) {
        return MineralFilm.flat(level, cursor.setWithOffset(wall, 0, -down, 0));
    }
}
