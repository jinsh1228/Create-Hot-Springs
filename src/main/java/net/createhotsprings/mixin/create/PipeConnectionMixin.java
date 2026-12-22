package net.createhotsprings.mixin.create;

import java.util.Optional;

import com.simibubi.create.content.fluids.FlowSource;
import com.simibubi.create.content.fluids.PipeConnection;
import net.createhotsprings.flow.PipeStream;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Client only: shows the streams at the open ends of the pipes, in place of the drops Create would throw out there. */
@Mixin(value = PipeConnection.class, remap = false)
public abstract class PipeConnectionMixin {
    @Shadow
    Optional<FlowSource> source;

    @Inject(method = "tickFlowProgress", at = @At("HEAD"))
    private void hotSprings$see(Level level, BlockPos pos, CallbackInfo info) {
        if (level.isClientSide && source.orElse(null) instanceof PipeStream.Holder end) {
            PipeStream.viewer.see(level, end.hotSprings$stream());
        }
    }

    @Inject(method = "spawnPouringLiquid", at = @At("HEAD"), cancellable = true)
    private void hotSprings$quiet(Level level, BlockPos pos, FluidStack fluid, int amount, CallbackInfo info) {
        if (PipeStream.carries(fluid)) {
            info.cancel();
        }
    }
}
