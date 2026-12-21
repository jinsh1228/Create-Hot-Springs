package net.createhotsprings.spring;

import net.createhotsprings.registry.HSFluids;

/**
 * A chunk's spring as the seed gives it: its analysis, the rate it can be pumped at without falling (mB per tick, where 1 mB/t stands for a
 * real 1 L/s), whether its pressure lifts water by itself, what it was made from, and whether it wells up at the surface into a natural
 * pool (野湯) that the world generator digs over it.
 */
public record SpringSource(SpringData data, int yield, boolean artesian, SpringRegion region, SpringArchetype archetype, boolean exposed) {
    /** Springs below this pH use the acidic water fluid. */
    public static final float ACIDIC_PH = 3;
    /** The most a full spring gives, as a multiple of its yield. */
    public static final int MAX_RATE_FACTOR = 2;
    /** Share of the yield an artesian spring gives without a pump. */
    public static final double ARTESIAN_SHARE = 0.25;

    /** Share of the yield that wells up through a natural pool's spring vent: the rest stays underground for a wellhead. */
    public static final double VENT_SHARE = 0.04;

    public SpringSource {
        if (yield <= 0) {
            throw new IllegalArgumentException("Invalid spring yield: " + yield);
        }
    }

    /** A spring that stays underground. */
    public SpringSource(SpringData data, int yield, boolean artesian, SpringRegion region, SpringArchetype archetype) {
        this(data, yield, artesian, region, archetype, false);
    }

    /** mB per tick that wells up through a natural pool's spring vent: a trickle, so the pool settles where its inflow and its cooling meet. */
    public double ventFlow() {
        return yield * switch (region) {
            case PEAKS, STONY_PEAKS, FOOTHILLS, YELLOWSTONE, CALDERA -> 0.5;
            default -> VENT_SHARE;
        };
    }

    public HSFluids.Entry fluid() {
        return data.ph() < ACIDIC_PH ? HSFluids.ACIDIC_HOT_SPRING_WATER : HSFluids.HOT_SPRING_WATER;
    }

    /** mB per tick that flows out of an artesian spring's wellhead with no pump. */
    public int artesianFlow() {
        return artesian ? Math.max(1, (int) Math.round(yield * ARTESIAN_SHARE)) : 0;
    }
}
