package net.createhotsprings.mixin;

import java.util.Set;

import net.createhotsprings.worldgen.HellValleyBiomeSource;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BiomeSource.class)
public abstract class BiomeSourceMixin {
    /** BiomeSource memoizes its original possible set, which can be populated before server startup. */
    @Inject(method = "possibleBiomes", at = @At("RETURN"), cancellable = true)
    private void chs$includeHellValley(CallbackInfoReturnable<Set<Holder<Biome>>> callback) {
        if ((Object) this instanceof HellValleyBiomeSource source && source.chs$possibleBiomes() != null) {
            callback.setReturnValue(source.chs$possibleBiomes());
        }
    }
}
