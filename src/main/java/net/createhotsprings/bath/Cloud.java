package net.createhotsprings.bath;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * The minerals someone has stirred into water: fine grains that hang in it, on top of the cloudiness its spring gives it. Only seen; the
 * analysis and the effects of the water do not change with it.
 *
 * @param strength from 0, none, to 1, too thick to look into
 * @param color    their colour, as RGB
 */
public record Cloud(float strength, int color) {
    public static final Cloud NONE = new Cloud(0, 0);
    public static final Codec<Cloud> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.FLOAT.fieldOf("strength").forGetter(Cloud::strength),
        Codec.INT.fieldOf("color").forGetter(Cloud::color)
    ).apply(instance, Cloud::new));

    /** To the percent, so that water drained a moment apart stacks. */
    static Cloud rounded(double strength, double red, double green, double blue) {
        float percent = Math.round(Math.clamp(strength, 0, 1) * 100) / 100f;
        return percent <= 0 ? NONE : new Cloud(percent, channel(red) << 16 | channel(green) << 8 | channel(blue));
    }

    private static int channel(double value) {
        return (int) Math.clamp(Math.round(value), 0, 255);
    }

    int red() {
        return color >> 16 & 255;
    }

    int green() {
        return color >> 8 & 255;
    }

    int blue() {
        return color & 255;
    }

    /** Water of a colour (ARGB) with the grains in it: more opaque, and the nearer to their colour the more of the light they catch. */
    int over(int water, boolean dirty) {
        if (strength <= 0) {
            return water;
        }
        float own = (water >>> 24) / 255f;
        float opacity = own + (1 - own) * strength;
        // The colour of dirt shows through whatever is stirred in.
        float share = dirty ? 0 : strength / (strength + own * (1 - strength));
        return Math.round(opacity * 255) << 24 | mix(water >> 16 & 255, red(), share) << 16 | mix(water >> 8 & 255, green(), share) << 8
            | mix(water & 255, blue(), share);
    }

    private static int mix(int from, int to, float share) {
        return Math.round(from + (to - from) * share);
    }
}
