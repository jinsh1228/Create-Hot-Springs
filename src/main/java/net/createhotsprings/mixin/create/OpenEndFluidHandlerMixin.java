package net.createhotsprings.mixin.create;

import com.simibubi.create.content.fluids.OpenEndedPipe;
import net.createhotsprings.flow.PipeStream;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hot spring water that reaches an open end goes into its {@link PipeStream}. Every other fluid goes on into Create's own code. */
@Mixin(targets = "com.simibubi.create.content.fluids.OpenEndedPipe$OpenEndFluidHandler", remap = false)
public abstract class OpenEndFluidHandlerMixin {
    @Shadow
    @Final
    OpenEndedPipe this$0;

    @Inject(method = "fill", at = @At("HEAD"), cancellable = true)
    private void hotSprings$fill(FluidStack stack, IFluidHandler.FluidAction action, CallbackInfoReturnable<Integer> info) {
        if (!PipeStream.carries(stack)) {
            return;
        }
        var level = this$0.getWorld();
        var stream = ((PipeStream.Holder) this$0).hotSprings$stream();
        if (level != null && level.isLoaded(this$0.getOutputPos()) && stream.open(level)) {
            info.setReturnValue(stream.fill(stack, action.simulate()));
        }
    }
}
