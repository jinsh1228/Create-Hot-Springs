package net.createhotsprings.client;

import com.simibubi.create.content.fluids.FluidPropagator;
import com.simibubi.create.content.fluids.OpenEndedPipe;
import net.createhotsprings.flow.PipeStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.fluids.FluidStack;

/** Keeps an open end of a pipe running for the documentation screenshots, without a pump. Loaded only with Create. */
final class PipeFlow {
    private PipeFlow() { }

    static void keep(ServerLevel level, BlockPos pos, Direction side, FluidStack water) {
        var pipe = FluidPropagator.getPipe(level, pos);
        var connection = pipe == null ? null : pipe.getConnection(side);
        if (connection != null
            && ((net.createhotsprings.mixin.create.PipeConnectionAccessor) connection).hotSprings$source().orElse(null) instanceof OpenEndedPipe end) {
            var stream = ((PipeStream.Holder) end).hotSprings$stream();
            if (stream.amount() < water.getAmount()) {
                stream.fill(water, false);
            }
        }
    }
}
