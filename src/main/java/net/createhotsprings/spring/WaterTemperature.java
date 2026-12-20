package net.createhotsprings.spring;

import net.createhotsprings.registry.HSComponents;
import net.neoforged.neoforge.fluids.FluidStack;

/** Current fluid temperature, independent of the spring's chemical analysis. */
public final class WaterTemperature {
    public static final double DEFAULT_KELVIN = 298.15;

    private WaterTemperature() { }

    public static double kelvin(FluidStack stack) {
        Double temperature = stack.get(HSComponents.TEMPERATURE_K.get());
        if (temperature != null && Double.isFinite(temperature) && temperature > 0) {
            return temperature;
        }
        SpringData spring = stack.get(HSComponents.SPRING.get());
        return spring == null ? DEFAULT_KELVIN : spring.sourceKelvin();
    }

    /** Returns a copy with the given temperature and all other components preserved. */
    public static FluidStack with(FluidStack stack, double kelvin) {
        if (!Double.isFinite(kelvin) || kelvin <= 0) {
            throw new IllegalArgumentException("Invalid water temperature: " + kelvin);
        }
        if (stack.isEmpty()) {
            return FluidStack.EMPTY;
        }
        FluidStack result = stack.copy();
        result.set(HSComponents.TEMPERATURE_K.get(), kelvin);
        return result;
    }
}
