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
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The surplus of a brimful bath or flume. The water crosses the top of the wall as a film, runs down every face where the ground drops, falls
 * free where there is nothing behind it, and spreads over the floor at the foot. All parts take how much runs from the nearest place on the
 * rim, so they meet without a seam and a tongue on the floor lies in front of the rivulets that feed it.
 *
 * <p>Only the shape of the surroundings is kept; no water is simulated. Every second the blocks it was made from are compared with those that are
 * there, and it is made anew only when one has changed. Where the surplus of several baths comes to the same ground, each cell of it belongs to
 * the bath whose rim is nearest, so that it is covered once.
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
        /** The square of the distance from the rim of the bath whose surplus was followed here. */
        double squared;
        /** Every how manieth vertex has been measured so far: from afar few of them are needed. */
        int measured = 2 * FINE;
        /** Drawn anew in every tick, as the ripples on it can be followed. */
        boolean close;
        /** The rims to measure from: those of all baths whose surplus comes here. */
        List<Edge> from;
        /** The other baths whose surplus comes here too, or nothing. */
        List<BathSpoutBlockEntity> others = List.of();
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

    /** Blocks that were looked at, to find out later whether one has changed. A place that was not loaded has no state. */
    private static final class Looks {
        private final it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<BlockState> states = new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<>();

        BlockState at(Level level, BlockPos pos) {
            long key = pos.asLong();
            var known = states.get(key);
            if (known == null && !states.containsKey(key)) {
                states.put(key, known = now(level, pos));
            }
            return known;
        }

        private static BlockState now(Level level, BlockPos pos) {
            return level.hasChunkAt(pos) && !level.isOutsideBuildHeight(pos) ? level.getBlockState(pos) : null;
        }

        boolean same(Level level) {
            var cursor = new BlockPos.MutableBlockPos();
            for (var entry : it.unimi.dsi.fastutil.longs.Long2ObjectMaps.fastIterable(states)) {
                if (now(level, cursor.set(entry.getLongKey())) != entry.getValue()) {
                    return false;
                }
            }
            return true;
        }
    }

    /** Another bath close by, with the height of its water. */
    private record Pool(BathSpoutBlockEntity bath, BathShape shape, double top) { }

    /** All the ground the surplus of a bath comes to, whether or not that of another comes there too. */
    private static final class Ground {
        final BathShape shape;
        final double rim;
        final BathSpoutBlockEntity bath;
        final List<Edge> edges = new ArrayList<>();
        final Map<Long, Cell> cells = new HashMap<>();
        final Looks looks = new Looks();
        final List<Pool> pools;
        long checked;

        Ground(BathShape shape, double rim, BathSpoutBlockEntity bath, List<Pool> pools) {
            this.shape = shape;
            this.rim = rim;
            this.bath = bath;
            this.pools = pools;
        }
    }

    private static final Map<BathSpoutBlockEntity, Ground> GROUNDS = new WeakHashMap<>();
    /** Ticks between two looks at whether anything round a bath has changed. */
    private static final int LOOK_AGAIN = 20;

    /** The baths with water of a chunk, as they were a moment ago: every bath close by asks for the same ones. */
    private record Baths(List<BathSpoutBlockEntity> all, long found) { }

    private static final it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<Baths> BATHS = new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<>();
    private static Level bathsOf;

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
    /** The same on the graphics card, for a bath in the world, but for the sheets that hang free: other falls may be seen through those. */
    private WaterBuffer close;
    private WaterBuffer rest;
    private long settled = Long.MIN_VALUE;
    private Int2ObjectOpenHashMap<Mesh> hanging = new Int2ObjectOpenHashMap<>();
    /** What a bath was worked out from: its own ground and that of its neighbours. */
    private Ground ground;
    private List<Ground> rivals = List.of();
    private Looks looks = new Looks();
    private List<Pool> pools = List.of();
    private List<Direction> flumeSides = List.of();
    private long flumeRivals;
    private long checked;
    /** How far from the edge the crust reaches over the rim, and how strong it is: the film over it is clearer. */
    private float crusted;
    private static final org.joml.Matrix4f CLIP = new org.joml.Matrix4f();
    private static final org.joml.FrustumIntersection FRUSTUM = new org.joml.FrustumIntersection();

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

    /** The ground round a bath, made anew only when a block it was made from or the water of a neighbour has changed. */
    private static Ground ground(BathSpoutBlockEntity spout, Level level) {
        var shape = spout.shape();
        double rim = spout.rimY();
        long now = level.getGameTime();
        var known = GROUNDS.get(spout);
        if (known != null && known.shape == shape && known.rim == rim && Math.abs(now - known.checked) < LOOK_AGAIN) {
            return known;
        }
        var bounds = shape.bounds();
        var pools = pools(level, spout, BlockPos.containing(bounds.minX, 0, bounds.minZ), BlockPos.containing(bounds.maxX, 0, bounds.maxZ));
        if (known != null && known.shape == shape && known.rim == rim && known.pools.equals(pools) && known.looks.same(level)) {
            known.checked = now;
            return known;
        }
        var ground = new Ground(shape, rim, spout, pools);
        ground.checked = now;
        var queue = new ArrayDeque<Cell>();
        for (var column : shape.columns()) {
            for (var side : Direction.Plane.HORIZONTAL) {
                int x = column.getX() + side.getStepX();
                int z = column.getZ() + side.getStepZ();
                if (shape.contains(x, z)) {
                    continue;
                }
                ground.edges.add(edge(column.getX(), column.getZ(), side));
                var turn = side.getClockWise();
                brim(level, ground, queue, x, z);
                brim(level, ground, queue, x + turn.getStepX(), z + turn.getStepZ());
                brim(level, ground, queue, x - turn.getStepX(), z - turn.getStepZ());
            }
        }
        spread(level, ground.looks, pools, queue, ground.cells, ground.edges, shape, 1);
        for (var cell : ground.cells.values()) {
            cell.squared = nearest(ground.edges, cell.x + .5, cell.z + .5);
        }
        GROUNDS.put(spout, ground);
        return ground;
    }

    /** The grounds of the baths that run over close by, where the same ground may be reached. */
    private static List<Ground> rivals(Level level, Ground ground) {
        var found = new ArrayList<Ground>();
        var reach = ground.shape.bounds().inflate(2 * (1 + REACH), 0, 2 * (1 + REACH));
        for (var pool : ground.pools) {
            var bounds = pool.shape.bounds();
            if (pool.bath.spillRate() > 0 && !pool.bath.riverbed() && pool.shape.columns().size() <= MAX_COLUMNS && bounds.maxX > reach.minX
                    && bounds.minX < reach.maxX && bounds.maxZ > reach.minZ && bounds.minZ < reach.maxZ) {
                found.add(ground(pool.bath, level));
            }
        }
        return found;
    }

    private static Overflow around(Level level, Ground ground, List<Ground> rivals, Overflow old) {
        var field = new Overflow(ground.shape, ground.rim, 1, level.getGameTime());
        field.checked = field.built;
        field.ground = ground;
        field.rivals = rivals;
        field.pools = ground.pools;
        field.edges.addAll(ground.edges);
        for (var entry : ground.cells.entrySet()) {
            var cell = entry.getValue();
            boolean own = true;
            List<Edge> from = field.edges;
            var others = new ArrayList<BathSpoutBlockEntity>();
            for (var rival : rivals) {
                var its = cell.water ? null : rival.cells.get(entry.getKey());
                if (its == null || its.water || Math.abs(its.top - cell.top) > .02) {
                    continue;
                }
                if (its.squared < cell.squared - 1e-6 || its.squared < cell.squared + 1e-6 && rival.bath.getBlockPos().asLong() < ground.bath.getBlockPos().asLong()) {
                    own = false;
                    break;
                }
                // Both measure from both rims, so that their films meet without a seam.
                if (from == field.edges) {
                    from = new ArrayList<>(field.edges);
                }
                from.addAll(rival.edges);
                others.add(rival.bath);
            }
            if (own) {
                var mine = new Cell(cell.x, cell.z, cell.top, cell.water);
                mine.from = near(from, cell.x, cell.z);
                mine.others = others.isEmpty() ? List.of() : others;
                field.cells.put(entry.getKey(), mine);
            }
        }
        field.finish(level, null, old);
        return field;
    }

    /** The top of the wall, or whatever stands in its place at the height of the water. */
    private static void brim(Level level, Ground ground, ArrayDeque<Cell> queue, int x, int z) {
        if (ground.shape.contains(x, z) || ground.cells.containsKey(key(x, z))) {
            return;
        }
        var cell = ground(level, ground.looks, ground.pools, x, z, ground.rim);
        if (cell != null && cell.top >= ground.rim - .3) {
            ground.cells.put(key(x, z), cell);
            queue.add(cell);
        }
    }

    private static Overflow around(ChannelEntity channel, Level level, List<Direction> sides, double rim, Overflow old) {
        var field = new Overflow(null, rim, 0, level.getGameTime());
        var at = channel.getBlockPos();
        var pools = pools(level, null, at, at);
        field.pools = pools;
        var queue = new ArrayDeque<Cell>();
        for (var side : sides) {
            field.edges.add(edge(at.getX(), at.getZ(), side));
            int x = at.getX() + side.getStepX();
            int z = at.getZ() + side.getStepZ();
            var cell = ground(level, field.looks, pools, x, z, rim);
            if (cell != null && cell.top < rim - .02) {
                field.cells.putIfAbsent(key(x, z), cell);
                queue.add(cell);
            }
        }
        spread(level, field.looks, pools, queue, field.cells, field.edges, null, 0);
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
                    double own = nearest(field.edges, cell.x + .5, cell.z + .5);
                    double its = edge.squared(cell.x + .5, cell.z + .5);
                    return its < own - 1e-6 || first && its < own + 1e-6;
                });
            }
        }
        field.edges.addAll(others);
        for (var cell : field.cells.values()) {
            cell.from = near(field.edges, cell.x, cell.z);
        }
        var back = channel.facing().getOpposite();
        if (!channel.slope() && level.getBlockEntity(at.relative(back)) instanceof ChannelEntity upstream && upstream.spillRate() <= 0) {
            for (var side : List.of(back.getClockWise(), back.getCounterClockWise())) {
                field.ends.add(new double[] { at.getX() + .5 + .5 * (back.getStepX() + side.getStepX()), at.getZ() + .5 + .5 * (back.getStepZ() + side.getStepZ()) });
            }
        }
        field.finish(level, channel, old);
        for (var side : sides) {
            field.face(level, at.getX(), at.getZ(), side, rim, sides, near(field.edges, at.getX(), at.getZ()));
        }
        return field;
    }

    private static double nearest(List<Edge> edges, double x, double z) {
        double best = Double.MAX_VALUE;
        for (var edge : edges) {
            best = Math.min(best, edge.squared(x, z));
        }
        return best;
    }

    /** Other baths close by, whose water the surplus may fall into. A Ponder scene has no chunks to look through. */
    private static List<Pool> pools(Level level, BathSpoutBlockEntity self, BlockPos from, BlockPos to) {
        if (level != Minecraft.getInstance().level) {
            return List.of();
        }
        if (bathsOf != level) {
            bathsOf = level;
            BATHS.clear();
        }
        var found = new ArrayList<Pool>();
        long now = level.getGameTime();
        // The spout stands in the wall, which may lie in the next chunk.
        for (int cx = from.getX() - 16 >> 4; cx <= to.getX() + 16 >> 4; cx++) {
            for (int cz = from.getZ() - 16 >> 4; cz <= to.getZ() + 16 >> 4; cz++) {
                long chunk = net.minecraft.world.level.ChunkPos.asLong(cx, cz);
                if (!level.hasChunk(cx, cz)) {
                    BATHS.remove(chunk);
                    continue;
                }
                var baths = BATHS.get(chunk);
                if (baths == null || Math.abs(now - baths.found) >= LOOK_AGAIN / 2) {
                    var all = new ArrayList<BathSpoutBlockEntity>();
                    for (var entity : level.getChunk(cx, cz).getBlockEntities().values()) {
                        if (entity instanceof BathSpoutBlockEntity bath) {
                            all.add(bath);
                        }
                    }
                    BATHS.put(chunk, baths = new Baths(all, now));
                }
                for (var bath : baths.all) {
                    if (bath != self && !bath.isRemoved() && bath.shape().whole() && !bath.water().isEmpty()) {
                        // Coarse enough that a trickle does not have all the ground round it made anew.
                        found.add(new Pool(bath, bath.shape(), Math.round(bath.shape().surface(bath.water().amount()) * 256) / 256.0));
                    }
                }
            }
        }
        return found;
    }

    private static void spread(Level level, Looks looks, List<Pool> pools, ArrayDeque<Cell> queue, Map<Long, Cell> cells, List<Edge> edges, BathShape shape,
            int wall) {
        while (!queue.isEmpty()) {
            var from = queue.poll();
            if (from.water) {
                continue;
            }
            for (var side : Direction.Plane.HORIZONTAL) {
                int x = from.x + side.getStepX();
                int z = from.z + side.getStepZ();
                if (cells.containsKey(key(x, z)) || shape != null && shape.contains(x, z) || nearest(edges, x + .5, z + .5) > Mth.square(wall + REACH)) {
                    continue;
                }
                var cell = ground(level, looks, pools, x, z, from.top);
                if (cell != null) {
                    cells.put(key(x, z), cell);
                    queue.add(cell);
                }
            }
        }
    }

    /** What water at a height comes to rest on in a column, or null where a block stands in its way or nothing lies below. */
    private static Cell ground(Level level, Looks looks, List<Pool> pools, int x, int z, double height) {
        double surface = Double.NEGATIVE_INFINITY;
        for (var pool : pools) {
            if (pool.top <= height + .02 && pool.shape.contains(x, z)) {
                surface = Math.max(surface, pool.top);
            }
        }
        var cursor = new BlockPos.MutableBlockPos();
        for (int y = Mth.floor(height + .02); y >= Mth.floor(height) - DEEPEST; y--) {
            cursor.set(x, y, z);
            var state = looks.at(level, cursor);
            if (state == null) {
                return null;
            }
            if (surface >= y) {
                return new Cell(x, z, surface, true);
            }
            double top = cover(level, cursor, state);
            if (!state.getFluidState().isEmpty()) {
                // The water above it raises it.
                looks.at(level, cursor.above());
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
    private static double cover(Level level, BlockPos pos, BlockState state) {
        var box = state.getCollisionShape(level, pos);
        if (box.isEmpty() || box.min(Direction.Axis.X) > .13 || box.max(Direction.Axis.X) < .87 || box.min(Direction.Axis.Z) > .13
            || box.max(Direction.Axis.Z) < .87) {
            return 0;
        }
        return box.max(Direction.Axis.Y);
    }

    private void finish(Level level, ChannelEntity channel, Overflow old) {
        for (var cell : cells.values()) {
            // The distances follow from the rim alone, not from what is built round it.
            var known = old == null ? null : old.cells.get(key(cell.x, cell.z));
            if (known != null && known.from.equals(cell.from)) {
                cell.away = known.away;
                cell.fromX = known.fromX;
                cell.fromZ = known.fromZ;
                cell.uneven = known.uneven;
                cell.nearest = known.nearest;
                cell.measured = known.measured;
                continue;
            }
            cell.away = new float[SIDE * SIDE];
            cell.uneven = new float[SIDE * SIDE];
            cell.fromX = new float[SIDE * SIDE];
            cell.fromZ = new float[SIDE * SIDE];
            cell.nearest = nearest(cell);
        }
        for (var cell : List.copyOf(cells.values())) {
            if (cell.water) {
                continue;
            }
            for (var side : Direction.Plane.HORIZONTAL) {
                if (!inside(cell.x + side.getStepX(), cell.z + side.getStepZ(), channel)) {
                    face(level, cell.x, cell.z, side, cell.top, List.of(Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST),
                        cell.from);
                }
            }
        }
    }

    private boolean inside(int x, int z, ChannelEntity channel) {
        return shape != null ? shape.contains(x, z) : channel.getBlockPos().getX() == x && channel.getBlockPos().getZ() == z;
    }

    private static List<Edge> near(List<Edge> edges, int x, int z) {
        double limit = Mth.square(Math.sqrt(nearest(edges, x + .5, z + .5)) + 1.5);
        return edges.stream().filter(edge -> edge.squared(x + .5, z + .5) <= limit).toList();
    }

    /** The least distance of any place in a cell from the rims. */
    private static float nearest(Cell cell) {
        double best = Double.MAX_VALUE;
        for (var edge : cell.from) {
            double x = Math.max(0, Math.max(edge.x0 - cell.x - 1, cell.x - edge.x1));
            double z = Math.max(0, Math.max(edge.z0 - cell.z - 1, cell.z - edge.z1));
            best = Math.min(best, x * x + z * z);
        }
        return (float) Math.sqrt(best);
    }

    /** Measures every {@code step}th vertex of a cell that has not been yet. */
    private static void measure(Cell cell, int step) {
        if (cell.measured <= step) {
            return;
        }
        for (int i = 0; i < SIDE; i += step) {
            for (int j = 0; j < SIDE; j += step) {
                if (cell.measured <= FINE && i % cell.measured == 0 && j % cell.measured == 0) {
                    continue;
                }
                double x = cell.x + (double) i / FINE;
                double z = cell.z + (double) j / FINE;
                measure(cell.from, x, z, i * SIDE + j, cell.away, cell.fromX, cell.fromZ);
                cell.uneven[i * SIDE + j] = uneven(x, z);
            }
        }
        cell.measured = step;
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
    private void face(Level level, int x, int z, Direction side, double top, List<Direction> open, List<Edge> near) {
        double drop = drop(level, x, z, side, top);
        // Beyond the base of a Ponder scene there is nothing for it to fall to.
        if (drop < .04 || drop > DEEPEST && level != Minecraft.getInstance().level) {
            return;
        }
        // How far down there is a wall behind it to run along.
        int y = Mth.ceil(top) - 1;
        float backed = (float) (top - y);
        var cursor = new BlockPos.MutableBlockPos();
        while (backed < Math.min(drop, DEEPEST)) {
            var state = looks.at(level, cursor.set(x, --y, z));
            if (state == null || cover(level, cursor, state) <= .99) {
                break;
            }
            backed++;
        }
        var across = side.getClockWise();
        boolean left = open.contains(across.getOpposite()) && !inShape(x, z, across.getOpposite()) && drop(level, x, z, across.getOpposite(), top) >= .04;
        boolean right = open.contains(across) && !inShape(x, z, across) && drop(level, x, z, across, top) >= .04;
        float[] away = new float[SIDE];
        float[] fromX = new float[SIDE];
        float[] fromZ = new float[SIDE];
        float[] uneven = new float[SIDE];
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
            next = ground(level, looks, pools, x + side.getStepX(), z + side.getStepZ(), top);
        }
        if (next != null) {
            return top - next.top;
        }
        // Either a block stands there, or it falls out of sight.
        var cursor = new BlockPos.MutableBlockPos(x + side.getStepX(), Mth.floor(top + .02), z + side.getStepZ());
        for (int i = 0; i < 2; i++, cursor.move(Direction.DOWN)) {
            var state = looks.at(level, cursor);
            if (state == null || cover(level, cursor, state) > 0) {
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
    private record Frame(Level level, Int2ObjectOpenHashMap<Mesh> meshes, Int2ObjectOpenHashMap<Mesh> hanging,
        com.mojang.blaze3d.vertex.VertexConsumer out, BlockPos origin, int color, float time, TextureAtlasSprite still,
        TextureAtlasSprite ripple, TextureAtlasSprite run, TextureAtlasSprite froth) {
        /** At a place in the space of the block that owns the water. */
        void vertex(float x, float y, float z, int argb, TextureAtlasSprite sprite, float u, float v, int light) {
            vertex(meshes, x, y, z, argb, sprite, u, v, light);
        }

        void vertex(Int2ObjectOpenHashMap<Mesh> into, float x, float y, float z, int argb, TextureAtlasSprite sprite, float u, float v, int light) {
            if (out != null && into == meshes) {
                out.addVertex(x, y, z, argb, sprite.getU(u), sprite.getV(v), net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, light, 0, 1, 0);
                return;
            }
            var mesh = into.get(light);
            if (mesh == null) {
                into.put(light, mesh = new Mesh());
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
        if (field == null || field.shape != spout.shape() || field.rim != spout.rimY() || Math.abs(level.getGameTime() - field.checked) >= LOOK_AGAIN) {
            if (!spout.shape().whole() || spout.shape().columns().size() > MAX_COLUMNS) {
                CACHE.remove(spout);
                return;
            }
            // Pools that came into sight together are not all looked at in one frame, the farther ones a few frames later.
            boolean waits = level == Minecraft.getInstance().level && !share()
                && spout.shape().bounds().distanceToSqr(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()) > CLOSE * CLOSE;
            if (waits && (field == null || field.shape != spout.shape() || field.rim != spout.rimY())) {
                return;
            }
            if (!waits) {
                long began = System.nanoTime();
                var ground = ground(spout, level);
                var rivals = rivals(level, ground);
                // The lists hold the very grounds: one that was made anew is another.
                if (field == null || field.ground != ground || !field.rivals.equals(rivals) || !field.looks.same(level)) {
                    field = renew(spout, field, around(level, ground, rivals, field));
                }
                field.checked = level.getGameTime();
                spent += System.nanoTime() - began;
            }
        }
        // The surplus is shared along the whole rim: a long one runs thin, a short one thick.
        float target = count == 0 ? 0 : Mth.sqrt(Math.min(1, Math.max(2f, 3f * rate / count) / 50));
        int color = spout.shape().muddy() ? 0xED967E69 : BathWaterColor.of(spout.water());
        var deposit = spout.deposit();
        field.crusted = deposit.stage() == 0 ? 0 : deposit.ancient() ? 1 : .45f;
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
        long now = level.getGameTime();
        if (field == null || field.rim != rim || !sides.equals(field.flumeSides) || Math.abs(now - field.checked) > LOOK_AGAIN) {
            long rivals = flumeRivals(channel, level);
            if (field == null || field.rim != rim || !sides.equals(field.flumeSides) || field.flumeRivals != rivals || !field.looks.same(level)) {
                field = renew(channel, field, around(channel, level, sides, rim, field));
                field.flumeSides = sides;
                field.flumeRivals = rivals;
            }
            field.checked = now;
        }
        field.draw(channel, level, rate == 0 ? 0 : Mth.sqrt(Math.min(1, rate / 50f)), color, pose, buffers, sides,
            channel.getBlockPos().getY() + water);
    }

    private static long flumeRivals(ChannelEntity channel, Level level) {
        var at = channel.getBlockPos();
        long hash = 1469598103934665603L;
        for (var near : BlockPos.betweenClosed(at.offset(-2 * REACH, 0, -2 * REACH), at.offset(2 * REACH, 0, 2 * REACH))) {
            if (!near.equals(at) && level.hasChunkAt(near) && level.getBlockEntity(near) instanceof ChannelEntity other && other.spillRate() > 0) {
                hash = (hash ^ near.asLong()) * 1099511628211L;
                hash = (hash ^ ChannelRenderer.spillSides(other).hashCode()) * 1099511628211L;
            }
        }
        var back = channel.facing().getOpposite();
        if (!channel.slope() && level.getBlockEntity(at.relative(back)) instanceof ChannelEntity upstream && upstream.spillRate() <= 0) {
            hash ^= 0x9E3779B97F4A7C15L;
        }
        return hash;
    }

    private static Overflow renew(BlockEntity owner, Overflow old, Overflow next) {
        if (old != null) {
            next.volume = old.volume;
            next.seen = old.seen;
            next.meshes = old.meshes;
            next.hanging = old.hanging;
            next.close = old.close;
            next.rest = old.rest;
            next.settled = Long.MIN_VALUE;
        }
        CACHE.put(owner, next);
        return next;
    }

    private void draw(BlockEntity owner, Level level, float target, int color, PoseStack pose, MultiBufferSource buffers,
        List<Direction> flume, double inner) {
        long now = level.getGameTime();
        if (flume == null && level == Minecraft.getInstance().level && !ShaderPacks.active() && WaterBuffer.fits(pose.last())) {
            keep(owner, level, target, color, pose, now);
            draw(hanging, pose.last(), ShaderWater.falling(level, buffers));
            return;
        }
        boolean far = flume == null && level == Minecraft.getInstance().level && away() >= CLOSE * CLOSE;
        if (far ? due(now) && share() : now != seen) {
            long began = System.nanoTime();
            if (seen == Long.MIN_VALUE && far) {
                // It has been running over all along.
                volume = target;
            }
            grow(target, now);
            settle(owner, now);
            meshes.values().forEach(Mesh::clear);
            hanging.values().forEach(Mesh::clear);
            if (volume > 0) {
                work(frame(owner, level, color, null), owner, flume, inner, true, true);
            } else if (target == 0) {
                CACHE.remove(owner);
            }
            if (far) {
                spent += System.nanoTime() - began;
            }
        }
        var out = ShaderWater.falling(level, buffers);
        if (level == Minecraft.getInstance().level) {
            out = ShaderWater.films(out);
        }
        draw(meshes, pose.last(), out);
        draw(hanging, pose.last(), out);
    }

    private void grow(float target, long now) {
        float passed = seen == Long.MIN_VALUE ? .05f : Mth.clamp((now - seen) / 20f, 0, .5f);
        seen = now;
        volume = target > volume ? Math.min(target, volume + .9f * passed) : Math.max(target, volume - .45f * passed);
    }

    /** Within so many blocks the ripples are followed from tick to tick. */
    private static final double CLOSE = 14;
    /** Ticks from one step of the slow swells to the next, close by and farther off than {@link #SMALL} blocks. */
    private static final int SWELLS = 4;
    private static final int SWELLS_AFAR = 10;
    private static final double SMALL = 40;
    /**
     * How long (ns) a frame may take over what is not close by, at least, and as a part of the last frame, so that it is not put off for ever
     * where frames are few. The rest waits for the next frames and stays as it was until then.
     */
    private static final long SHARE = 2_000_000;
    private static final int PART = 8;
    private static final long MOST = 40_000_000;
    private static long spent;
    private static int sharedFrame;

    /** Whether this frame still has time for what is not close by. */
    private static boolean share() {
        if (WorldWater.frame() != sharedFrame) {
            sharedFrame = WorldWater.frame();
            spent = 0;
        }
        return spent < Mth.clamp(WorldWater.lasted() / PART, SHARE, MOST);
    }

    private double away() {
        return shape.bounds().distanceToSqr(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition());
    }

    /** Whether the slow swells have moved on enough to be drawn anew. */
    private boolean due(long now) {
        return settled == Long.MIN_VALUE || Math.abs(now - settled) >= (away() < SMALL * SMALL ? SWELLS : SWELLS_AFAR);
    }

    /** Pools that came into sight together do not go on doing everything in the same tick. */
    private void settle(BlockEntity owner, long now) {
        settled = settled == Long.MIN_VALUE ? now - (owner.getBlockPos().hashCode() & 3) : now;
    }

    /** Works out what is due and sends it to the graphics card, which goes on drawing the rest. */
    private void keep(BlockEntity owner, Level level, float target, int color, PoseStack pose, long now) {
        if (close == null) {
            close = new WaterBuffer(0);
            rest = new WaterBuffer(1);
        }
        boolean inView = true;
        if (shape != null && LakeSteam.canCull()) {
            var eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            CLIP.set(com.mojang.blaze3d.systems.RenderSystem.getProjectionMatrix())
                .mul(com.mojang.blaze3d.systems.RenderSystem.getModelViewMatrix());
            FRUSTUM.set(CLIP, false);
            var b = shape.bounds();
            inView = FRUSTUM.testAab((float) (b.minX - 3 - eye.x), (float) (b.minY - DEEPEST - eye.y), (float) (b.minZ - 3 - eye.z),
                (float) (b.maxX + 3 - eye.x), (float) (b.maxY + 2 - eye.y), (float) (b.maxZ + 3 - eye.z));
        }
        if (!inView && volume > 0 && target > 0) {
            return;
        }
        boolean near = away() < CLOSE * CLOSE;
        boolean due = rest.lost() || close.lost() || due(now);
        if (due && !near) {
            due = share();
        }
        if (due || near && now != seen) {
            long began = System.nanoTime();
            if (seen == Long.MIN_VALUE && !near) {
                // It has been running over all along.
                volume = target;
            }
            grow(target, now);
            if (due) {
                settle(owner, now);
                hanging.values().forEach(Mesh::clear);
                if (volume > 0) {
                    work(frame(owner, level, color, rest.fill()), owner, null, 0, false, true);
                    rest.filled();
                }
            }
            if (volume > 0) {
                work(frame(owner, level, color, close.fill()), owner, null, 0, true, false);
                close.filled();
            } else if (target == 0) {
                CACHE.remove(owner);
            }
            if (!near) {
                spent += System.nanoTime() - began;
            }
        }
        if (volume > 0) {
            WorldWater.running(rest, pose.last());
            WorldWater.running(close, pose.last());
        }
    }

    private static void draw(Int2ObjectOpenHashMap<Mesh> meshes, PoseStack.Pose pose, com.mojang.blaze3d.vertex.VertexConsumer out) {
        for (var entry : Int2ObjectMaps.fastIterable(meshes)) {
            entry.getValue().draw(pose, out, entry.getIntKey());
        }
    }

    private Frame frame(BlockEntity owner, Level level, int color, com.mojang.blaze3d.vertex.VertexConsumer out) {
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        return new Frame(level, meshes, hanging, out, owner.getBlockPos(), color, (level.getGameTime() % 24000) / 20f, atlas.apply(STILL), atlas.apply(RIPPLE),
            atlas.apply(RUN), atlas.apply(FROTH));
    }

    /**
     * The vertices for this tick, in the space of the block that owns the water: the film {@code close} to the eye, and the {@code rest}, which is
     * worked out less often and says which film is close.
     */
    private void work(Frame frame, BlockEntity owner, List<Direction> flume, double inner, boolean close, boolean rest) {
        var eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        boolean world = frame.level == Minecraft.getInstance().level;
        for (var cell : cells.values()) {
            double far = world ? eye.distanceToSqr(cell.x + .5, cell.top, cell.z + .5) : 0;
            if (rest) {
                cell.close = far < CLOSE * CLOSE;
            }
            if (far < 96 * 96 && (cell.close ? close : rest)) {
                float own = volume;
                volume = together(cell);
                film(frame, cell, far < 8 * 8 ? 1 : far < 24 * 24 ? 2 : 4);
                volume = own;
            }
        }
        if (rest) {
            for (var face : faces) {
                double far = world ? eye.distanceToSqr(face.x + .5, eye.y, face.z + .5) : 0;
                if (far < 96 * 96) {
                    curtain(frame, face, far < 16 * 16 ? 1 : 2);
                }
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

    /** How strongly it runs where the surplus of several baths comes together: the rates add up, and a volume is the root of a rate. */
    private float together(Cell cell) {
        float squared = volume * volume;
        for (var other : cell.others) {
            var field = CACHE.get(other);
            squared += field == null ? 0 : field.volume * field.volume;
        }
        return cell.others.isEmpty() ? volume : Math.min(1, Mth.sqrt(squared));
    }

    private void film(Frame frame, Cell cell, int step) {
        // The water cannot come this far now, however uneven the ground is.
        if (cell.nearest - wall > (.25f + 1.5f * volume) * 1.1f + .34f) {
            return;
        }
        measure(cell, step);
        int n = SIDE;
        float fallen = (float) (rim - cell.top);
        float force = smooth((fallen - .15f) / 1.6f);
        float most = 0;
        boolean rimmed = crusted > 0 && cell.nearest <= .001f && fallen < .3f;
        for (int i = 0; i < n; i += step) {
            for (int j = 0; j < n; j += step) {
                int at = i * n + j;
                float beyond = cell.away[at] - wall;
                float swell = swell(cell.fromX[at], cell.fromZ[at], frame.time);
                float presence = presence(cell.fromX[at], cell.fromZ[at], swell, .5f);
                float uneven = cell.uneven[at];
                float left = reach(swell, presence, uneven) - beyond;
                float wet = beyond <= .001f ? presence : Math.min(presence, smooth(left / .2f));
                // Over the crust it is clearer: what grows there shows through.
                float crust = !rimmed ? 0 : crusted >= 1 ? 1 : 1 - smooth((cell.away[at] - crusted) / .2f);
                COVER[at] = cell.water ? 0 : wet * (1 - .55f * crust);
                // The edge of the water bulges and catches the light; behind it, low waves run outwards.
                float shore = beyond <= .001f ? 0 : smooth(left / .1f) * (1 - smooth((left - .1f) / .16f));
                float wave = .5f + .5f * Mth.sin(cell.away[at] * 8.5f + 5 * uneven - frame.time * 4.6f);
                SHINE[at] = (cell.water ? 0 : wet * (1 - .2f * crust)) * (.38f + .3f * wave * wave + .35f * shore);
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
                boolean open = face.depths[r + 1] > face.backed + .01f;
                var into = open && face.drop() - face.backed > .3f ? frame.hanging : frame.meshes;
                hang(into, upper + i + step, u1, v0, light, frame);
                hang(into, lower + i + step, u1, v1, light, frame);
                hang(into, lower + i, u0, v1, light, frame);
                hang(into, upper + i, u0, v0, light, frame);
                // A sheet with nothing behind it is seen from both sides.
                if (open) {
                    hang(into, upper + i, u0, v0, light, frame);
                    hang(into, lower + i, u0, v1, light, frame);
                    hang(into, lower + i + step, u1, v1, light, frame);
                    hang(into, upper + i + step, u1, v0, light, frame);
                }
            }
        }
    }

    private static void hang(Int2ObjectOpenHashMap<Mesh> into, int at, float u, float v, int light, Frame frame) {
        frame.vertex(into, FACE_X[at], FACE_Y[at], FACE_Z[at], FACE_COLOR[at], frame.run, u, v, light);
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
