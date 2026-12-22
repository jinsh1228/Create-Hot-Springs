package net.createhotsprings.worldgen;

import java.util.Set;

import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate;

/** Access to the per-source injection state before the server starts generating chunks. */
public interface HellValleyBiomeSource {
    void chs$installHellValley(Holder<Biome> biome);

    Set<Holder<Biome>> chs$possibleBiomes();

    /** The valleys of the world the sampler belongs to, or null while the biome is not installed. */
    MountainValleys chs$valleys(Climate.Sampler sampler);
}
