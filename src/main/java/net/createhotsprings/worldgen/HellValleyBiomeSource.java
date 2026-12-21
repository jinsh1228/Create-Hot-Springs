package net.createhotsprings.worldgen;

import java.util.Set;

import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;

/** Access to the per-source injection state before the server starts generating chunks. */
public interface HellValleyBiomeSource {
    void chs$installHellValley(Holder<Biome> biome);

    Set<Holder<Biome>> chs$possibleBiomes();
}
