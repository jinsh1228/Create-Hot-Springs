package net.createhotsprings.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.createhotsprings.client.ChannelRenderer.Section;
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
            var fallen = new Fall(level, out, x, z, lip, height, side, color, from, to);
            for (int lane = 0; lane < LANES; lane++) {
                float centre = (lane + .5f) / LANES * 2 - 1;
                fallen.strand(pose.last(), lane, .5f * centre, -.5f, .5f / LANES, 0);
            }
            // Where the lip turns a corner the water leaves it in all directions between, or a slit would open down the whole fall.
            var turned = side.getClockWise();
            var other = columns.at(x + side.getStepX() + turned.getStepX(), z + side.getStepZ() + turned.getStepZ());
            if (other != null && other.falls() && other.surface() < lip && other.top() >= lip) {
                pose.translate(-.5f, 0, -.5f);
                for (int lane = 0; lane < CORNER_LANES; lane++) {
                    pose.pushPose();
                    pose.mulPose(Axis.YP.rotationDegrees(90 * (lane + .5f) / CORNER_LANES));
                    fallen.strand(pose.last(), LANES + lane, 0, 0, .01f, (float) Math.tan(Math.PI / 4 / CORNER_LANES));
                    pose.popPose();
                }
            }
            pose.popPose();
        }
    }

    /** The water going over one side of one block. */
    private record Fall(BlockAndTintGetter level, VertexConsumer out, int x, int z, int lip, float height, Direction side, int color, int from,
            int to) {
        /** One strand from a place on the lip straight away from it, its half width growing with the way it has gone. */
        void strand(PoseStack.Pose p, int lane, float startX, float startZ, float width, float spread) {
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
            var a = section(0, startX, startZ, reach, width, spread, h);
            int colorA = whitened(color, 0, arc);
            for (int i = 1; i <= steps; i++) {
                float along = (float) i / steps;
                var b = section(along, startX, startZ, reach, width, spread, h);
                int colorB = whitened(color, along * along * height, arc);
                int y = lip + Mth.floor((a.y() + b.y()) / 2);
                if (y >= from && y < to) {
                    int light = LevelRenderer.getLightColor(level, cursor.set(x, y, z));
                    int j = (i - 1 + shift) % perTile;
                    float v = Mth.lerp(j / (float) perTile, 1 - 1 / 32f, 1 / 32f);
                    float next = Mth.lerp((j + 1) / (float) perTile, 1 - 1 / 32f, 1 / 32f);
                    ChannelRenderer.strip(p, out, water, light, colorA, colorB, a, b, -1, 0, 1, 0, v, next);
                    ChannelRenderer.strip(p, out, water, light, colorA, colorB, a, b, 1, 0, 1, -2, v, next);
                    ChannelRenderer.strip(p, out, water, light, colorA, colorB, a, b, 1, -2, -1, -2, v, next);
                    ChannelRenderer.strip(p, out, water, light, colorA, colorB, a, b, -1, -2, -1, 0, v, next);
                }
                a = b;
                colorA = colorB;
            }
        }

        /** A cut through a strand. All strands leave the lip as one sheet as deep as the river, then thin out and part. */
        private Section section(float t, float startX, float startZ, float reach, float width, float spread, float h) {
            float fallen = height * t * t;
            float tangent = 2 * height * t / reach;
            float loose = 1 - (float) Math.exp(-fallen * 1.6f);
            float thin = Mth.lerp(loose, .42f, .12f * (.6f + .4f * Mth.frac(h * 7.3f)));
            float thickness = thin / Mth.sqrt(1 + tangent * tangent);
            float half = (width + spread * reach * t) * (1.3f + .6f * h * loose);
            float depth = (Mth.frac(h * 13.1f) - .5f) * .3f * loose;
            return new Section(startX * (1 + .08f * t), LIP - fallen, startZ - reach * t + depth, half, thickness, -tangent * thickness);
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
