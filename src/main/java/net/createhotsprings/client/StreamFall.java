package net.createhotsprings.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.createhotsprings.client.ChannelRenderer.Section;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.river.HotStreamBlock;
import net.createhotsprings.river.StreamChunk;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.BlockAndTintGetter;

/**
 * The falls of a hot river, built like the water that leaves a flume: strands that bend over the lip, fall clear of the rock and turn white on
 * the way down. The strands stand still and their texture runs, so a fall is drawn once into the mesh of its chunks.
 */
final class StreamFall {
    /** Where the surface of a river lies in its uppermost block. */
    static final float LIP = 0.875f;
    private static final int LANES = 7;
    private static final int CORNER_LANES = 4;
    /** Broad water is churned by the rock sooner than the smooth sheet from a flume. */
    private static final float CHURN = 1.5f;

    /** The columns of a river by place, null where there is no water. */
    @FunctionalInterface
    interface Columns {
        StreamChunk.Water at(int x, int z);
    }

    private StreamFall() { }

    /** The height of the water that runs into a falling column from a side, or null. */
    static Integer lip(Columns columns, int x, int z, StreamChunk.Water fall, Direction from) {
        var above = columns.at(x + from.getStepX(), z + from.getStepZ());
        return above != null && above.surface() > fall.surface() && above.surface() <= fall.top() ? above.surface() : null;
    }

    static float reach(float height) {
        return Math.min(.86f, .4f * Mth.sqrt(height));
    }

    /** The part of a column's falls between two heights, relative to origin. */
    static void draw(BlockAndTintGetter level, PoseStack pose, VertexConsumer out, BlockPos origin, Columns columns, int x, int z,
            StreamChunk.Water fall, int color, int from, int to) {
        if (!fall.falls()) {
            return;
        }
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        if (fall.surface() >= from && fall.surface() < to) {
            // The pool under a fall has water above it, so the game leaves out its surface.
            var foam = atlas.apply(ChannelRenderer.FOAM);
            int light = LevelRenderer.getLightColor(level, new BlockPos(x, fall.surface(), z));
            int tint = ChannelRenderer.aerated(color, .9f, 1);
            float px = x - origin.getX();
            float py = fall.surface() + 1 - origin.getY();
            float pz = z - origin.getZ();
            var p = pose.last();
            for (int[] corner : new int[][] { { 0, 0 }, { 0, 1 }, { 1, 1 }, { 1, 0 } }) {
                out.addVertex(p, px + corner[0], py, pz + corner[1]).setColor(FastColor.ARGB32.color(FastColor.ARGB32.alpha(color), tint))
                    .setUv(foam.getU(corner[0]), foam.getV(corner[1])).setLight(light).setNormal(p, 0, 1, 0);
            }
        }
        for (var side : Direction.Plane.HORIZONTAL) {
            var lip = lip(columns, x, z, fall, side);
            if (lip == null) {
                continue;
            }
            pose.pushPose();
            pose.translate(x + side.getStepX() - origin.getX() + .5f, lip - origin.getY(), z + side.getStepZ() - origin.getZ() + .5f);
            pose.mulPose(Axis.YP.rotationDegrees(180 - side.getOpposite().toYRot()));
            float height = LIP - (fall.surface() + 1 - lip) + .03f;
            var toward = side.getOpposite();
            var edge = new BlockPos(x + side.getStepX(), lip, z + side.getStepZ());
            var right = toward.getClockWise();
            float leftY = brim(level, edge, toward, right.getOpposite());
            float rightY = brim(level, edge, toward, right);
            var fallen = new Fall(level, out, x, z, lip, height, side, color, from, to);
            var outline = new FallLip.Outline(-.5f, reach(height), 0, height);
            var film = film(level, edge, toward, columns.at(edge.getX(), edge.getZ()).direction());
            for (int lane = 0; lane < LANES; lane++) {
                float centre = (lane + .5f) / LANES * 2 - 1;
                float a = (float) lane / LANES;
                float b = (lane + 1f) / LANES;
                var strip = new FallLip.Strip(a - .5f, b - .5f, 0, Mth.lerp(a, leftY, rightY), Mth.lerp(b, leftY, rightY));
                fallen.strand(pose.last(), lane, .5f * centre, -.5f, .5f / LANES, 0, film, outline, strip);
            }
            // Where the lip turns a corner the water leaves it in all directions between, or a slit would open down the whole fall.
            var turned = side.getClockWise();
            var other = columns.at(x + side.getStepX() + turned.getStepX(), z + side.getStepZ() + turned.getStepZ());
            if (other != null && other.falls() && other.surface() < lip && other.top() >= lip) {
                pose.translate(-.5f, 0, -.5f);
                for (int lane = 0; lane < CORNER_LANES; lane++) {
                    pose.pushPose();
                    float turn = Mth.HALF_PI * (lane + .5f) / CORNER_LANES;
                    float spread = (float) Math.tan(Math.PI / 4 / CORNER_LANES);
                    pose.mulPose(Axis.YP.rotation(turn));
                    float sin = Mth.sin(turn);
                    float cos = Mth.cos(turn);
                    var bent = new FallLip(film.sprite(), (across, beyond) -> film.skin().at(-.5f + across * cos - beyond * sin,
                        beyond * cos + across * sin), film.color(), film.light());
                    fallen.strand(pose.last(), LANES + lane, 0, 0, .01f, spread, bent, new FallLip.Outline(0, outline.reach(), 0, height),
                        new FallLip.Strip(0, 0, spread * outline.reach(), leftY, leftY));
                    pose.popPose();
                }
            }
            pose.popPose();
        }
    }

    /** The height of the river at one end of an edge it falls over, as the game draws it: the mean of the four blocks that meet there. */
    private static float brim(BlockAndTintGetter level, BlockPos edge, Direction toward, Direction end) {
        float sum = 0;
        float weight = 0;
        for (var at : new BlockPos[] { edge, edge.relative(toward), edge.relative(end), edge.relative(toward).relative(end) }) {
            var state = level.getBlockState(at);
            boolean water = state.is(HSBlocks.HOT_STREAM.get());
            if (water && level.getBlockState(at.above()).is(HSBlocks.HOT_STREAM.get())) {
                return 1;
            }
            if (!water && state.isSolid()) {
                continue;
            }
            float counts = water ? 10 : 1;
            sum += water ? counts * state.getFluidState().getOwnHeight() : 0;
            weight += counts;
        }
        return sum / weight - .001f;
    }

    /** The surface of the river, running on over the edge as the game would draw it if it went on. */
    private static FallLip film(BlockAndTintGetter level, BlockPos edge, Direction toward, int direction) {
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        boolean still = direction == HotStreamBlock.STILL;
        float angle = direction * Mth.PI / 4 - Mth.HALF_PI;
        float sin = Mth.sin(angle) / 2;
        float cos = Mth.cos(angle) / 2;
        var right = toward.getClockWise();
        FallLip.Skin skin = (across, beyond) -> {
            float x = toward.getStepX() * (.5f + beyond) + right.getStepX() * across;
            float z = toward.getStepZ() * (.5f + beyond) + right.getStepZ() * across;
            return still ? new float[] {.5f + x, .5f + z} : new float[] {.5f + cos * x + sin * z, .5f - sin * x + cos * z};
        };
        int below = LevelRenderer.getLightColor(level, edge);
        int above = LevelRenderer.getLightColor(level, edge.above());
        int light = Math.max(below & 0xffff, above & 0xffff) | Math.max(below >>> 16, above >>> 16) << 16;
        return new FallLip(atlas.apply(still ? ChannelRenderer.FOAM : ChannelRenderer.FLOW), skin, HotStreamClient.color(level, edge), light);
    }

    /** The water going over one side of one block. */
    private record Fall(BlockAndTintGetter level, VertexConsumer out, int x, int z, int lip, float height, Direction side, int color, int from,
            int to) {
        /** One strand from a place on the lip straight away from it, its half width growing with the way it has gone. */
        void strand(PoseStack.Pose p, int lane, float startX, float startZ, float width, float spread, FallLip film,
                FallLip.Outline outline, FallLip.Strip strip) {
            var water = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(ChannelRenderer.CASCADE);
            float reach = reach(height);
            float arc = Mth.sqrt(Mth.square(reach) + Mth.square(height)) + .35f * reach;
            int perTile = height > 4 ? 2 : 4;
            var cursor = new BlockPos.MutableBlockPos();
            // By place, so that no two blocks of a broad fall look alike.
            float h = Mth.frac(Mth.sin(lane * 12.9898f + x * 7.13f + z * 3.71f + side.get2DDataValue()) * 43758.55f);
            int shift = (int) (h * 31) % perTile;
            // Tiles of a slightly different length in every strand keep their ends from lining up across a tall fall.
            int steps = Math.max(1, Math.round(arc * (.85f + .3f * Mth.frac(h * 3.7f)))) * perTile;
            float brim = (strip.leftY() + strip.rightY()) / 2;
            var a = section(0, startX, startZ, reach, width, spread, h, brim, 0, arc);
            float t = 0;
            float way = 0;
            int colorA = FallLip.faded(whitened(color, 0, arc), 0);
            int innerA = colorA;
            for (int i = 1; i <= steps; i++) {
                int j = (i - 1 + shift) % perTile;
                float stretch = Mth.sqrt(Mth.square(reach / steps) + Mth.square(height * (2 * i - 1) / steps / steps));
                int pieces = FallLip.pieces(way, stretch, arc);
                for (int piece = 1; piece <= pieces; piece++) {
                    float next = (i - 1 + (float) piece / pieces) / steps;
                    float after = way + Mth.sqrt(Mth.square(reach * (next - t)) + Mth.square(height * (next * next - t * t)));
                    var b = section(next, startX, startZ, reach, width, spread, h, brim, after, arc);
                    int colorB = FallLip.faded(whitened(color, next * next * height, arc), FallLip.shown(after, arc));
                    int innerB = FallLip.faded(colorB, FallLip.inner(after, arc));
                    int y = lip + Mth.floor((a.y() + b.y()) / 2);
                    if (y >= from && y < to) {
                        film.draw(p, out, outline, strip, t, way, next, after);
                        int light = LevelRenderer.getLightColor(level, cursor.set(x, y, z));
                        float v = Mth.lerp((j + (piece - 1f) / pieces) / perTile, 1 - 1 / 32f, 1 / 32f);
                        float w = Mth.lerp((j + (float) piece / pieces) / perTile, 1 - 1 / 32f, 1 / 32f);
                        ChannelRenderer.strip(p, out, water, light, colorA, colorB, a, b, -1, 0, 1, 0, v, w);
                        ChannelRenderer.strip(p, out, water, light, innerA, innerB, a, b, 1, 0, 1, -2, v, w);
                        ChannelRenderer.strip(p, out, water, light, innerA, innerB, a, b, 1, -2, -1, -2, v, w);
                        ChannelRenderer.strip(p, out, water, light, innerA, innerB, a, b, -1, -2, -1, 0, v, w);
                    }
                    t = next;
                    way = after;
                    a = b;
                    colorA = colorB;
                    innerA = innerB;
                }
            }
        }

    /** A cut through a strand. All strands leave the lip as one sheet as deep as the river, then thin out and part. */
        private Section section(float t, float startX, float startZ, float reach, float width, float spread, float h, float brim, float way,
                float arc) {
            float fallen = height * t * t;
            float tangent = 2 * height * t / reach;
            float slope = Mth.sqrt(1 + tangent * tangent);
            float loose = 1 - (float) Math.exp(-fallen * 1.6f);
            float thin = Mth.lerp(loose, .42f, .12f * (.6f + .4f * Mth.frac(h * 7.3f)));
            float thickness = thin / slope;
            float half = (width + spread * reach * t) * (1.3f + .6f * h * loose);
            float depth = (Mth.frac(h * 13.1f) - .5f) * .3f * loose * FallLip.shown(way, arc);
            float inside = FallLip.inside(way, arc, h) / slope;
            return new Section(startX * (1 + .08f * t), brim - fallen - inside, startZ - reach * t + depth + tangent * inside, half, thickness, -tangent * thickness);
        }
    }

    /** As the water from a flume, but never clearer than the river it comes from. */
    private static int whitened(int color, float fallen, float arc) {
        // The sprite of falling water is far brighter than that of the river, whose colour would glare at the lip.
        int pale = FastColor.ARGB32.multiply(FastColor.ARGB32.lerp(.4f, color, FastColor.ARGB32.color(FastColor.ARGB32.alpha(color), 0xDCE4E2)),
            0xFFB4B4B4);
        int white = ChannelRenderer.aerated(pale, fallen * CHURN, arc);
        return FastColor.ARGB32.color(Math.max(FastColor.ARGB32.alpha(color), FastColor.ARGB32.alpha(white)), white);
    }
}
