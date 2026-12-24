package net.createhotsprings.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.createhotsprings.registry.HSFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A float drifts on a hot river instead of sinking to its bed. No fish live in it. */
@Mixin(FishingHook.class)
abstract class FishingHookMixin {
    @WrapOperation(method = "tick",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/material/FluidState;is(Lnet/minecraft/tags/TagKey;)Z"))
    private boolean floats(FluidState state, TagKey<Fluid> tag, Operation<Boolean> original) {
        return original.call(state, tag) || HSFluids.spring(state.getType());
    }

    @Inject(method = "catchingFish", at = @At("HEAD"), cancellable = true)
    private void nothingBites(BlockPos pos, CallbackInfo ci) {
        if (HSFluids.spring(((FishingHook) (Object) this).level().getFluidState(pos).getType())) {
            ci.cancel();
        }
    }
}
