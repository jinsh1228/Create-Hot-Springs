package net.createhotsprings.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;

/**
 * Where water goes over an edge. The surface of the water above bends over the edge as the same film, with its own texture running on, and
 * gives way to the strands of the fall little by little, so no line shows where the one ends and the other begins.
 */
record FallLip(TextureAtlasSprite sprite, Skin skin, int color, int light) {
    /** How far down the fall the film can still be seen, along the water. */
    private static final float LENGTH = .8f;
    private static final float PIECE = .12f;
    private static final float INSIDE = .04f;

    /** The place in the sprite, in shares of it, for a place so far across the water and so far along it beyond the edge. */
    @FunctionalInterface
    interface Skin {
        float[] at(float across, float beyond);
    }

    /** The outline of a fall: it leaves the edge at a height and place, falling grade·reach·t + bend·t² over its reach. */
    record Outline(float z, float reach, float grade, float bend) {
        private float arc() {
            return Mth.sqrt(Mth.square(reach) + Mth.square(grade * reach + bend));
        }
    }

    /** One strip of the film: its sides at the edge, how far they part by the end of the fall, and the height of the water at each. */
    record Strip(float left, float right, float spread, float leftY, float rightY) { }

    private static float length(float arc) {
        return Math.min(LENGTH, .7f * arc);
    }

    /** How much of the fall's own strands shows at a distance from the edge. */
    static float shown(float way, float arc) {
        float share = Mth.clamp(way / length(arc), 0, 1);
        return share * share * (3 - 2 * share);
    }

    static int faded(int color, float share) {
        return FastColor.ARGB32.color(Math.round(FastColor.ARGB32.alpha(color) * share), color);
    }

    /** Turns back at the ends of the sprite, so that no other texture of the atlas shows. */
    private static float folded(float at) {
        float turned = Mth.positiveModulo(at, 2);
        return Mth.clamp(turned > 1 ? 2 - turned : turned, 1 / 64f, 63 / 64f);
    }

    /** Into how many pieces a stretch of the fall is cut, so that film and strands bend over the edge together and are sorted as they lie. */
    static int pieces(float way, float stretch, float arc) {
        return way >= length(arc) ? 1 : Mth.clamp(Mth.ceil(stretch / PIECE), 1, 8);
    }

    /**
     * How far inside the film the strands begin: a clear strand on the film would punch a hole into it. Each has its own depth, or they would
     * flicker through one another.
     */
    static float inside(float way, float arc, float own) {
        return INSIDE * (1 + own) * (1 - shown(way, arc));
    }

    /** The other sides of a strand in the broad water of a river, which would darken it at the edge. */
    static float inner(float way, float arc) {
        return shown(way / 2, arc);
    }

    /** The film between two places on the fall. */
    void draw(PoseStack.Pose p, VertexConsumer out, Outline fall, Strip strip, float t, float way, float next, float after) {
        float arc = fall.arc();
        if (way >= length(arc)) {
            return;
        }
        vertex(p, out, fall, strip, t, way, arc, true);
        vertex(p, out, fall, strip, t, way, arc, false);
        vertex(p, out, fall, strip, next, after, arc, false);
        vertex(p, out, fall, strip, next, after, arc, true);
    }

    private void vertex(PoseStack.Pose p, VertexConsumer out, Outline fall, Strip strip, float t, float way, float arc, boolean left) {
        float x = left ? strip.left - strip.spread * t : strip.right + strip.spread * t;
        // Any difference in height at the edge is made up by the bottom.
        float y = (left ? strip.leftY : strip.rightY) - fall.grade * fall.reach * t - fall.bend * t * t;
        var uv = skin.at(x, way);
        out.addVertex(p, x, y, fall.z - fall.reach * t).setColor(faded(color, 1 - shown(way, arc)))
            .setUv(sprite.getU(folded(uv[0])), sprite.getV(folded(uv[1]))).setLight(light).setNormal(p, 0, 1, 0);
    }
}
