package net.createhotsprings.client;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.createhotsprings.bath.BathShape;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.river.HotStreamBlock;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Where a natural pool or a lake runs out into a hot river. The pool draws its own water and the river is a fluid of the level, so without this the
 * river shows its side to the pool and the two surfaces meet in a line. Here the pool's surface sinks to that of the river and takes on its
 * pattern and colour over the last blocks before it.
 */
final class RiverMouth {
    /** How far into the pool the river is seen, in blocks. */
    private static final float REACH = 2.4f;
    /** From how far off the deep water of a pool grows as pale as the river, in blocks. */
    private static final float SHOAL = 9;
    private static final int PIECES = 4;
    private static final int SIDE = PIECES + 1;
    /** The surface of the river over the lower side of its block, just under what the game draws. */
    private static final float RIVER = 8 / 9f - .003f;
    static final float LIP = RIVER + .001f;

    /** Cells of pools that touch a river, read by the threads that build the chunks. */
    private static final Set<Long> CELLS = ConcurrentHashMap.newKeySet();

    /** The ground under the pools near a river, with the height of the uppermost water: by its column, as in {@link ChunkPos#asLong}. */
    private static final Map<Long, Integer> UNDER = new ConcurrentHashMap<>();
    /** How far down a river its water looks like that of the pool it runs through or comes from, in blocks. */
    private static final int CARRIED = 16;
    /** The pools that touch a river, by their mouths. */
    private static final Map<RiverMouth, Pool> POOLS = new ConcurrentHashMap<>();

    /** Where a pool meets the river, the box around that, and the colour of the water in it. */
    private record Pool(int color, int[] x, int[] z, int fromX, int fromZ, int toX, int toZ, int y) { }

    /** One block of the edge over which the water leaves. */
    private record Edge(BlockPos river, Direction out) { }

    /** A cell of the pool near an edge: how much of the river shows at each corner of its pieces, and the river it runs into. */
    private record Cell(float[] near, BlockPos river, Look look) { }

    /** What that river looks like, asked for now and then. */
    private static final class Look {
        private static final int AGAIN = 20;
        private long until = Long.MIN_VALUE;
        private int color;
        private float murk;

        void see(BlockAndTintGetter level, BlockPos river) {
            long now = Util.getMillis() / 50;
            if (now >= until) {
                until = now + AGAIN;
                color = HotStreamClient.color(level, river);
                murk = Haze.murk(HotStreamClient.opacity(river));
            }
        }
    }

    private final Int2ObjectOpenHashMap<Cell> cells = new Int2ObjectOpenHashMap<>();
    private float[] deep = {};
    private Set<Long> known = Set.of();
    private Set<Long> under = Set.of();
    /** The blocks of rivers beside the pool. */
    private List<BlockPos> rivers = List.of();
    private long again;
    private BlockEntity owner;

    static boolean pool(int x, int y, int z) {
        return CELLS.contains(BlockPos.asLong(x, y, z));
    }

    /** Whether a place lies under the water of a pool that touches a river. */
    static boolean covered(int x, int y, int z) {
        var surface = UNDER.isEmpty() ? null : UNDER.get(ChunkPos.asLong(x, z));
        return surface != null && y <= surface;
    }

    static void clear() {
        CELLS.clear();
        UNDER.clear();
        POOLS.clear();
    }

    /** The colour of a river at a place, which near a pool is that of the pool. The river may bring water of its own there, and the two mix downstream. */
    static int like(BlockPos pos, int color, boolean pure) {
        if (POOLS.isEmpty()) {
            return color;
        }
        for (var pool : POOLS.values()) {
            if (pos.getX() <= pool.fromX - CARRIED || pos.getX() >= pool.toX + CARRIED || pos.getZ() <= pool.fromZ - CARRIED || pos.getZ() >= pool.toZ + CARRIED
                    || Math.abs(pos.getY() - pool.y) > CARRIED) {
                continue;
            }
            int nearest = CARRIED * CARRIED;
            for (int i = 0; i < pool.x.length; i++) {
                nearest = Math.min(nearest, Mth.square(pool.x[i] - pos.getX()) + Mth.square(pool.z[i] - pos.getZ()));
            }
            float share = 1 - Mth.sqrt(nearest) / CARRIED;
            if (share > 0) {
                color = FastColor.ARGB32.lerp(share * share * (3 - 2 * share), color, pure ? pool.color : HotStreamClient.running(pool.color));
            }
        }
        return color;
    }

    /** The water of the pool looks like this now. Anything but a slight change is seen in the river as well. */
    void colored(BlockEntity spout, int color) {
        if (rivers.isEmpty() || spout.getLevel() != Minecraft.getInstance().level) {
            return;
        }
        var before = POOLS.get(this);
        long now = Util.getMillis();
        if (before != null && (color == before.color || now < again || !differs(color, before.color))) {
            return;
        }
        again = now + 2000;
        owner = spout;
        int[] x = rivers.stream().mapToInt(BlockPos::getX).toArray();
        int[] z = rivers.stream().mapToInt(BlockPos::getZ).toArray();
        var pool = new Pool(color, x, z, Arrays.stream(x).min().getAsInt(), Arrays.stream(z).min().getAsInt(), Arrays.stream(x).max().getAsInt(),
            Arrays.stream(z).max().getAsInt(), rivers.getFirst().getY());
        POOLS.put(this, pool);
        dirty(pool);
    }

    private static boolean differs(int one, int other) {
        for (int shift = 0; shift < 32; shift += 8) {
            if (Math.abs((one >>> shift & 255) - (other >>> shift & 255)) > 3) {
                return true;
            }
        }
        return false;
    }

    /** Has the river around a pool built again. */
    private static void dirty(Pool pool) {
        Minecraft.getInstance().levelRenderer.setBlocksDirty(pool.fromX - CARRIED, pool.y - CARRIED, pool.fromZ - CARRIED, pool.toX + CARRIED, pool.y + 1,
            pool.toZ + CARRIED);
    }

    /** Forgets the pools that are gone. */
    static void prune() {
        for (var mouth : POOLS.keySet()) {
            if (mouth.owner.isRemoved()) {
                mouth.forget();
            }
        }
    }

    private void forget() {
        CELLS.removeAll(known);
        UNDER.keySet().removeAll(under);
        var pool = POOLS.remove(this);
        if (pool != null) {
            dirty(pool);
        }
        known = Set.of();
        under = Set.of();
        rivers = List.of();
    }

    /** Takes a new look at the edges. Bit n of a column's mark: there is a river on that side of it. */
    void find(Level level, BathShape shape, byte[] marks, Direction[] sides) {
        prune();
        cells.clear();
        var edges = new ArrayList<Edge>();
        var touching = new java.util.HashSet<Long>();
        var columns = shape.columns();
        for (int i = 0; i < marks.length; i++) {
            for (int side = 0; side < sides.length; side++) {
                if ((marks[i] >> side & 1) != 0) {
                    edges.add(new Edge(columns.get(i).relative(sides[side]), sides[side]));
                    touching.add(columns.get(i).asLong());
                }
            }
        }
        deep = new float[edges.isEmpty() ? 0 : marks.length];
        if (!edges.isEmpty()) {
            for (int i = 0; i < marks.length; i++) {
                var cell = cell(columns.get(i), edges);
                if (cell != null) {
                    cells.put(i, cell);
                }
                double nearest = SHOAL * SHOAL;
                for (var edge : edges) {
                    nearest = Math.min(nearest, edge.river().distSqr(columns.get(i).atY(edge.river().getY())));
                }
                float share = Mth.clamp((Mth.sqrt((float) nearest) - 1) / (SHOAL - 1), 0, 1);
                deep[i] = share * share * (3 - 2 * share);
            }
        }
        if (level != Minecraft.getInstance().level) {
            return;
        }
        var beds = new java.util.HashSet<Long>();
        for (int i : cells.keySet()) {
            var column = columns.get(i);
            beds.add(ChunkPos.asLong(column.getX(), column.getZ()));
            UNDER.put(ChunkPos.asLong(column.getX(), column.getZ()), edges.getFirst().river().getY());
        }
        var dry = new java.util.HashSet<>(under);
        dry.removeAll(beds);
        UNDER.keySet().removeAll(dry);
        under = beds;
        if (!touching.equals(known)) {
            rivers = edges.stream().map(Edge::river).distinct().toList();
            var old = POOLS.remove(this);
            if (old != null) {
                dirty(old);
            }
            var changed = new java.util.HashSet<>(known);
            changed.addAll(touching);
            CELLS.removeAll(known);
            CELLS.addAll(touching);
            known = touching;
            HotStreamClient.mouthChanged();
            for (long at : changed) {
                var pos = BlockPos.of(at);
                for (var side : Direction.Plane.HORIZONTAL) {
                    var beside = pos.relative(side);
                    Minecraft.getInstance().levelRenderer.setSectionDirty(SectionPos.blockToSectionCoord(beside.getX()),
                        SectionPos.blockToSectionCoord(beside.getY()), SectionPos.blockToSectionCoord(beside.getZ()));
                }
            }
        }
    }

    private static Cell cell(BlockPos column, List<Edge> edges) {
        float[] near = null;
        BlockPos river = null;
        float most = 0;
        for (var edge : edges) {
            if (Math.abs(edge.river().getX() - column.getX()) > REACH + 1 || Math.abs(edge.river().getZ() - column.getZ()) > REACH + 1) {
                continue;
            }
            for (int i = 0; i < SIDE; i++) {
                for (int j = 0; j < SIDE; j++) {
                    // How far a corner lies from the river's block, which it touches along the edge.
                    float x = column.getX() - edge.river().getX() + (float) i / PIECES;
                    float z = column.getZ() - edge.river().getZ() + (float) j / PIECES;
                    float dx = Math.max(0, Math.max(-x, x - 1));
                    float dz = Math.max(0, Math.max(-z, z - 1));
                    float share = 1 - Mth.sqrt(dx * dx + dz * dz) / REACH;
                    if (share <= 0) {
                        continue;
                    }
                    share = share * share * (3 - 2 * share);
                    if (near == null) {
                        near = new float[SIDE * SIDE];
                    }
                    near[i * SIDE + j] = Math.max(near[i * SIDE + j], share);
                    if (share > most) {
                        most = share;
                        river = edge.river();
                    }
                }
            }
        }
        return near == null ? null : new Cell(near, river, new Look());
    }

    /** How much of the colour that comes from its depth a column of the pool keeps: none where it runs out over the shallow bed of the river. */
    float deep(int column) {
        return deep.length == 0 ? 1 : deep[column];
    }

    boolean near(int column) {
        return cells.containsKey(column);
    }

    /** How much of a pool's own water is left at a corner of a cell. */
    float still(int column, int x, int z) {
        return 1 - cells.get(column).near()[x * PIECES * SIDE + z * PIECES];
    }

    /**
     * How much of the cloudiness of a pool is left there. The river takes it along, so that there is none lost, unless minerals were stirred into
     * the pool.
     *
     * @param murk how cloudy the pool is, as {@link Haze#murk} says. {@link #draw} has to have been called for the cell
     */
    float cloud(int column, int x, int z, float murk) {
        float river = cells.get(column).look().murk;
        return river >= murk ? 1 : Mth.lerp(still(column, x, z), river / murk, 1);
    }

    /**
     * The surface of one cell near the river.
     *
     * @param y the height of the pool there, and bottom that of the block its surface lies in, both from the origin of the pose
     */
    void draw(BlockAndTintGetter level, int column, PoseStack.Pose pose, VertexConsumer out, TextureAtlasSprite still, float x, float y, float z,
            float bottom, int color, int light) {
        var cell = cells.get(column);
        var state = level.getBlockState(cell.river());
        int direction = state.is(HSBlocks.HOT_STREAM.get()) ? state.getValue(HotStreamBlock.DIRECTION) : HotStreamBlock.STILL;
        boolean calm = direction == HotStreamBlock.STILL;
        var flow = calm ? still : Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(ChannelRenderer.FLOW);
        float angle = direction * Mth.PI / 4 - Mth.HALF_PI;
        float sin = calm ? 0 : Mth.sin(angle) / 2;
        float cos = calm ? 1 : Mth.cos(angle) / 2;
        cell.look().see(level, cell.river());
        int running = cell.look().color;
        // Shader packs draw both layers as if they were whole, and the upper one would end in a line.
        boolean packs = out == ShaderWater.SURFACE;
        float lower = Math.min(y, bottom + RIVER);
        for (int i = 0; i < PIECES; i++) {
            for (int j = 0; j < PIECES; j++) {
                for (int layer = 0; layer < (packs ? 1 : 2); layer++) {
                    for (int corner = 0; corner < 4; corner++) {
                        int a = i + (corner >> 1);
                        int b = j + (corner == 1 || corner == 2 ? 1 : 0);
                        float near = cell.near()[a * SIDE + b];
                        float u = (float) a / PIECES;
                        float v = (float) b / PIECES;
                        int tint = packs ? FastColor.ARGB32.lerp(near, color, running) : layer == 0 ? FallLip.faded(color, 1 - near) : FallLip.faded(running, near);
                        var sprite = layer == 0 ? still : flow;
                        float su = layer == 0 ? u : .5f + cos * (u - .5f) + sin * (v - .5f);
                        float sv = layer == 0 ? v : .5f - sin * (u - .5f) + cos * (v - .5f);
                        out.addVertex(pose, x + u, Mth.lerp(near, y, lower) + .001f * layer, z + v).setColor(tint).setUv(sprite.getU(su), sprite.getV(sv))
                            .setLight(light).setNormal(pose, 0, 1, 0);
                    }
                }
            }
        }
    }

    // ---- The river's side of it ----

    /** Whether a block of a river stands beside a pool that runs into it. */
    static boolean beside(BlockPos river) {
        if (CELLS.isEmpty()) {
            return false;
        }
        for (var side : Direction.Plane.HORIZONTAL) {
            if (CELLS.contains(BlockPos.asLong(river.getX() + side.getStepX(), river.getY(), river.getZ() + side.getStepZ()))) {
                return true;
            }
        }
        return false;
    }
}
