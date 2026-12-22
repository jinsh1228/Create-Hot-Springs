package net.createhotsprings.mixin.create;

import java.util.Optional;

import com.simibubi.create.content.fluids.FlowSource;
import com.simibubi.create.content.fluids.PipeConnection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** What lies beyond an end of a pipe. */
@Mixin(value = PipeConnection.class, remap = false)
public interface PipeConnectionAccessor {
    @Accessor("source")
    Optional<FlowSource> hotSprings$source();
}
