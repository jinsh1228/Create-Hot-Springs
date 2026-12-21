package net.createhotsprings.ponder;

import net.createhotsprings.CreateHotSprings;
import net.createmod.ponder.api.registration.PonderPlugin;
import net.createmod.ponder.api.registration.PonderSceneRegistrationHelper;
import net.minecraft.resources.ResourceLocation;

/**
 * Every block and item of the well opens its scene; the spout and the drain open building a bath, soaking in it and keeping its water; the
 * spout and the eggs open foot baths, eggs and animals; the filter, the cover, the notice board, the yubatake and the spring vent open their own.
 */
public class HotSpringsPonderPlugin implements PonderPlugin {
    @Override
    public String getModId() {
        return CreateHotSprings.MOD_ID;
    }

    @Override
    public void registerScenes(PonderSceneRegistrationHelper<ResourceLocation> helper) {
        helper.forComponents(CreateHotSprings.id("sloped_flume"), CreateHotSprings.id("half_sloped_flume"), CreateHotSprings.id("flume"))
            .addStoryBoard("slopes", FlowScenes::slopes);
        helper.forComponents(CreateHotSprings.id("flume"), CreateHotSprings.id("sluice_gate"))
            .addStoryBoard("flumes", FlowScenes::flumes);
        helper.forComponents(CreateHotSprings.id("spring_heater"), CreateHotSprings.id("flume"))
            .addStoryBoard("heater", FlowScenes::heater);
        helper.forComponents(CreateHotSprings.id("wellhead"), CreateHotSprings.id("geothermal_meter"), CreateHotSprings.id("hot_spring_sample"),
                CreateHotSprings.id("analysis_sheet"))
            .addStoryBoard("wellhead", WellheadPonderScenes::well);
        helper.forComponents(CreateHotSprings.id("wellhead"), CreateHotSprings.id("flume"), CreateHotSprings.id("flume_paddle"))
            .addStoryBoard("pressure", FlowScenes::pressure);
        helper.forComponents(CreateHotSprings.id("bath_spout"), CreateHotSprings.id("bath_drain"))
            .addStoryBoard("bath", BathPonderScenes::bath)
            .addStoryBoard("bath", BathPonderScenes::bathing)
            .addStoryBoard("bath", BathPonderScenes::care)
            .addStoryBoard("bath", BathPonderScenes::hinoki);
        helper.forComponents(CreateHotSprings.id("bath_spout"), CreateHotSprings.id("onsen_egg"), CreateHotSprings.id("boiled_egg"))
            .addStoryBoard("bath_extras", ExtrasPonderScenes::pleasures);
        helper.forComponents(CreateHotSprings.id("bath_filter"))
            .addStoryBoard("bath_extras", ExtrasPonderScenes::filter);
        helper.forComponents(CreateHotSprings.id("bath_cover"))
            .addStoryBoard("bath_extras", ExtrasPonderScenes::cover);
        helper.forComponents(CreateHotSprings.id("notice_board"))
            .addStoryBoard("bath_extras", ExtrasPonderScenes::noticeBoard);
        helper.forComponents(CreateHotSprings.id("yubatake"), CreateHotSprings.id("yunohana"))
            .addStoryBoard("yubatake", ExtrasPonderScenes::yubatake);
        helper.forComponents(CreateHotSprings.id("spring_vent"))
            .addStoryBoard("natural_pool", NaturalPoolPonderScenes::pool);
    }
}
