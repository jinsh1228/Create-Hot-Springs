package net.createhotsprings.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec2;

/**
 * Where water goes over an edge. The surface of the water above bends over the edge as the same film, with its own texture running on, and
 * gives way to the strands of the fall little by little, so no line shows where the one ends and the other begins.
 */
record FallLip(TextureAtlasSprite sprite, Skin skin, int color, int light, float depth) {
    /** How far down the fall the film can still be seen, along the water. */
    private static final float LENGTH = .8f;
    private static final float PIECE = .12f;
    private static final float INSIDE = .04f;

    FallLip(TextureAtlasSprite sprite, Skin skin, int color, int light) {
        this(sprite, skin, color, light, 0);
    }

    /**
     * The place in the sprite, in shares of it: where the middle of the edge lies, and how far a step across the water and a step along it
     * beyond the edge lead. Compared by value, so that a fall that stays as it is need not be built again.
     */
    record Skin(float u, float v, float acrossU, float acrossV, float beyondU, float beyondV) {
        /** For a sprite laid over a block by its x and z from the middle: u = .5 + xu·x + zu·z, and v likewise. */
        static Skin block(Direction toward, float xu, float zu, float xv, float zv) {
            var right = toward.getClockWise();
            float beyondU = xu * toward.getStepX() + zu * toward.getStepZ();
            float beyondV = xv * toward.getStepX() + zv * toward.getStepZ();
            return new Skin(.5f + beyondU / 2, .5f + beyondV / 2, xu * right.getStepX() + zu * right.getStepZ(),
                xv * right.getStepX() + zv * right.getStepZ(), beyondU, beyondV);
        }

        /** For water that leaves the left end of the edge at an angle to it. */
        Skin turned(float angle) {
            float sin = Mth.sin(angle);
            float cos = Mth.cos(angle);
            return new Skin(u - acrossU / 2, v - acrossV / 2, acrossU * cos + beyondU * sin, acrossV * cos + beyondV * sin,
                beyondU * cos - acrossU * sin, beyondV * cos - acrossV * sin);
        }
    }

    FallLip lit(int light) {
        return new FallLip(sprite, skin, color, light, depth);
    }

    /** The outline of a fall: it leaves the edge at a height and place, falling grade·reach·t + bend·t² over its reach. */
    record Outline(float z, float reach, float grade, float bend) {
        private float arc() {
            return Mth.sqrt(Mth.square(reach) + Mth.square(grade * reach + bend));
        }
    }

    /** One strip of the film: its sides at the edge, how far they part by the end of the fall, and the height of the water at each. */
    record Strip(float left, float right, float spread, float leftY, float rightY) { }

    /** Where water that left the edge at a place across it has drifted to after falling a distance, across the edge and along z. */
    @FunctionalInterface
    interface Drift {
        Drift NONE = (x, fallen) -> Vec2.ZERO;

        Vec2 at(float x, float fallen);
    }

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
        draw(p, out, fall, strip, Drift.NONE, t, way, next, after);
    }

    void draw(PoseStack.Pose p, VertexConsumer out, Outline fall, Strip strip, Drift drift, float t, float way, float next, float after) {
        float arc = fall.arc();
        if (way >= length(arc)) {
            return;
        }
        vertex(p, out, fall, strip, drift, t, way, arc, true);
        vertex(p, out, fall, strip, drift, t, way, arc, false);
        vertex(p, out, fall, strip, drift, next, after, arc, false);
        vertex(p, out, fall, strip, drift, next, after, arc, true);
    }

    /** How strongly the water breaks at the edge itself. */
    private static final float BROKEN = .62f;
    private static final int BROKEN_WATER = 0xF2FAF9;
    private static final int APPROACH = 4;

    /** The colour of the water at the edge, where it begins to break: that of the river with the white of {@link #approach} laid on it. */
    static int broken(int color) {
        float clear = FastColor.ARGB32.alpha(color) / 255f * (1 - BROKEN);
        float alpha = clear + BROKEN;
        return FastColor.ARGB32.color(Math.round(255 * alpha), FastColor.ARGB32.lerp(BROKEN / alpha, color, BROKEN_WATER));
    }

    /**
     * The last block of the river before the edge. There is rock under the river and none under the film, so that the edge would show as a line if the
     * water did not turn white before it gets there.
     *
     * @param backLeftY the height of the water a block before the edge
     */
    void approach(PoseStack.Pose p, VertexConsumer out, Strip strip, float z, float backLeftY, float backRightY) {
        for (int i = 0; i < APPROACH; i++) {
            float near = (float) i / APPROACH;
            float far = (i + 1f) / APPROACH;
            approach(p, out, strip, z, near, strip.left, Mth.lerp(near, strip.leftY, backLeftY));
            approach(p, out, strip, z, far, strip.left, Mth.lerp(far, strip.leftY, backLeftY));
            approach(p, out, strip, z, far, strip.right, Mth.lerp(far, strip.rightY, backRightY));
            approach(p, out, strip, z, near, strip.right, Mth.lerp(near, strip.rightY, backRightY));
        }
    }

    private void approach(PoseStack.Pose p, VertexConsumer out, Strip strip, float z, float before, float x, float y) {
        float share = (1 - before) * (1 - before);
        float u = skin.u + skin.acrossU * x - skin.beyondU * before;
        float v = skin.v + skin.acrossV * x - skin.beyondV * before;
        out.addVertex(p, x, y + .006f, z + before).setColor(Math.round(255 * BROKEN * share) << 24 | BROKEN_WATER).setUv(sprite.getU(folded(u)),
            sprite.getV(folded(v))).setLight(light).setNormal(p, 0, 1, 0);
    }

    private void vertex(PoseStack.Pose p, VertexConsumer out, Outline fall, Strip strip, Drift drift, float t, float way, float arc,
            boolean left) {
        float x = left ? strip.left - strip.spread * t : strip.right + strip.spread * t;
        // Any difference in height at the edge is made up by the bottom.
        float fallen = fall.grade * fall.reach * t + fall.bend * t * t;
        float y = (left ? strip.leftY : strip.rightY) - fallen;
        var drifted = drift.at(left ? strip.left : strip.right, fallen);
        float u = skin.u + skin.acrossU * x + skin.beyondU * way;
        float v = skin.v + skin.acrossV * x + skin.beyondV * way;
        out.addVertex(p, x + drifted.x, y, fall.z - fall.reach * t + drifted.y).setColor(faded(color, 1 - shown(way, arc)))
            .setUv(sprite.getU(folded(u)), sprite.getV(folded(v))).setLight(light).setNormal(p, 0, 1, 0);
    }
}
