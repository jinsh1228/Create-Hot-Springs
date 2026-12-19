package net.createhotsprings.ponder;

import net.createhotsprings.CreateHotSprings;
import net.createmod.ponder.api.registration.PonderPlugin;
import net.createmod.ponder.api.registration.PonderSceneRegistrationHelper;
import net.minecraft.resources.ResourceLocation;

/** Every block and item of the well opens its scene. */
public class HotSpringsPonderPlugin implements PonderPlugin {
    @Override
    public String getModId() {
        return CreateHotSprings.MOD_ID;
    }

    @Override
    public void registerScenes(PonderSceneRegistrationHelper<ResourceLocation> helper) {
        helper.forComponents(CreateHotSprings.id("wellhead"), CreateHotSprings.id("geothermal_meter"), CreateHotSprings.id("hot_spring_sample"),
                CreateHotSprings.id("analysis_sheet"))
            .addStoryBoard("wellhead", WellheadPonderScenes::well);
    }
}
