package net.createhotsprings.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.client.ChannelRenderer.Section;
import net.createhotsprings.river.FallFan;
import net.createhotsprings.river.HotStreamBlock;
import net.createhotsprings.river.StreamChunk;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.phys.Vec2;

/**
 * The falls of a hot river. Water leaves the lip as from a flume, in strands that bend over it and turn white. In a tall fall the strands soon
 * break up: torn white masses go down in ribbons with soft, ragged sides that lie over one another, turn about the fall and open like a fan as
 * {@link FallFan} says, with loose drops around them and mist drifting off the sides. The ribbons stand still and their texture runs, so a fall is drawn
 * once into a mesh of {@link FallCurtains}. The mesh of the chunk section has none of it: there the film at the lip would cut holes into the river.
 */
final class StreamFall {
    /** Where the surface of a river lies in its uppermost block. */
    static final float LIP = 0.875f;
    /** How far the water that comes straight down through a hole draws together. */
    static final float HANGING = .12f;
    private static final int[][] POOL = { { 0, 0 }, { 0, 1 }, { 1, 1 }, { 1, 0 } };
    private static final float OVERLAP = .015f;
    private static final int LANES = 7;
    private static final int CORNER_LANES = 4;
    /** Broad water is churned by the rock sooner than the smooth sheet from a flume. */
    static final float CHURN = 1.5f;

    private static final ResourceLocation MASS = CreateHotSprings.id("block/fall_mass");
    private static final ResourceLocation DROPS = CreateHotSprings.id("block/fall_drops");
    private static final ResourceLocation MIST = CreateHotSprings.id("block/fall_mist");
    /** Ribbons of torn water from each block of the lip, from the back of the fall to its front. */
    private static final int MASSES = 8;
    /** Broad ribbons that fill its inside. */
    private static final int HEARTS = 3;
    /** Falls lower than this keep their strands all the way down; those higher by {@link #BREAKING} lose them altogether. */
    private static final float WHOLE = 5;
    private static final float BREAKING = 4;
    /** How far the strands of a tall fall go before nothing is left of them. */
    private static final float STRANDS = 7;
    /** The lowest part of a tall fall never hides the white water heaped up at its foot. */
    private static final float FOOT = 4;
    /** Speed of the water at the lip and the speed at which the air holds it, in blocks a second. */
    private static final float SLOW = 2.6f;
    private static final float FAST = 9;
    /** Seconds in which the texture of a ribbon runs through once, and the pieces in which one such run is drawn. */
    private static final float RUN = 1.6f;
    private static final int PIECES = 8;

    private static final ResourceLocation[] MOVING = { MASS, DROPS, MIST, ChannelRenderer.CASCADE, ChannelRenderer.FLOW, ChannelRenderer.FOAM };
    private static int keptFrame = -1;

    private StreamFall() { }

    /**
     * To be called for every frame in which a finished mesh of falls is drawn. Sodium only moves the sprites that were asked for since the last one,
     * and nothing else asks for these.
     */
    static void keepMoving() {
        int frame = WorldWater.frame();
        if (keptFrame == frame) {
            return;
        }
        keptFrame = frame;
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        for (var sprite : MOVING) {
            atlas.apply(sprite);
        }
        if (ShaderPacks.active()) {
            FaintSprites.keepMoving(MOVING);
        }
    }

    static float reach(float height) {
        return Math.min(.86f, .4f * Mth.sqrt(height));
    }

    /** The part of a column's low falls between two heights, relative to origin, for a scene. {@link #tear} draws those of the world. */
    static void draw(BlockAndTintGetter level, PoseStack pose, VertexConsumer out, BlockPos origin, FallFan.Columns columns, int x, int z,
            StreamChunk.Water fall, int color, int from, int to) {
        if (!fall.falls()) {
            return;
        }
        for (var side : Direction.Plane.HORIZONTAL) {
            var lip = FallFan.lip(columns, x, z, fall, side);
            if (lip == null) {
                continue;
            }
            var over = over(level, out, x, z, fall, side, lip, color, from, to);
            if (over.torn() == 0) {
                over.strands(pose, origin, columns, null, true);
            }
        }
    }

    /**
     * The pool under a fall has water above it, so the game leaves out its surface.
     *
     * @param below whether to draw it as seen from below as well, for a layer that is culled
     */
    static void pool(BlockAndTintGetter level, PoseStack.Pose p, VertexConsumer out, BlockPos origin, int x, int z, StreamChunk.Water fall,
            int color, boolean below) {
        // On a step it is as white as the water that comes from above and runs on.
        var foam = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
            .apply(OrdinaryFalls.step(fall) ? ChannelRenderer.CASCADE : ChannelRenderer.FOAM);
        int light = LevelRenderer.getLightColor(level, new BlockPos(x, fall.surface(), z));
        int tint = OrdinaryFalls.step(fall) ? whitened(color, OrdinaryFalls.churned(fall) / CHURN, 1) : ChannelRenderer.aerated(color, .9f, 1);
        float px = x - origin.getX();
        float py = fall.surface() + 1 - origin.getY();
        float pz = z - origin.getZ();
        // The water that falls on from a step is in another mesh, so without this a line of dots would be left open between the two.
        float over = OrdinaryFalls.step(fall) ? OVERLAP : 0;
        for (int i = 0; i < (below ? 2 : 1) * POOL.length; i++) {
            var corner = POOL[i < POOL.length ? i : 2 * POOL.length - 1 - i];
            float cx = px + corner[0] + over * (2 * corner[0] - 1);
            float cz = pz + corner[1] + over * (2 * corner[1] - 1);
            out.addVertex(p, cx, py, cz).setColor(FastColor.ARGB32.color(FastColor.ARGB32.alpha(color), tint))
                .setUv(foam.getU(corner[0]), foam.getV(corner[1])).setLight(light).setNormal(p, 0, 1, 0);
        }
    }

    private static Fall over(BlockAndTintGetter level, VertexConsumer out, int x, int z, StreamChunk.Water fall, Direction side, int lip, int color,
            int from, int to) {
        float start = LIP;
        if (OrdinaryFalls.hangs(fall)) {
            start = 1;
        } else if (fall.reach() == OrdinaryFalls.NO_REACH) {
            // This water is seldom as high as a river.
            var edge = new BlockPos(x + side.getStepX(), lip, z + side.getStepZ());
            var right = side.getOpposite().getClockWise();
            start = (brim(level, edge, side.getOpposite(), right.getOpposite()) + brim(level, edge, side.getOpposite(), right)) / 2;
        }
        // The game does not lift the water under a fall that is only seen.
        float into = OrdinaryFalls.seems(fall) ? .12f : .03f;
        return new Fall(level, out, x, z, lip, start, start - (fall.surface() + 1 - lip) + into, side, color, fall, from, to,
            new int[fall.top() - fall.surface() + 3]);
    }

    /** How far the water of a fall leaps from the lip. Through a hole it only draws together. */
    private static float reach(StreamChunk.Water fall, float height) {
        return OrdinaryFalls.hangs(fall) ? HANGING : reach(height);
    }

    /**
     * A column's falls from the lip to the pool, relative to origin.
     *
     * @param solid takes what is dense enough to hide the things behind the fall
     * @param pool whether to draw the surface of the pool under it as well
     */
    static void tear(BlockAndTintGetter level, PoseStack pose, VertexConsumer out, VertexConsumer solid, BlockPos origin, FallFan.Falls falls, int x, int z,
            StreamChunk.Water fall, int color, boolean pool) {
        if (pool && !OrdinaryFalls.seems(fall)) {
            pool(level, pose.last(), out, origin, x, z, fall, color, false);
        }
        for (var side : Direction.Plane.HORIZONTAL) {
            var lip = FallFan.lip(falls.columns(), x, z, fall, side);
            if (lip == null) {
                continue;
            }
            var over = over(level, out, x, z, fall, side, lip, color, Integer.MIN_VALUE, Integer.MAX_VALUE);
            if (over.torn() == 0) {
                over.strands(pose, origin, falls.columns(), null, true);
                over(level, solid, x, z, fall, side, lip, color, Integer.MIN_VALUE, Integer.MAX_VALUE)
                    .strands(pose, origin, falls.columns(), null, false);
            } else {
                var fan = falls.at(x, z);
                over.strands(pose, origin, falls.columns(), fan, true);
                over.masses(pose.last(), origin, falls.columns(), fan);
                var inside = over(level, solid, x, z, fall, side, lip, color, Integer.MIN_VALUE, Integer.MAX_VALUE);
                inside.strands(pose, origin, falls.columns(), fan, false);
                inside.hearts(pose.last(), origin, fan, inside.height - FOOT);
            }
        }
    }

    /** The height of the water at one end of an edge it falls over, as the game draws it: the mean of the four blocks that meet there. */
    private static float brim(BlockAndTintGetter level, BlockPos edge, Direction toward, Direction end) {
        var kind = level.getFluidState(edge).getType();
        float sum = 0;
        float weight = 0;
        for (var at : new BlockPos[] { edge, edge.relative(toward), edge.relative(end), edge.relative(toward).relative(end) }) {
            var state = level.getBlockState(at);
            boolean water = kind.isSame(state.getFluidState().getType());
            if (water && kind.isSame(level.getFluidState(at.above()).getType())) {
                return 1;
            }
            if (!water && state.isSolid()) {
                continue;
            }
            float height = water ? state.getFluidState().getOwnHeight() : 0;
            float counts = height >= .8f ? 10 : 1;
            sum += counts * height;
            weight += counts;
        }
        return weight == 0 ? LIP : sum / weight - .001f;
    }

    /** The surface of the river, running on over the edge as the game would draw it if it went on. */
    private static FallLip film(BlockAndTintGetter level, BlockPos edge, Direction toward, int direction, int color) {
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        boolean still = direction == HotStreamBlock.STILL;
        float angle = direction * Mth.PI / 4 - Mth.HALF_PI;
        float sin = Mth.sin(angle) / 2;
        float cos = Mth.cos(angle) / 2;
        var skin = still ? FallLip.Skin.block(toward, 1, 0, 0, 1) : FallLip.Skin.block(toward, cos, sin, -sin, cos);
        int below = LevelRenderer.getLightColor(level, edge);
        int above = LevelRenderer.getLightColor(level, edge.above());
        int light = Math.max(below & 0xffff, above & 0xffff) | Math.max(below >>> 16, above >>> 16) << 16;
        return new FallLip(atlas.apply(still ? ChannelRenderer.FOAM : ChannelRenderer.FLOW), skin, FallLip.broken(color), light);
    }

    /** A place at the lip and the way its water goes: that is -Z, with X to the right of it. */
    private record Frame(Vec2 at, Vec2 way) {
        Vec2 level(float x, float z) {
            return new Vec2(at.x - way.y * x - way.x * z, at.y + way.x * x - way.y * z);
        }

        /** A way over the ground, as X and Z of this frame. */
        Vec2 local(Vec2 over) {
            return new Vec2(over.y * way.x - over.x * way.y, -over.x * way.x - over.y * way.y);
        }

        /** Seen from a place in this frame, turned to the left. */
        Frame turned(float x, float z, float angle) {
            float sin = Mth.sin(angle);
            float cos = Mth.cos(angle);
            return new Frame(level(x, z), new Vec2(way.x * cos + way.y * sin, way.y * cos - way.x * sin));
        }
    }

    /**
     * A low fall of water that runs by the rules of the game has no banks to hold it, so where nothing falls beside it, it draws together on its way
     * down and frays, instead of ending in a straight edge.
     *
     * @param left  how far down there is nothing beside the left side, seen the way the water goes
     * @param right the same for the right side
     * @param phase by place, so that no two sides look alike
     */
    private record Sides(float left, float right, float phase) {
        static final Sides HELD = new Sides(0, 0, 0);
        private static final float DRAWN = .13f;

        private static float free(float until, float fallen) {
            return Mth.clamp(fallen / 1.2f, 0, 1) * Mth.clamp(until - fallen, 0, 1);
        }

        Vec2 drawn(float x, float fallen) {
            float free = free(x < 0 ? left : right, fallen);
            float side = Math.max(0, Math.abs(x) - .08f) / .42f;
            float sway = Mth.sin(fallen * 2.3f + phase * 40 + (x < 0 ? 0 : 2)) * .05f + Mth.sin(fallen * 5.1f + phase * 17) * .025f;
            return new Vec2(-Math.signum(x) * side * free * (DRAWN + sway), 0);
        }

        /** How dense a strand is. */
        float dense(float x, float fallen) {
            float side = Math.max(0, Math.abs(x) - .2f) / .3f;
            return 1 - .6f * side * free(x < 0 ? left : right, fallen);
        }
    }

    /** The water going over one side of one block. */
    private record Fall(BlockAndTintGetter level, VertexConsumer out, int x, int z, int lip, float start, float height, Direction side, int color,
            StreamChunk.Water fall, int from, int to, int[] lights) {
        /** The light in this column, looked up once for each height. The lowest bit marks what is known. */
        private int light(int y) {
            int i = Mth.clamp(y - lip + lights.length - 2, 0, lights.length - 1);
            if (lights[i] == 0) {
                lights[i] = LevelRenderer.getLightColor(level, new BlockPos(x, y, z)) | 1;
            }
            return lights[i] & ~1;
        }

        /** The light at a height above the lip, without steps from one block to the next. */
        private int lit(float above) {
            int y = Mth.floor(above - .5f);
            int low = light(Math.max(lip + y, fall.surface()));
            int high = light(Math.min(lip + y + 1, lip));
            if (low == high) {
                return low;
            }
            float share = above - .5f - y;
            return (int) Mth.lerp(share, low & 0xffff, high & 0xffff) | (int) Mth.lerp(share, low >>> 16, high >>> 16) << 16;
        }

        /** How much water there is at a height above the lip: the front of it as it comes down and the end as it runs dry are ragged. */
        private float there(float above, float ragged) {
            float there = 1;
            if (OrdinaryFalls.coming(fall)) {
                there = Mth.clamp((lip + above - OrdinaryFalls.lowest(fall) - 1.1f * ragged) / .7f, 0, 1);
            }
            int highest = OrdinaryFalls.highest(fall);
            return highest == fall.top() ? there : there * Mth.clamp((highest + 1 - lip - above - 1.1f * ragged) / .7f, 0, 1);
        }

        /** @param fan how the fall opens, or null for a low one */
        void strands(PoseStack pose, BlockPos origin, FallFan.Columns columns, FallFan fan, boolean approach) {
            pose.pushPose();
            pose.translate(x + side.getStepX() - origin.getX() + .5f, lip - origin.getY(), z + side.getStepZ() - origin.getZ() + .5f);
            pose.mulPose(Axis.YP.rotationDegrees(180 - side.getOpposite().toYRot()));
            var toward = side.getOpposite();
            var edge = new BlockPos(x + side.getStepX(), lip, z + side.getStepZ());
            var right = toward.getClockWise();
            var upstream = columns.at(edge.getX(), edge.getZ());
            boolean hangs = OrdinaryFalls.hangs(fall);
            // Out of a natural pool the water comes at the height of its mouth.
            boolean mouth = upstream == null && fall.reach() != OrdinaryFalls.NO_REACH;
            float leftY = hangs ? start : mouth ? RiverMouth.LIP : brim(level, edge, toward, right.getOpposite());
            float rightY = hangs ? start : mouth ? RiverMouth.LIP : brim(level, edge, toward, right);
            var outline = new FallLip.Outline(-.5f, reach(fall, height), 0, height);
            var film = hangs ? film(level, new BlockPos(x, lip, z), toward, fall.direction(), color)
                : film(level, edge, toward, upstream == null ? fall.direction() : upstream.direction(),
                    fall.reach() == OrdinaryFalls.NO_REACH ? color : HotStreamClient.color(level, edge));
            // Water that comes from a step above is still white.
            float churned = upstream != null && OrdinaryFalls.step(upstream) && upstream.surface() == lip ? OrdinaryFalls.churned(upstream) : 0;
            if (churned > 0) {
                int white = FallLip.broken(ChannelRenderer.aerated(color, churned, 1));
                film = new FallLip(film.sprite(), film.skin(), FallLip.faded(white, 1 - Math.min(.95f, churned / 2)), film.light());
            }
            var sides = fan != null || hangs || fall.reach() != OrdinaryFalls.NO_REACH ? Sides.HELD
                : new Sides(free(columns, right.getOpposite()), free(columns, right), random(3));
            var frame = frame();
            for (int lane = 0; lane < LANES; lane++) {
                float centre = (lane + .5f) / LANES * 2 - 1;
                float a = (float) lane / LANES;
                float b = (lane + 1f) / LANES;
                var strip = new FallLip.Strip(a - .5f, b - .5f, 0, Mth.lerp(a, leftY, rightY), Mth.lerp(b, leftY, rightY));
                strand(pose.last(), fan, frame, lane, .5f * centre, -.5f, .5f / LANES, 0, film, outline, strip, sides, churned);
            }
            boolean fed = fall.reach() != OrdinaryFalls.NO_REACH || OrdinaryFalls.highest(fall) == fall.top();
            if (approach && !hangs && fed && lip >= from && lip < to) {
                film.approach(pose.last(), out, new FallLip.Strip(-.5f, .5f, 0, leftY, rightY), -.5f,
                    mouth ? leftY : brim(level, edge, side, right.getOpposite()),
                    mouth ? rightY : brim(level, edge, side, right));
            }
            // Where the lip turns a corner the water leaves it in all directions between, or a slit would open down the whole fall.
            var turned = side.getClockWise();
            var other = columns.at(x + side.getStepX() + turned.getStepX(), z + side.getStepZ() + turned.getStepZ());
            if (!hangs && other != null && other.falls() && other.surface() < lip && other.top() >= lip) {
                pose.translate(-.5f, 0, -.5f);
                for (int lane = 0; lane < CORNER_LANES; lane++) {
                    pose.pushPose();
                    float turn = Mth.HALF_PI * (lane + .5f) / CORNER_LANES;
                    float spread = (float) Math.tan(Math.PI / 4 / CORNER_LANES);
                    pose.mulPose(Axis.YP.rotation(turn));
                    var bent = new FallLip(film.sprite(), film.skin().turned(turn), film.color(), film.light());
                    strand(pose.last(), fan, frame.turned(-.5f, -.5f, turn), LANES + lane, 0, 0, .01f, spread, bent, new FallLip.Outline(0, outline.reach(), 0, height),
                        new FallLip.Strip(0, 0, spread * outline.reach(), leftY, leftY), Sides.HELD, churned);
                    pose.popPose();
                }
            }
            pose.popPose();
        }

        /** How far down nothing holds the water on one of its sides. */
        private float free(FallFan.Columns columns, Direction along) {
            int besideX = x + along.getStepX();
            int besideZ = z + along.getStepZ();
            var other = columns.at(besideX, besideZ);
            if (other != null && other.falls() && other.surface() < lip && FallFan.lip(columns, besideX, besideZ, other, side) != null) {
                return Math.max(0, lip - other.top());
            }
            var beside = level.getBlockState(new BlockPos(besideX, lip - 1, besideZ));
            return beside.isSolid() || !beside.getFluidState().isEmpty() && other == null ? 0 : Float.MAX_VALUE;
        }

        /** How much of the fall breaks up into masses, from 0 to 1. */
        float torn() {
            return Mth.clamp((height - WHOLE) / BREAKING, 0, 1);
        }

        /** By place, so that no two blocks of a broad fall look alike. */
        private float random(int of) {
            return Mth.frac(Mth.sin(of * 12.9898f + x * 7.13f + z * 3.71f + side.get2DDataValue()) * 43758.55f);
        }

        /** One strand from a place on the lip straight away from it, its half width growing with the way it has gone. */
        void strand(PoseStack.Pose p, FallFan fan, Frame frame, int lane, float startX, float startZ, float width, float spread, FallLip film,
                FallLip.Outline outline, FallLip.Strip strip, Sides sides, float churned) {
            var water = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(ChannelRenderer.CASCADE);
            float reach = reach(fall, height);
            float arc = Mth.sqrt(Mth.square(reach) + Mth.square(height)) + .35f * reach;
            int perBlock = height > 4 ? 2 : 4;
            int perTile = perBlock * ChannelRenderer.CASCADE_BLOCKS;
            float h = random(lane);
            int shift = (int) (h * 131) % perTile;
            // Adjacent strips must sample the same parabola at identical distances.
            // Only the texture phase varies per strand, never the shared film edges.
            int steps = Math.max(1, Math.round(arc)) * perBlock;
            float brim = (strip.leftY() + strip.rightY()) / 2;
            // Film and strands leave the lip as one and are carried apart together with all the rest of the fall.
            FallLip.Drift drift = fan == null ? sides == Sides.HELD ? FallLip.Drift.NONE : sides::drawn : (x, fallen) -> {
                var from = frame.level(x, startZ);
                return frame.local(fan.drift(from.x, from.y, fallen, height, .5f));
            };
            // The film is that of the still water above, so there is less of it where the water comes white from a step.
            float white = Math.min(.95f, churned / 2);
            var a = section(0, startX, startZ, reach, width, spread, h, brim, 0, arc, 1 - white);
            float t = 0;
            float way = 0;
            boolean fed = fall.reach() != OrdinaryFalls.NO_REACH || OrdinaryFalls.highest(fall) == fall.top();
            int colorA = FallLip.faded(whitened(color, churned / CHURN, arc), white * there(brim, h));
            int lightA = lit(brim);
            int innerA = colorA;
            for (int i = 1; i <= steps; i++) {
                int j = (i - 1 + shift) % perTile;
                float stretch = Mth.sqrt(Mth.square(reach / steps) + Mth.square(height * (2 * i - 1) / steps / steps));
                int pieces = FallLip.pieces(way, stretch, arc);
                for (int piece = 1; piece <= pieces; piece++) {
                    float next = (i - 1 + (float) piece / pieces) / steps;
                    float after = way + Mth.sqrt(Mth.square(reach * (next - t)) + Mth.square(height * (next * next - t * t)));
                    var b = section(next, startX, startZ, reach, width, spread, h, brim, after, arc, 1 - white);
                    float fallen = next * next * height;
                    if (fan != null) {
                        b = carried(b, drift.at(startX, fallen), fan.breadth(fallen, height));
                    }
                    if (sides != Sides.HELD) {
                        b = carried(b, drift.at(startX, fallen), 1);
                    }
                    float left = sides.dense(startX, fallen) - torn() * Mth.clamp((fallen - .8f) / (STRANDS - .8f), 0, 1);
                    int colorB = FallLip.faded(whitened(color, churned / CHURN + fallen, arc),
                        Mth.lerp(white, FallLip.shown(after, arc), 1) * left * there(b.y(), h));
                    int innerB = FallLip.faded(colorB, FallLip.inner(after, arc));
                    int lightB = lit(b.y());
                    int y = lip + Mth.floor((a.y() + b.y()) / 2);
                    if (y >= from && y < to) {
                        if (fed) {
                            film.draw(p, out, outline, strip, drift, t, way, next, after);
                        }
                        float v = ChannelRenderer.cascadeV((j + (piece - 1f) / pieces) / perTile);
                        float w = ChannelRenderer.cascadeV((j + (float) piece / pieces) / perTile);
                        ChannelRenderer.strip(p, out, water, lightA, lightB, colorA, colorB, a, b, -1, 0, 1, 0, v, w);
                        ChannelRenderer.strip(p, out, water, lightA, lightB, innerA, innerB, a, b, 1, 0, 1, -2, v, w);
                        ChannelRenderer.strip(p, out, water, lightA, lightB, innerA, innerB, a, b, 1, -2, -1, -2, v, w);
                        ChannelRenderer.strip(p, out, water, lightA, lightB, innerA, innerB, a, b, -1, -2, -1, 0, v, w);
                    }
                    t = next;
                    way = after;
                    a = b;
                    colorA = colorB;
                    innerA = innerB;
                    lightA = lightB;
                    if (left <= 0) {
                        return;
                    }
                }
            }
        }

        /** A cut through a strand. All strands leave the lip as one sheet as deep as the river, then thin out and part. */
        private Section section(float t, float startX, float startZ, float reach, float width, float spread, float h, float brim, float way,
                float arc, float filmed) {
            float fallen = height * t * t;
            float tangent = 2 * height * t / reach;
            float slope = Mth.sqrt(1 + tangent * tangent);
            float loose = 1 - (float) Math.exp(-fallen * 1.6f);
            float thin = Mth.lerp(loose, .42f, .12f * (.6f + .4f * Mth.frac(h * 7.3f)));
            float thickness = thin / slope;
            float half = (width + spread * reach * t) * (1.3f + .6f * h * loose);
            float depth = (Mth.frac(h * 13.1f) - .5f) * .3f * loose * FallLip.shown(way, arc);
            float inside = filmed * FallLip.inside(way, arc, h) / slope;
            return new Section(startX * (1 + .08f * t), brim - fallen - inside, startZ - reach * t + depth + tangent * inside, half, thickness, -tangent * thickness);
        }

        private static Section carried(Section at, Vec2 drift, float broader) {
            return new Section(at.x() + drift.x, at.y(), at.z() + drift.y, at.w() * broader, at.dy(), at.dz());
        }

        /** What a tall fall breaks up into. Nothing here is sorted, so it goes from the back to the front as seen from before the fall. */
        void masses(PoseStack.Pose p, BlockPos origin, FallFan.Columns columns, FallFan fan) {
            var frame = frame();
            var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
            var mass = atlas.apply(MASS);
            var drops = atlas.apply(DROPS);
            var mist = atlas.apply(MIST);
            var from = frame.level(0, -.5f);
            float aside = Math.abs(fan.sideways(from.x, from.y));
            ribbon(p, origin, fan, frame, mist, 40, 0, 0, 2.2f, .3f + .7f * aside, .8f);
            ribbon(p, origin, fan, frame, mist, 41, 0, .5f, 2, aside, 1.4f);
            // The heart of the fall reaches over what its neighbours leave open.
            hearts(p, origin, fan, height);
            var corner = corner(columns, frame);
            for (int i = 0; corner != null && i < MASSES / 2; i++) {
                ribbon(p, origin, fan, corner, mass, 90 + i, .5f * random(94 + i) - .25f, i / (MASSES / 2 - 1f), 1.2f, 1, 0);
            }
            for (int i = 0; i < MASSES; i++) {
                // Neighbours along the lip lie at different depths.
                float place = (i * 3 % MASSES + .2f + .6f * random(80 + i)) / MASSES - .5f;
                ribbon(p, origin, fan, frame, mass, 50 + i, place, (float) i / (MASSES - 1), 1, 1, 0);
            }
            ribbon(p, origin, fan, frame, drops, 60, random(61) - .5f, random(62), 1.5f, 1, .15f);
            // The very edge is lost in mist, and a little of it hangs before the rest.
            ribbon(p, origin, fan, frame, mist, 70, 0, 1, 1.8f, .12f + .85f * aside, .6f);
        }

        private Frame frame() {
            var outward = side.getOpposite();
            return new Frame(new Vec2(x + side.getStepX() + .5f, z + side.getStepZ() + .5f), new Vec2(outward.getStepX(), outward.getStepZ()));
        }

        /** The inside of the fall, as far down as given. */
        void hearts(PoseStack.Pose p, BlockPos origin, FallFan fan, float until) {
            var mass = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(MASS);
            for (int i = 0; i < HEARTS; i++) {
                ribbon(p, origin, fan, frame(), mass, 30 + i, 0, (i + 1f) / (HEARTS + 1), 1.8f, 1, 0, until);
            }
        }

        /** Where the lip turns outward at its right end, the way between both sides from half a block behind that corner, or null. */
        private Frame corner(FallFan.Columns columns, Frame frame) {
            var turned = side.getClockWise();
            var other = columns.at(x + side.getStepX() + turned.getStepX(), z + side.getStepZ() + turned.getStepZ());
            if (OrdinaryFalls.hangs(fall) || other == null || !other.falls() || other.surface() >= lip || other.top() < lip) {
                return null;
            }
            var way = new Vec2(turned.getStepX() - side.getStepX(), turned.getStepZ() - side.getStepZ()).scale(Mth.SQRT_OF_TWO / 2);
            var at = frame.at.add(new Vec2(turned.getStepX() - side.getStepX(), turned.getStepZ() - side.getStepZ()).scale(.5f));
            return new Frame(at.add(way.scale(-.5f)), way);
        }

        private void ribbon(PoseStack.Pose p, BlockPos origin, FallFan fan, Frame frame, TextureAtlasSprite sprite, int of, float place, float depth,
                float broad, float dense, float fringe) {
            ribbon(p, origin, fan, frame, sprite, of, place, depth, broad, dense, fringe, height);
        }

        /**
         * One ribbon of falling water. Its pieces take the same time each and not the same height, so what runs along it speeds up on its way
         * and is drawn out longer.
         *
         * @param place where along this block of the lip it begins, from -.5 to .5
         * @param depth from 0 at the back of the fall to 1 at its front
         * @param broad how broad it is against the others
         * @param fringe how far it is carried out beyond the side of the fall as the fall opens
         * @param until how far down to draw it
         */
        private void ribbon(PoseStack.Pose p, BlockPos origin, FallFan fan, Frame frame, TextureAtlasSprite sprite, int of, float place, float depth, float broad,
                float dense, float fringe, float until) {
            float h = random(of);
            float turn = random(of + 100);
            var from = frame.level(place, -.5f);
            float slower = .85f + .4f * Mth.frac(h * 7.7f);
            int piece = (int) (h * 97) % PIECES;
            boolean mirrored = Mth.frac(h * 3.3f) < .5f;
            // The back of the fall lies in the shade of its front.
            int light = (int) Mth.lerp(depth, 206, 255);
            int tint = FastColor.ARGB32.lerp(.12f, FastColor.ARGB32.color(255, light, light, light), color);
            // Only a little beyond the sides, where a ribbon on its own would stand out like a fin.
            float furthest = Mth.lerp(Math.abs(fan.sideways(from.x, from.y)), 1.25f, 1.05f);
            float thrown = of >= 50 && fringe == 0 ? Mth.lerp(Mth.frac(h * 5.9f), .75f, furthest) : 1;
            var a = edge(fan, frame, from, 0, depth, broad, h, turn, thrown, fringe);
            float alphaA = 0;
            float fallen = 0;
            while (fallen < until) {
                float before = fallen;
                float speed = Mth.sqrt(Mth.lerp(1 - (float) Math.exp(-(fallen + .4f) / 5), SLOW * SLOW, FAST * FAST));
                float step = speed * RUN / PIECES * slower;
                float share = Math.min(1, (height - fallen) / step);
                fallen = share < 1 ? height : fallen + step;
                var b = edge(fan, frame, from, fallen, depth, broad, h, turn, thrown, fringe);
                float alphaB = dense * torn() * Mth.clamp((fallen - .2f) / 1.6f, 0, 1) * Mth.lerp(Mth.clamp((height - fallen) / 1.5f, 0, 1), .55f, 1)
                    * there(start - fallen, h);
                int brightA = lit(start - before);
                int brightB = lit(start - fallen);
                float u0 = sprite.getU(mirrored ? 1 : 0);
                float u1 = sprite.getU(mirrored ? 0 : 1);
                float v0 = sprite.getV(Mth.lerp((float) piece / PIECES, .002f, .998f));
                float v1 = sprite.getV(Mth.lerp((piece + share) / PIECES, .002f, .998f));
                int colorA = FastColor.ARGB32.color((int) (255 * alphaA), tint);
                int colorB = FastColor.ARGB32.color((int) (255 * alphaB), tint);
                float yA = lip + start - before - origin.getY();
                float yB = lip + start - fallen - origin.getY();
                float um = sprite.getU(.5f);
                half(p, origin, a.x0, a.z0, a.xm, a.zm, b.x0, b.z0, b.xm, b.zm, yA, yB, u0, um, v0, v1, colorA, colorB, brightA, brightB);
                half(p, origin, a.xm, a.zm, a.x1, a.z1, b.xm, b.zm, b.x1, b.z1, yA, yB, um, u1, v0, v1, colorA, colorB, brightA, brightB);
                piece = (piece + 1) % PIECES;
                a = b;
                alphaA = alphaB;
            }
        }

        /** One half of a piece. It is drawn without culling and so seen from both sides. */
        private void half(PoseStack.Pose p, BlockPos origin, double ax0, double az0, double ax1, double az1, double bx0, double bz0, double bx1,
                double bz1, float yA, float yB, float u0, float u1, float v0, float v1, int colorA, int colorB, int lightA, int lightB) {
            corner(p, origin, ax0, yA, az0, colorA, u0, v0, lightA);
            corner(p, origin, ax1, yA, az1, colorA, u1, v0, lightA);
            corner(p, origin, bx1, yB, bz1, colorB, u1, v1, lightB);
            corner(p, origin, bx0, yB, bz0, colorB, u0, v1, lightB);
        }

        private void corner(PoseStack.Pose p, BlockPos origin, double atX, float y, double atZ, int color, float u, float v, int light) {
            out.addVertex(p, (float) (atX - origin.getX()), y, (float) (atZ - origin.getZ())).setColor(color).setUv(u, v).setLight(light)
                .setNormal(p, 0, 1, 0);
        }

        /** A cut through a ribbon where it has fallen a distance. Inside the fall it is bent, so that from nowhere it shrinks to a line. */
        private Edge edge(FallFan fan, Frame frame, Vec2 from, float fallen, float depth, float broad, float h, float turn, float thrown,
                float fringe) {
            float opened = fan.opened(fallen, height);
            float loose = Math.min(1, fallen / 5);
            var way = frame.way();
            // Each ribbon was thrown a little harder or softer than the next, so that they follow different parabolas and nothing runs in parallel.
            var drift = fan.drift(from.x, from.y, fallen, height, depth).scale(thrown);
            float reach = reach(fall, height) * Mth.sqrt(fallen / height) + (depth - .5f) * .5f * loose;
            // The air tosses each ribbon about, so that the fall is nowhere bounded by a straight line.
            float sway = loose * (.4f * Mth.sin(fallen * .43f + h * 40) + .2f * Mth.sin(fallen * .97f + turn * 40))
                + fringe * fan.sideways(from.x, from.y) * (.6f * loose + opened * .25f);
            double x = from.x + drift.x + way.x * reach - way.y * sway;
            double z = from.y + drift.y + way.y * reach + way.x * sway;
            float half = broad * (.62f + (.2f + .12f * h) * opened) * (1 + .16f * loose * Mth.sin(fallen * .61f + turn * 23));
            // Not at the sides, where the thick middle of a bent ribbon would draw a sharp outline, and one turned edge-on would hang there as a line.
            float inside = 1 - Math.abs(fan.sideways(from.x, from.y));
            // Towards its sides the fall turns away, so that it is as full seen from there.
            float angle = Math.min(1, opened) * (fan.sideways(from.x, from.y) * 1.1f + (turn - .5f) * (.3f + .9f * inside));
            double acrossX = -way.y * Mth.cos(angle) - way.x * Mth.sin(angle);
            double acrossZ = way.x * Mth.cos(angle) - way.y * Mth.sin(angle);
            double bend = fringe > 0 ? 0 : .4 * half * Math.min(1, fallen / 3) * inside;
            return new Edge(x - acrossX * half, z - acrossZ * half, x + acrossZ * bend, z - acrossX * bend, x + acrossX * half, z + acrossZ * half);
        }
    }

    private record Edge(double x0, double z0, double xm, double zm, double x1, double z1) { }

    /** As the water from a flume, but never clearer than the river it comes from. */
    private static int whitened(int color, float fallen, float arc) {
        // The sprite of falling water is far brighter than that of the river, whose colour would glare at the lip.
        int pale = FastColor.ARGB32.multiply(FastColor.ARGB32.lerp(.4f, color, FastColor.ARGB32.color(FastColor.ARGB32.alpha(color), 0xDCE4E2)),
            0xFFB4B4B4);
        int white = ChannelRenderer.aerated(pale, fallen * CHURN, arc);
        return FastColor.ARGB32.color(Math.max(FastColor.ARGB32.alpha(color), FastColor.ARGB32.alpha(white)), white);
    }
}
