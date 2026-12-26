package net.createhotsprings.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.PaneSketch;
import net.createhotsprings.bath.RoomClimate;
import net.createhotsprings.bath.SteamRoom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

/**
 * The fog on the inside of window panes. Drops grow in it and run down, each leaving a clear track, and a finger can draw in it. The film of a
 * pane is built once and kept until the pane changes.
 */
final class WindowFog {
    private static final ResourceLocation FILM = CreateHotSprings.id("block/window_fog");
    private static final ResourceLocation DROP = CreateHotSprings.id("block/window_drop");
    /** Blocks over which the pattern runs on, across and down. */
    private static final int WIDE = 8;
    private static final int HIGH = 4;
    /** How far the film stands off the pane. */
    private static final float OFF = .004f;
    private static final int SIZE = PaneSketch.SQUARES;

    /** Fog on which a finger leaves a mark. */
    private static final float TOUCHED = .12f;
    /** Seconds for which a mark stays clear, and those it then takes to fog over again; then the same for the track of a drop. */
    private static final int KEPT = 240;
    private static final int FADING = 60;
    private static final int TRACK_KEPT = 4;
    private static final int TRACK_FADING = 15;
    private static final int STEPS = 6;
    private static final float TRACK = .55f;
    /** Beyond this many blocks a pane also dries only because its bath is no longer looked at: what is drawn on it stays. */
    private static final int LOOKED_AT = 24;

    /** Fog in which drops gather until they run, and how many begin on a pane each tick when it is fogged fully. */
    private static final float RUNNING = .45f;
    private static final float RUNS = .0045f;
    private static final int NEAR = 14;
    private static final int MOST = 72;
    /** One in this many squares wiped by a finger gathers a drop at its lower edge. */
    private static final int WRUNG = 150;

    /** What is clear on a pane: the second in which each of its squares was wiped by a finger or crossed by a drop, or 0. */
    private static final class Sketch {
        final int[] wiped = new int[SIZE * SIZE];
        final int[] crossed = new int[SIZE * SIZE];
        int until;

        float clear(int square, int now) {
            return Math.max(left(wiped[square], now, KEPT, FADING), TRACK * left(crossed[square], now, TRACK_KEPT, TRACK_FADING));
        }

        private static float left(int since, int now, int kept, int fading) {
            if (since == 0) {
                return 0;
            }
            int age = now - since - kept;
            return age < 0 ? 1 : Math.max(0, 1 - (1 + age * STEPS / fading) / (float) STEPS);
        }

        boolean fades(int now) {
            for (int i = 0; i < wiped.length; i++) {
                if (clear(i, now) != clear(i, now - 1)) {
                    return true;
                }
            }
            return false;
        }
    }

    private static final class Pane {
        final BlockPos pos;
        final Direction side;
        BlockState state;
        float dew;
        float target;
        int light;
        /** The film as it was last built, from the corner of the block. */
        float[] places = new float[80];
        int[] looks = new int[16];
        int vertices;
        boolean stale = true;

        Pane(BlockPos pos, Direction side, BlockState state) {
            this.pos = pos;
            this.side = side;
            this.state = state;
        }

        /** How far out the glass stands at a place across it, or NaN beside it. */
        float surface(double across, double up) {
            var axis = side.getAxis();
            float found = Float.NaN;
            for (var box : state.getShape(Minecraft.getInstance().level, pos).toAabbs()) {
                if (box.min(wide(axis)) <= across && across <= box.max(wide(axis)) && box.minY <= up && up <= box.maxY) {
                    float off = off(side, box.min(axis), box.max(axis));
                    if (Float.isNaN(found) || off * side.getAxisDirection().getStep() > found * side.getAxisDirection().getStep()) {
                        found = off;
                    }
                }
            }
            return found;
        }
    }

    /** A drop on its way down the glass. Its place is counted in blocks from the origin of the world, in the plane of the pane. */
    private static final class Drop {
        Pane pane;
        double across;
        double up;
        double acrossBefore;
        double upBefore;
        float off;
        final float size;
        double aim;
        float grown;
        float speed;
        float goal;
        int change;
        float leaving;

        Drop(Pane pane, double across, double up, float off, float size) {
            this.pane = pane;
            this.across = across;
            this.up = up;
            acrossBefore = across;
            upBefore = up;
            aim = across;
            this.off = off;
            this.size = size;
        }
    }

    private static final org.joml.Matrix4f CLIP = new org.joml.Matrix4f();
    private static final org.joml.FrustumIntersection FRUSTUM = new org.joml.FrustumIntersection();

    private final List<Long2ObjectOpenHashMap<Pane>> panes = new ArrayList<>();
    private final Map<SteamRoom.Pane, Sketch> sketches = new HashMap<>();
    private final List<Drop> drops = new ArrayList<>();
    private final RandomSource random = RandomSource.create();
    private BlockPos origin = BlockPos.ZERO;
    private int seconds = 1;
    private int checkedGeneration = -1;

    WindowFog() {
        for (int i = 0; i < Direction.values().length; i++) {
            panes.add(new Long2ObjectOpenHashMap<>());
        }
    }

    private static Direction.Axis wide(Direction.Axis axis) {
        return axis == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X;
    }

    private static float off(Direction side, double low, double high) {
        return (float) (side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? high + OFF : low - OFF);
    }

    private static SteamRoom.Pane key(Pane pane) {
        return new SteamRoom.Pane(pane.pos, pane.side);
    }

    @Nullable
    private Pane pane(BlockPos pos, Direction side) {
        return panes.get(side.ordinal()).get(pos.asLong());
    }

    void clear() {
        panes.forEach(Long2ObjectOpenHashMap::clear);
        sketches.clear();
        drops.clear();
        checkedGeneration = -1;
    }

    // ---------------------------------------------------------------- once a second

    void begin() {
        for (var side : panes) {
            for (var pane : side.values()) {
                pane.target = 0;
            }
        }
    }

    void add(Level level, SteamRoom.Pane face, float target, boolean settled) {
        var side = panes.get(face.side().ordinal());
        var pane = side.get(face.pos().asLong());
        if (pane == null) {
            if (target == 0) {
                return;
            }
            pane = new Pane(face.pos(), face.side(), level.getBlockState(face.pos()));
            side.put(face.pos().asLong(), pane);
        }
        pane.target = Math.max(pane.target, target);
        if (settled && pane.dew < target) {
            pane.dew = target;
            pane.stale = true;
        }
    }

    void finish(Level level, @Nullable Vec3 eye) {
        seconds++;
        for (var side : panes) {
            side.values().removeIf(pane -> {
                float dew = RoomClimate.fog(pane.dew, pane.target);
                int light = dew > 0 ? light(level, pane) : pane.light;
                pane.stale |= dew != pane.dew || light != pane.light;
                pane.dew = dew;
                pane.light = light;
                if (dew == 0 && (eye == null || pane.pos.closerToCenterThan(eye, LOOKED_AT))) {
                    sketches.remove(key(pane));
                }
                return dew == 0 && pane.target == 0;
            });
        }
        sketches.entrySet().removeIf(entry -> {
            var pane = pane(entry.getKey().pos(), entry.getKey().side());
            if (pane != null && !pane.stale) {
                pane.stale = entry.getValue().fades(seconds);
            }
            return seconds >= entry.getValue().until;
        });
    }

    /** A fogged pane glows with the daylight behind it as well as with the lamps in front of it. */
    private static int light(Level level, Pane pane) {
        int inside = LevelRenderer.getLightColor(level, pane.pos.relative(pane.side));
        int behind = LevelRenderer.getLightColor(level, pane.pos.relative(pane.side.getOpposite()));
        return LightTexture.pack(Math.max(LightTexture.block(inside), LightTexture.block(behind)),
            Math.max(LightTexture.sky(inside), LightTexture.sky(behind)));
    }

    // ---------------------------------------------------------------- the finger

    /** Whether a finger would leave a mark on this side of a block. */
    boolean fogged(BlockPos pos, Direction side) {
        var pane = pane(pos, side);
        return pane != null && pane.dew >= TOUCHED;
    }

    /** Wipes one square of a pane. False where it was wiped just now. */
    boolean wipe(SteamRoom.Pane at, int square) {
        var pane = pane(at.pos(), at.side());
        if (pane == null || pane.dew < TOUCHED) {
            return false;
        }
        var sketch = sketches.computeIfAbsent(at, key -> new Sketch());
        if (sketch.wiped[square] == seconds) {
            return false;
        }
        boolean fresh = sketch.wiped[square] == 0;
        sketch.wiped[square] = seconds;
        sketch.until = seconds + KEPT + FADING;
        pane.stale = true;
        if (fresh && pane.side.getAxis().isHorizontal() && pane.dew >= RUNNING && random.nextInt(WRUNG) == 0) {
            begin(pane, (square % SIZE + .5) / SIZE, (square / SIZE + .1) / SIZE);
        }
        return true;
    }

    // ---------------------------------------------------------------- the drops

    void tick(Level level, @Nullable Vec3 eye, int steps) {
        boolean world = level == Minecraft.getInstance().level;
        int currentGeneration = world ? ClientBlocks.generation() : -1;
        boolean checkBlocks = !world || currentGeneration != checkedGeneration;
        if (world) {
            checkedGeneration = currentGeneration;
        }
        for (var side : panes) {
            if (side.isEmpty()) {
                continue;
            }
            if (checkBlocks) {
                side.values().removeIf(pane -> {
                    var state = level.getBlockState(pane.pos);
                    if (state != pane.state) {
                        // Broken, replaced, or a pane that joins its new neighbour.
                        pane.state = state;
                        pane.stale = true;
                        if (!state.is(SteamRoom.FOGGING_GLASS)) {
                            sketches.remove(key(pane));
                            return true;
                        }
                    }
                    if (pane.dew > RUNNING && pane.side.getAxis().isHorizontal()
                            && random.nextFloat() < RUNS * steps * (pane.dew - RUNNING) / (1 - RUNNING)
                            && (eye == null || pane.pos.closerToCenterThan(eye, NEAR))) {
                        begin(pane, .04 + .92 * random.nextDouble(), .2 + .78 * random.nextDouble());
                    }
                    return false;
                });
            } else {
                for (var pane : side.values()) {
                    if (pane.dew > RUNNING && pane.side.getAxis().isHorizontal()
                            && random.nextFloat() < RUNS * steps * (pane.dew - RUNNING) / (1 - RUNNING)
                            && (eye == null || pane.pos.closerToCenterThan(eye, NEAR))) {
                        begin(pane, .04 + .92 * random.nextDouble(), .2 + .78 * random.nextDouble());
                    }
                }
            }
        }
        drops.removeIf(drop -> {
            drop.acrossBefore = drop.across;
            drop.upBefore = drop.up;
            for (int i = 0; i < steps; i++) {
                run(drop);
            }
            return drop.leaving >= 1;
        });
    }

    private void begin(Pane pane, double across, double up) {
        float off = pane.surface(across, up);
        if (drops.size() < MOST && !Float.isNaN(off)) {
            int left = pane.side.getAxis() == Direction.Axis.X ? pane.pos.getZ() : pane.pos.getX();
            drops.add(new Drop(pane, left + across, pane.pos.getY() + up, off, random.nextFloat()));
        }
    }

    /** One tick: it grows, then runs by fits and starts, turning a little aside now and then, until the glass ends or dries. */
    private void run(Drop drop) {
        if (drop.leaving > 0) {
            drop.leaving += .06f;
            return;
        }
        if (drop.grown < 1) {
            drop.grown = Math.min(1, drop.grown + .03f);
            return;
        }
        if (--drop.change <= 0) {
            drop.change = 5 + random.nextInt(34);
            drop.goal = random.nextInt(4) == 0 ? 0 : (.005f + .034f * random.nextFloat()) * (.6f + .7f * drop.size);
            if (drop.speed > .008f && random.nextInt(3) == 0) {
                drop.aim = drop.across + (random.nextBoolean() ? 1 : -1) / 16.0;
            }
        }
        drop.speed += (drop.goal - drop.speed) * .16f;
        double across = drop.across + Mth.clamp(drop.aim - drop.across, -drop.speed * .6, drop.speed * .6);
        double up = drop.up - drop.speed;
        int left = Mth.floor(across);
        double foot = up - .05;
        var pos = drop.pane.side.getAxis() == Direction.Axis.X ? new BlockPos(drop.pane.pos.getX(), Mth.floor(foot), left)
            : new BlockPos(left, Mth.floor(foot), drop.pane.pos.getZ());
        var pane = pos.equals(drop.pane.pos) ? drop.pane : pane(pos, drop.pane.side);
        float off = pane == null || pane.dew < TOUCHED ? Float.NaN : pane.surface(across - left, foot - pos.getY());
        if (Float.isNaN(off)) {
            drop.leaving = .06f;
            return;
        }
        // The square it has left stays clear behind it.
        var side = pane.side;
        int a = Mth.floor(across * SIZE + .5);
        int b = Mth.floor(up * SIZE) + 2;
        if (a != Mth.floor(drop.across * SIZE + .5) || b != Mth.floor(drop.up * SIZE) + 2) {
            PaneSketch.stroke(a, b, a, b, (x, y) -> cross(PaneSketch.pane(pos, side, x, y), side, PaneSketch.square(x, y)));
        }
        drop.pane = pane;
        drop.across = across;
        drop.up = up;
        drop.off = off;
    }

    private void cross(BlockPos pos, Direction side, int square) {
        var pane = pane(pos, side);
        if (pane == null) {
            return;
        }
        var sketch = sketches.computeIfAbsent(key(pane), key -> new Sketch());
        sketch.crossed[square] = seconds;
        sketch.until = Math.max(sketch.until, seconds + TRACK_KEPT + TRACK_FADING);
        pane.stale = true;
    }

    // ---------------------------------------------------------------- the film

    /** Whether there is nothing to draw. */
    boolean dry() {
        BlockPos first = null;
        for (var side : panes) {
            for (var pane : side.values()) {
                if (pane.dew > 0) {
                    first = pane.pos;
                    break;
                }
            }
        }
        if (first == null) {
            return true;
        }
        origin = first;
        return false;
    }

    /** Where the pose must stand for {@link #draw}. */
    BlockPos origin() {
        return origin;
    }

    private void build(Pane pane, TextureAtlasSprite film) {
        pane.stale = false;
        pane.vertices = 0;
        if (pane.dew == 0) {
            return;
        }
        var sketch = sketches.get(key(pane));
        var axis = pane.side.getAxis();
        var high = axis.isVertical() ? Direction.Axis.Z : Direction.Axis.Y;
        for (var box : pane.state.getShape(Minecraft.getInstance().level, pane.pos).toAabbs()) {
            float off = off(pane.side, box.min(axis), box.max(axis));
            float left = (float) box.min(wide(axis));
            float right = (float) box.max(wide(axis));
            float low = (float) box.min(high);
            float top = (float) box.max(high);
            if (sketch == null) {
                quad(pane, film, 1, off, left, right, low, top);
            } else {
                around(pane, sketch, film, off, left, right, low, top);
            }
        }
    }

    /** The film around what is clear: stretches of squares that are equally clear, over as many rows as look the same. */
    private void around(Pane pane, Sketch sketch, TextureAtlasSprite film, float off, float left, float right, float low, float top) {
        for (int row = 0; row < SIZE;) {
            int next = row + 1;
            while (next < SIZE && alike(sketch, row, next)) {
                next++;
            }
            float bottom = Math.max(low, row / (float) SIZE);
            float upper = Math.min(top, next / (float) SIZE);
            for (int column = 0; column < SIZE && bottom < upper;) {
                float clear = sketch.clear(row * SIZE + column, seconds);
                int end = column + 1;
                while (end < SIZE && sketch.clear(row * SIZE + end, seconds) == clear) {
                    end++;
                }
                float from = Math.max(left, column / (float) SIZE);
                float to = Math.min(right, end / (float) SIZE);
                if (clear < 1 && from < to) {
                    quad(pane, film, 1 - clear, off, from, to, bottom, upper);
                }
                column = end;
            }
            row = next;
        }
    }

    private boolean alike(Sketch sketch, int row, int other) {
        for (int i = 0; i < SIZE; i++) {
            if (sketch.clear(row * SIZE + i, seconds) != sketch.clear(other * SIZE + i, seconds)) {
                return false;
            }
        }
        return true;
    }

    /** Seen from the room, and through the glass from behind. */
    private static void quad(Pane pane, TextureAtlasSprite film, float share, float off, float left, float right, float low, float top) {
        var axis = pane.side.getAxis();
        boolean flat = axis.isVertical();
        int column = Math.floorMod(axis == Direction.Axis.X ? pane.pos.getZ() : pane.pos.getX(), WIDE);
        int row = Math.floorMod(flat ? pane.pos.getZ() : -pane.pos.getY(), HIGH);
        for (int corner = 0; corner < 8; corner++) {
            int i = corner < 4 ? corner : 7 - corner;
            float a = i < 2 ? left : right;
            float b = i == 0 || i == 3 ? top : low;
            float down = flat ? b : 1 - b;
            vertex(pane, film.getU((column + a) / WIDE), film.getV((row + down) / HIGH), share, axis == Direction.Axis.X ? off : a,
                flat ? off : b, axis == Direction.Axis.X ? a : flat ? b : off);
        }
    }

    private static void vertex(Pane pane, float u, float v, float share, float x, float y, float z) {
        if (pane.vertices == pane.looks.length) {
            pane.looks = Arrays.copyOf(pane.looks, pane.looks.length * 2);
            pane.places = Arrays.copyOf(pane.places, pane.looks.length * 5);
        }
        int at = pane.vertices * 5;
        pane.places[at] = x;
        pane.places[at + 1] = y;
        pane.places[at + 2] = z;
        pane.places[at + 3] = u;
        pane.places[at + 4] = v;
        // Not every spot of a window fogs or clears at the same time.
        float uneven = unevenness(pane.pos.getX() + x, pane.pos.getY() + y, pane.pos.getZ() + z);
        float dew = Mth.clamp(pane.dew * 2.4f - uneven * .8f * (1 - pane.dew), 0, 1);
        pane.looks[pane.vertices++] = FastColor.ARGB32.color(Math.round(255 * dew * share), 255, 255, 255);
    }

    /** The same at a corner for all the panes that meet there and even in between, so the film runs on from one to the next. */
    private static float unevenness(double x, double y, double z) {
        int x0 = Mth.floor(x);
        int y0 = Mth.floor(y);
        int z0 = Mth.floor(z);
        return (float) Mth.lerp3(x - x0, y - y0, z - z0, uneven(x0, y0, z0), uneven(x0 + 1, y0, z0), uneven(x0, y0 + 1, z0),
            uneven(x0 + 1, y0 + 1, z0), uneven(x0, y0, z0 + 1), uneven(x0 + 1, y0, z0 + 1), uneven(x0, y0 + 1, z0 + 1),
            uneven(x0 + 1, y0 + 1, z0 + 1));
    }

    private static double uneven(int x, int y, int z) {
        return (Mth.getSeed(x, y, z) >>> 11 & 255) / 255.0;
    }

    /** Draws the film and the drops; the pose stands at {@link #origin}. */
    void draw(PoseStack.Pose pose, VertexConsumer out, float partial) {
        var mc = Minecraft.getInstance();
        var atlas = mc.getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        var film = atlas.apply(FILM);
        var normal = new Vector3f();
        boolean cull = WaterBuffer.fits(pose) && LakeSteam.canCull();
        Vec3 cam = cull ? mc.gameRenderer.getMainCamera().getPosition() : null;
        if (cull) {
            CLIP.set(com.mojang.blaze3d.systems.RenderSystem.getProjectionMatrix())
                .mul(com.mojang.blaze3d.systems.RenderSystem.getModelViewMatrix());
            FRUSTUM.set(CLIP, false);
        }
        for (var side : panes) {
            if (side.isEmpty()) {
                continue;
            }
            pose.transformNormal(side.values().iterator().next().side.getStepX(), side.values().iterator().next().side.getStepY(),
                side.values().iterator().next().side.getStepZ(), normal);
            for (var pane : side.values()) {
                if (cull && !FRUSTUM.testSphere((float) (pane.pos.getX() + .5 - cam.x), (float) (pane.pos.getY() + .5 - cam.y),
                        (float) (pane.pos.getZ() + .5 - cam.z), 1.25f)) {
                    continue;
                }
                if (pane.stale) {
                    build(pane, film);
                }
                float x = pane.pos.getX() - origin.getX();
                float y = pane.pos.getY() - origin.getY();
                float z = pane.pos.getZ() - origin.getZ();
                for (int i = 0; i < pane.vertices; i++) {
                    int at = i * 5;
                    Mesh.vertex(pose.pose(), out, x + pane.places[at], y + pane.places[at + 1], z + pane.places[at + 2], pane.looks[i],
                        pane.places[at + 3], pane.places[at + 4], pane.light, normal);
                }
            }
        }
        var sprite = atlas.apply(DROP);
        for (var drop : drops) {
            if (cull && !FRUSTUM.testSphere((float) (drop.pane.pos.getX() + .5 - cam.x), (float) (drop.up - cam.y),
                    (float) (drop.pane.pos.getZ() + .5 - cam.z), 1.1f)) {
                continue;
            }
            draw(drop, sprite, pose, out, partial, normal);
        }
    }

    private void draw(Drop drop, TextureAtlasSprite sprite, PoseStack.Pose pose, VertexConsumer out, float partial, Vector3f normal) {
        var pane = drop.pane;
        boolean turned = pane.side.getAxis() == Direction.Axis.X;
        float a = (float) (Mth.lerp(partial, drop.acrossBefore, drop.across) - (turned ? origin.getZ() : origin.getX()));
        float b = (float) (Mth.lerp(partial, drop.upBefore, drop.up) - origin.getY());
        float off = drop.off + OFF * pane.side.getAxisDirection().getStep()
            + (turned ? pane.pos.getX() - origin.getX() : pane.pos.getZ() - origin.getZ());
        float wide = (.032f + .018f * drop.size) * (.4f + .6f * drop.grown);
        float high = wide * (1.35f + drop.speed * 14);
        int color = FastColor.ARGB32.color(Math.round(255 * Math.min(1, drop.grown * 1.5f) * Math.max(0, 1 - drop.leaving)), 0xFFFFFF);
        pose.transformNormal(pane.side.getStepX(), 0, pane.side.getStepZ(), normal);
        for (int corner = 0; corner < 8; corner++) {
            int i = corner < 4 ? corner : 7 - corner;
            float across = a + (i < 2 ? -wide : wide);
            Mesh.vertex(pose.pose(), out, turned ? off : across, b + (i == 0 || i == 3 ? high : -high), turned ? across : off, color,
                i < 2 ? sprite.getU0() : sprite.getU1(), i == 0 || i == 3 ? sprite.getV0() : sprite.getV1(), pane.light, normal);
        }
    }
}
