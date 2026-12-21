package net.createhotsprings.compat;

import com.simibubi.create.AllBlockEntityTypes;
import com.simibubi.create.api.boiler.BoilerHeater;
import com.simibubi.create.api.event.BlockEntityBehaviourEvent;
import com.simibubi.create.content.fluids.tank.FluidTankBlock;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import com.simibubi.create.foundation.blockEntity.behaviour.BehaviourType;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import net.createhotsprings.bath.BathHygiene;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.bath.BathWater;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.spring.WaterTemperature;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.NeoForge;

/** Heat from Create, read only when Create is installed: a blaze burner, or the boiler it heats. */
public final class CreateHeat {
    private CreateHeat() { }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(CreateHeat::attachReheating);
    }

    private static void attachReheating(BlockEntityBehaviourEvent event) {
        event.forType(AllBlockEntityTypes.FLUID_TANK.get(), tank -> event.attach(new Reheating(tank)));
    }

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
     * way Create finds it (every block under the tank's bottom layer that Create counts as a heater). A tank holding drained water instead
     * spends that heat on its contents, so it can return heated water through a pipe.
     */
    private static double boiler(Level level, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof FluidTankBlockEntity tank) || tank.getControllerBE() == null) {
            return 0;
        }
        var controller = tank.getControllerBE();
        var fluid = controller.getTankInventory().getFluid();
        if (fluid.isEmpty() || !fluid.getFluid().is(FluidTags.WATER) || fluid.get(HSComponents.TREATMENT.get()) != null) {
            return 0;
        }
        return boilerHeat(level, controller);
    }

    /** Heat supplied to the tank's bottom layer according to Create's heater registry. */
    private static double boilerHeat(Level level, FluidTankBlockEntity controller) {
        float active = 0;
        for (int x = 0; x < controller.getWidth(); x++) {
            for (int z = 0; z < controller.getWidth(); z++) {
                var under = controller.getBlockPos().offset(x, -1, z);
                if (!level.hasChunkAt(under)) {
                    continue;
                }
                float heat = BoilerHeater.findHeat(level, under, level.getBlockState(under));
                if (heat > BoilerHeater.PASSIVE_HEAT) {
                    active += heat;
                }
            }
        }
        return active * BathSpoutBlockEntity.BURNER_JOULES_PER_TICK;
    }

    /** Reheat drained bath water in Create's pump-accessible tank, keeping its analysis and treatment attached. */
    private static final class Reheating extends BlockEntityBehaviour {
        private static final BehaviourType<Reheating> TYPE = new BehaviourType<>("Hot spring reheating");
        private final FluidTankBlockEntity tank;

        private Reheating(FluidTankBlockEntity tank) {
            super(tank);
            this.tank = tank;
        }

        @Override
        public BehaviourType<?> getType() {
            return TYPE;
        }

        @Override
        public void tick() {
            if (!(tank.getLevel() instanceof ServerLevel level) || !tank.isController() || tank.boiler.isActive()) {
                return;
            }
            var inventory = tank.getTankInventory();
            var fluid = inventory.getFluid();
            if (fluid.isEmpty() || fluid.get(HSComponents.TREATMENT.get()) == null) {
                return;
            }
            var incoming = BathWater.Incoming.of(fluid);
            if (incoming.isEmpty() || incoming.get().disinfectant()) {
                return;
            }
            double temperature = WaterTemperature.kelvin(fluid);
            if (temperature >= BathHygiene.MAX_KELVIN) {
                return;
            }
            double joules = boilerHeat(level, tank);
            if (joules <= 0) {
                return;
            }
            double capacity = fluid.getAmount() * 4180.0 / 1000.0;
            double warmed = Math.min(BathHygiene.MAX_KELVIN, temperature + joules / capacity);
            inventory.setFluid(WaterTemperature.with(fluid, warmed));
            tank.setChanged();
        }
    }
}
