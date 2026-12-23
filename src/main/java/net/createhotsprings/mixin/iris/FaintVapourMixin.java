package net.createhotsprings.mixin.iris;

import net.createhotsprings.client.IrisLink;
import net.createhotsprings.client.Vapour;
import net.irisshaders.iris.gl.blending.BlendModeOverride;
import net.irisshaders.iris.pipeline.programs.ExtendedShader;
import net.irisshaders.iris.uniforms.CapturedRenderingState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Leaves the faint rims of vapour in the picture, which end in a hard line where the program for particles cuts them off. */
@Mixin(value = ExtendedShader.class, remap = false)
abstract class FaintVapourMixin implements IrisLink.BlendingShader {
    @Shadow
    @Final
    private BlendModeOverride blendModeOverride;

    @Override
    public boolean hotSprings$solid() {
        return blendModeOverride == BlendModeOverride.OFF;
    }

    @Inject(method = "apply", at = @At(value = "INVOKE",
        target = "Lnet/irisshaders/iris/uniforms/CapturedRenderingState;setCurrentAlphaTest(F)V", shift = At.Shift.AFTER), require = 0)
    private void keepRims(CallbackInfo info) {
        if (Vapour.drawn()) {
            CapturedRenderingState.INSTANCE.setCurrentAlphaTest(0);
        }
    }
}
