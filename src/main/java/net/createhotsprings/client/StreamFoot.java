package net.createhotsprings.client;

import org.joml.Vector3f;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BiPredicate;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.river.FallFan;
import net.createhotsprings.river.FallFan.Columns;
import net.createhotsprings.flow.ChannelEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.phys.Vec3;

/**
 * What falling water does to the water it lands in, be it a fall of a hot river, of a flume or a single jet: white water heaped up against its
 * foot, foam that spreads and thins out, and rings that run outward. It moves, so it is drawn every frame, after the water it lies on. All of
 * it grows with the height of the fall and the flow.
 */
final class StreamFoot {
    /**
     * Foam lies closely over water and over other foam, so it writes no depth: a thin edge would cut a hole into what is drawn after it.
     */
    static final RenderType LAYER = RenderType.create("hot_spring_foam", DefaultVertexFormat.BLOCK, VertexFormat.Mode.QUADS, 262144, false, false,
        RenderType.CompositeState.builder()
            .setShaderState(RenderType.RENDERTYPE_TRANSLUCENT_MOVING_BLOCK_SHADER)
            .setTextureState(RenderType.BLOCK_SHEET_MIPPED)
            .setLightmapState(RenderType.LIGHTMAP)
            .setTransparencyState(RenderType.TRANSLUCENT_TRANSPARENCY)
            .setOutputState(RenderType.TRANSLUCENT_TARGET)
            .setWriteMaskState(RenderType.COLOR_WRITE)
            .createCompositeState(false));
    private static final ResourceLocation FOAM = CreateHotSprings.id("block/stream_foam");
    /** Each block of the pool is cut into this many pieces each way. */
    private static final int PIECES = 4;
    private static final int ROUND = 4;
    private static final int OUTWARD = 4;
    private static final int WHITE = 0xF4FBFA;
    /** Seen steeper than this from above, a fall that has opened covers the white water at its foot. */
    private static final double STEEP = .8;
    /** Banks up to this high are looked over for light. */
    private static final int BANK = 4;

    /**
     * Where falling water strikes: the middle of the line on which it lands, the way it was going (a unit vector), half the length of the line,
     * how hard it strikes from 0 to 1, how high and how far the white water heaps up, how far the foam spreads, and at which ends of the line
     * the heap is carried round. A free fall is heaped up behind as well.
     */
    record Landing(Vec3 strike, float dx, float dz, float half, float force, float height, float length, float spread, boolean leftEnd,
            boolean rightEnd, boolean free) {
        /** One block of the lip of a fall of a river. */
        static Landing river(BlockPos pool, Direction from, float drop, int flow, boolean leftEnd, boolean rightEnd, FallFan fan) {
            float force = ChannelEffects.force(drop, flow);
            double away = StreamFall.reach(drop) - .5;
            var strike = new Vec3(pool.getX() + .5 - from.getStepX() * away, pool.getY() + 1, pool.getZ() + .5 - from.getStepZ() * away);
            float opened = fan.opened(drop, drop);
            if (opened < .3f) {
                return new Landing(strike, -from.getStepX(), -from.getStepZ(), .5f, force, .12f + .85f * force, .3f + .95f * force,
                    .8f + 5.4f * force, leftEnd, rightEnd, false);
            }
            // A fall that has opened strikes along a longer line and over some depth, with white water on both sides of it.
            var drift = fan.drift(pool.getX() + .5 + from.getStepX() * .5, pool.getZ() + .5 + from.getStepZ() * .5, drop, drop, .5f);
            return new Landing(strike.add(drift.x, 0, drift.y), -from.getStepX(), -from.getStepZ(), .5f * fan.breadth(drop, drop), force,
                .12f + .85f * force, .3f + .95f * force + .42f * opened, .8f + 5.4f * force + .45f * opened, leftEnd, rightEnd, true);
        }

        /** One side of water that comes straight down: it is thrown outward, and lands less than a block from where it left. */
        static Landing hanging(BlockPos pool, Direction side, float drop, int flow, boolean leftEnd, boolean rightEnd, FallFan fan) {
            float force = ChannelEffects.force(drop, flow);
            double away = .5 - StreamFall.HANGING;
            float opened = fan.opened(drop, drop);
            var drift = fan.drift(pool.getX() + .5 + side.getStepX() * .5, pool.getZ() + .5 + side.getStepZ() * .5, drop, drop, .5f);
            var strike = new Vec3(pool.getX() + .5 + side.getStepX() * away + drift.x, pool.getY() + 1, pool.getZ() + .5 + side.getStepZ() * away + drift.y);
            return new Landing(strike, side.getStepX(), side.getStepZ(), .5f * fan.breadth(drop, drop), force, .12f + .85f * force,
                .3f + .95f * force + .42f * opened, .8f + 5.4f * force + .45f * opened, leftEnd, rightEnd, false);
        }

        /** A fall much narrower than a block. */
        static Landing jet(Vec3 strike, float dx, float dz, float half, float force) {
            return new Landing(strike, dx, dz, half, force, .06f + .9f * force, .1f + .3f * half + .95f * force, .3f + half + 3.4f * force,
                true, true, true);
        }

        /**
         * The same where the water has only the room of a step before it falls on.
         *
         * @param room  how far there is water before the fall
         * @param left  the same to its left, and right to its right
         */
        Landing onto(float drop, float room, float left, float right) {
            float hard = Mth.clamp(drop / 5, .2f, 1);
            float broad = Math.min(half, Math.max(.5f, Math.max(left, right)));
            return new Landing(strike, dx, dz, broad, force * hard, Math.min(height, .05f + .2f * drop), Math.min(length, Math.max(.1f, room)), spread,
                leftEnd && left > broad, rightEnd && right > broad, free);
        }

        /** The same on ground that has no water on it, over which the foam does not run far. */
        Landing soaking() {
            return new Landing(strike, dx, dz, half, force, height, length, Math.min(spread, half + .7f), leftEnd, rightEnd, free);
        }

        /** A weak jet only clouds the water around it. */
        float whiteness() {
            return free ? Math.min(1, .5f + 1.5f * force) : 1;
        }

        /** The same fall into a narrow trough, whose walls hold the white water in. */
        Landing within(float width) {
            return new Landing(strike, dx, dz, Math.min(half, width * .6f), force, Math.min(height, .3f), width * .35f, Math.min(spread, 1.6f),
                true, true, true);
        }
    }

    /** The part of a block that is covered by water, and the height of that water over the lower side of the block at its four corners. */
    record Cell(float x0, float x1, float z0, float z1, float[] height) {
        static Cell whole(float... height) {
            return new Cell(0, 1, 0, 1, height);
        }
    }

    /** The water into which something falls: what lies in a column of blocks, or null. */
    @FunctionalInterface
    interface Water {
        Cell at(int x, int z);
    }

    /** One block of foaming water: how far each corner of its pieces is from the fall, and how near that is for the fall. */
    private static final class Foam {
        final BlockPos pos;
        final Cell cell;
        final float[] distance;
        final float[] near;
        int light;
        long litTick = Long.MIN_VALUE;

        Foam(BlockPos pos, Cell cell, float[] distance, float[] near) {
            this.pos = pos;
            this.cell = cell;
            this.distance = distance;
            this.near = near;
        }
    }

    private static final org.joml.Matrix4f CLIP = new org.joml.Matrix4f();
    private static final org.joml.FrustumIntersection FRUSTUM = new org.joml.FrustumIntersection();
    private static final float[] RAY_A = new float[8];
    private static final float[] RAY_B = new float[8];

    private final List<Landing> landings = new ArrayList<>();
    private final it.unimi.dsi.fastutil.ints.IntArrayList landingLights = new it.unimi.dsi.fastutil.ints.IntArrayList();
    private final it.unimi.dsi.fastutil.longs.LongArrayList landingLitTicks = new it.unimi.dsi.fastutil.longs.LongArrayList();
    private final Long2ObjectOpenHashMap<Foam> foam = new Long2ObjectOpenHashMap<>();

    /** Looks at one falling column. */
    void add(FallFan.Falls falls, int x, int z, int flow, net.minecraft.client.multiplayer.ClientLevel level) {
        add(falls, x, z, flow, (cx, cz) -> true, level);
    }

    /** The same where only part of the water around it can be seen. */
    void add(FallFan.Falls falls, int x, int z, int flow, BiPredicate<Integer, Integer> seen) {
        add(falls, x, z, flow, seen, null);
    }

    private void add(FallFan.Falls falls, int x, int z, int flow, BiPredicate<Integer, Integer> seen,
            net.minecraft.client.multiplayer.ClientLevel level) {
        var columns = falls.columns();
        var fall = columns.at(x, z);
        if (fall == null || !fall.falls()) {
            return;
        }
        var fan = falls.at(x, z);
        for (var side : Direction.Plane.HORIZONTAL) {
            var lip = FallFan.lip(columns, x, z, fall, side);
            if (lip == null) {
                continue;
            }
            var along = side.getClockWise();
            var pool = new BlockPos(x, fall.surface(), z);
            boolean left = !joins(columns, x, z, fall.surface(), side, along);
            boolean right = !joins(columns, x, z, fall.surface(), side, along.getOpposite());
            // Water that hangs is thrown the other way, so its ends change places.
            var landing = OrdinaryFalls.hangs(fall) ? Landing.hanging(pool, side, lip - fall.surface(), flow, right, left, fan)
                : Landing.river(pool, side, lip + StreamFall.LIP - fall.surface() - 1, flow, left, right, fan);
            boolean ground = level != null && OrdinaryFalls.seems(fall) && level.getFluidState(pool).isEmpty();
            Water around = (cx, cz) -> {
                if (ground) {
                    // The game has no water there, or only a little. It splashes over the ground and is gone.
                    var floor = new BlockPos(cx, pool.getY(), cz);
                    if (level.hasChunkAt(floor) && OrdinaryFalls.water(level.getBlockState(floor.above()))) {
                        var heights = surface(level, floor.above());
                        for (int corner = 0; corner < heights.length; corner++) {
                            heights[corner]++;
                        }
                        return Cell.whole(heights);
                    }
                    return level.hasChunkAt(floor) && level.getBlockState(floor).isFaceSturdy(level, floor, Direction.UP)
                        && !level.getBlockState(floor.above()).isSolid() ? Cell.whole(1.014f, 1.014f, 1.014f, 1.014f) : null;
                }
                var water = columns.at(cx, cz);
                var pos = new BlockPos(cx, pool.getY(), cz);
                if (water != null) {
                    return water.surface() == pool.getY() && seen.test(cx, cz) ? Cell.whole(heights(columns, pos, StreamFall.LIP + .014f)) : null;
                }
                // Continue the same foam across exposed water of the sea, of a river or on the floor of a cave.
                if (level == null || !level.hasChunkAt(pos) || !OrdinaryFalls.water(level.getBlockState(pos)) || !level.getBlockState(pos.above()).isAir()) {
                    return null;
                }
                return Cell.whole(surface(level, pos));
            };
            if (level != null && fall.reach() == OrdinaryFalls.NO_REACH) {
                float drop = lip + StreamFall.LIP - fall.surface() - 1;
                float across = landing.half() + .3f;
                // The ends are named as seen along the way the white water runs.
                landing = landing.onto(drop, room(landing, landing.dx(), landing.dz(), .1f, landing.length(), around),
                    room(landing, landing.dz(), -landing.dx(), .1f, across, around), room(landing, -landing.dz(), landing.dx(), .1f, across, around));
                if (ground) {
                    landing = landing.soaking();
                }
            }
            add(landing, pool.getY(), around);
        }
    }

    /** How far there is water from the place where a fall strikes, looking from one distance to another. */
    private static float room(Landing landing, float dx, float dz, float from, float to, Water water) {
        float room = 0;
        for (float away = from; away <= to; away += .1f) {
            if (water.at(Mth.floor(landing.strike().x + dx * away), Mth.floor(landing.strike().z + dz * away)) == null) {
                return room;
            }
            room = away;
        }
        return room;
    }

    private static boolean joins(Columns columns, int x, int z, int surface, Direction side, Direction along) {
        var beside = columns.at(x + along.getStepX(), z + along.getStepZ());
        return beside != null && beside.surface() == surface && beside.falls()
            && FallFan.lip(columns, x + along.getStepX(), z + along.getStepZ(), beside, side) != null;
    }

    /** Adds a fall into water whose blocks lie at a height. */
    void add(Landing landing, int y, Water water) {
        landings.add(landing);
        landingLights.add(0);
        landingLitTicks.add(Long.MIN_VALUE);
        var strike = landing.strike();
        float spread = landing.spread();
        int side = PIECES + 1;
        for (int x = Mth.floor(strike.x - spread - landing.half()); x <= Mth.floor(strike.x + spread + landing.half()); x++) {
            for (int z = Mth.floor(strike.z - spread - landing.half()); z <= Mth.floor(strike.z + spread + landing.half()); z++) {
                long key = BlockPos.asLong(x, y, z);
                var known = foam.get(key);
                if (known == null) {
                    var cell = water.at(x, z);
                    if (cell == null) {
                        continue;
                    }
                    known = new Foam(new BlockPos(x, y, z), cell, new float[side * side], new float[side * side]);
                    Arrays.fill(known.distance, Float.MAX_VALUE);
                    foam.put(key, known);
                }
                var cell = known.cell;
                for (int i = 0; i <= PIECES; i++) {
                    for (int j = 0; j <= PIECES; j++) {
                        double px = x + Mth.lerp((float) i / PIECES, cell.x0(), cell.x1()) - strike.x;
                        double pz = z + Mth.lerp((float) j / PIECES, cell.z0(), cell.z1()) - strike.z;
                        double outward = px * landing.dx() + pz * landing.dz();
                        double along = Math.max(0, Math.abs(px * -landing.dz() + pz * landing.dx()) - landing.half());
                        float distance = (float) Math.sqrt(outward * outward + along * along);
                        int k = i * side + j;
                        known.distance[k] = Math.min(known.distance[k], distance);
                        known.near[k] = Math.max(known.near[k], landing.whiteness() * (1 - distance / spread));
                    }
                }
            }
        }
    }

    /** The game lifts the surface of water at every corner that touches falling water. */
    private static float[] heights(Columns columns, BlockPos pos, float level) {
        var heights = new float[4];
        for (int corner = 0; corner < 4; corner++) {
            heights[corner] = level;
            for (int touching = 0; touching < 4; touching++) {
                var water = columns.at(pos.getX() + (corner & 1) - (touching & 1), pos.getZ() + (corner >> 1) - (touching >> 1));
                if (water != null && water.surface() <= pos.getY() && water.top() > pos.getY()) {
                    heights[corner] = 1;
                }
            }
        }
        return heights;
    }

    /** The surface of water at its four corners as the game draws it: the mean of the blocks that meet there. */
    static float[] surface(BlockAndTintGetter level, BlockPos pos) {
        var kind = level.getFluidState(pos).getType();
        // Each block around it once: three by three.
        var around = new float[9];
        var cursor = new BlockPos.MutableBlockPos();
        for (int i = 0; i < 9; i++) {
            var state = level.getBlockState(cursor.setWithOffset(pos, i % 3 - 1, 0, i / 3 - 1));
            boolean water = kind.isSame(state.getFluidState().getType());
            around[i] = !water ? state.isSolid() ? -1 : 0
                : kind.isSame(level.getFluidState(cursor.move(Direction.UP)).getType()) ? 1 : state.getFluidState().getOwnHeight();
        }
        var heights = new float[4];
        for (int corner = 0; corner < 4; corner++) {
            float sum = 0;
            float weight = 0;
            boolean full = false;
            for (int touching = 0; touching < 4; touching++) {
                float height = around[(corner & 1) + (touching & 1) + 3 * ((corner >> 1) + (touching >> 1))];
                full |= height >= 1;
                float counts = height < 0 ? 0 : height >= .8f ? 10 : 1;
                sum += counts * height;
                weight += counts;
            }
            heights[corner] = full ? 1 : sum / weight + .013f;
        }
        return heights;
    }

    List<Landing> landings() {
        return landings;
    }

    /** Draws the foam within a distance of the eye. The pose stands at origin; time is in seconds. */
    void drawFoam(BlockAndTintGetter level, PoseStack pose, VertexConsumer out, Vec3 origin, Vec3 eye, double range, float time) {
        if (foam.isEmpty()) {
            return;
        }
        var mc = Minecraft.getInstance();
        boolean world = level == mc.level;
        boolean cull = world && LakeSteam.canCull();
        Vec3 cam = world ? mc.gameRenderer.getMainCamera().getPosition() : null;
        if (cull) {
            CLIP.set(com.mojang.blaze3d.systems.RenderSystem.getProjectionMatrix()).mul(com.mojang.blaze3d.systems.RenderSystem.getModelViewMatrix());
            FRUSTUM.set(CLIP, false);
        }
        long tick = world ? mc.level.getGameTime() : Long.MIN_VALUE;
        var sprite = mc.getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(FOAM);
        double rangeSqr = range * range;
        for (var cell : foam.values()) {
            var pos = cell.pos;
            double away = pos.distToCenterSqr(eye.x, eye.y, eye.z);
            if (away >= rangeSqr) {
                continue;
            }
            if (cull && !FRUSTUM.testSphere((float) (pos.getX() + .5 - cam.x), (float) (pos.getY() + .8 - cam.y), (float) (pos.getZ() + .5 - cam.z), 1.35f)) {
                continue;
            }
            foam(level, pose.last(), out, sprite, origin, cell, time, away < 28 * 28 ? 1 : 2, world, tick);
        }
    }

    /** Which of the white water to draw: what lies behind its falls as seen by the eye, what lies before them, or all of it at once. */
    enum Heaps { BEHIND, BEFORE, ALL }

    /**
     * How much of a heap lies before its own fall, from 0 to 1, so that nothing jumps as the eye goes round it. Seen from high above, a fall that has
     * opened hangs out over all of it.
     */
    private static float before(Landing landing, int way, Vec3 eye) {
        var strike = landing.strike();
        double ahead = way * ((eye.x - strike.x) * landing.dx() + (eye.z - strike.z) * landing.dz());
        double steep = landing.free() ? STEEP * Math.max(0, eye.y - strike.y) : 0;
        return (float) Mth.clamp(.5 + ahead - steep, 0, 1);
    }

    void drawHeaps(BlockAndTintGetter level, PoseStack pose, VertexConsumer out, Vec3 origin, Vec3 eye, double range, float time, Heaps which) {
        if (landings.isEmpty()) {
            return;
        }
        var mc = Minecraft.getInstance();
        boolean world = level == mc.level;
        boolean cull = world && LakeSteam.canCull();
        Vec3 cam = world ? mc.gameRenderer.getMainCamera().getPosition() : null;
        if (cull) {
            CLIP.set(com.mojang.blaze3d.systems.RenderSystem.getProjectionMatrix()).mul(com.mojang.blaze3d.systems.RenderSystem.getModelViewMatrix());
            FRUSTUM.set(CLIP, false);
        }
        long tick = world ? mc.level.getGameTime() : Long.MIN_VALUE;
        var sprite = mc.getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(FOAM);
        var lastPose = pose.last();
        lastPose.transformNormal(0, 1, 0, UP);
        double rangeSqr = range * range;
        for (int idx = 0, size = landings.size(); idx < size; idx++) {
            var landing = landings.get(idx);
            var strike = landing.strike();
            if (eye.distanceToSqr(strike) >= rangeSqr) {
                continue;
            }
            if (cull) {
                float reach = landing.half() + landing.length() * 1.4f + landing.height() + 1.0f;
                if (!FRUSTUM.testSphere((float) (strike.x - cam.x), (float) (strike.y - cam.y), (float) (strike.z - cam.z), reach)) {
                    continue;
                }
            }
            for (int way = 1; way >= (landing.free() ? -1 : 1); way -= 2) {
                float before = which == Heaps.ALL ? 1 : before(landing, way, eye);
                if (which == Heaps.BEHIND ? before < 1 : before > 0) {
                    float dense = which == Heaps.BEHIND ? 1 : before;
                    int light = landingLight(level, idx, strike, world, tick);
                    heap(lastPose, out, sprite, light, origin, landing, way * landing.dx(), way * landing.dz(), dense,
                        which == Heaps.BEFORE ? 0 : dense, time);
                }
            }
        }
    }

    private int landingLight(BlockAndTintGetter level, int idx, Vec3 strike, boolean world, long tick) {
        if (world && landingLitTicks.getLong(idx) == tick) {
            return landingLights.getInt(idx);
        }
        var lit = BlockPos.containing(strike);
        int light = LevelRenderer.getLightColor(level, lit);
        for (int i = 0; light == 0 && i < BANK; i++) {
            lit = lit.above();
            light = LevelRenderer.getLightColor(level, lit);
        }
        if (world) {
            landingLitTicks.set(idx, tick);
            landingLights.set(idx, light);
        }
        return light;
    }

    /** Reused on the render thread. */
    private static final int[] ALPHA = new int[(PIECES + 1) * (PIECES + 1)];
    private static final Vector3f UP = new Vector3f();

    private static void foam(BlockAndTintGetter level, PoseStack.Pose p, VertexConsumer out, TextureAtlasSprite sprite, Vec3 origin, Foam cell,
            float time, int step, boolean world, long tick) {
        var pos = cell.pos;
        int side = PIECES + 1;
        var alpha = ALPHA;
        Arrays.fill(alpha, 0);
        int most = 0;
        for (int i = 0; i <= PIECES; i += step) {
            for (int j = 0; j <= PIECES; j += step) {
                int k = i * side + j;
                float near = cell.near[k];
                if (near <= 0) {
                    continue;
                }
                double x = pos.getX() + Mth.lerp((float) i / PIECES, cell.cell.x0(), cell.cell.x1());
                double z = pos.getZ() + Mth.lerp((float) j / PIECES, cell.cell.z0(), cell.cell.z1());
                double uneven = StreamFilm.noise(x * 1.15, time * .7, z * 1.15);
                double churned = Mth.clamp(Math.pow(near, 1.35) * (.75 + 1.7 * uneven), 0, 1);
                double ring = Math.max(0, Math.sin((cell.distance[k] * .85 - time * .75 + .12 * uneven) * Mth.TWO_PI));
                double seen = Math.max(churned, .55 * ring * ring * Math.min(1, near * 1.8));
                alpha[k] = (int) (245 * seen);
                most = Math.max(most, alpha[k]);
            }
        }
        if (most < 5) {
            return;
        }
        int light;
        if (world && cell.litTick == tick) {
            light = cell.light;
        } else {
            light = LevelRenderer.getLightColor(level, pos.above());
            if (world) {
                cell.litTick = tick;
                cell.light = light;
            }
        }
        float x0 = (float) (pos.getX() - origin.x);
        float y0 = (float) (pos.getY() - origin.y) + .022f;
        float z0 = (float) (pos.getZ() - origin.z);
        p.transformNormal(0, 1, 0, UP);
        for (int i = 0; i < PIECES; i += step) {
            for (int j = 0; j < PIECES; j += step) {
                if (alpha[i * side + j] + alpha[i * side + j + step] + alpha[(i + step) * side + j + step] + alpha[(i + step) * side + j] < 8) {
                    continue;
                }
                corner(p, out, sprite, cell, light, x0, y0, z0, i, j);
                corner(p, out, sprite, cell, light, x0, y0, z0, i, j + step);
                corner(p, out, sprite, cell, light, x0, y0, z0, i + step, j + step);
                corner(p, out, sprite, cell, light, x0, y0, z0, i + step, j);
            }
        }
    }

    /**
     * The height of sloping water at a place in its block. It is drawn as two triangles, and which corners they join is up to the renderer: the higher
     * way, or the foam would dip below the water along one of them.
     */
    private static float height(float u, float v, float low, float x, float z, float both) {
        float one = u > v ? low + (x - low) * u + (both - x) * v : low + (z - low) * v + (both - z) * u;
        float other = u + v < 1 ? low + (x - low) * u + (z - low) * v : both + (z - both) * (1 - u) + (x - both) * (1 - v);
        return Math.max(one, other);
    }

    private static void corner(PoseStack.Pose p, VertexConsumer out, TextureAtlasSprite sprite, Foam cell, int light, float x0, float y0, float z0,
            int i, int j) {
        var pos = cell.pos;
        float u = Mth.lerp((float) i / PIECES, cell.cell.x0(), cell.cell.x1());
        float v = Mth.lerp((float) j / PIECES, cell.cell.z0(), cell.cell.z1());
        var height = cell.cell.height();
        float y = height(u, v, height[0], height[1], height[2], height[3]);
        Mesh.vertex(p.pose(), out, x0 + u, y0 + y, z0 + v, ALPHA[i * (PIECES + 1) + j] << 24 | WHITE, sprite.getU(((pos.getX() & 1) + u) / 2),
            sprite.getV(((pos.getZ() & 1) + v) / 2), light, UP);
    }

    private static void heap(PoseStack.Pose p, VertexConsumer out, TextureAtlasSprite sprite, int light, Vec3 origin, Landing landing, float dx,
            float dz, float dense, float crest, float time) {
        float half = landing.half();
        int parts = half > .3f ? ROUND * Math.max(1, Math.round(half * 1.5f)) : ROUND / 2;
        float[] last = RAY_A;
        float[] next = RAY_B;
        ray(last, origin, landing, dx, dz, time, -half, 0);
        for (int part = 0; part < parts; part++) {
            ray(next, origin, landing, dx, dz, time, ((part + 1f) / parts * 2 - 1) * half, 0);
            strip(p, out, sprite, light, last, next, dense, crest);
            float[] swap = last;
            last = next;
            next = swap;
        }
        if (landing.rightEnd()) {
            ray(last, origin, landing, dx, dz, time, half, 0);
            for (int part = 0; part < ROUND; part++) {
                ray(next, origin, landing, dx, dz, time, half, Mth.HALF_PI * (part + 1) / ROUND);
                strip(p, out, sprite, light, last, next, dense, crest);
                float[] swap = last;
                last = next;
                next = swap;
            }
        }
        if (landing.leftEnd()) {
            ray(last, origin, landing, dx, dz, time, -half, -0f);
            for (int part = 0; part < ROUND; part++) {
                ray(next, origin, landing, dx, dz, time, -half, -(Mth.HALF_PI * (part + 1) / ROUND));
                strip(p, out, sprite, light, next, last, dense, crest);
                float[] swap = last;
                last = next;
                next = swap;
            }
        }
    }

    private static void strip(PoseStack.Pose p, VertexConsumer out, TextureAtlasSprite sprite, int light, float[] a, float[] b, float dense, float crest) {
        var matrix = p.pose();
        for (int i = 0; i < OUTWARD; i++) {
            float t0 = (float) i / OUTWARD;
            float t1 = (i + 1f) / OUTWARD;
            float d0 = i == 0 ? crest : dense;
            corner(matrix, out, sprite, light, a, t0, d0);
            corner(matrix, out, sprite, light, b, t0, d0);
            corner(matrix, out, sprite, light, b, t1, dense);
            corner(matrix, out, sprite, light, a, t1, dense);
        }
    }

    /** Seen from above, lateral runs to the right of someone who looks along outward. Writes (x, y, z, dx, dz, height, length, u) into {@code dst}. */
    private static void ray(float[] dst, Vec3 origin, Landing landing, float outX, float outZ, float time, float along, float angle) {
        float acrossX = -outZ;
        float acrossZ = outX;
        double x = landing.strike().x + acrossX * along;
        double z = landing.strike().z + acrossZ * along;
        float cos = Mth.cos(angle);
        float sin = Mth.sin(angle);
        float dx = cos * outX + sin * acrossX;
        float dz = cos * outZ + sin * acrossZ;
        // By place, so that the heaps of neighbouring blocks join.
        double surge = StreamFilm.noise((x + .5 * dx) * 2.6, time * 2.6, (z + .5 * dz) * 2.6);
        double sway = StreamFilm.noise((x + .5 * dx) * 1.9 + 31, time * 1.7, (z + .5 * dz) * 1.9 + 7);
        dst[0] = (float) (x - origin.x);
        dst[1] = (float) (landing.strike().y - origin.y);
        dst[2] = (float) (z - origin.z);
        dst[3] = dx;
        dst[4] = dz;
        dst[5] = (float) (landing.height() * (.35 + 1.1 * surge));
        dst[6] = (float) (landing.length() * (.65 + .7 * sway));
        dst[7] = Mth.frac(along + .5f) * .5f + Math.abs(angle) / Mth.TWO_PI;
    }

    private static void corner(org.joml.Matrix4f matrix, VertexConsumer out, TextureAtlasSprite sprite, int light, float[] ray, float t, float dense) {
        // The crest reaches a little into the falling water, which hides where the two meet.
        float away = ray[6] * t - Math.min(.12f, ray[6] * .3f);
        float y = ray[1] + .03f + ray[5] * (1 - t) * (1 - t);
        int alpha = (int) (250 * dense * (1 - t * t));
        Mesh.vertex(matrix, out, ray[0] + ray[3] * away, y, ray[2] + ray[4] * away, alpha << 24 | WHITE,
            sprite.getU(ray[7]), sprite.getV(t / 2), light, UP);
    }
}
