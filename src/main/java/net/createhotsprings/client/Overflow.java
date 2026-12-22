package net.createhotsprings.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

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

        Cell(int x, int z, double top, boolean water) {
            this.x = x;
            this.z = z;
            this.top = top;
            this.water = water;
        }
    }

    /** A face the water runs down, on the given side of a column; no floor below it when {@code bottom} is NaN. */
    private record Face(int x, int z, Direction side, double top, double bottom, float backed, boolean leftTurn, boolean rightTurn,
        float[] away, float[] fromX, float[] fromZ) { }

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
    private double seen;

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

    private static Overflow around(BathSpoutBlockEntity spout, Level level) {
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
        field.finish(level, null);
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

    private static Overflow around(ChannelEntity channel, Level level, List<Direction> sides, double rim) {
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
        field.finish(level, channel);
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

    private void finish(Level level, ChannelEntity channel) {
        for (var cell : cells.values()) {
            int n = FINE + 1;
            cell.away = new float[n * n];
            cell.fromX = new float[n * n];
            cell.fromZ = new float[n * n];
            var near = near(cell.x, cell.z);
            for (int i = 0; i < n; i++) {
                for (int j = 0; j < n; j++) {
                    measure(near, cell.x + (double) i / FINE, cell.z + (double) j / FINE, i * n + j, cell.away, cell.fromX, cell.fromZ);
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
        float[] away = new float[FINE + 1];
        float[] fromX = new float[FINE + 1];
        float[] fromZ = new float[FINE + 1];
        var near = near(x, z);
        for (int i = 0; i <= FINE; i++) {
            double s = (double) i / FINE - .5;
            measure(near, x + .5 + .5 * side.getStepX() + s * across.getStepX(), z + .5 + .5 * side.getStepZ() + s * across.getStepZ(), i, away, fromX, fromZ);
        }
        faces.add(new Face(x, z, side, top, drop > DEEPEST ? Double.NaN : top - drop, backed, left, right, away, fromX, fromZ));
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
        float presence = Mth.clamp(volume / .1f, 0, 1) * smooth((swell - .5f + 1.25f * volume) / .3f);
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

    /** Everything one frame needs. */
    private record Frame(Level level, PoseStack.Pose pose, VertexConsumer out, BlockPos origin, int color, float time, TextureAtlasSprite still,
        TextureAtlasSprite ripple, TextureAtlasSprite run, TextureAtlasSprite froth) {
        void vertex(double x, double y, double z, int argb, TextureAtlasSprite sprite, float u, float v, int light) {
            out.addVertex(pose, (float) (x - origin.getX()), (float) (y - origin.getY()), (float) (z - origin.getZ())).setColor(argb)
                .setUv(sprite.getU(u), sprite.getV(v)).setLight(light).setNormal(pose, 0, 1, 0);
        }

        int light(int x, double y, int z) {
            return LevelRenderer.getLightColor(level, new BlockPos(x, Mth.floor(y + .1), z));
        }
    }

    static void bath(BathSpoutBlockEntity spout, float partial, PoseStack pose, MultiBufferSource buffers) {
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
            field = renew(spout, field, around(spout, level));
        }
        // The surplus is shared along the whole rim: a long one runs thin, a short one thick.
        float target = count == 0 ? 0 : Mth.sqrt(Math.min(1, Math.max(2f, 3f * rate / count) / 50));
        int color = spout.shape().muddy() ? 0xED967E69 : BathWaterColor.of(spout.water());
        field.draw(spout, level, target, color, partial, pose, buffers, null, 0);
    }

    static void flume(ChannelEntity channel, float partial, PoseStack pose, MultiBufferSource buffers, float water, int color) {
        var level = channel.getLevel();
        int rate = channel.spillRate();
        var field = CACHE.get(channel);
        if (field == null && rate == 0) {
            return;
        }
        var sides = ChannelRenderer.spillSides(channel);
        double rim = channel.getBlockPos().getY() + FLUME_RIM + channel.outletOffset();
        if (field == null || field.rim != rim || Math.abs(level.getGameTime() - field.built) > 20) {
            field = renew(channel, field, around(channel, level, sides, rim));
        }
        field.draw(channel, level, rate == 0 ? 0 : Mth.sqrt(Math.min(1, rate / 50f)), color, partial, pose, buffers, sides,
            channel.getBlockPos().getY() + water);
    }

    private static Overflow renew(BlockEntity owner, Overflow old, Overflow next) {
        if (old != null) {
            next.volume = old.volume;
            next.seen = old.seen;
        }
        CACHE.put(owner, next);
        return next;
    }

    private void draw(BlockEntity owner, Level level, float target, int color, float partial, PoseStack pose, MultiBufferSource buffers,
        List<Direction> flume, double inner) {
        double now = level.getGameTime() + partial;
        float passed = seen == 0 ? .05f : (float) Mth.clamp((now - seen) / 20, 0, .25);
        seen = now;
        volume = target > volume ? Math.min(target, volume + .9f * passed) : Math.max(target, volume - .45f * passed);
        if (volume <= 0) {
            if (target == 0) {
                CACHE.remove(owner);
            }
            return;
        }
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        var out = level == Minecraft.getInstance().level ? buffers.getBuffer(RenderType.translucent()) : BathSpoutRenderer.translucent(buffers);
        var frame = new Frame(level, pose.last(), out, owner.getBlockPos(), color, (float) ((level.getGameTime() % 24000 + partial) / 20),
            atlas.apply(STILL), atlas.apply(RIPPLE), atlas.apply(RUN), atlas.apply(FROTH));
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
        int n = FINE + 1;
        float[] cover = new float[n * n];
        float[] shine = new float[n * n];
        float[] foam = new float[n * n];
        float[] lift = new float[n * n];
        float fallen = (float) (rim - cell.top);
        float force = smooth((fallen - .15f) / 1.6f);
        float most = 0;
        for (int i = 0; i < n; i += step) {
            for (int j = 0; j < n; j += step) {
                int at = i * n + j;
                float x = cell.x + (float) i / FINE;
                float z = cell.z + (float) j / FINE;
                float beyond = cell.away[at] - wall;
                float swell = swell(cell.fromX[at], cell.fromZ[at], frame.time);
                float presence = presence(cell.fromX[at], cell.fromZ[at], swell, .5f);
                float uneven = uneven(x, z);
                float left = reach(swell, presence, uneven) - beyond;
                float wet = beyond <= .001f ? presence : Math.min(presence, smooth(left / .2f));
                cover[at] = cell.water ? 0 : wet;
                // The edge of the water bulges and catches the light; behind it, low waves run outwards.
                float shore = beyond <= .001f ? 0 : smooth(left / .1f) * (1 - smooth((left - .1f) / .16f));
                float wave = .5f + .5f * Mth.sin(cell.away[at] * 8.5f + 5 * uneven - frame.time * 4.6f);
                shine[at] = cover[at] * (.38f + .3f * wave * wave + .35f * shore);
                foam[at] = force * presence * (1 - smooth((beyond - .04f) / (.2f + .3f * force * (.6f + .8f * volume)))) * (.75f + .5f * uneven);
                lift[at] = LIFT + wet * .006f * (wave - .5f);
                most = Math.max(most, Math.max(cover[at], foam[at]));
            }
        }
        if (most < .02f) {
            return;
        }
        int light = frame.light(cell.x, cell.top, cell.z);
        layer(frame, cell, step, light, frame.still, cover, lift, 0, 0);
        layer(frame, cell, step, light, frame.ripple, shine, lift, .003f, 1);
        layer(frame, cell, step, light, frame.froth, foam, lift, .006f, 2);
    }

    /** One layer of a cell; its texture goes on over two blocks and into the next cell. */
    private static void layer(Frame frame, Cell cell, int step, int light, TextureAtlasSprite sprite, float[] amount, float[] lift, float above, int kind) {
        int n = FINE + 1;
        float tile = kind == 0 ? 1 : .5f;
        float u0 = kind == 0 ? 0 : (cell.x & 1) * .5f;
        float v0 = kind == 0 ? 0 : (cell.z & 1) * .5f;
        for (int i = 0; i < FINE; i += step) {
            for (int j = 0; j < FINE; j += step) {
                int[] is = { i, i, i + step, i + step };
                int[] js = { j, j + step, j + step, j };
                float sum = 0;
                for (int k = 0; k < 4; k++) {
                    sum += amount[is[k] * n + js[k]];
                }
                if (sum < .03f) {
                    continue;
                }
                for (int k = 0; k < 4; k++) {
                    float a = amount[is[k] * n + js[k]];
                    float s = (float) is[k] / FINE;
                    float t = (float) js[k] / FINE;
                    int color = kind == 0 ? body(frame.color, a) : glint(frame.color, a);
                    frame.vertex(cell.x + s, cell.top + lift[is[k] * n + js[k]] + above, cell.z + t, color, sprite, u0 + tile * s, v0 + tile * t, light);
                }
            }
        }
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
                        if (layer == 0) {
                            frame.vertex(x, heights[rs[k]], z, body(frame.color, presence), frame.still, u, v, light);
                        } else {
                            frame.vertex(x, heights[rs[k]] + .003, z, glint(frame.color, .7f * presence), frame.ripple,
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
        boolean endless = Double.isNaN(face.bottom);
        float drop = endless ? DEEPEST : (float) (face.top - face.bottom);
        var side = face.side;
        var across = side.getClockWise();
        int columns = FINE / step;
        // Rows end where the texture does: eight to a tile. The first is cut finer, to round the lip.
        var depths = new ArrayList<Float>();
        var along = new ArrayList<Float>();
        depths.add(0f);
        along.add(0f);
        float y = 0;
        for (int row = 0; y < drop; row++) {
            float size = .25f * speed(y - face.backed);
            float part = Math.min(1, (drop - y) / size);
            if (row == 0) {
                for (float cut : new float[] { .1f, .3f }) {
                    if (cut < part) {
                        depths.add(cut * size);
                        along.add(cut);
                    }
                }
            }
            y = part < 1 ? drop : y + size;
            depths.add(y);
            along.add(row + part);
        }
        float[][] strength = new float[columns + 1][];
        for (int c = 0; c <= columns; c++) {
            int at = c * step;
            float swell = swell(face.fromX[at], face.fromZ[at], frame.time);
            float presence = presence(face.fromX[at], face.fromZ[at], swell, 0);
            // Down a step in the floor goes only what has come that far.
            float beyond = face.away[at] - wall;
            float arrived = 1;
            if (beyond > .001f) {
                float s = (float) at / FINE - .5f;
                arrived = smooth((reach(swell, presence, uneven(face.x + .5 + .5 * side.getStepX() + s * across.getStepX(),
                    face.z + .5 + .5 * side.getStepZ() + s * across.getStepZ())) - beyond) / .2f);
            }
            strength[c] = new float[] { presence * arrived, swell };
        }
        int light = 0;
        int lit = Integer.MIN_VALUE;
        float shade = side.getAxis() == Direction.Axis.Z ? .95f : .87f;
        for (int r = 0; r + 1 < depths.size(); r++) {
            float d0 = depths.get(r);
            float d1 = depths.get(r + 1);
            int at = Mth.floor(face.top - (d0 + d1) / 2);
            if (at != lit) {
                lit = at;
                light = frame.light(face.x + side.getStepX(), at, face.z + side.getStepZ());
            }
            float base = Mth.floor(along.get(r) + 1e-3f);
            float v0 = ((int) base % 8 + along.get(r) - base) / 8;
            float v1 = v0 + (along.get(r + 1) - along.get(r)) / 8;
            boolean free = d1 > face.backed + .01f;
            for (int c = 0; c < columns; c++) {
                if (strength[c][0] + strength[c + 1][0] < .02f) {
                    continue;
                }
                int[] cs = { c, c, c + 1, c + 1 };
                float[] ds = { d0, d1, d1, d0 };
                float[] vs = { v0, v1, v1, v0 };
                // A sheet with nothing behind it is seen from both sides.
                for (int turn = 0; turn < (free ? 2 : 1); turn++) {
                    for (int k = 0; k < 4; k++) {
                        int kk = turn == 0 ? 3 - k : k;
                        corner(frame, face, across, (float) cs[kk] / columns, cs[kk] * step, strength[cs[kk]], ds[kk], drop, endless, vs[kk], shade, light);
                    }
                }
            }
        }
    }

    /** How many times as fast as down a wall water moves that has fallen free for a distance. */
    private static float speed(float free) {
        return free <= 0 ? 1 : Math.min(5, Mth.sqrt(1 + 5 * free));
    }

    private void corner(Frame frame, Face face, Direction across, float s, int column, float[] strength, float depth, float drop, boolean endless, float v,
        float shade, int light) {
        float free = Math.max(0, depth - face.backed);
        // Round the lip, close along the wall, away from it where the wall ends, and out over the floor at the foot.
        float away = depth <= 0 ? -.004f : .012f + .02f * (.5f + volume) * Mth.sin(Mth.PI * Mth.clamp(depth / .3f, 0, 1));
        away += free <= 0 ? 0 : (.05f + .1f * volume) * Mth.sqrt(Math.min(free, 6));
        float foot = Math.min(.12f, drop * .3f);
        if (!endless && depth > drop - foot) {
            away += .05f * Mth.square((depth - drop + foot) / foot);
        }
        float along = s - .5f;
        if (s == 0 && face.leftTurn) {
            along -= Math.max(0, away);
        } else if (s == 1 && face.rightTurn) {
            along += Math.max(0, away);
        }
        var side = face.side;
        double x = face.x + .5 + (.5 + away) * side.getStepX() + along * across.getStepX();
        double z = face.z + .5 + (.5 + away) * side.getStepZ() + along * across.getStepZ();
        double y = Math.max(face.top + LIFT - depth, endless ? -1e9 : face.bottom + .012);
        // Along the wall in the world, so that the threads go on from block to block.
        float place = (float) (side.getAxis() == Direction.Axis.X ? face.z + .5 + (s - .5) * across.getStepZ() : face.x + .5 + (s - .5) * across.getStepX());
        float torn = 0;
        if (free > .3f) {
            float thread = (float) StreamFilm.noise(place * 3.4, side.ordinal() * 11.3, depth * .12 + 40);
            torn = smooth((free - .3f) / 5) * (1 - .45f * volume) * smooth((thread - .25f) / .4f);
        }
        float white = .2f + .5f * smooth(free / 4);
        float clear = FastColor.ARGB32.alpha(frame.color) / 255f;
        float presence = ends.isEmpty() ? strength[0]
            : presence(face.fromX[column], face.fromZ[column], strength[1], ragged(depth, frame.time));
        float alpha = presence * (1 - .9f * torn) * (.62f + .38f * Math.max(clear, white)) * (.85f + .15f * strength[1]);
        if (endless) {
            alpha *= 1 - smooth((depth - .5f * drop) / (.5f * drop));
        }
        int tint = FastColor.ARGB32.lerp(white, frame.color, 0xFFF1FAFC);
        int color = FastColor.ARGB32.color(Math.round(255 * Mth.clamp(alpha, 0, 1)), Math.round(FastColor.ARGB32.red(tint) * shade),
            Math.round(FastColor.ARGB32.green(tint) * shade), Math.round(FastColor.ARGB32.blue(tint) * shade));
        boolean forward = (side.getAxis() == Direction.Axis.X ? across.getStepZ() : across.getStepX()) > 0;
        int cell = side.getAxis() == Direction.Axis.X ? face.z : face.x;
        frame.vertex(x, y, z, color, frame.run, ((cell & 1) + (forward ? s : 1 - s)) / 2, v, light);
    }
}
