package net.createhotsprings.mixin;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

import net.createhotsprings.worldgen.HellValleyBiomeSource;
import net.createhotsprings.worldgen.HellValleyBiomes;
import net.minecraft.core.Holder;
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

    @Inject(method = "getNoiseBiome(Lnet/minecraft/world/level/biome/Climate$TargetPoint;)Lnet/minecraft/core/Holder;",
        at = @At("RETURN"), cancellable = true)
    private void chs$selectHellValley(Climate.TargetPoint climate, CallbackInfoReturnable<Holder<Biome>> callback) {
        if (chs$hellValley != null && HellValleyBiomes.matches(climate, callback.getReturnValue())) {
            callback.setReturnValue(chs$hellValley);
        }
    }
}
