package net.createhotsprings.compat;

import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class CreateHeat {
    private CreateHeat() { }

    public static double perTick(BlockState state) {
        if (!(state.getBlock() instanceof BlazeBurnerBlock)) {
            return 0;
        }
        return switch (state.getValue(BlazeBurnerBlock.HEAT_LEVEL)) {
            case KINDLED -> BathSpoutBlockEntity.BURNER_JOULES_PER_TICK;
            case SEETHING -> 2 * BathSpoutBlockEntity.BURNER_JOULES_PER_TICK;
            default -> 0;
        };
    }
}
