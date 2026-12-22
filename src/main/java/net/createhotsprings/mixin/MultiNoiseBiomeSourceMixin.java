package net.createhotsprings.mixin;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

import net.createhotsprings.worldgen.HellValleyBiomeSource;
import net.createhotsprings.worldgen.HellValleyBiomes;
import net.createhotsprings.worldgen.MountainValleys;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiNoiseBiomeSource.class)
public abstract class MultiNoiseBiomeSourceMixin implements HellValleyBiomeSource {
    @Unique
    private Holder<Biome> chs$hellValley;

    @Unique
    private Set<Holder<Biome>> chs$biomes;

    @Unique
    private volatile MountainValleys chs$valleys;

    @Override
    public void chs$installHellValley(Holder<Biome> biome) {
        var possible = new LinkedHashSet<>(((BiomeSource) (Object) this).possibleBiomes());
        possible.add(biome);
        chs$biomes = Collections.unmodifiableSet(possible);
        chs$hellValley = biome;
    }

    @Override
    public Set<Holder<Biome>> chs$possibleBiomes() {
        return chs$biomes;
    }

    /** Every sampler of a world reads the same noise, so the first one to ask will do. */
    @Override
    public MountainValleys chs$valleys(Climate.Sampler sampler) {
        if (chs$hellValley == null) {
            return null;
        }
        var valleys = chs$valleys;
        if (valleys != null) {
            return valleys;
        }
        // The threads that generate the first chunks all ask at once, and what one of them works out should serve the others.
        synchronized (this) {
            if (chs$valleys == null) {
                chs$valleys = new MountainValleys(sampler.depth(), HellValleyBiomes.LOWEST);
            }
            return chs$valleys;
        }
    }

    @Inject(method = "getNoiseBiome(IIILnet/minecraft/world/level/biome/Climate$Sampler;)Lnet/minecraft/core/Holder;",
        at = @At("RETURN"), cancellable = true)
    private void chs$selectHellValley(int x, int y, int z, Climate.Sampler sampler, CallbackInfoReturnable<Holder<Biome>> callback) {
        // The search for strongholds asks for the biomes at the height 0 all over the world, where there is no need to look for valleys.
        if (QuartPos.toBlock(y) < HellValleyBiomes.DEEPEST) {
            return;
        }
        var valleys = chs$valleys(sampler);
        if (valleys != null && valleys.contains(QuartPos.toBlock(x), QuartPos.toBlock(z))
            && HellValleyBiomes.replaces(sampler.sample(x, y, z), callback.getReturnValue())) {
            callback.setReturnValue(chs$hellValley);
        }
    }
}
