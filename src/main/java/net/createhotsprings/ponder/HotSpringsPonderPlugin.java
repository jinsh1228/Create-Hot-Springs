package net.createhotsprings.ponder;

import java.util.ArrayList;
import java.util.List;

import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.flow.FlumeWood;
import net.createhotsprings.registry.HSDecor;
import net.createmod.ponder.api.registration.PonderPlugin;
import net.createmod.ponder.api.registration.PonderSceneRegistrationHelper;
import net.minecraft.resources.ResourceLocation;

/**
 * Every block and item of the well opens its scene; the spout and the drain open building a bath, soaking in it and keeping its water; the
 * spout and the eggs open foot baths, eggs and animals; the filter, the cover, the notice board, the yunohana and the spring vent open their own.
 */
public class HotSpringsPonderPlugin implements PonderPlugin {
    @Override
    public String getModId() {
        return CreateHotSprings.MOD_ID;
    }

    @Override
    public void registerScenes(PonderSceneRegistrationHelper<ResourceLocation> helper) {
        helper.forComponents(CreateHotSprings.id("yuzu"), CreateHotSprings.id("yuzu_log"),
            CreateHotSprings.id("yuzu_leaves"), CreateHotSprings.id("yuzu_sapling"))
            .addStoryBoard("yuzu_bath", BathPonderScenes::yuzu);
        helper.forComponents(java.util.Arrays.stream(net.createhotsprings.town.BathFurniture.Kind.values())
            .filter(kind -> kind != net.createhotsprings.town.BathFurniture.Kind.SHOP_COUNTER)
            .map(kind -> CreateHotSprings.id(kind.name().toLowerCase(java.util.Locale.ROOT))).toArray(ResourceLocation[]::new))
            .addStoryBoard("furnishings", ExtrasPonderScenes::furnishings);
        helper.forComponents(net.createhotsprings.registry.HSBlocks.NOREN.keySet().stream().map(CreateHotSprings::id).toArray(ResourceLocation[]::new))
            .addStoryBoard("noren", ExtrasPonderScenes::noren)
            .addStoryBoard("furnishings", ExtrasPonderScenes::furnishings);
        helper.forComponents(materials(HSDecor.Group.DOORS, HSDecor.Group.TATAMI)).addStoryBoard("sliding_doors", MaterialsPonderScenes::doors);
        helper.forComponents(materials(HSDecor.Group.ROOF, HSDecor.Group.WALLS)).addStoryBoard("tiled_roof", MaterialsPonderScenes::roof);
        helper.forComponents(materials(HSDecor.Group.LAMPS, HSDecor.Group.ROOM)).addStoryBoard("japanese_room", MaterialsPonderScenes::room);
        helper.forComponents(materials(HSDecor.Group.TILES, HSDecor.Group.STONE, HSDecor.Group.WASHROOM, HSDecor.Group.SIGNS))
            .addStoryBoard("washing_place", MaterialsPonderScenes::washing);
        helper.forComponents(CreateHotSprings.id("bath_counter")).addStoryBoard("bath_extras", ExtrasPonderScenes::milk);
        helper.forComponents(plus(woods("sloped_flume", "half_sloped_flume", "flume")))
            .addStoryBoard("slopes", FlowScenes::slopes);
        helper.forComponents(plus(woods("flume"), "sluice_gate", "flume_paddle", "flume_wrench", "pool_inlet"))
            .addStoryBoard("flumes", FlowScenes::flumes);
        helper.forComponents(plus(woods("flume"), "flume_support", "flume_lid"))
            .addStoryBoard("flume_fittings", FlowScenes::fittings);
        helper.forComponents(CreateHotSprings.id("wellhead"), CreateHotSprings.id("well_handle"), CreateHotSprings.id("geothermal_meter"), CreateHotSprings.id("hot_spring_sample"),
                CreateHotSprings.id("analysis_sheet"))
            .addStoryBoard("wellhead", WellheadPonderScenes::well);
        
        helper.forComponents(CreateHotSprings.id("bath_spout"), CreateHotSprings.id("bath_drain"))
            .addStoryBoard("bath", BathPonderScenes::bath)
            .addStoryBoard("bath", BathPonderScenes::bathing)
            .addStoryBoard("bath", BathPonderScenes::towel)
            .addStoryBoard("bath", BathPonderScenes::care)
            .addStoryBoard("bath", BathPonderScenes::hinoki)
            .addStoryBoard("bath_boiler", BathPonderScenes::boiler);
        helper.forComponents(CreateHotSprings.id("towel"), CreateHotSprings.id("wet_towel"))
            .addStoryBoard("bath", BathPonderScenes::towel);
        helper.forComponents(java.util.stream.Stream.concat(net.createhotsprings.item.ClothingItem.YUKATA.stream(), java.util.stream.Stream.of("geta"))
                .map(CreateHotSprings::id).toArray(ResourceLocation[]::new))
            .addStoryBoard("japanese_room", MaterialsPonderScenes::yukata);
        helper.forComponents(woods("shower_spout").toArray(ResourceLocation[]::new))
            .addStoryBoard("shower_spout", ShowerPonderScenes::shower);
        helper.forComponents(plus(woods("flume", "sloped_flume"), "hinoki_masu", "log_spout", "bath_spout"))
            .addStoryBoard("town_outlets", PipePonderScenes::townOutlets);
        helper.forComponents(net.createhotsprings.registry.HSBlocks.OUTLET_BLOCKS.entrySet().stream()
                .filter(entry -> entry.getValue().get().kind().needsCreate()).map(entry -> CreateHotSprings.id(entry.getKey())).toArray(ResourceLocation[]::new))
            .addStoryBoard("bath_outlet", ShowerPonderScenes::outlet);
        helper.forComponents(CreateHotSprings.id("rock_bath_outlet"), CreateHotSprings.id("bath_boulder"))
            .addStoryBoard("rock_outlet", PipePonderScenes::rock);
        var pipe = ResourceLocation.fromNamespaceAndPath("create", "fluid_pipe");
        helper.forComponents(CreateHotSprings.id("pipe_frame"), CreateHotSprings.id("embedded_pipe"), pipe)
            .addStoryBoard("pipe_falls", PipePonderScenes::embedding);
        helper.forComponents(plus(woods("shower_spout"), "pipe_frame", "embedded_pipe", "rock_bath_outlet", "hinoki_masu", "log_spout"))
            .addStoryBoard("pipe_falls", PipePonderScenes::falls);
        helper.forComponents(pipe).addStoryBoard("pipe_falls", PipePonderScenes::falls);
        helper.forComponents(CreateHotSprings.id("ventilation_fan"), CreateHotSprings.id("bath_spout"))
            .addStoryBoard("ventilation", BathPonderScenes::ventilation);
        helper.forComponents(CreateHotSprings.id("bath_spout"), CreateHotSprings.id("onsen_egg"), CreateHotSprings.id("boiled_egg"))
            .addStoryBoard("bath_extras", ExtrasPonderScenes::pleasures);
        helper.forComponents(CreateHotSprings.id("bath_filter"), CreateHotSprings.id("bath_drain"), CreateHotSprings.id("bath_spout"))
            .addStoryBoard("bath_extras", ExtrasPonderScenes::filter);
        helper.forComponents(CreateHotSprings.id("sauna_stove"), CreateHotSprings.id("sauna_thermometer"), CreateHotSprings.id("sauna_bench"), CreateHotSprings.id("sauna_ladle"))
            .addStoryBoard("sauna", SaunaPonderScenes::sauna);
        helper.forComponents(CreateHotSprings.id("ventilation_fan"), CreateHotSprings.id("sauna_thermometer"), CreateHotSprings.id("bath_spout"))
            .addStoryBoard("condensation", BathPonderScenes::condensation);
        helper.forComponents(CreateHotSprings.id("rest_chair"), CreateHotSprings.id("sauna_stove"), CreateHotSprings.id("sauna_bench"))
            .addStoryBoard("sauna", SaunaPonderScenes::totonou);
        helper.forComponents(CreateHotSprings.id("yuoke"), CreateHotSprings.id("shower"), CreateHotSprings.id("wash_faucet"))
            .addStoryBoard("kakeyu", SaunaPonderScenes::kakeyu);
        helper.forComponents(CreateHotSprings.id("yuoke"), CreateHotSprings.id("shower"))
            .addStoryBoard("sauna", SaunaPonderScenes::totonou);
        helper.forComponents(CreateHotSprings.id("vibra"), CreateHotSprings.id("bath_spout"))
            .addStoryBoard("vibra", ExtrasPonderScenes::vibra);
        helper.forComponents(CreateHotSprings.id("yumomi_board"), CreateHotSprings.id("yumomi_rack"))
            .addStoryBoard("yumomi", SpaPonderScenes::yumomi);
        helper.forComponents(CreateHotSprings.id("jet_nozzle"), CreateHotSprings.id("vibra"))
            .addStoryBoard("jet_bath", SpaPonderScenes::jetBath);
        helper.forComponents(CreateHotSprings.id("bath_electrode"))
            .addStoryBoard("electric_bath", SpaPonderScenes::electricBath);
        helper.forComponents(net.createhotsprings.registry.HSBlocks.SITTING_BATHS.keySet().stream().map(CreateHotSprings::id).toArray(ResourceLocation[]::new))
            .addStoryBoard("sitting_bath", SpaPonderScenes::sittingBath);
        helper.forComponents(CreateHotSprings.id("stone_bath"))
            .addStoryBoard("stone_bath", SpaPonderScenes::stoneBath);
        helper.forComponents(CreateHotSprings.id("bath_cover"))
            .addStoryBoard("bath_extras", ExtrasPonderScenes::cover);
        helper.forComponents(CreateHotSprings.id("notice_board"), CreateHotSprings.id("report_board"), CreateHotSprings.id("large_report_board"), CreateHotSprings.id("portrait_report_board"), CreateHotSprings.id("large_portrait_report_board"))
            .addStoryBoard("bath_extras", ExtrasPonderScenes::noticeBoard);
        helper.forComponents(plus(woods("flume"), "yunohana", "iron_yunohana", "lime_yunohana", "alum_yunohana", "silica_yunohana", "yunohana_rake"))
            .addStoryBoard("yunohana", ExtrasPonderScenes::yunohana);
        helper.forComponents(CreateHotSprings.id("yunohana"), CreateHotSprings.id("iron_yunohana"), CreateHotSprings.id("lime_yunohana"),
                CreateHotSprings.id("alum_yunohana"), CreateHotSprings.id("silica_yunohana"), CreateHotSprings.id("bath_spout"))
            .addStoryBoard("bath_extras", ExtrasPonderScenes::cloudyBath);
        helper.forComponents(java.util.stream.Stream.concat(HSBlocks.YUNOHANA_BLOCKS.values().stream(), HSBlocks.YUNOHANA_CLUSTERS.values().stream())
                .map(block -> block.getId()).toArray(ResourceLocation[]::new))
            .addStoryBoard("yunohana_cluster", ExtrasPonderScenes::yunohanaCluster);
        helper.forComponents(CreateHotSprings.id("thermometer"), CreateHotSprings.id("spring_analyzer"), CreateHotSprings.id("analysis_sheet"), CreateHotSprings.id("notice_board"), CreateHotSprings.id("report_board"), CreateHotSprings.id("large_report_board"), CreateHotSprings.id("portrait_report_board"), CreateHotSprings.id("large_portrait_report_board"))
            .addStoryBoard("meters", MeterPonderScenes::meters);
        helper.forComponents(timber())
            .addStoryBoard("timber", TimberPonderScenes::timber);
        // Each opens on its own scene.
        helper.forComponents(CreateHotSprings.id("upward_spring_vent"))
            .addStoryBoard("spouting_pool", NaturalPoolPonderScenes::spouting);
        helper.forComponents(CreateHotSprings.id("small_spring_vent"))
            .addStoryBoard("lake_vents", NaturalPoolPonderScenes::vents);
        helper.forComponents(CreateHotSprings.id("spring_vent"), CreateHotSprings.id("upward_spring_vent"), CreateHotSprings.id("small_spring_vent"))
            .addStoryBoard("natural_pool", NaturalPoolPonderScenes::pool);
        helper.forComponents(CreateHotSprings.id("spring_vent"), CreateHotSprings.id("upward_spring_vent"))
            .addStoryBoard("lake_vents", NaturalPoolPonderScenes::vents);
        helper.forComponents(CreateHotSprings.id("spring_vent"), CreateHotSprings.id("small_spring_vent"))
            .addStoryBoard("spouting_pool", NaturalPoolPonderScenes::spouting);
        helper.forComponents(CreateHotSprings.id("hot_spring_gravel"), CreateHotSprings.id("geothermal_meter"), CreateHotSprings.id("sluice_gate"))
            .addStoryBoard("kawayu", KawayuPonderScenes::kawayu);
        helper.forComponents(CreateHotSprings.id("spring_vent"), CreateHotSprings.id("thermometer"), CreateHotSprings.id("spring_analyzer"),
            CreateHotSprings.id("hot_spring_sample"))
            .addStoryBoard("hot_river", HotRiverPonderScenes::river);
        helper.forComponents(CreateHotSprings.id("sulfur_crystal"), CreateHotSprings.id("dripping_sinter"), CreateHotSprings.id("steam_vent"),
                CreateHotSprings.id("spring_vent"))
            .addStoryBoard("cave_spring", CaveSpringPonderScenes::cave);
        // Each opens on its own scene.
        helper.forComponents(CreateHotSprings.id("yotsuya_cider"))
            .addStoryBoard("cold_spring", ColdSpringPonderScenes::cider);
        helper.forComponents(CreateHotSprings.id("cold_spring"), CreateHotSprings.id("mineral_water"), CreateHotSprings.id("yotsuya_cider"))
            .addStoryBoard("cold_spring", ColdSpringPonderScenes::spring);
        helper.forComponents(CreateHotSprings.id("mineral_water"))
            .addStoryBoard("cold_spring", ColdSpringPonderScenes::cider);
        helper.forComponents(CreateHotSprings.id("bottled_milk"), CreateHotSprings.id("maiji_fruit"), CreateHotSprings.id("maiji_coffee"))
            .addStoryBoard("bath_extras", ExtrasPonderScenes::milk);
        helper.forComponents(CreateHotSprings.id("food_steamer"), CreateHotSprings.id("manju_dough"), CreateHotSprings.id("onsen_manju"),
                CreateHotSprings.id("steamed_egg"), CreateHotSprings.id("steamed_vegetables"), CreateHotSprings.id("custard_mix"),
                CreateHotSprings.id("steamed_pudding"), CreateHotSprings.id("steam_vent"), CreateHotSprings.id("geyser"))
            .addStoryBoard("steaming", ExtrasPonderScenes::steaming);
        helper.forComponents(CreateHotSprings.id("shop_counter"), CreateHotSprings.id("bottled_milk"), CreateHotSprings.id("onsen_manju"),
                CreateHotSprings.id("steamed_egg"), CreateHotSprings.id("steamed_vegetables"), CreateHotSprings.id("steamed_pudding"))
            .addStoryBoard("steaming", ExtrasPonderScenes::shop);
        helper.forComponents(CreateHotSprings.id("herb_bag"), CreateHotSprings.id("yunohana_paste"))
            .addStoryBoard("bath_extras", ExtrasPonderScenes::herbs);
        helper.forComponents(CreateHotSprings.id("shower"), CreateHotSprings.id("bath_spout"))
            .addStoryBoard("mud_bath", ExtrasPonderScenes::mudBath);
        helper.forComponents(CreateHotSprings.id("geyser"), CreateHotSprings.id("silica_rock"), CreateHotSprings.id("rusty_rock"),
                CreateHotSprings.id("altered_clay"), CreateHotSprings.id("fumarole_ash"))
            .addStoryBoard("hell_valley", HydrothermalVentPonderScenes::valley);
        helper.forComponents(CreateHotSprings.id("geyser"))
            .addStoryBoard("geyser", HydrothermalVentPonderScenes::geyser);
        helper.forComponents(CreateHotSprings.id("hydrothermal_vent"))
            .addStoryBoard("hydrothermal_vent", HydrothermalVentPonderScenes::vent);
        var mineralComponents = woods("flume", "sloped_flume", "half_sloped_flume", "shower_spout");
        mineralComponents.add(CreateHotSprings.id("mineral_scraper"));
        mineralComponents.add(CreateHotSprings.id("bath_spout"));
        mineralComponents.add(CreateHotSprings.id("spring_vent"));
        mineralComponents.add(CreateHotSprings.id("hot_spring_gravel"));
        net.createhotsprings.registry.HSBlocks.OUTLET_BLOCKS.keySet().stream()
            .map(CreateHotSprings::id).forEach(mineralComponents::add);
        helper.forComponents(mineralComponents.toArray(ResourceLocation[]::new))
            .addStoryBoard("mineral_deposits", MineralDepositPonderScenes::minerals);
        helper.forComponents(plus(woods("flume"), "hot_spring_water_bucket", "bath_spout"))
            .addStoryBoard("bath", BathPonderScenes::bucket);
    }

    private static ResourceLocation[] materials(HSDecor.Group... groups) {
        return java.util.Arrays.stream(groups).flatMap(group -> HSDecor.of(group).stream()).map(CreateHotSprings::id).toArray(ResourceLocation[]::new);
    }

    private static ResourceLocation[] timber() {
        var ids = new ArrayList<ResourceLocation>();
        for (var wood : List.of("sugi", "hinoki")) {
            for (var type : List.of("log", "wood", "planks", "stairs", "slab", "leaves", "sapling")) {
                ids.add(CreateHotSprings.id(wood + "_" + type));
            }
            ids.add(CreateHotSprings.id("stripped_" + wood + "_log"));
            ids.add(CreateHotSprings.id("stripped_" + wood + "_wood"));
        }
        return ids.toArray(ResourceLocation[]::new);
    }

    /** The ids of the flumes of every wood for each device named; every wood opens the same scenes as the spruce flume. */
    private static List<ResourceLocation> woods(String... devices) {
        var ids = new ArrayList<ResourceLocation>();
        for (var device : devices) {
            for (var wood : FlumeWood.values()) {
                ids.add(FlumeWood.id(wood, device));
            }
        }
        return ids;
    }

    /** The ids given, then the extra ids of the mod. */
    private static ResourceLocation[] plus(List<ResourceLocation> ids, String... extra) {
        var all = new ArrayList<>(ids);
        for (var id : extra) {
            all.add(CreateHotSprings.id(id));
        }
        return all.toArray(ResourceLocation[]::new);
    }
}
