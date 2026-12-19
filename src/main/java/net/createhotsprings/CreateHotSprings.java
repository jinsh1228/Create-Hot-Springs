package net.createhotsprings;

import net.createhotsprings.compat.KombinatFluids;
import net.createhotsprings.config.HSConfig;
import net.createhotsprings.registry.HSBlockEntities;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.registry.HSCreativeTabs;
import net.createhotsprings.registry.HSFluids;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.well.WellheadBlockEntity;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;

@Mod(CreateHotSprings.MOD_ID)
public class CreateHotSprings {
    public static final String MOD_ID = "create_hot_springs";

    public CreateHotSprings(IEventBus modEventBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, HSConfig.SPEC);
        HSComponents.register(modEventBus);
        HSFluids.register(modEventBus);
        HSBlocks.register(modEventBus);
        HSBlockEntities.register(modEventBus);
        HSItems.register(modEventBus);
        HSCreativeTabs.register(modEventBus);
        modEventBus.addListener(WellheadBlockEntity::registerCapabilities);
        modEventBus.addListener(KombinatFluids::register);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
