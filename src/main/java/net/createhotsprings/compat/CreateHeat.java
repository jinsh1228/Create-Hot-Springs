package net.createhotsprings.compat;

import com.simibubi.create.api.boiler.BoilerHeater;
import com.simibubi.create.content.fluids.tank.FluidTankBlock;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** Heat from Create, read only when Create is installed: a blaze burner, or the boiler it heats. */
public final class CreateHeat {
    private CreateHeat() { }

    /** Joules a tick that the block gives a bath above it: a kindled or seething blaze burner, or a Create boiler (a fluid tank) heated from below. */
    public static double perTick(Level level, BlockPos pos) {
        var state = level.getBlockState(pos);
        if (FluidTankBlock.isTank(state)) {
            return boiler(level, pos);
        }
        return burner(state);
    }

    public static double burner(BlockState state) {
        if (!(state.getBlock() instanceof BlazeBurnerBlock)) {
            return 0;
        }
        return switch (state.getValue(BlazeBurnerBlock.HEAT_LEVEL)) {
            case KINDLED -> BathSpoutBlockEntity.BURNER_JOULES_PER_TICK;
            case SEETHING -> 2 * BathSpoutBlockEntity.BURNER_JOULES_PER_TICK;
            default -> 0;
        };
    }

    /**
     * A boiler gives heat while its tank holds water: as much as one kindled burner for each level of the active heat under its floor, found the
     * way Create finds it (every block under the tank's bottom layer that Create counts as a heater). A boiler with no water gives none.
     */
    private static double boiler(Level level, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof FluidTankBlockEntity tank) || tank.getControllerBE() == null) {
            return 0;
        }
        var controller = tank.getControllerBE();
        var fluid = controller.getTankInventory().getFluid();
        if (fluid.isEmpty() || !fluid.getFluid().is(FluidTags.WATER)) {
            return 0;
        }
        float active = 0;
        for (int x = 0; x < controller.getWidth(); x++) {
            for (int z = 0; z < controller.getWidth(); z++) {
                var under = controller.getBlockPos().offset(x, -1, z);
                float heat = BoilerHeater.findHeat(level, under, level.getBlockState(under));
                if (heat > BoilerHeater.PASSIVE_HEAT) {
                    active += heat;
                }
            }
        }
        return active * BathSpoutBlockEntity.BURNER_JOULES_PER_TICK;
    }
}
