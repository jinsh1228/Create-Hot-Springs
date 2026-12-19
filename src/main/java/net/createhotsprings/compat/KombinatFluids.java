package net.createhotsprings.compat;

import net.createhotsprings.registry.HSFluids;
import net.createkombinat.api.fluid.FluidStates;
import net.createkombinat.api.fluid.ThermodynamicConstants;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

/** Gives hot spring water its physical properties and transport class in Kombinat, so its thermal equipment and pipes handle it. */
public final class KombinatFluids {
    /** Hot spring water is a dilute solution: water's density and specific heat. */
    public static final double KILOGRAMS_PER_LITRE = 1.0;
    public static final double JOULES_PER_KILOGRAM_KELVIN = 4180;

    private KombinatFluids() { }

    public static void register(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            for (var entry : HSFluids.all()) {
                for (var form : entry.forms()) {
                    FluidStates.registerThermal(form, ThermodynamicConstants.STANDARD_TEMPERATURE_K, KILOGRAMS_PER_LITRE, JOULES_PER_KILOGRAM_KELVIN);
                }
            }
            FluidStates.registerTransport(HSFluids.HOT_SPRING_WATER.source().get(), FluidStates.Corrosion.NONE, false);
            FluidStates.registerTransport(HSFluids.ACIDIC_HOT_SPRING_WATER.source().get(), FluidStates.Corrosion.ACID, false);
        });
    }
}
