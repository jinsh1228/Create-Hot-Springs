package net.createhotsprings.spring;

import net.createhotsprings.registry.HSFluids;

/**
 * A chunk's spring as the seed gives it: its analysis, the rate it can be pumped at without falling (mB per tick, where 1 mB/t stands for a
 * real 1 L/s), whether its pressure lifts water by itself, and what it was made from.
 */
public record SpringSource(SpringData data, int yield, boolean artesian, SpringRegion region, SpringArchetype archetype) {
    /** Springs below this pH are acidic water, which Kombinat lets corrode copper. */
    public static final float ACIDIC_PH = 3;
    /** The most a full spring gives, as a multiple of its yield. */
    public static final int MAX_RATE_FACTOR = 2;
    /** Share of the yield an artesian spring gives without a pump. */
    public static final double ARTESIAN_SHARE = 0.25;

    public SpringSource {
        if (yield <= 0) {
            throw new IllegalArgumentException("Invalid spring yield: " + yield);
        }
    }

    public HSFluids.Entry fluid() {
        return data.ph() < ACIDIC_PH ? HSFluids.ACIDIC_HOT_SPRING_WATER : HSFluids.HOT_SPRING_WATER;
    }

    /** mB per tick that flows out of an artesian spring's wellhead with no pump. */
    public int artesianFlow() {
        return artesian ? Math.max(1, (int) Math.round(yield * ARTESIAN_SHARE)) : 0;
    }
}
