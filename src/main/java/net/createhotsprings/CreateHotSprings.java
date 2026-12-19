package net.createhotsprings;

import net.createhotsprings.compat.KombinatFluids;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.registry.HSFluids;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

@Mod(CreateHotSprings.MOD_ID)
public class CreateHotSprings {
    public static final String MOD_ID = "create_hot_springs";

    public CreateHotSprings(IEventBus modEventBus) {
        HSComponents.register(modEventBus);
        HSFluids.register(modEventBus);
        modEventBus.addListener(KombinatFluids::register);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
