package net.createhotsprings.client;

import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Cloudy water as evenly spaced sheets, which together dim what is below them as the water would: by the same share for every bit of depth.
 *
 * @param layers  how many sheets there are, none for water that is clear enough to do without
 * @param spacing the blocks between them
 * @param alpha   the opacity of each, from 0 to 255
 * @param reach   how far down anything can be seen
 * @param from    the depth above the first of them
 */
record Haze(int layers, float spacing, int alpha, double reach, float from) {
    static final Haze NONE = new Haze(0, 0, 0, Double.POSITIVE_INFINITY, 0);
    /** Water of up to this opacity, from 0 to 1, is clear: the tint of its surface is enough. */
    private static final float CLEAR = .4f;
    /** What the most opaque water takes from the sight per block, as an exponent: a finger's breadth down, two thirds are gone. */
    private static final float THICKEST = 38;
    /** An exponent at which nothing is left to see. */
    private static final float HIDDEN = 4;
    /** The most that one of many sheets takes, so that they do not show as steps on a wall or a body. */
    private static final float FINE = .36f;

    private static final float DRIFT_SEEN = 40;
    private static final int SKY = 0xFFB9D9F4;

    /** How much the water of this opacity, from 0 to 255, takes from the sight per block. */
    static float murk(int opacity) {
        return THICKEST * Mth.square(Mth.square(Math.max(0, opacity / 255f - CLEAR) / (1 - CLEAR)));
    }

    /** How much of what lies a hand's breadth under water of this opacity is hidden, from 0 to 1. */
    static float cover(int opacity) {
        return 1 - (float) Math.exp(-murk(opacity) * .3f);
    }

    /** The same from 0 for clear to 1 for the most opaque water. */
    static float thickness(int opacity) {
        return murk(opacity) / THICKEST;
    }

    /** For a pool of water this deep. */
    static Haze of(int opacity, double deep, int most) {
        return of(murk(opacity), deep, most);
    }

    static Haze of(float murk, double deep, int most) {
        if (murk * deep < .02) {
            return NONE;
        }
        float reach = (float) Math.min(deep, HIDDEN / murk);
        int layers = Mth.clamp(Mth.ceil(murk * reach / FINE), 1, most);
        float spacing = reach / layers;
        return new Haze(layers, spacing, Math.round(255 * (1 - (float) Math.exp(-murk * spacing))), reach, 0);
    }

    /**
     * The colour at a corner of the blocks. The minerals drift about in slow, wide clouds, a little lighter or darker, so that thick water does
     * not look like a slab, and it gleams with the sky. By place in the world, so that neighbouring blocks meet in the same colour.
     * Towards a river, whose clouds are part of the chunk mesh, the gleam is lost: {@code open} is how much is left of it.
     * From afar, at more than {@link #DRIFT_SEEN} blocks from the eye, it is not worked out.
     */
    static int shaded(int color, double x, double z, double height, double time, Vec3 eye, int light, float open) {
        double away = Math.sqrt(Mth.square(x - eye.x) + Mth.square(z - eye.z));
        float near = Math.min(1, (DRIFT_SEEN - (float) away) / 8);
        if (near <= 0) {
            return color;
        }
        double wander = time * .006;
        float drift = (float) (StreamFilm.noise(x * .43 + wander, 3.7, z * .43 - wander * .6) - .5);
        int toward = drift > 0 ? 0xFFFFFF : 0;
        float share = near * Math.abs(drift) * (drift > 0 ? .5f : .32f);
        int tint = FastColor.ARGB32.lerp(share, 0xFF000000 | color, 0xFF000000 | toward);
        // The flatter one looks at the water, the more of the open sky it mirrors.
        float flat = 1 - (float) (Math.max(0, height) / Math.sqrt(height * height + away * away + 1e-4));
        float gleam = open * near * .8f * flat * flat * (light >> 20 & 15) / 15f;
        return color & 0xFF000000 | FastColor.ARGB32.lerp(gleam, tint, SKY) & 0xFFFFFF;
    }

    /** A single sheet for all the water between two depths. */
    static Haze below(int opacity, double from, double to) {
        float deep = (float) (to - from);
        return new Haze(1, Math.min(deep, 2), Math.round(255 * (1 - (float) Math.exp(-murk(opacity) * deep))), to, (float) from);
    }

    float depth(int layer) {
        return from + (layer + .5f) * spacing;
    }
}
