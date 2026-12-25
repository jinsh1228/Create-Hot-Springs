package net.createhotsprings.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.createhotsprings.bath.BathShape;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.bath.BathWaterColor;
import net.createhotsprings.flow.ChannelBlock;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.river.RiverPool;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * The colour of the hot spring over river water (川湯). The pool is ordinary water, which is drawn after block entities, so the tint waits
 * until that is done and is then laid on the water's surface. It has no hard edge: it thins toward the gap the river comes in by, runs out
 * through it in a fading tongue, and lies in a faint round patch over hot gravel that is open to the river. All of it is drawn as one sheet,
 * each corner taking its colour from the cells round it.
 */
final class RiverWaterRenderer {
    private static final ResourceLocation STILL = ResourceLocation.withDefaultNamespace("block/water_still");
    /** Just over the surface of a still water block, which stands 8/9 of a block high. */
    static final float SURFACE = 0.892f;
    /** Blocks the water running out of a gap can be seen for, and the water round bare hot gravel. */
    private static final int TONGUE = 8;
    private static final double PATCH = 4.5;
    /** Ticks between looks at the water round the pools; what stands in the way of the colour may change at any time. */
    private static final int LOOK = 20;
    /** How much thicker the colour is laid on than in a bath. */
    private static final int THICKER = 72;
    private static final RenderType TINT = RenderType.create("hot_spring_river_tint", DefaultVertexFormat.BLOCK,
        VertexFormat.Mode.QUADS, 65536, false, true, RenderType.CompositeState.builder()
            .setShaderState(RenderType.RENDERTYPE_TRANSLUCENT_MOVING_BLOCK_SHADER)
            .setTextureState(RenderType.BLOCK_SHEET_MIPPED)
            .setLightmapState(RenderType.LIGHTMAP)
            .setTransparencyState(RenderType.TRANSLUCENT_TRANSPARENCY)
            .setWriteMaskState(RenderType.COLOR_WRITE)
            .setLayeringState(RenderType.VIEW_OFFSET_Z_LAYERING)
            .createCompositeState(false));
    private static final MultiBufferSource.BufferSource BUFFER = MultiBufferSource.immediate(new ByteBufferBuilder(65536));
    private static final List<BathSpoutBlockEntity> WAITING = new ArrayList<>();

    /** How strongly the colour lies on a cell of water, and the colour. */
    private record Tint(float weight, int color) { }

    /** The cells one hot gravel block colours, and what it was worked out from. */
    private record Patch(Object key, Long2ObjectLinkedOpenHashMap<Tint> cells) { }

    /** A cell of the sheet, with the colour of each corner: north-west, south-west, south-east and north-east. */
    private record Quad(BlockPos cell, int c00, int c01, int c11, int c10, int light) { }

    /** What shader packs show of a patch. */
    private record Body(Patch of, List<Quad> quads) { }

    private static final org.joml.Vector3f UP = new org.joml.Vector3f(0, 1, 0);
    private static final Map<BathSpoutBlockEntity, Patch> PATCHES = new WeakHashMap<>();
    private static final Map<BathSpoutBlockEntity, Body> BODIES = new WeakHashMap<>();
    private static List<Patch> sheetOf = List.of();
    private static List<Quad> sheet = List.of();

    private RiverWaterRenderer() { }

    /** Ponder has a late phase of its own; in the world the water waits for {@link #finish}. */
    static void draw(BathSpoutBlockEntity pool, PoseStack pose, MultiBufferSource buffers) {
        boolean pooled = pool.shape().whole() && !pool.water().isEmpty();
        if (!pooled && !pool.openToRiver()) {
            return;
        }
        if (pool.getLevel() == Minecraft.getInstance().level) {
            if (ShaderPacks.active()) {
                body(pool, pose.last(), buffers);
            } else {
                WAITING.add(pool);
            }
        } else {
            // A scene is small and its time stands still: nothing is kept.
            var out = BathSpoutRenderer.translucent(buffers);
            var patch = new Patch(null, cells(pool));
            var origin = pool.getBlockPos();
            var sprite = sprite();
            for (var quad : mesh(pool.getLevel(), List.of(patch))) {
                lay(quad, pose.last(), out, sprite, quad.cell().getX() - origin.getX(), quad.cell().getY() - origin.getY(),
                    quad.cell().getZ() - origin.getZ());
            }
            gates(pool, patch, pose.last(), out, sprite);
        }
    }

    /**
     * Shader packs draw the river as water of their own and a tint on it as glass, so there the colour lies in the water: a cloudy body, close
     * below the surface where the colour is full, which sinks to the bed of the river as it thins.
     */
    private static void body(BathSpoutBlockEntity pool, PoseStack.Pose pose, MultiBufferSource buffers) {
        if (ShaderPacks.shadows()) {
            return;
        }
        var level = pool.getLevel();
        var patch = patch(pool, level);
        var body = BODIES.get(pool);
        if (body == null || body.of() != patch) {
            body = new Body(patch, mesh(level, List.of(patch)).stream().filter(quad -> cloudy(level, quad)).toList());
            BODIES.put(pool, body);
        }
        if (body.quads().isEmpty()) {
            return;
        }
        var out = buffers.getBuffer(RenderType.solid());
        var sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(BathSpoutRenderer.CLOUD);
        var origin = pool.getBlockPos();
        boolean painted = ShaderPacks.paintsWater();
        for (var quad : body.quads()) {
            var cell = quad.cell();
            float x = cell.getX() - origin.getX();
            float y = cell.getY() - origin.getY() + SURFACE - .02f;
            float z = cell.getZ() - origin.getZ();
            int[] colors = {quad.c00(), quad.c01(), quad.c11(), quad.c10()};
            // A corner without colour has none to give, only the depth to which the body sinks there.
            int full = Integer.compareUnsigned(quad.c00(), quad.c11()) > 0 ? quad.c00() : quad.c11();
            int other = Integer.compareUnsigned(quad.c01(), quad.c10()) > 0 ? quad.c01() : quad.c10();
            full = Integer.compareUnsigned(full, other) > 0 ? full : other;
            for (int i = 0; i < 4; i++) {
                ShaderWater.body(pose.pose(), out, sprite, cell, i, x, y - depth(colors[i]), z, colors[i] >>> 24 == 0 ? full : colors[i], quad.light());
            }
            if (painted) {
                // Laid on the river after its water, which is painted like any other.
                var over = ShaderWater.foam(buffers);
                for (int i = 0; i < 4; i++) {
                    int dx = i >> 1;
                    int dz = i == 1 || i == 2 ? 1 : 0;
                    int alpha = ShaderWater.veilAlpha(colors[i] >>> 24);
                    Mesh.vertex(pose.pose(), over, x + dx, y + .02f + ShaderWater.VEIL_RISE, z + dz, alpha << 24 | (full & 0xFFFFFF),
                        sprite.getU(dx), sprite.getV(dz), quad.light(), UP);
                }
            }
        }
    }

    /** How far below the surface the cloudy body lies under a corner of the sheet, whose colour was laid on thicker. */
    private static float depth(int color) {
        return ShaderWater.cloudDepth(Math.max(0, (color >>> 24) - THICKER));
    }

    /** Whether any of the body is above the bed of the river. */
    private static boolean cloudy(Level level, Quad quad) {
        float depth = Math.min(Math.min(depth(quad.c00()), depth(quad.c01())), Math.min(depth(quad.c11()), depth(quad.c10())));
        int down = 0;
        while (down < depth - SURFACE && level.getFluidState(quad.cell().below(down + 1)).is(FluidTags.WATER)) {
            down++;
        }
        return depth < SURFACE + down;
    }

    private static Patch patch(BathSpoutBlockEntity pool, Level level) {
        var key = List.of(level.getGameTime() / LOOK, pool.shape(), pool.openToRiver(), pool.riverInlet(), pool.riverSeeps(), color(pool));
        var patch = PATCHES.get(pool);
        if (patch == null || !key.equals(patch.key())) {
            patch = new Patch(key, cells(pool));
            PATCHES.put(pool, patch);
        }
        return patch;
    }

    static void finish(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || WAITING.isEmpty()) {
            return;
        }
        var level = Minecraft.getInstance().level;
        var patches = new ArrayList<Patch>(WAITING.size());
        WAITING.removeIf(pool -> pool.isRemoved() || pool.getLevel() != level);
        for (var pool : WAITING) {
            patches.add(patch(pool, level));
        }
        if (!same(patches, sheetOf)) {
            sheetOf = patches;
            sheet = mesh(level, patches);
        }
        var eye = event.getCamera().getPosition();
        var pose = event.getPoseStack();
        var out = BUFFER.getBuffer(TINT);
        var sprite = sprite();
        for (var quad : sheet) {
            lay(quad, pose.last(), out, sprite, (float) (quad.cell().getX() - eye.x), (float) (quad.cell().getY() - eye.y),
                (float) (quad.cell().getZ() - eye.z));
        }
        for (int i = 0; i < WAITING.size(); i++) {
            var origin = WAITING.get(i).getBlockPos();
            pose.pushPose();
            pose.translate(origin.getX() - eye.x, origin.getY() - eye.y, origin.getZ() - eye.z);
            gates(WAITING.get(i), patches.get(i), pose.last(), out, sprite);
            pose.popPose();
        }
        WAITING.clear();
        BUFFER.endBatch(TINT);
    }

    private static boolean same(List<Patch> one, List<Patch> other) {
        if (one.size() != other.size()) {
            return false;
        }
        for (int i = 0; i < one.size(); i++) {
            if (one.get(i) != other.get(i)) {
                return false;
            }
        }
        return true;
    }

    private static TextureAtlasSprite sprite() {
        return Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(STILL);
    }

    /** The colour at full strength. The blue of the river below would swallow the thin tint of a bath, so it is laid on thicker. */
    private static int color(BathSpoutBlockEntity pool) {
        int tint = pool.water().isEmpty() ? pool.seepColor() : BathWaterColor.of(pool.water());
        return Math.min(230, (tint >>> 24) + THICKER) << 24 | tint & 0xFFFFFF;
    }

    /** Water whose surface is at the top of this block, with nothing lying on it. */
    private static boolean surface(Level level, BlockPos cell) {
        if (!level.getFluidState(cell).is(FluidTags.WATER)) {
            return false;
        }
        var above = cell.above();
        return !level.getFluidState(above).is(FluidTags.WATER) && !level.getBlockState(above).is(HSBlocks.BATH_COVER.get());
    }

    private static Long2ObjectLinkedOpenHashMap<Tint> cells(BathSpoutBlockEntity pool) {
        var cells = new Long2ObjectLinkedOpenHashMap<Tint>();
        if (pool.shape().whole() && !pool.water().isEmpty()) {
            pooled(pool, cells);
        } else if (pool.openToRiver()) {
            bare(pool, cells);
        }
        return cells;
    }

    /** A sluice gate that lets water through toward {@code side}. */
    private static boolean openGate(Level level, BlockPos pos, Direction side) {
        var state = level.getBlockState(pos);
        return state.getBlock() instanceof ChannelBlock.Gate && state.getValue(ChannelBlock.FACING).getAxis() == side.getAxis()
            && state.getValue(ChannelBlock.OPENING) > 0;
    }

    /** A dammed pool: full colour, thinner at the gaps, and a fading tongue of it outside them. */
    private static void pooled(BathSpoutBlockEntity pool, Long2ObjectLinkedOpenHashMap<Tint> cells) {
        var level = pool.getLevel();
        BathShape shape = pool.shape();
        int color = color(pool);
        double hot = pool.riverSeeps() * BathSpoutBlockEntity.SEEP_RATE;
        double cold = pool.riverInlet() * BathSpoutBlockEntity.INLET_RATE;
        float share = hot + cold > 0 ? (float) (hot / (hot + cold)) : 1;
        // The water just outside each gap, where the tongues begin.
        var mouths = new ArrayList<BlockPos>();
        var inner = new ArrayList<BlockPos>();
        if (pool.riverInlet() > 0) {
            for (var column : shape.columns()) {
                for (var side : Direction.Plane.HORIZONTAL) {
                    var next = column.relative(side);
                    if (shape.contains(next.getX(), next.getZ())) {
                        continue;
                    }
                    if (openGate(level, next, side)) {
                        next = next.relative(side);
                    }
                    if (!shape.contains(next.getX(), next.getZ()) && surface(level, next)) {
                        mouths.add(next);
                        inner.add(column);
                    }
                }
            }
        }
        for (var column : shape.columns()) {
            if (!surface(level, column)) {
                continue;
            }
            double near = Double.MAX_VALUE;
            for (var cell : inner) {
                near = Math.min(near, Math.sqrt(column.distSqr(cell)));
            }
            float thinned = (float) Math.max(0, 1 - near / 2.5) * 0.4f * (1 - share);
            cells.put(column.asLong(), new Tint(1 - thinned, color));
        }
        float strength = 0.65f + 0.3f * share;
        for (var mouth : mouths) {
            spread(level, mouth, TONGUE, strength, color, cells, shape);
        }
    }

    /** Over hot gravel open to the river: a faint round patch on the surface, however deep the gravel lies. */
    private static void bare(BathSpoutBlockEntity pool, Long2ObjectLinkedOpenHashMap<Tint> cells) {
        var level = pool.getLevel();
        var at = pool.getBlockPos().mutable();
        int depth = 0;
        while (depth < RiverPool.MAX_DEPTH && level.getFluidState(at.move(Direction.UP)).is(FluidTags.WATER)) {
            depth++;
        }
        if (depth == 0) {
            return;
        }
        var top = pool.getBlockPos().above(depth);
        if (surface(level, top)) {
            spread(level, top, PATCH, 0.6f / (1 + 0.15f * (depth - 1)), color(pool), cells, null);
        }
    }

    /** Lays the colour on the water that can be reached from {@code from} without leaving it, fading to nothing {@code reach} blocks away. */
    private static void spread(Level level, BlockPos from, double reach, float strength, int color, Long2ObjectLinkedOpenHashMap<Tint> cells,
        BathShape pool) {
        var queue = new ArrayDeque<BlockPos>();
        var seen = new LongOpenHashSet();
        queue.add(from);
        seen.add(from.asLong());
        while (!queue.isEmpty()) {
            var cell = queue.remove();
            double distance = Math.sqrt(cell.distSqr(from));
            float weight = (float) (strength * (1 - distance / reach));
            if (weight <= 0) {
                continue;
            }
            var before = cells.get(cell.asLong());
            if (before == null || before.weight() < weight) {
                cells.put(cell.asLong(), new Tint(weight, color));
            }
            for (var side : Direction.Plane.HORIZONTAL) {
                var next = cell.relative(side);
                if ((pool == null || !pool.contains(next.getX(), next.getZ())) && seen.add(next.asLong()) && surface(level, next)) {
                    queue.add(next);
                }
            }
        }
    }

    /** One sheet out of every patch: where two lie over each other the stronger colour counts, so that they never add up. */
    private static List<Quad> mesh(Level level, List<Patch> patches) {
        var cells = new Long2ObjectLinkedOpenHashMap<Tint>();
        for (var patch : patches) {
            for (var entry : patch.cells().long2ObjectEntrySet()) {
                var before = cells.get(entry.getLongKey());
                if (before == null || before.weight() < entry.getValue().weight()) {
                    cells.put(entry.getLongKey(), entry.getValue());
                }
            }
        }
        // The water round the coloured cells takes a corner of their colour, which lets it end softly.
        var drawn = new LongOpenHashSet(cells.keySet());
        var order = new ArrayList<BlockPos>(cells.size());
        for (long key : cells.keySet()) {
            order.add(BlockPos.of(key));
        }
        for (int i = 0, count = order.size(); i < count; i++) {
            var cell = order.get(i);
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    var next = cell.offset(dx, 0, dz);
                    if (drawn.add(next.asLong()) && surface(level, next)) {
                        order.add(next);
                    }
                }
            }
        }
        var quads = new ArrayList<Quad>(order.size());
        var above = new BlockPos.MutableBlockPos();
        for (var cell : order) {
            int c00 = corner(level, cells, cell, -1, -1);
            int c01 = corner(level, cells, cell, -1, 1);
            int c11 = corner(level, cells, cell, 1, 1);
            int c10 = corner(level, cells, cell, 1, -1);
            if ((c00 | c01 | c11 | c10) >>> 24 != 0) {
                quads.add(new Quad(cell, c00, c01, c11, c10, LevelRenderer.getLightColor(level, above.set(cell).move(0, 1, 0))));
            }
        }
        return quads;
    }

    /**
     * The colour of one corner of {@code cell}: the mean over the cells of water that meet there. Walls do not count, so the colour stands
     * full against them; water across the corner counts only when water leads round to it.
     */
    private static int corner(Level level, Long2ObjectLinkedOpenHashMap<Tint> cells, BlockPos cell, int dx, int dz) {
        var across = cell.offset(dx, 0, 0);
        var along = cell.offset(0, 0, dz);
        var beyond = cell.offset(dx, 0, dz);
        boolean acrossWet = surface(level, across);
        boolean alongWet = surface(level, along);
        float[] sum = new float[5];
        add(cells, cell, sum);
        if (acrossWet) {
            add(cells, across, sum);
        }
        if (alongWet) {
            add(cells, along, sum);
        }
        if ((acrossWet || alongWet) && surface(level, beyond)) {
            add(cells, beyond, sum);
        }
        if (sum[0] <= 0) {
            return 0;
        }
        int alpha = Math.round(sum[0] / sum[4]);
        return alpha << 24 | Math.round(sum[1] / sum[0]) << 16 | Math.round(sum[2] / sum[0]) << 8 | Math.round(sum[3] / sum[0]);
    }

    /** Adds one cell to the sums of alpha, the colour weighted by it, and the number of cells. */
    private static void add(Long2ObjectLinkedOpenHashMap<Tint> cells, BlockPos cell, float[] sum) {
        sum[4]++;
        var tint = cells.get(cell.asLong());
        if (tint == null) {
            return;
        }
        float alpha = tint.weight() * (tint.color() >>> 24);
        sum[0] += alpha;
        sum[1] += alpha * (tint.color() >> 16 & 255);
        sum[2] += alpha * (tint.color() >> 8 & 255);
        sum[3] += alpha * (tint.color() & 255);
    }

    /** The colour of the pool and of the tongue outside it go on into a sluice gate in the wall, up to the board from either side. */
    private static void gates(BathSpoutBlockEntity pool, Patch patch, PoseStack.Pose pose, VertexConsumer out, TextureAtlasSprite sprite) {
        if (!pool.shape().whole()) {
            return;
        }
        var level = pool.getLevel();
        var origin = pool.getBlockPos();
        for (var column : pool.shape().columns()) {
            var tint = patch.cells().get(column.asLong());
            if (tint == null) {
                continue;
            }
            for (var side : Direction.Plane.HORIZONTAL) {
                GateWater.beside(level, column, side, origin, column.getY() + SURFACE, pose, out, sprite, faded(tint));
                if (openGate(level, column.relative(side), side)) {
                    var mouth = column.relative(side, 2);
                    var outside = patch.cells().get(mouth.asLong());
                    if (outside != null) {
                        GateWater.beside(level, mouth, side.getOpposite(), origin, column.getY() + SURFACE, pose, out, sprite, faded(outside));
                    }
                }
            }
        }
    }

    private static int faded(Tint tint) {
        return Math.round(tint.weight() * (tint.color() >>> 24)) << 24 | tint.color() & 0xFFFFFF;
    }

    private static void lay(Quad quad, PoseStack.Pose pose, VertexConsumer out, TextureAtlasSprite sprite, float x, float y, float z) {
        float top = y + SURFACE;
        int light = quad.light();
        out.addVertex(pose, x, top, z).setColor(quad.c00()).setUv(sprite.getU0(), sprite.getV0()).setLight(light).setNormal(pose, 0, 1, 0);
        out.addVertex(pose, x, top, z + 1).setColor(quad.c01()).setUv(sprite.getU0(), sprite.getV1()).setLight(light).setNormal(pose, 0, 1, 0);
        out.addVertex(pose, x + 1, top, z + 1).setColor(quad.c11()).setUv(sprite.getU1(), sprite.getV1()).setLight(light).setNormal(pose, 0, 1, 0);
        out.addVertex(pose, x + 1, top, z).setColor(quad.c10()).setUv(sprite.getU1(), sprite.getV0()).setLight(light).setNormal(pose, 0, 1, 0);
    }
}
