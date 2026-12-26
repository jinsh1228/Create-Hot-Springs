package net.createhotsprings.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.bath.BathWaterColor;
import net.createhotsprings.flow.ChannelEntity;
import net.createhotsprings.flow.FlumeFall;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

/**
 * The foot of the water that falls from a flume or a spout: the same white water as under a fall of a hot river, kept to the bath, trough or
 * floor it lands on. The renderers of the flumes say where water lands; it is drawn once the water it lies on has been.
 */
final class JetFoot {
    private static final double RANGE = 48;
    /** The surroundings of a fall are looked at again after this many milliseconds, and forgotten when it has not been drawn for as long. */
    private static final long LOOK_AGAIN = 1000;
    private static final long DRAWN_LATELY = 250;

    private record Key(Object source, int branch) { }

    /** A fall with the water around it, as it was at a surface height. */
    private record Known(StreamFoot foot, StreamFoot.Landing landing, BathSpoutBlockEntity bath, Level level, long found) { }

    private static final Map<Key, Known> KNOWN = new HashMap<>();
    private static final Map<Key, Long> SEEN = new HashMap<>();
    /** Baths whose water is being drawn, with the time. */
    private static final Map<BathSpoutBlockEntity, Long> BATHS = new HashMap<>();
    /** What to draw in this frame. A set, as shader packs draw the block entities a second time for the shadows. */
    private static final Set<Known> QUEUE = new LinkedHashSet<>();
    private static long swept;

    private JetFoot() { }

    /**
     * Water that lands. The pose stands at the block of its source.
     *
     * @param strike where in the world; the height is only near enough, the water that lies there decides
     */
    static void land(BlockEntity source, int branch, Vec3 strike, float dx, float dz, float half, float force, PoseStack pose,
            MultiBufferSource buffers) {
        land(source.getLevel(), source.getBlockPos(), source, branch, strike, dx, dz, half, force, pose, buffers);
    }

    static void land(ChannelEntity source, int branch, Vec3 strike, float dx, float dz, FlumeFall fall, PoseStack pose, MultiBufferSource buffers) {
        land(source.getLevel(), source.getBlockPos(), source, branch, strike, dx, dz, fall.half(), fall.force(), pose, buffers, fall);
    }

    /** Water from a source that need not be a block entity of this mod; the pose stands at the block {@code from}. */
    static void land(Level level, BlockPos from, Object source, int branch, Vec3 strike, float dx, float dz, float half, float force, PoseStack pose,
            MultiBufferSource buffers) {
        land(level, from, source, branch, strike, dx, dz, half, force, pose, buffers, null);
    }

    private static void land(Level level, BlockPos from, Object source, int branch, Vec3 strike, float dx, float dz, float half, float force,
            PoseStack pose, MultiBufferSource buffers, FlumeFall fall) {
        long now = Util.getMillis();
        sweep(now);
        var key = new Key(source, branch);
        var known = KNOWN.get(key);
        if (known == null || now - known.found() > LOOK_AGAIN || Math.abs(known.landing().force() - force) > .02f
                || known.landing().strike().distanceToSqr(strike.x, known.landing().strike().y, strike.z) > 1e-3
                || known.bath() == null && Math.abs(known.landing().strike().y - strike.y) > .6) {
            var landing = fall == null ? StreamFoot.Landing.jet(strike, dx, dz, half, force)
                : new StreamFoot.Landing(strike, dx, dz, half, force, .065f + .085f * fall.strength(), .164f + .097f * fall.strength(),
                    .7f + .45f * fall.strength(), true, true, true);
            known = look(level, landing, now);
            KNOWN.put(key, known);
        }
        SEEN.put(key, now);
        if (level == Minecraft.getInstance().level) {
            QUEUE.add(known);
        } else if (known.bath() == null) {
            draw(known, pose, BathSpoutRenderer.translucent(buffers), Vec3.atLowerCornerOf(from), null, true, true);
        }
    }

    /** The water of a bath has been drawn. In a Ponder scene, which has no later moment, the feet in it follow at once. */
    static void bath(BathSpoutBlockEntity bath, PoseStack pose, MultiBufferSource buffers) {
        long now = Util.getMillis();
        BATHS.put(bath, now);
        if (bath.getLevel() == Minecraft.getInstance().level) {
            return;
        }
        var out = BathSpoutRenderer.translucent(buffers);
        var origin = Vec3.atLowerCornerOf(bath.getBlockPos());
        var landed = new ArrayList<Known>();
        for (var entry : KNOWN.entrySet()) {
            if (entry.getValue().bath() == bath && now - SEEN.getOrDefault(entry.getKey(), 0L) < DRAWN_LATELY) {
                landed.add(entry.getValue());
            }
        }
        // All of the foam first: these buffers write depth.
        for (var known : landed) {
            draw(known, pose, out, origin, null, true, false);
        }
        for (var known : landed) {
            draw(known, pose, out, origin, null, false, true);
        }
    }

    /** Draws what has landed in the world since the last frame. */
    static void finish(PoseStack pose, MultiBufferSource.BufferSource buffers, Vec3 eye) {
        if (QUEUE.isEmpty()) {
            return;
        }
        var out = ShaderWater.foam(buffers);
        for (var known : QUEUE) {
            draw(known, pose, out, eye, eye, true, false);
        }
        for (var known : QUEUE) {
            draw(known, pose, out, eye, eye, false, true);
        }
        QUEUE.clear();
        ShaderWater.finishFoam(buffers);
    }

    private static void draw(Known known, PoseStack pose, VertexConsumer out, Vec3 origin, Vec3 eye, boolean foam, boolean heaps) {
        var strike = known.landing().strike();
        var bath = known.bath();
        var level = known.level();
        // The water of a bath rises and sinks between two looks at it.
        double risen = bath == null ? 0 : surface(bath) - strike.y;
        float time = (level.getGameTime() % 24000 + Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false)) / 20f;
        var from = origin.add(0, -risen, 0);
        var near = eye == null ? strike : eye;
        if (foam) {
            known.foot().drawFoam(level, pose, out, from, near, RANGE, time);
        }
        if (heaps) {
            known.foot().drawHeaps(level, pose, out, from, near, RANGE, time, StreamFoot.Heaps.ALL);
        }
    }

    static void clear() {
        KNOWN.clear();
        SEEN.clear();
        BATHS.clear();
        asked = null;
        QUEUE.clear();
    }

    /** How cloudy the water of the bath at a place is, as {@link Haze#murk} says, or 0 where none has been drawn lately. */
    static float murk(Level level, double x, double z, double surface) {
        // Most who ask one after another ask for the same bath.
        if (asked == null || !holds(asked, level, x, z, surface)) {
            asked = null;
            for (var bath : BATHS.keySet()) {
                if (holds(bath, level, x, z, surface)) {
                    asked = bath;
                    break;
                }
            }
        }
        return asked == null ? 0 : Haze.murk(BathWaterColor.of(asked.water()) >>> 24);
    }

    /** The surface of a bath drawn lately that lies over a floor and below {@code from}, or NaN. */
    static double surface(Level level, double x, double z, double floor, double from) {
        for (var bath : BATHS.keySet()) {
            if (bath.getLevel() == level && !bath.isRemoved() && bath.shape().whole() && bath.shape().contains(Mth.floor(x), Mth.floor(z))) {
                double surface = surface(bath);
                if (surface > floor && surface < from && surface - floor < 3) {
                    return surface;
                }
            }
        }
        return Double.NaN;
    }

    private static BathSpoutBlockEntity asked;

    private static boolean holds(BathSpoutBlockEntity bath, Level level, double x, double z, double surface) {
        return bath.getLevel() == level && !bath.isRemoved() && bath.shape().whole() && bath.shape().contains(Mth.floor(x), Mth.floor(z))
            && Math.abs(surface(bath) - surface) < .5;
    }

    private static void sweep(long now) {
        if (now - swept < LOOK_AGAIN) {
            return;
        }
        swept = now;
        SEEN.values().removeIf(seen -> now - seen > LOOK_AGAIN);
        KNOWN.keySet().retainAll(SEEN.keySet());
        BATHS.values().removeIf(seen -> now - seen > LOOK_AGAIN);
        asked = null;
    }

    private static Known look(Level level, StreamFoot.Landing landing, long now) {
        var foot = new StreamFoot();
        var strike = landing.strike();
        int x = Mth.floor(strike.x);
        int z = Mth.floor(strike.z);
        for (var bath : BATHS.keySet()) {
            var shape = bath.shape();
            if (bath.getLevel() != level || bath.isRemoved() || !shape.whole() || !shape.contains(x, z)) {
                continue;
            }
            double surface = surface(bath);
            if (Math.abs(surface - strike.y) > 1.1) {
                continue;
            }
            int y = Mth.floor(surface) - 1;
            float height = (float) (surface - y);
            var at = new BlockPos.MutableBlockPos();
            var landed = at(landing, surface);
            foot.add(landed, y, (cx, cz) -> shape.contains(cx, cz) && !bath.covered(at.set(cx, shape.columns().getFirst().getY(), cz))
                ? StreamFoot.Cell.whole(height, height, height, height) : null);
            return new Known(foot, landed, bath, level, now);
        }
        var below = BlockPos.containing(strike);
        if (level.getBlockEntity(below) instanceof ChannelEntity trough) {
            return trough(level, foot, landing, trough, now);
        }
        // Water in the world, else a floor: the splash runs over what is level with the place where it lands.
        var fluid = level.getFluidState(below);
        boolean wet = !fluid.isEmpty();
        double surface = wet ? below.getY() + fluid.getHeight(level, below) : strike.y;
        int y = Mth.floor(surface) - 1;
        float height = (float) (surface - y);
        var landed = at(landing, surface);
        var open = open(level, x, z, surface, wet, Mth.ceil(landed.spread()));
        foot.add(landed, y, (cx, cz) -> open.contains(BlockPos.asLong(cx, 0, cz)) ? StreamFoot.Cell.whole(height, height, height, height) : null);
        return new Known(foot, landed, null, level, now);
    }

    /** Where the water of a bath is seen: in a pool of a river it stands no higher than the river does. */
    private static double surface(BathSpoutBlockEntity bath) {
        var shape = bath.shape();
        double surface = shape.surface(bath.water().amount());
        return bath.riverbed() ? Math.min(surface, shape.columns().getFirst().getY() + RiverWaterRenderer.SURFACE) : surface;
    }

    private static StreamFoot.Landing at(StreamFoot.Landing landing, double surface) {
        var strike = landing.strike();
        return new StreamFoot.Landing(new Vec3(strike.x, surface, strike.z), landing.dx(), landing.dz(), landing.half(), landing.force(),
            landing.height(), landing.length(), landing.spread(), landing.leftEnd(), landing.rightEnd(), landing.free());
    }

    /** Into another flume: along the water in it and in the flumes that go on from it at the same height. */
    private static Known trough(Level level, StreamFoot foot, StreamFoot.Landing landing, ChannelEntity trough, long now) {
        double surface = trough.getBlockPos().getY() + ChannelRenderer.depth(trough) + (trough.inletOffset() + trough.outletOffset()) / 2;
        float width = ChannelRenderer.width(trough);
        var landed = at(landing, surface).within(width);
        int y = Mth.floor(surface) - 1;
        float height = (float) (surface - y);
        var at = new BlockPos.MutableBlockPos();
        if (trough.slope()) {
            foot.add(landed, y, (cx, cz) -> null);
            return new Known(foot, landed, null, level, now);
        }
        foot.add(landed, y, (cx, cz) -> {
            if (!(level.getBlockEntity(at.set(cx, trough.getBlockPos().getY(), cz)) instanceof ChannelEntity part) || part.slope() || part.covered()
                    || part.amount() == 0 && part.flow() == 0) {
                return null;
            }
            float half = ChannelRenderer.width(part);
            float[] heights = { height, height, height, height };
            return part.facing().getAxis() == Direction.Axis.X ? new StreamFoot.Cell(0, 1, .5f - half, .5f + half, heights)
                : new StreamFoot.Cell(.5f - half, .5f + half, 0, 1, heights);
        });
        return new Known(foot, landed, null, level, now);
    }

    /** The columns a splash can run to from where it lands without crossing a wall or an edge. */
    private static Set<Long> open(Level level, int x, int z, double surface, boolean wet, int range) {
        var found = new HashSet<Long>();
        var next = new ArrayDeque<BlockPos>();
        next.add(new BlockPos(x, Mth.floor(surface - .03), z));
        while (!next.isEmpty()) {
            var pos = next.remove();
            if (Math.abs(pos.getX() - x) > range || Math.abs(pos.getZ() - z) > range || found.contains(BlockPos.asLong(pos.getX(), 0, pos.getZ()))) {
                continue;
            }
            var state = level.getBlockState(pos);
            boolean even;
            if (wet) {
                even = !state.getFluidState().isEmpty() && level.getFluidState(pos.above()).isEmpty()
                    && Math.abs(pos.getY() + state.getFluidState().getHeight(level, pos) - surface) < .1;
            } else {
                var shape = state.getCollisionShape(level, pos);
                even = !shape.isEmpty() && Math.abs(pos.getY() + shape.max(Direction.Axis.Y) - surface) < .06
                    && level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty();
            }
            if (!even) {
                continue;
            }
            found.add(BlockPos.asLong(pos.getX(), 0, pos.getZ()));
            for (var side : Direction.Plane.HORIZONTAL) {
                next.add(pos.relative(side));
            }
        }
        return found;
    }
}
