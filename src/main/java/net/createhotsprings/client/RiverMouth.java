package net.createhotsprings.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.createhotsprings.bath.BathShape;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.river.HotStreamBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;

/**
 * Where a natural pool or a lake runs out into a hot river. The pool draws its own water and the river is a fluid of the level, so without this the
 * river shows its side to the pool and the two surfaces meet in a line. Here the pool's surface sinks to that of the river and takes on its
 * pattern and colour over the last blocks before it.
 */
final class RiverMouth {
    /** How far into the pool the river is seen, in blocks. */
    private static final float REACH = 2.4f;
    private static final int PIECES = 4;
    private static final int SIDE = PIECES + 1;
    /** The surface of the river over the lower side of its block, just under what the game draws. */
    private static final float RIVER = 8 / 9f - .003f;
    static final float LIP = RIVER + .001f;

    /** Cells of pools that touch a river, read by the threads that build the chunks. */
    private static final Set<Long> CELLS = ConcurrentHashMap.newKeySet();

    /** One block of the edge over which the water leaves. */
    private record Edge(BlockPos river, Direction out) { }

    /** A cell of the pool near an edge: how much of the river shows at each corner of its pieces, and the river it runs into. */
    private record Cell(float[] near, BlockPos river) { }

    private final Int2ObjectOpenHashMap<Cell> cells = new Int2ObjectOpenHashMap<>();
    private Set<Long> known = Set.of();

    static boolean pool(int x, int y, int z) {
        return CELLS.contains(BlockPos.asLong(x, y, z));
    }

    static void clear() {
        CELLS.clear();
    }

    /** Takes a new look at the edges. Bit n of a column's mark: there is a river on that side of it. */
    void find(Level level, BathShape shape, byte[] rivers, Direction[] sides) {
        cells.clear();
        var edges = new ArrayList<Edge>();
        var touching = new java.util.HashSet<Long>();
        var columns = shape.columns();
        for (int i = 0; i < rivers.length; i++) {
            for (int side = 0; side < sides.length; side++) {
                if ((rivers[i] >> side & 1) != 0) {
                    edges.add(new Edge(columns.get(i).relative(sides[side]), sides[side]));
                    touching.add(columns.get(i).asLong());
                }
            }
        }
        if (!edges.isEmpty()) {
            for (int i = 0; i < rivers.length; i++) {
                var cell = cell(columns.get(i), edges);
                if (cell != null) {
                    cells.put(i, cell);
                }
            }
        }
        if (level == Minecraft.getInstance().level && !touching.equals(known)) {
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
        return near == null ? null : new Cell(near, river);
    }

    boolean near(int column) {
        return cells.containsKey(column);
    }

    /** How much of a pool's own water is left at a corner of a cell. */
    float still(int column, int x, int z) {
        return 1 - cells.get(column).near()[x * PIECES * SIDE + z * PIECES];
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
        int running = HotStreamClient.color(level, cell.river());
        float lower = Math.min(y, bottom + RIVER);
        for (int i = 0; i < PIECES; i++) {
            for (int j = 0; j < PIECES; j++) {
                for (int layer = 0; layer < 2; layer++) {
                    for (int corner = 0; corner < 4; corner++) {
                        int a = i + (corner >> 1);
                        int b = j + (corner == 1 || corner == 2 ? 1 : 0);
                        float near = cell.near()[a * SIDE + b];
                        float u = (float) a / PIECES;
                        float v = (float) b / PIECES;
                        int tint = layer == 0 ? FallLip.faded(color, 1 - near) : FallLip.faded(running, near);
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

    /** The level with river water in the cells of the pools, so that the game draws no side of the river towards them. */
    record Joined(BlockAndTintGetter level) implements BlockAndTintGetter {
        private static boolean pool(BlockPos pos) {
            return CELLS.contains(pos.asLong());
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            return pool(pos) ? HSBlocks.HOT_STREAM.get().defaultBlockState() : level.getBlockState(pos);
        }

        @Override
        public FluidState getFluidState(BlockPos pos) {
            return pool(pos) ? HSBlocks.HOT_STREAM.get().defaultBlockState().getFluidState() : level.getFluidState(pos);
        }

        @Override
        public BlockEntity getBlockEntity(BlockPos pos) {
            return level.getBlockEntity(pos);
        }

        @Override
        public float getShade(Direction direction, boolean shade) {
            return level.getShade(direction, shade);
        }

        @Override
        public LevelLightEngine getLightEngine() {
            return level.getLightEngine();
        }

        @Override
        public int getBrightness(net.minecraft.world.level.LightLayer layer, BlockPos pos) {
            return level.getBrightness(layer, pos);
        }

        @Override
        public int getBlockTint(BlockPos pos, ColorResolver resolver) {
            return level.getBlockTint(pos, resolver);
        }

        @Override
        public int getHeight() {
            return level.getHeight();
        }

        @Override
        public int getMinBuildHeight() {
            return level.getMinBuildHeight();
        }
    }
}
