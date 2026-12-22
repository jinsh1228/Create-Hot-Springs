package net.createhotsprings.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import com.mojang.blaze3d.vertex.PoseStack;

import it.unimi.dsi.fastutil.floats.FloatArrayList;
import it.unimi.dsi.fastutil.ints.Int2ObjectMaps;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathShape;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.bath.BathWaterColor;
import net.createhotsprings.flow.ChannelEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * The surplus of a brimful bath or flume. The water crosses the top of the wall as a film, runs down every face where the ground drops, falls
 * free where there is nothing behind it, and spreads over the floor at the foot. All parts take how much runs from the nearest place on the
 * rim, so they meet without a seam and a tongue on the floor lies in front of the rivulets that feed it.
 *
 * <p>Only the shape of the surroundings is kept, looked at again every second; no water is simulated.
 */
final class Overflow {
    private static final ResourceLocation STILL = ResourceLocation.withDefaultNamespace("block/water_still");
    private static final ResourceLocation RIPPLE = CreateHotSprings.id("block/overflow_ripple");
    private static final ResourceLocation RUN = CreateHotSprings.id("block/overflow_run");
    private static final ResourceLocation FROTH = CreateHotSprings.id("block/stream_foam");
    private static final Map<BlockEntity, Overflow> CACHE = new WeakHashMap<>();

    /** Vertices along a block, close to the camera. */
    private static final int FINE = 8;
    private static final int REACH = 2;
    private static final int DEEPEST = 24;
    private static final int MAX_COLUMNS = 1600;
    /** Clear of the ground by more than the ripples are high. */
    private static final float LIFT = .022f;
    /** The height of the walls of a flume, and where the water inside them begins. */
    private static final float FLUME_RIM = .5625f;
    private static final float FLUME_INNER = .3125f;

    /** A straight piece of the edge the water comes over, in world coordinates. */
    private record Edge(double x0, double z0, double x1, double z1) {
        double squared(double x, double z) {
            return Mth.square(x - Mth.clamp(x, x0, x1)) + Mth.square(z - Mth.clamp(z, z0, z1));
        }
    }

    /** Ground the water can lie on. For every vertex: how far it is from the edge, and the place on the edge nearest to it. */
    private static final class Cell {
        final int x;
        final int z;
        final double top;
        /** Not ground but the surface of other water: what falls in there only froths. */
        final boolean water;
        float[] away;
        float[] fromX;
        float[] fromZ;
        float[] uneven;
        float nearest = Float.MAX_VALUE;
        int light;
        long lit = Long.MIN_VALUE;

        Cell(int x, int z, double top, boolean water) {
            this.x = x;
            this.z = z;
            this.top = top;
            this.water = water;
        }
    }

    /**
     * A face the water runs down, on one side of a column, cut into rows as deep as a piece of the texture lasts. No floor lies below it when
     * {@code bottom} is NaN. How far the thread at a vertex has torn does not change either.
     */
    private record Face(int x, int z, Direction side, double top, double bottom, float backed, boolean leftTurn, boolean rightTurn,
        float[] away, float[] fromX, float[] fromZ, float[] uneven, float[] depths, float[] along, float[] torn, int[] lights, long[] lit) {
        float drop() {
            return Double.isNaN(bottom) ? DEEPEST : (float) (top - bottom);
        }
    }

    /** Values of the drawing being worked out, one for each vertex. Only used on the render thread. */
    private static final int SIDE = FINE + 1;
    private static final float[] COVER = new float[SIDE * SIDE];
    private static final float[] SHINE = new float[SIDE * SIDE];
    private static final float[] FOAM = new float[SIDE * SIDE];
    private static final float[] RISE = new float[SIDE * SIDE];
    private static final float[] PRESENCE = new float[SIDE];
    private static final float[] SWELL = new float[SIDE];
    private static final float[] FACE_X = new float[SIDE * 2];
    private static final float[] FACE_Y = new float[SIDE * 2];
    private static final float[] FACE_Z = new float[SIDE * 2];
    private static final int[] FACE_COLOR = new int[SIDE * 2];
    /** How long a look at the light holds, in ticks. */
    private static final int LIGHT_HOLDS = 5;

    private final BathShape shape;
    private final double rim;
    /** How far from the edge the outer face of the wall lies. */
    private final int wall;
    private final List<Edge> edges = new ArrayList<>();
    private final Map<Long, Cell> cells = new HashMap<>();
    private final List<Face> faces = new ArrayList<>();
    /** Where the rim goes on but nothing runs over it any more (x, z in turn): the water dies away towards these places. */
    private final List<double[]> ends = new ArrayList<>();
    private final long built;
    /** How strongly it runs now: follows the rate slowly, so that it swells and dries up instead of appearing. */
    private float volume;
    private long seen = Long.MIN_VALUE;
    /** What was worked out for this tick, by its light. The frames until the next tick draw it again. */
    private Int2ObjectOpenHashMap<Mesh> meshes = new Int2ObjectOpenHashMap<>();

    private Overflow(BathShape shape, double rim, int wall, long built) {
        this.shape = shape;
        this.rim = rim;
        this.wall = wall;
        this.built = built;
    }

    // ---- What the water runs over ----

    private static long key(int x, int z) {
        return (long) x << 32 ^ z & 0xffffffffL;
    }

    private static Edge edge(int x, int z, Direction side) {
        double cx = x + .5 + .5 * side.getStepX();
        double cz = z + .5 + .5 * side.getStepZ();
        double ax = .5 * Math.abs(side.getStepZ());
        double az = .5 * Math.abs(side.getStepX());
        return new Edge(cx - ax, cz - az, cx + ax, cz + az);
    }

    private static Overflow around(BathSpoutBlockEntity spout, Level level, Overflow old) {
        var shape = spout.shape();
        var field = new Overflow(shape, spout.rimY(), 1, level.getGameTime());
        var bounds = shape.bounds();
        var pools = pools(level, spout, BlockPos.containing(bounds.minX, 0, bounds.minZ), BlockPos.containing(bounds.maxX, 0, bounds.maxZ));
        var queue = new ArrayDeque<Cell>();
        for (var column : shape.columns()) {
            for (var side : Direction.Plane.HORIZONTAL) {
                int x = column.getX() + side.getStepX();
                int z = column.getZ() + side.getStepZ();
                if (shape.contains(x, z)) {
                    continue;
                }
                field.edges.add(edge(column.getX(), column.getZ(), side));
                var turn = side.getClockWise();
                field.brim(level, pools, queue, x, z);
                field.brim(level, pools, queue, x + turn.getStepX(), z + turn.getStepZ());
                field.brim(level, pools, queue, x - turn.getStepX(), z - turn.getStepZ());
            }
        }
        field.spread(level, pools, queue);
        field.finish(level, null, old);
        return field;
    }

    /** The top of the wall, or whatever stands in its place at the height of the water. */
    private void brim(Level level, List<BathSpoutBlockEntity> pools, ArrayDeque<Cell> queue, int x, int z) {
        if (shape.contains(x, z) || cells.containsKey(key(x, z))) {
            return;
        }
        var cell = ground(level, pools, x, z, rim);
        if (cell != null && cell.top >= rim - .3) {
            cells.put(key(x, z), cell);
            queue.add(cell);
        }
    }

    private static Overflow around(ChannelEntity channel, Level level, List<Direction> sides, double rim, Overflow old) {
        var field = new Overflow(null, rim, 0, level.getGameTime());
        var at = channel.getBlockPos();
        var pools = pools(level, null, at, at);
        var queue = new ArrayDeque<Cell>();
        for (var side : sides) {
            field.edges.add(edge(at.getX(), at.getZ(), side));
            int x = at.getX() + side.getStepX();
            int z = at.getZ() + side.getStepZ();
            var cell = field.ground(level, pools, x, z, rim);
            if (cell != null && cell.top < rim - .02) {
                field.cells.putIfAbsent(key(x, z), cell);
                queue.add(cell);
            }
        }
        field.spread(level, pools, queue);
        // Other flumes that run over close by share the floor: each cell belongs to the nearest, and both measure from all their rims.
        var others = new ArrayList<Edge>();
        for (var near : BlockPos.betweenClosed(at.offset(-2 * REACH, 0, -2 * REACH), at.offset(2 * REACH, 0, 2 * REACH))) {
            if (near.equals(at) || !level.hasChunkAt(near) || !(level.getBlockEntity(near) instanceof ChannelEntity other) || other.spillRate() <= 0) {
                continue;
            }
            for (var side : ChannelRenderer.spillSides(other)) {
                var edge = edge(near.getX(), near.getZ(), side);
                others.add(edge);
                boolean first = near.asLong() < at.asLong();
                field.cells.values().removeIf(cell -> {
                    double own = field.nearest(cell.x + .5, cell.z + .5);
                    double its = edge.squared(cell.x + .5, cell.z + .5);
                    return its < own - 1e-6 || first && its < own + 1e-6;
                });
            }
        }
        field.edges.addAll(others);
        var back = channel.facing().getOpposite();
        if (!channel.slope() && level.getBlockEntity(at.relative(back)) instanceof ChannelEntity upstream && upstream.spillRate() <= 0) {
            for (var side : List.of(back.getClockWise(), back.getCounterClockWise())) {
                field.ends.add(new double[] { at.getX() + .5 + .5 * (back.getStepX() + side.getStepX()), at.getZ() + .5 + .5 * (back.getStepZ() + side.getStepZ()) });
            }
        }
        field.finish(level, channel, old);
        for (var side : sides) {
            field.face(level, at.getX(), at.getZ(), side, rim, sides);
        }
        return field;
    }

    private double nearest(double x, double z) {
        double best = Double.MAX_VALUE;
        for (var edge : edges) {
            best = Math.min(best, edge.squared(x, z));
        }
        return best;
    }

    /** Other baths close by, whose water the surplus may fall into. A Ponder scene has no chunks to look through. */
    private static List<BathSpoutBlockEntity> pools(Level level, BathSpoutBlockEntity self, BlockPos from, BlockPos to) {
        if (level != Minecraft.getInstance().level) {
            return List.of();
        }
        var found = new ArrayList<BathSpoutBlockEntity>();
        // The spout stands in the wall, which may lie in the next chunk.
        for (int cx = from.getX() - 16 >> 4; cx <= to.getX() + 16 >> 4; cx++) {
            for (int cz = from.getZ() - 16 >> 4; cz <= to.getZ() + 16 >> 4; cz++) {
                if (!level.hasChunk(cx, cz)) {
                    continue;
                }
                for (var entity : level.getChunk(cx, cz).getBlockEntities().values()) {
                    if (entity instanceof BathSpoutBlockEntity pool && pool != self && pool.shape().whole() && !pool.water().isEmpty()) {
                        found.add(pool);
                    }
                }
            }
        }
        return found;
    }

    private void spread(Level level, List<BathSpoutBlockEntity> pools, ArrayDeque<Cell> queue) {
        while (!queue.isEmpty()) {
            var from = queue.poll();
            if (from.water) {
                continue;
            }
            for (var side : Direction.Plane.HORIZONTAL) {
                int x = from.x + side.getStepX();
                int z = from.z + side.getStepZ();
                if (cells.containsKey(key(x, z)) || shape != null && shape.contains(x, z) || nearest(x + .5, z + .5) > Mth.square(wall + REACH)) {
                    continue;
                }
                var cell = ground(level, pools, x, z, from.top);
                if (cell != null) {
                    cells.put(key(x, z), cell);
                    queue.add(cell);
                }
            }
        }
    }

    /** What water at a height comes to rest on in a column, or null where a block stands in its way or nothing lies below. */
    private Cell ground(Level level, List<BathSpoutBlockEntity> pools, int x, int z, double height) {
        double surface = Double.NEGATIVE_INFINITY;
        for (var pool : pools) {
            double top = pool.shape().surface(pool.water().amount());
            if (top <= height + .02 && pool.shape().contains(x, z)) {
                surface = Math.max(surface, top);
            }
        }
        var cursor = new BlockPos.MutableBlockPos();
        for (int y = Mth.floor(height + .02); y >= Mth.floor(height) - DEEPEST; y--) {
            cursor.set(x, y, z);
            if (!level.hasChunkAt(cursor) || level.isOutsideBuildHeight(y)) {
                return null;
            }
            if (surface >= y) {
                return new Cell(x, z, surface, true);
            }
            var state = level.getBlockState(cursor);
            double top = cover(level, cursor);
            if (!state.getFluidState().isEmpty()) {
                double fluid = y + state.getFluidState().getHeight(level, cursor);
                if (fluid > y + top) {
                    return fluid > height + .02 ? null : new Cell(x, z, fluid, true);
                }
            }
            if (top > 0) {
                return y + top > height + .02 ? null : new Cell(x, z, y + top, false);
            }
        }
        return null;
    }

    /** The height of a block that fills its cell from side to side, 0 for one that water runs round. */
    private static double cover(Level level, BlockPos pos) {
        var box = level.getBlockState(pos).getCollisionShape(level, pos);
        if (box.isEmpty() || box.min(Direction.Axis.X) > .13 || box.max(Direction.Axis.X) < .87 || box.min(Direction.Axis.Z) > .13
            || box.max(Direction.Axis.Z) < .87) {
            return 0;
        }
        return box.max(Direction.Axis.Y);
    }

    private void finish(Level level, ChannelEntity channel, Overflow old) {
        boolean same = old != null && old.edges.equals(edges);
        for (var cell : cells.values()) {
            // The distances follow from the rim alone, not from what is built round it.
            var known = same ? old.cells.get(key(cell.x, cell.z)) : null;
            if (known != null) {
                cell.away = known.away;
                cell.fromX = known.fromX;
                cell.fromZ = known.fromZ;
                cell.uneven = known.uneven;
                cell.nearest = known.nearest;
                continue;
            }
            int n = SIDE;
            cell.away = new float[n * n];
            cell.uneven = new float[n * n];
            cell.fromX = new float[n * n];
            cell.fromZ = new float[n * n];
            var near = near(cell.x, cell.z);
            for (int i = 0; i < n; i++) {
                for (int j = 0; j < n; j++) {
                    measure(near, cell.x + (double) i / FINE, cell.z + (double) j / FINE, i * n + j, cell.away, cell.fromX, cell.fromZ);
                    cell.nearest = Math.min(cell.nearest, cell.away[i * n + j]);
                    cell.uneven[i * n + j] = uneven(cell.x + (double) i / FINE, cell.z + (double) j / FINE);
                }
            }
        }
        for (var cell : List.copyOf(cells.values())) {
            if (cell.water) {
                continue;
            }
            for (var side : Direction.Plane.HORIZONTAL) {
                if (!inside(cell.x + side.getStepX(), cell.z + side.getStepZ(), channel)) {
                    face(level, cell.x, cell.z, side, cell.top, List.of(Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST));
                }
            }
        }
    }

    private boolean inside(int x, int z, ChannelEntity channel) {
        return shape != null ? shape.contains(x, z) : channel.getBlockPos().getX() == x && channel.getBlockPos().getZ() == z;
    }

    private List<Edge> near(int x, int z) {
        double limit = Mth.square(Math.sqrt(nearest(x + .5, z + .5)) + 1.5);
        return edges.stream().filter(edge -> edge.squared(x + .5, z + .5) <= limit).toList();
    }

    private static void measure(List<Edge> near, double x, double z, int at, float[] away, float[] fromX, float[] fromZ) {
        double best = Double.MAX_VALUE;
        for (var edge : near) {
            double squared = edge.squared(x, z);
            if (squared < best) {
                best = squared;
                fromX[at] = (float) Mth.clamp(x, edge.x0, edge.x1);
                fromZ[at] = (float) Mth.clamp(z, edge.z0, edge.z1);
            }
        }
        away[at] = (float) Math.sqrt(best);
    }

    /** The drop from a cell to the next one on a side, if there is one. */
    private void face(Level level, int x, int z, Direction side, double top, List<Direction> open) {
        double drop = drop(level, x, z, side, top);
        // Beyond the base of a Ponder scene there is nothing for it to fall to.
        if (drop < .04 || drop > DEEPEST && level != Minecraft.getInstance().level) {
            return;
        }
        // How far down there is a wall behind it to run along.
        int y = Mth.ceil(top) - 1;
        float backed = (float) (top - y);
        var cursor = new BlockPos.MutableBlockPos();
        while (backed < Math.min(drop, DEEPEST) && level.hasChunkAt(cursor.set(x, --y, z)) && cover(level, cursor) > .99) {
            backed++;
        }
        var across = side.getClockWise();
        boolean left = open.contains(across.getOpposite()) && !inShape(x, z, across.getOpposite()) && drop(level, x, z, across.getOpposite(), top) >= .04;
        boolean right = open.contains(across) && !inShape(x, z, across) && drop(level, x, z, across, top) >= .04;
        float[] away = new float[SIDE];
        float[] fromX = new float[SIDE];
        float[] fromZ = new float[SIDE];
        float[] uneven = new float[SIDE];
        var near = near(x, z);
        for (int i = 0; i < SIDE; i++) {
            double s = (double) i / FINE - .5;
            double px = x + .5 + .5 * side.getStepX() + s * across.getStepX();
            double pz = z + .5 + .5 * side.getStepZ() + s * across.getStepZ();
            measure(near, px, pz, i, away, fromX, fromZ);
            uneven[i] = uneven(px, pz);
        }
        boolean endless = drop > DEEPEST;
        float deep = (float) Math.min(drop, DEEPEST);
        // Rows end where the texture does: eight to a tile. The first is cut finer, to round the lip.
        var depths = new FloatArrayList();
        var along = new FloatArrayList();
        depths.add(0);
        along.add(0);
        float down = 0;
        for (int row = 0; down < deep; row++) {
            float size = .25f * speed(down - backed);
            float part = Math.min(1, (deep - down) / size);
            if (row == 0) {
                for (float cut : new float[] { .1f, .3f }) {
                    if (cut < part) {
                        depths.add(cut * size);
                        along.add(cut);
                    }
                }
            }
            down = part < 1 ? deep : down + size;
            depths.add(down);
            along.add(row + part);
        }
        int rows = depths.size();
        float[] torn = new float[rows * SIDE];
        for (int r = 0; r < rows; r++) {
            float free = depths.getFloat(r) - backed;
            for (int i = 0; free > .3f && i < SIDE; i++) {
                double s = (double) i / FINE - .5;
                // By the place along the wall in the world, so that the threads go on from block to block.
                double place = side.getAxis() == Direction.Axis.X ? z + .5 + s * across.getStepZ() : x + .5 + s * across.getStepX();
                torn[r * SIDE + i] = smooth((free - .3f) / 5)
                    * smooth(((float) StreamFilm.noise(place * 3.4, side.ordinal() * 11.3, depths.getFloat(r) * .12 + 40) - .25f) / .4f);
            }
        }
        faces.add(new Face(x, z, side, top, endless ? Double.NaN : top - drop, backed, left, right, away, fromX, fromZ, uneven,
            depths.toFloatArray(), along.toFloatArray(), torn, new int[rows], new long[] { Long.MIN_VALUE }));
    }

    private boolean inShape(int x, int z, Direction side) {
        return shape != null && shape.contains(x + side.getStepX(), z + side.getStepZ());
    }

    private double drop(Level level, int x, int z, Direction side, double top) {
        var next = cells.get(key(x + side.getStepX(), z + side.getStepZ()));
        if (next == null) {
            next = ground(level, List.of(), x + side.getStepX(), z + side.getStepZ(), top);
        }
        if (next != null) {
            return top - next.top;
        }
        // Either a block stands there, or it falls out of sight.
        var cursor = new BlockPos.MutableBlockPos(x + side.getStepX(), Mth.floor(top + .02), z + side.getStepZ());
        for (int i = 0; i < 2; i++, cursor.move(Direction.DOWN)) {
            if (!level.hasChunkAt(cursor) || cover(level, cursor) > 0) {
                return 0;
            }
        }
        return DEEPEST + 1;
    }

    // ---- How much runs where ----

    /** Slow swells along the rim, 0 to 1. */
    private static float swell(float x, float z, float time) {
        return Mth.clamp(.5f + .27f * Mth.sin(1.1f * x + 1.4f * z - .55f * time) + .17f * Mth.sin(2.3f * x - 1.9f * z + .43f * time + 2)
            + .12f * Mth.sin(4.1f * x + 3.7f * z - .8f * time + 4.1f), 0, 1);
    }

    /**
     * How much of the sheet there is at a place on the rim: a small surplus breaks into rivulets, a large one covers it all. Where it dies away,
     * {@code ragged} (0 to 1) draws its edge back, so that it does not end along a straight line.
     */
    private float presence(float x, float z, float swell, float ragged) {
        float presence = Mth.clamp(volume / .1f, 0, 1) * smooth((swell - .4f + 1.25f * volume) / .3f);
        for (var end : ends) {
            presence *= smooth(((float) Math.sqrt(Mth.square(x - end[0]) + Mth.square(z - end[1])) - .3f * ragged) / .55f);
        }
        return presence;
    }

    private static float ragged(float depth, float time) {
        return .5f + .3f * Mth.sin(5.3f * depth - 1.1f * time) + .2f * Mth.sin(11.7f * depth - 1.9f * time + 2);
    }

    private static float smooth(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    /** An uneven shore, not a circle: the ground leads the water a little farther here and there. */
    private static float uneven(double x, double z) {
        return (float) (StreamFilm.noise(x * 1.7, 3, z * 1.7) - .5 + .5 * (StreamFilm.noise(x * 4.3, 9, z * 4.3) - .5));
    }

    /** How far from the wall the film on the floor goes. */
    private float reach(float swell, float presence, float uneven) {
        return (.25f + 1.5f * volume) * (.6f + .5f * swell) * presence + .45f * uneven * Math.min(1, volume * 3);
    }

    // ---- Drawing ----

    /** Everything one drawing needs. */
    private record Frame(Level level, Int2ObjectOpenHashMap<Mesh> meshes, BlockPos origin, int color, float time, TextureAtlasSprite still,
        TextureAtlasSprite ripple, TextureAtlasSprite run, TextureAtlasSprite froth) {
        /** At a place in the space of the block that owns the water. */
        void vertex(float x, float y, float z, int argb, TextureAtlasSprite sprite, float u, float v, int light) {
            var mesh = meshes.get(light);
            if (mesh == null) {
                meshes.put(light, mesh = new Mesh());
            }
            mesh.addVertex(x, y, z).setColor(argb).setUv(sprite.getU(u), sprite.getV(v)).setNormal(0, 1, 0);
        }

        int light(int x, double y, int z) {
            return LevelRenderer.getLightColor(level, new BlockPos(x, Mth.floor(y + .1), z));
        }
    }

    static void bath(BathSpoutBlockEntity spout, PoseStack pose, MultiBufferSource buffers) {
        var level = spout.getLevel();
        int rate = spout.spillRate();
        var field = CACHE.get(spout);
        int count = rate > 0 ? spout.spillEdges().size() : 0;
        if (field == null && count == 0) {
            return;
        }
        boolean stale = field == null || field.shape != spout.shape() || field.rim != spout.rimY() || Math.abs(level.getGameTime() - field.built) > 20;
        if (stale) {
            if (!spout.shape().whole() || spout.shape().columns().size() > MAX_COLUMNS) {
                CACHE.remove(spout);
                return;
            }
            field = renew(spout, field, around(spout, level, field));
        }
        // The surplus is shared along the whole rim: a long one runs thin, a short one thick.
        float target = count == 0 ? 0 : Mth.sqrt(Math.min(1, Math.max(2f, 3f * rate / count) / 50));
        int color = spout.shape().muddy() ? 0xED967E69 : BathWaterColor.of(spout.water());
        field.draw(spout, level, target, color, pose, buffers, null, 0);
    }

    static void flume(ChannelEntity channel, PoseStack pose, MultiBufferSource buffers, float water, int color) {
        var level = channel.getLevel();
        int rate = channel.spillRate();
        var field = CACHE.get(channel);
        if (field == null && rate == 0) {
            return;
        }
        var sides = ChannelRenderer.spillSides(channel);
        double rim = channel.getBlockPos().getY() + FLUME_RIM + channel.outletOffset();
        if (field == null || field.rim != rim || Math.abs(level.getGameTime() - field.built) > 20) {
            field = renew(channel, field, around(channel, level, sides, rim, field));
        }
        field.draw(channel, level, rate == 0 ? 0 : Mth.sqrt(Math.min(1, rate / 50f)), color, pose, buffers, sides,
            channel.getBlockPos().getY() + water);
    }

    private static Overflow renew(BlockEntity owner, Overflow old, Overflow next) {
        if (old != null) {
            next.volume = old.volume;
            next.seen = old.seen;
            next.meshes = old.meshes;
        }
        CACHE.put(owner, next);
        return next;
    }

    private void draw(BlockEntity owner, Level level, float target, int color, PoseStack pose, MultiBufferSource buffers,
        List<Direction> flume, double inner) {
        long now = level.getGameTime();
        if (now != seen) {
            float passed = seen == Long.MIN_VALUE ? .05f : Mth.clamp((now - seen) / 20f, 0, .25f);
            seen = now;
            volume = target > volume ? Math.min(target, volume + .9f * passed) : Math.max(target, volume - .45f * passed);
            meshes.values().forEach(Mesh::clear);
            if (volume <= 0) {
                if (target == 0) {
                    CACHE.remove(owner);
                }
                return;
            }
            work(owner, level, color, flume, inner);
        }
        var out = level == Minecraft.getInstance().level ? buffers.getBuffer(RenderType.translucent()) : BathSpoutRenderer.translucent(buffers);
        for (var entry : Int2ObjectMaps.fastIterable(meshes)) {
            entry.getValue().draw(pose.last(), out, entry.getIntKey());
        }
    }

    /** All vertices for this tick, in the space of the block that owns the water. */
    private void work(BlockEntity owner, Level level, int color, List<Direction> flume, double inner) {
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        var frame = new Frame(level, meshes, owner.getBlockPos(), color, (level.getGameTime() % 24000) / 20f, atlas.apply(STILL), atlas.apply(RIPPLE),
            atlas.apply(RUN), atlas.apply(FROTH));
        var eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        boolean world = level == Minecraft.getInstance().level;
        for (var cell : cells.values()) {
            double far = world ? eye.distanceToSqr(cell.x + .5, cell.top, cell.z + .5) : 0;
            if (far < 96 * 96) {
                film(frame, cell, far < 14 * 14 ? 1 : far < 32 * 32 ? 2 : 4);
            }
        }
        for (var face : faces) {
            double far = world ? eye.distanceToSqr(face.x + .5, eye.y, face.z + .5) : 0;
            if (far < 96 * 96) {
                curtain(frame, face, far < 24 * 24 ? 1 : 2);
            }
        }
        if (flume != null) {
            for (var side : flume) {
                brim(frame, owner.getBlockPos(), side, side.getAxis() != flume.getFirst().getAxis(), inner);
            }
        }
    }

    /** Thin water lets more of the ground through than a full bath, but never disappears. */
    private static int body(int color, float amount) {
        float alpha = .3f + .62f * FastColor.ARGB32.alpha(color) / 255;
        return FastColor.ARGB32.color(Math.round(255 * Mth.clamp(alpha * amount, 0, 1)), FastColor.ARGB32.lerp(.12f, color, 0xFFFFFFFF));
    }

    private static int glint(int color, float amount) {
        return FastColor.ARGB32.color(Math.round(255 * Mth.clamp(amount, 0, 1)), FastColor.ARGB32.lerp(.72f, color, 0xFFFFFFFF));
    }

    private void film(Frame frame, Cell cell, int step) {
        // The water cannot come this far now, however uneven the ground is.
        if (cell.nearest - wall > (.25f + 1.5f * volume) * 1.1f + .34f) {
            return;
        }
        int n = SIDE;
        float fallen = (float) (rim - cell.top);
        float force = smooth((fallen - .15f) / 1.6f);
        float most = 0;
        for (int i = 0; i < n; i += step) {
            for (int j = 0; j < n; j += step) {
                int at = i * n + j;
                float beyond = cell.away[at] - wall;
                float swell = swell(cell.fromX[at], cell.fromZ[at], frame.time);
                float presence = presence(cell.fromX[at], cell.fromZ[at], swell, .5f);
                float uneven = cell.uneven[at];
                float left = reach(swell, presence, uneven) - beyond;
                float wet = beyond <= .001f ? presence : Math.min(presence, smooth(left / .2f));
                COVER[at] = cell.water ? 0 : wet;
                // The edge of the water bulges and catches the light; behind it, low waves run outwards.
                float shore = beyond <= .001f ? 0 : smooth(left / .1f) * (1 - smooth((left - .1f) / .16f));
                float wave = .5f + .5f * Mth.sin(cell.away[at] * 8.5f + 5 * uneven - frame.time * 4.6f);
                SHINE[at] = COVER[at] * (.38f + .3f * wave * wave + .35f * shore);
                FOAM[at] = force * presence * (1 - smooth((beyond - .04f) / (.2f + .3f * force * (.6f + .8f * volume)))) * (.75f + .5f * uneven);
                RISE[at] = LIFT + wet * .006f * (wave - .5f);
                most = Math.max(most, Math.max(COVER[at], FOAM[at]));
            }
        }
        if (most < .02f) {
            return;
        }
        long now = frame.level.getGameTime();
        if (now < cell.lit || now - cell.lit >= LIGHT_HOLDS || cell.lit == Long.MIN_VALUE) {
            cell.light = frame.light(cell.x, cell.top, cell.z);
            cell.lit = now;
        }
        layer(frame, cell, step, frame.still, COVER, 0, 0);
        layer(frame, cell, step, frame.ripple, SHINE, .003f, 1);
        layer(frame, cell, step, frame.froth, FOAM, .006f, 2);
    }

    /** One layer of a cell; its texture goes on over two blocks and into the next cell. */
    private static void layer(Frame frame, Cell cell, int step, TextureAtlasSprite sprite, float[] amount, float above, int kind) {
        for (int i = 0; i < FINE; i += step) {
            for (int j = 0; j < FINE; j += step) {
                if (amount[i * SIDE + j] + amount[i * SIDE + j + step] + amount[(i + step) * SIDE + j] + amount[(i + step) * SIDE + j + step] < .03f) {
                    continue;
                }
                point(frame, cell, sprite, amount, above, kind, i, j);
                point(frame, cell, sprite, amount, above, kind, i, j + step);
                point(frame, cell, sprite, amount, above, kind, i + step, j + step);
                point(frame, cell, sprite, amount, above, kind, i + step, j);
            }
        }
    }

    private static void point(Frame frame, Cell cell, TextureAtlasSprite sprite, float[] amount, float above, int kind, int i, int j) {
        int at = i * SIDE + j;
        float s = (float) i / FINE;
        float t = (float) j / FINE;
        int color = kind == 0 ? body(frame.color, amount[at]) : glint(frame.color, amount[at]);
        frame.vertex(cell.x - frame.origin.getX() + s, (float) (cell.top - frame.origin.getY()) + RISE[at] + above, cell.z - frame.origin.getZ() + t, color,
            sprite, kind == 0 ? s : ((cell.x & 1) + s) / 2, kind == 0 ? t : ((cell.z & 1) + t) / 2, cell.light);
    }

    /** The film over the wall of a flume: up out of the water inside, then level to the outer edge. */
    private void brim(Frame frame, BlockPos at, Direction side, boolean between, double inner) {
        var across = side.getClockWise();
        int light = frame.light(at.getX(), rim, at.getZ());
        float half = between ? FLUME_INNER : .5f;
        float[] outs = { FLUME_INNER - .01f, FLUME_INNER + .03f, .5f };
        double[] heights = { inner, rim + LIFT, rim + LIFT };
        for (int c = 0; c < FINE; c++) {
            float s0 = Mth.lerp((float) c / FINE, -half, half);
            float s1 = Mth.lerp((c + 1f) / FINE, -half, half);
            for (int r = 0; r < 2; r++) {
                float[] ss = { s0, s1, s1, s0 };
                int[] rs = { r, r, r + 1, r + 1 };
                for (int layer = 0; layer < 2; layer++) {
                    for (int k = 0; k < 4; k++) {
                        double x = at.getX() + .5 + outs[rs[k]] * side.getStepX() + ss[k] * across.getStepX();
                        double z = at.getZ() + .5 + outs[rs[k]] * side.getStepZ() + ss[k] * across.getStepZ();
                        float rimX = (float) (at.getX() + .5 + .5 * side.getStepX() + ss[k] * across.getStepX());
                        float rimZ = (float) (at.getZ() + .5 + .5 * side.getStepZ() + ss[k] * across.getStepZ());
                        float presence = presence(rimX, rimZ, swell(rimX, rimZ, frame.time), ragged(0, frame.time));
                        float u = (float) (x - at.getX());
                        float v = (float) (z - at.getZ());
                        float y = (float) (heights[rs[k]] - at.getY());
                        if (layer == 0) {
                            frame.vertex(u, y, v, body(frame.color, presence), frame.still, u, v, light);
                        } else {
                            frame.vertex(u, y + .003f, v, glint(frame.color, .7f * presence), frame.ripple,
                                ((at.getX() & 1) + u) / 2, ((at.getZ() & 1) + v) / 2, light);
                        }
                    }
                }
            }
        }
    }

    /**
     * Water running down a face. The texture runs at the speed of water on a wall; where there is no wall the water falls faster and faster, so
     * the texture is drawn out, the sheet comes away, tears into threads and turns white.
     */
    private void curtain(Frame frame, Face face, int step) {
        var side = face.side;
        var across = side.getClockWise();
        float most = 0;
        for (int i = 0; i < SIDE; i += step) {
            SWELL[i] = swell(face.fromX[i], face.fromZ[i], frame.time);
            float presence = presence(face.fromX[i], face.fromZ[i], SWELL[i], 0);
            // Down a step in the floor goes only what has come that far.
            float beyond = face.away[i] - wall;
            PRESENCE[i] = beyond <= .001f ? presence : presence * smooth((reach(SWELL[i], presence, face.uneven[i]) - beyond) / .2f);
            most = Math.max(most, PRESENCE[i]);
        }
        if (most < .01f) {
            return;
        }
        int rows = face.depths.length;
        long now = frame.level.getGameTime();
        if (now < face.lit[0] || now - face.lit[0] >= LIGHT_HOLDS || face.lit[0] == Long.MIN_VALUE) {
            face.lit[0] = now;
            for (int r = 0; r + 1 < rows; r++) {
                face.lights[r] = frame.light(face.x + side.getStepX(), Mth.floor(face.top - (face.depths[r] + face.depths[r + 1]) / 2), face.z + side.getStepZ());
            }
        }
        row(frame, face, across, 0, 0, step);
        boolean forward = (side.getAxis() == Direction.Axis.X ? across.getStepZ() : across.getStepX()) > 0;
        int tile = (side.getAxis() == Direction.Axis.X ? face.z : face.x) & 1;
        for (int r = 0; r + 1 < rows; r++) {
            // Two rows of vertices are kept in turn.
            int upper = (r & 1) * SIDE;
            int lower = SIDE - upper;
            row(frame, face, across, r + 1, lower, step);
            int base = (int) (face.along[r] + 1e-3f);
            float v0 = (base % 8 + face.along[r] - base) / 8;
            float v1 = v0 + (face.along[r + 1] - face.along[r]) / 8;
            int light = face.lights[r];
            for (int i = 0; i < FINE; i += step) {
                if (PRESENCE[i] + PRESENCE[i + step] < .02f) {
                    continue;
                }
                float u0 = (tile + (forward ? (float) i / FINE : 1 - (float) i / FINE)) / 2;
                float u1 = (tile + (forward ? (float) (i + step) / FINE : 1 - (float) (i + step) / FINE)) / 2;
                hang(frame, upper + i + step, u1, v0, light);
                hang(frame, lower + i + step, u1, v1, light);
                hang(frame, lower + i, u0, v1, light);
                hang(frame, upper + i, u0, v0, light);
                // A sheet with nothing behind it is seen from both sides.
                if (face.depths[r + 1] > face.backed + .01f) {
                    hang(frame, upper + i, u0, v0, light);
                    hang(frame, lower + i, u0, v1, light);
                    hang(frame, lower + i + step, u1, v1, light);
                    hang(frame, upper + i + step, u1, v0, light);
                }
            }
        }
    }

    private static void hang(Frame frame, int at, float u, float v, int light) {
        frame.vertex(FACE_X[at], FACE_Y[at], FACE_Z[at], FACE_COLOR[at], frame.run, u, v, light);
    }

    /** How many times as fast as down a wall water moves that has fallen free for a distance. */
    private static float speed(float free) {
        return free <= 0 ? 1 : Math.min(5, Mth.sqrt(1 + 5 * free));
    }

    /** The vertices of a face at one depth. */
    private void row(Frame frame, Face face, Direction across, int row, int into, int step) {
        float depth = face.depths[row];
        float drop = face.drop();
        boolean endless = Double.isNaN(face.bottom);
        float free = Math.max(0, depth - face.backed);
        // Round the lip, close along the wall, away from it where the wall ends, and out over the floor at the foot.
        float away = depth <= 0 ? -.004f : .012f + .02f * (.5f + volume) * Mth.sin(Mth.PI * Mth.clamp(depth / .3f, 0, 1));
        away += free <= 0 ? 0 : (.05f + .1f * volume) * Mth.sqrt(Math.min(free, 6));
        float foot = Math.min(.12f, drop * .3f);
        if (!endless && depth > drop - foot) {
            away += .05f * Mth.square((depth - drop + foot) / foot);
        }
        var side = face.side;
        float x = face.x - frame.origin.getX() + .5f + (.5f + away) * side.getStepX();
        float z = face.z - frame.origin.getZ() + .5f + (.5f + away) * side.getStepZ();
        double height = face.top + LIFT - depth;
        float y = (float) ((endless ? height : Math.max(height, face.bottom + .012)) - frame.origin.getY());
        float white = .2f + .5f * smooth(free / 4);
        float strength = .62f + .38f * Math.max(FastColor.ARGB32.alpha(frame.color) / 255f, white);
        if (endless) {
            strength *= 1 - smooth((depth - .5f * drop) / (.5f * drop));
        }
        float shade = side.getAxis() == Direction.Axis.Z ? .95f : .87f;
        int tint = FastColor.ARGB32.lerp(white, frame.color, 0xFFF1FAFC);
        int red = Math.round(FastColor.ARGB32.red(tint) * shade);
        int green = Math.round(FastColor.ARGB32.green(tint) * shade);
        int blue = Math.round(FastColor.ARGB32.blue(tint) * shade);
        float ragged = ends.isEmpty() ? 0 : ragged(depth, frame.time);
        for (int i = 0; i < SIDE; i += step) {
            float along = (float) i / FINE - .5f;
            if (i == 0 && face.leftTurn) {
                along -= Math.max(0, away);
            } else if (i == FINE && face.rightTurn) {
                along += Math.max(0, away);
            }
            float presence = ends.isEmpty() ? PRESENCE[i] : Math.min(PRESENCE[i], presence(face.fromX[i], face.fromZ[i], SWELL[i], ragged));
            float alpha = presence * strength * (1 - .9f * face.torn[row * SIDE + i] * (1 - .45f * volume)) * (.85f + .15f * SWELL[i]);
            FACE_X[into + i] = x + along * across.getStepX();
            FACE_Y[into + i] = y;
            FACE_Z[into + i] = z + along * across.getStepZ();
            FACE_COLOR[into + i] = FastColor.ARGB32.color(Math.round(255 * Mth.clamp(alpha, 0, 1)), red, green, blue);
        }
    }
}
