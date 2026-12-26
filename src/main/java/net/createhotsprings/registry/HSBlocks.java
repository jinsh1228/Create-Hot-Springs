package net.createhotsprings.registry;

import java.util.EnumMap;
import java.util.Map;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.worldgen.HydrothermalVentBlock;
import net.createhotsprings.flow.ChannelBlock;
import net.createhotsprings.flow.FlumeWood;
import net.createhotsprings.bath.BathCoverBlock;
import net.createhotsprings.bath.BathDrainBlock;
import net.createhotsprings.bath.VibraBlock;
import net.createhotsprings.bath.VentilationFanBlock;
import net.createhotsprings.bath.BathFilterBlock;
import net.createhotsprings.bath.NoticeBoardBlock;
import net.createhotsprings.bath.BathSpoutBlock;
import net.createhotsprings.bath.CloudyMineral;
import net.createhotsprings.block.YunohanaBlock;
import net.createhotsprings.block.YunohanaClusterBlock;
import net.createhotsprings.bath.SmallVentBlock;
import net.createhotsprings.bath.SpringVentBlock;
import net.createhotsprings.bath.UpwardVentBlock;
import net.createhotsprings.bath.SpringColumnBlock;
import net.createhotsprings.well.WellheadBlock;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class HSBlocks {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(CreateHotSprings.MOD_ID);
    public static final java.util.Map<net.createhotsprings.town.BathFurniture.Kind, DeferredBlock<net.createhotsprings.town.BathFurniture>> FURNISHINGS = new java.util.EnumMap<>(net.createhotsprings.town.BathFurniture.Kind.class);
    /** The noren by name, in the order they are listed: men, hot spring mark on blue, women, hot spring mark on red, and the character yu on blue and on red; then the same two blocks high. */
    public static final java.util.Map<String, DeferredBlock<net.createhotsprings.town.NorenBlock>> NOREN = new java.util.LinkedHashMap<>();
    static {
        for (var name : java.util.List.of("men_noren", "noren", "women_noren", "red_noren", "yu_noren", "red_yu_noren")) {
            NOREN.put(name, BLOCKS.register(name, () -> new net.createhotsprings.town.NorenBlock(net.createhotsprings.town.NorenBlock.cloth())));
        }
        for (var name : java.util.List.copyOf(NOREN.keySet())) {
            NOREN.put("long_" + name, BLOCKS.register("long_" + name,
                () -> new net.createhotsprings.town.LongNorenBlock(net.createhotsprings.town.NorenBlock.cloth())));
        }
        for (var kind : net.createhotsprings.town.BathFurniture.Kind.values()) {
            FURNISHINGS.put(kind, BLOCKS.register(kind.name().toLowerCase(java.util.Locale.ROOT), () -> net.createhotsprings.town.BathFurniture.create(kind)));
        }
    }

    static {
        HSDecor.register(BLOCKS);
    }

    public static final DeferredBlock<net.createhotsprings.block.ShowerBlock> SHOWER = BLOCKS.register("shower",
        () -> new net.createhotsprings.block.ShowerBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
            .sound(SoundType.COPPER).strength(1.5f).noOcclusion().noCollission()));

    /** The ground of a hell valley: bleached rock, the clay it decays to, rock stained by iron and the grey ground of the floor. */
    public static final DeferredBlock<net.minecraft.world.level.block.Block> SILICA_ROCK = valleyRock("silica_rock", MapColor.TERRACOTTA_WHITE, 1.5f, SoundType.CALCITE, true);
    public static final DeferredBlock<net.minecraft.world.level.block.Block> RUSTY_ROCK = valleyRock("rusty_rock", MapColor.TERRACOTTA_ORANGE, 1.5f, SoundType.CALCITE, true);
    public static final DeferredBlock<net.minecraft.world.level.block.Block> ALTERED_CLAY = valleyRock("altered_clay", MapColor.SAND, .7f, SoundType.PACKED_MUD, false);
    public static final DeferredBlock<net.minecraft.world.level.block.Block> FUMAROLE_ASH = valleyRock("fumarole_ash", MapColor.TERRACOTTA_LIGHT_GRAY, .7f, SoundType.TUFF, false);

    private static DeferredBlock<net.minecraft.world.level.block.Block> valleyRock(String name, MapColor color, float strength, SoundType sound, boolean pickaxe) {
        return BLOCKS.register(name, () -> {
            var properties = BlockBehaviour.Properties.of().mapColor(color).strength(strength, pickaxe ? 6 : strength).sound(sound);
            return new net.minecraft.world.level.block.Block(pickaxe ? properties.requiresCorrectToolForDrops() : properties);
        });
    }

    public static final DeferredBlock<net.createhotsprings.worldgen.GeyserBlock> GEYSER = BLOCKS.register("geyser",
        () -> new net.createhotsprings.worldgen.GeyserBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE)
            .strength(3, 6).sound(SoundType.BASALT).requiresCorrectToolForDrops()));

    public static final DeferredBlock<HydrothermalVentBlock> HYDROTHERMAL_VENT = BLOCKS.register("hydrothermal_vent",
        () -> new HydrothermalVentBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(3, 6)
            .sound(SoundType.BASALT).requiresCorrectToolForDrops()));

    public static final DeferredBlock<WellheadBlock> WELLHEAD = BLOCKS.register("wellhead", () -> new WellheadBlock(BlockBehaviour.Properties.of()
        .mapColor(MapColor.COLOR_ORANGE).strength(3.0f, 6.0f).sound(SoundType.COPPER).requiresCorrectToolForDrops().noOcclusion()));

    public static final DeferredBlock<net.createhotsprings.well.WellHandleBlock> WELL_HANDLE = BLOCKS.register("well_handle",
        () -> new net.createhotsprings.well.WellHandleBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.0f, 6.0f)
            .sound(SoundType.METAL).noOcclusion()));

    public static final DeferredBlock<BathSpoutBlock> BATH_SPOUT = BLOCKS.register("bath_spout", () -> new BathSpoutBlock(BlockBehaviour.Properties.of()
        .mapColor(MapColor.STONE).strength(2.0f, 6.0f).sound(SoundType.STONE).requiresCorrectToolForDrops()));
    /** Placed only by the world generator, at natural pools; drops nothing. */
    public static final DeferredBlock<SpringVentBlock> SPRING_VENT = BLOCKS.register("spring_vent", () -> new SpringVentBlock(BlockBehaviour.Properties.of()
        .mapColor(MapColor.TERRACOTTA_WHITE).strength(3.0f, 6.0f).sound(SoundType.CALCITE).requiresCorrectToolForDrops()));
    /** The vent in the floor of a pool whose spring is thrown up; drops nothing. */
    public static final DeferredBlock<UpwardVentBlock> UPWARD_SPRING_VENT = BLOCKS.register("upward_spring_vent",
        () -> new UpwardVentBlock(BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_WHITE).strength(3.0f, 6.0f).sound(SoundType.CALCITE)
            .requiresCorrectToolForDrops()));
    /** Another place where the spring of a lake wells up; drops nothing. */
    public static final DeferredBlock<SmallVentBlock> SMALL_SPRING_VENT = BLOCKS.register("small_spring_vent",
        () -> new SmallVentBlock(BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_WHITE).strength(3.0f, 6.0f).sound(SoundType.CALCITE)
            .requiresCorrectToolForDrops()));
    /** A cold mineral spring in a mountainside (docs/springs.md). Placed only by the world generator; drops nothing. */
    public static final DeferredBlock<net.createhotsprings.flow.NozzleBlock> COLD_SPRING = BLOCKS.register("cold_spring",
        () -> new net.createhotsprings.flow.NozzleBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(3.0f, 6.0f).sound(SoundType.STONE)
            .requiresCorrectToolForDrops().noOcclusion(), FlumeWood.SPRUCE, net.createhotsprings.flow.NozzleBlock.Kind.SPRING));
    /** River gravel that hot water rises through. It comes up where hot ground by a river is dug away; dug itself, it is only gravel. */
    public static final DeferredBlock<net.createhotsprings.river.HotSpringGravelBlock> HOT_SPRING_GRAVEL = BLOCKS.register("hot_spring_gravel",
        () -> new net.createhotsprings.river.HotSpringGravelBlock(BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_WHITE)
            .strength(0.8f).sound(SoundType.GRAVEL)));
    public static final DeferredBlock<VentilationFanBlock> VENTILATION_FAN = BLOCKS.register("ventilation_fan",
        () -> new VentilationFanBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2).sound(SoundType.METAL)));

    /** The stove of a sauna: burns fuel, heats the room around it and makes steam from water thrown on its stones. */
    public static final DeferredBlock<net.createhotsprings.sauna.SaunaStoveBlock> SAUNA_STOVE = BLOCKS.register("sauna_stove",
        () -> new net.createhotsprings.sauna.SaunaStoveBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.0f, 6.0f)
            .sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion().lightLevel(state -> state.getValue(net.createhotsprings.sauna.SaunaStoveBlock.LIT) ? 13 : 0)));
    /** The slatted bench of a sauna, to sit on in the heat. */
    public static final DeferredBlock<net.createhotsprings.sauna.SaunaBenchBlock> SAUNA_BENCH = BLOCKS.register("sauna_bench",
        () -> new net.createhotsprings.sauna.SaunaBenchBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.0f)
            .sound(SoundType.WOOD).noOcclusion()));
    /** The wall thermometer of a sauna, which shows the heat of the room in front of it. */
    public static final DeferredBlock<net.createhotsprings.sauna.SaunaThermometerBlock> SAUNA_THERMOMETER = BLOCKS.register("sauna_thermometer",
        () -> new net.createhotsprings.sauna.SaunaThermometerBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(0.6f)
            .sound(SoundType.WOOD).noOcclusion()));

    /** The reclining chair for resting outdoors after a cold bath. */
    public static final DeferredBlock<net.createhotsprings.sauna.RestChairBlock> REST_CHAIR = BLOCKS.register("rest_chair",
        () -> new net.createhotsprings.sauna.RestChairBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.0f)
            .sound(SoundType.WOOD).noOcclusion()));

    public static final DeferredBlock<VibraBlock> VIBRA = BLOCKS.register("vibra", () -> new VibraBlock(BlockBehaviour.Properties.of()
        .mapColor(MapColor.METAL).strength(2.5f, 6).sound(SoundType.METAL).requiresCorrectToolForDrops()));

    /** The two nozzles of a jet bath, an electrode plate of an electric bath, the stand of the yumomi boards and the heated slab of a stone bath. */
    public static final DeferredBlock<net.createhotsprings.spa.JetNozzleBlock> JET_NOZZLE = BLOCKS.register("jet_nozzle",
        () -> new net.createhotsprings.spa.JetNozzleBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.5f, 6)
            .sound(SoundType.STONE).requiresCorrectToolForDrops()));
    public static final DeferredBlock<net.createhotsprings.spa.ElectrodeBlock> BATH_ELECTRODE = BLOCKS.register("bath_electrode",
        () -> new net.createhotsprings.spa.ElectrodeBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.5f, 6)
            .sound(SoundType.STONE).requiresCorrectToolForDrops()));
    public static final DeferredBlock<net.createhotsprings.spa.YumomiRackBlock> YUMOMI_RACK = BLOCKS.register("yumomi_rack",
        () -> new net.createhotsprings.spa.YumomiRackBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.0f)
            .sound(SoundType.WOOD).noOcclusion().ignitedByLava()));
    public static final DeferredBlock<net.createhotsprings.spa.StoneBathBlock> STONE_BATH = BLOCKS.register("stone_bath",
        () -> new net.createhotsprings.spa.StoneBathBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.0f, 6)
            .sound(SoundType.STONE).requiresCorrectToolForDrops().noOcclusion().pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK)));

    /** The seats of a sitting bath, of polished granite and of hinoki, by registry name. */
    public static final Map<String, DeferredBlock<net.createhotsprings.flow.NozzleBlock>> SITTING_BATHS = new java.util.LinkedHashMap<>();
    static {
        SITTING_BATHS.put("sitting_bath", BLOCKS.register("sitting_bath", () -> new net.createhotsprings.flow.NozzleBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.0f, 6.0f).sound(SoundType.STONE).requiresCorrectToolForDrops().noOcclusion(),
            FlumeWood.SPRUCE, net.createhotsprings.flow.NozzleBlock.Kind.SEAT)));
        SITTING_BATHS.put("hinoki_sitting_bath", BLOCKS.register("hinoki_sitting_bath", () -> new net.createhotsprings.flow.NozzleBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.5f, 3.0f).sound(SoundType.WOOD).noOcclusion(),
            FlumeWood.SPRUCE, net.createhotsprings.flow.NozzleBlock.Kind.SEAT)));
    }

    public static final DeferredBlock<BathDrainBlock> BATH_DRAIN = BLOCKS.register("bath_drain", () -> new BathDrainBlock(BlockBehaviour.Properties.of()
        .mapColor(MapColor.STONE).strength(2.0f, 6.0f).sound(SoundType.STONE).requiresCorrectToolForDrops()));

    /** The shower spouts of a waterfall bath, one of every flume wood (spruce is {@code shower_spout}): a straight pipe, open at its front. */
    public static final Map<FlumeWood, DeferredBlock<net.createhotsprings.flow.NozzleBlock>> SHOWER_SPOUTS = new EnumMap<>(FlumeWood.class);
    static {
        for (var wood : FlumeWood.values()) {
            SHOWER_SPOUTS.put(wood, BLOCKS.register(wood.blockName("shower_spout"), () -> new net.createhotsprings.flow.NozzleBlock(
                BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.0f).sound(SoundType.WOOD).noOcclusion().ignitedByLava(), wood)));
        }
    }
    public static final DeferredBlock<net.createhotsprings.flow.NozzleBlock> SHOWER_SPOUT = SHOWER_SPOUTS.get(FlumeWood.SPRUCE);

    /** The bath outlet (吐水口): a stone block that pours water into a bath, fed by a Create pipe. */
    public static final java.util.List<String> OUTLET_STONES = java.util.List.of("andesite", "granite", "diorite");
    /** The outlets for an edge of a bath (湯口A) by stone, the outlets for a corner (湯口B) by stone, and both by registry name. */
    public static final Map<String, DeferredBlock<net.createhotsprings.flow.NozzleBlock>> BATH_OUTLETS = new java.util.LinkedHashMap<>();
    public static final Map<String, DeferredBlock<net.createhotsprings.flow.NozzleBlock>> CORNER_OUTLETS = new java.util.LinkedHashMap<>();
    public static final Map<String, DeferredBlock<net.createhotsprings.flow.NozzleBlock>> OUTLET_BLOCKS = new java.util.LinkedHashMap<>();
    static {
        for (var corner : new boolean[] {false, true}) {
            for (var stone : OUTLET_STONES) {
                var kind = corner ? net.createhotsprings.flow.NozzleBlock.Kind.CORNER : net.createhotsprings.flow.NozzleBlock.Kind.OUTLET;
                var name = outletName(stone, corner);
                var block = BLOCKS.register(name, () -> new net.createhotsprings.flow.NozzleBlock(
                    BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.0f, 6.0f).sound(SoundType.STONE).requiresCorrectToolForDrops().noOcclusion(),
                    FlumeWood.SPRUCE, kind));
                (corner ? CORNER_OUTLETS : BATH_OUTLETS).put(stone, block);
                OUTLET_BLOCKS.put(name, block);
            }
        }
    }
    /** The rock outlet (岩の湯口) of an open-air bath. It takes a flume as well as a pipe, so it works without Create too. */
    public static final DeferredBlock<net.createhotsprings.flow.NozzleBlock> ROCK_OUTLET = BLOCKS.register("rock_bath_outlet",
        () -> new net.createhotsprings.flow.NozzleBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.0f, 6.0f).sound(SoundType.STONE)
            .requiresCorrectToolForDrops().noOcclusion(), FlumeWood.SPRUCE, net.createhotsprings.flow.NozzleBlock.Kind.ROCK));
    public static final DeferredBlock<net.createhotsprings.flow.NozzleBlock> HINOKI_MASU = BLOCKS.register("hinoki_masu",
        () -> new net.createhotsprings.flow.NozzleBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.0f).sound(SoundType.WOOD)
            .noOcclusion().ignitedByLava(), FlumeWood.SPRUCE, net.createhotsprings.flow.NozzleBlock.Kind.MASU));
    public static final DeferredBlock<net.createhotsprings.flow.NozzleBlock> LOG_SPOUT = BLOCKS.register("log_spout",
        () -> new net.createhotsprings.flow.NozzleBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.0f).sound(SoundType.WOOD)
            .noOcclusion().ignitedByLava(), FlumeWood.SPRUCE, net.createhotsprings.flow.NozzleBlock.Kind.LOG));
    static {
        OUTLET_BLOCKS.put("rock_bath_outlet", ROCK_OUTLET);
        OUTLET_BLOCKS.put("hinoki_masu", HINOKI_MASU);
        OUTLET_BLOCKS.put("log_spout", LOG_SPOUT);
    }
    public static final DeferredBlock<net.createhotsprings.flow.NozzleBlock> BATH_OUTLET = BATH_OUTLETS.get("andesite");

    /** {@code bath_outlet} for polished andesite, {@code granite_bath_outlet} and {@code diorite_bath_outlet} for the others. */
    public static String outletName(String stone) {
        return outletName(stone, false);
    }

    /** The same for the corner outlets: {@code corner_bath_outlet}, {@code granite_corner_bath_outlet} and {@code diorite_corner_bath_outlet}. */
    public static String outletName(String stone, boolean corner) {
        String base = corner ? "corner_bath_outlet" : "bath_outlet";
        return stone.equals("andesite") ? base : stone + "_" + base;
    }

    public static final DeferredBlock<BathCoverBlock> BATH_COVER = BLOCKS.register("bath_cover", () -> new BathCoverBlock(BlockBehaviour.Properties.of()
        .mapColor(MapColor.WOOD).strength(1.0f).sound(SoundType.WOOD).ignitedByLava()));
    public static final DeferredBlock<BathFilterBlock> BATH_FILTER = BLOCKS.register("bath_filter", () -> new BathFilterBlock(BlockBehaviour.Properties.of()
        .mapColor(MapColor.COLOR_ORANGE).strength(3.0f, 6.0f).sound(SoundType.COPPER).requiresCorrectToolForDrops()));
    public static final DeferredBlock<NoticeBoardBlock> NOTICE_BOARD = BLOCKS.register("notice_board", () -> new NoticeBoardBlock(BlockBehaviour.Properties.of()
        .mapColor(MapColor.WOOD).strength(1.0f).sound(SoundType.WOOD).noCollission().ignitedByLava()));

    public static final DeferredBlock<net.createhotsprings.flow.FlumeSupportBlock> FLUME_SUPPORT = BLOCKS.register("flume_support",
        () -> new net.createhotsprings.flow.FlumeSupportBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD)
            .strength(2).sound(SoundType.WOOD).noOcclusion()));
    /** Flumes of every wood, by wood. The spruce ones are the original {@code flume}, {@code sloped_flume} and {@code half_sloped_flume}. */
    public static final Map<FlumeWood, DeferredBlock<ChannelBlock>> FLUMES = new EnumMap<>(FlumeWood.class);
    public static final Map<FlumeWood, DeferredBlock<ChannelBlock.Slope>> SLOPED_FLUMES = new EnumMap<>(FlumeWood.class);
    public static final Map<FlumeWood, DeferredBlock<ChannelBlock.HalfSlope>> HALF_SLOPED_FLUMES = new EnumMap<>(FlumeWood.class);

    static {
        for (var wood : FlumeWood.values()) {
            FLUMES.put(wood, BLOCKS.register(wood.blockName("flume"), () ->
                new ChannelBlock(flumeProperties(), wood)));
            SLOPED_FLUMES.put(wood, BLOCKS.register(wood.blockName("sloped_flume"), () ->
                new ChannelBlock.Slope(flumeProperties(), wood)));
            HALF_SLOPED_FLUMES.put(wood, BLOCKS.register(wood.blockName("half_sloped_flume"), () ->
                new ChannelBlock.HalfSlope(flumeProperties(), wood)));
        }
    }

    public static final DeferredBlock<ChannelBlock> FLUME = FLUMES.get(FlumeWood.SPRUCE);
    public static final DeferredBlock<ChannelBlock.Slope> SLOPED_FLUME = SLOPED_FLUMES.get(FlumeWood.SPRUCE);
    public static final DeferredBlock<ChannelBlock.HalfSlope> HALF_SLOPED_FLUME = HALF_SLOPED_FLUMES.get(FlumeWood.SPRUCE);
    public static final DeferredBlock<ChannelBlock.Gate> SLUICE_GATE = BLOCKS.register("sluice_gate", () ->
        new ChannelBlock.Gate(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2).sound(SoundType.WOOD).noOcclusion()));
    public static final DeferredBlock<net.createhotsprings.bath.PoolInletBlock> POOL_INLET = BLOCKS.register("pool_inlet", () ->
        new net.createhotsprings.bath.PoolInletBlock(BlockBehaviour.Properties.of().noCollission().noOcclusion().noLootTable().replaceable()));

    public static final DeferredBlock<SpringColumnBlock> SPRING_COLUMN = BLOCKS.register("spring_column", () ->
        new SpringColumnBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WATER).noCollission().noOcclusion()
            .liquid().noLootTable().replaceable().strength(100.0f)));

    /** The running water of a hot river. World generation lays it; it has no item. */
    public static final DeferredBlock<net.createhotsprings.river.HotStreamBlock> HOT_STREAM = BLOCKS.register("hot_stream", () ->
        new net.createhotsprings.river.HotStreamBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WATER).noCollission().noOcclusion()
            .liquid().noLootTable().replaceable().randomTicks().pushReaction(net.minecraft.world.level.material.PushReaction.DESTROY)
            .strength(100.0f)));

    private static BlockBehaviour.Properties flumeProperties() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.5f).sound(SoundType.WOOD).noOcclusion();
    }

    public static final DeferredBlock<net.createhotsprings.bath.HerbBagBlock> HERB_BAG = BLOCKS.register("herb_bag",
        () -> new net.createhotsprings.bath.HerbBagBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GREEN)
            .strength(.3f).noCollission().noOcclusion().sound(SoundType.WOOL)));

    /** The crust round a spring, for each kind of yunohana; it grows clusters of its kind while hot water is near. */
    public static final Map<CloudyMineral, DeferredBlock<YunohanaBlock>> YUNOHANA_BLOCKS = new EnumMap<>(CloudyMineral.class);
    /** The clusters of crystals on a face of such a block, in four stages of growth. */
    public static final Map<CloudyMineral, DeferredBlock<YunohanaClusterBlock>> YUNOHANA_CLUSTERS = new EnumMap<>(CloudyMineral.class);
    static {
        for (var mineral : CloudyMineral.values()) {
            var color = switch (mineral) {
                case SULFUR -> MapColor.COLOR_YELLOW;
                case IRON -> MapColor.TERRACOTTA_ORANGE;
                case LIME -> MapColor.SAND;
                case ALUM -> MapColor.TERRACOTTA_LIGHT_GREEN;
                case SILICA -> MapColor.COLOR_LIGHT_BLUE;
            };
            YUNOHANA_BLOCKS.put(mineral, BLOCKS.register(mineral.prefix() + "yunohana_block", () -> new YunohanaBlock(mineral,
                BlockBehaviour.Properties.of().mapColor(color).strength(1.5f).sound(SoundType.CALCITE).requiresCorrectToolForDrops().randomTicks())));
            YUNOHANA_CLUSTERS.put(mineral, BLOCKS.register(mineral.prefix() + "yunohana_cluster", () -> new YunohanaClusterBlock(
                BlockBehaviour.Properties.of().mapColor(color).strength(1.0f).sound(SoundType.DRIPSTONE_BLOCK).noOcclusion()
                    .requiresCorrectToolForDrops().pushReaction(net.minecraft.world.level.material.PushReaction.DESTROY))));
        }
    }
    public static final DeferredBlock<YunohanaBlock> YUNOHANA_BLOCK = YUNOHANA_BLOCKS.get(CloudyMineral.SULFUR);
    public static final DeferredBlock<YunohanaClusterBlock> YUNOHANA_CLUSTER = YUNOHANA_CLUSTERS.get(CloudyMineral.SULFUR);

    /** Sulfur crystals of caves and steam vents, in four sizes. They glow a little, as amethyst does. */
    public static final DeferredBlock<net.createhotsprings.block.SulfurCrystalBlock> SULFUR_CRYSTAL = BLOCKS.register("sulfur_crystal",
        () -> new net.createhotsprings.block.SulfurCrystalBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_YELLOW)
            .strength(1.0f).sound(SoundType.AMETHYST_CLUSTER).noOcclusion().requiresCorrectToolForDrops()
            .lightLevel(state -> 7 + 2 * state.getValue(net.createhotsprings.block.SulfurCrystalBlock.AGE))
            .pushReaction(net.minecraft.world.level.material.PushReaction.DESTROY)));
    /** Cave ceiling rock that hot spring water seeps through. */
    public static final DeferredBlock<net.createhotsprings.worldgen.DrippingSinterBlock> DRIPPING_SINTER = BLOCKS.register("dripping_sinter",
        () -> new net.createhotsprings.worldgen.DrippingSinterBlock(BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_WHITE)
            .strength(1.5f, 3).sound(SoundType.DRIPSTONE_BLOCK).requiresCorrectToolForDrops()));
    public static final DeferredBlock<net.createhotsprings.worldgen.SteamVentBlock> STEAM_VENT = BLOCKS.register("steam_vent",
        () -> new net.createhotsprings.worldgen.SteamVentBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE)
            .strength(3, 6).sound(SoundType.BASALT).requiresCorrectToolForDrops()));

    /** The steaming basket that cooks over a hot spring. */
    public static final DeferredBlock<net.createhotsprings.food.FoodSteamerBlock> FOOD_STEAMER = BLOCKS.register("food_steamer",
        () -> new net.createhotsprings.food.FoodSteamerBlock(BlockBehaviour.Properties.of().mapColor(MapColor.SAND)
            .strength(.8f).sound(SoundType.BAMBOO_WOOD).noOcclusion()));

    /** The folded towel set down on top of a block, and the wet one set out to dry. */
    public static final DeferredBlock<net.createhotsprings.block.TowelBlock> TOWEL = BLOCKS.register("towel",
        () -> new net.createhotsprings.block.TowelBlock(towel(MapColor.SNOW)));
    public static final DeferredBlock<net.createhotsprings.block.WetTowelBlock> WET_TOWEL = BLOCKS.register("wet_towel",
        () -> new net.createhotsprings.block.WetTowelBlock(towel(MapColor.COLOR_LIGHT_BLUE)));

    /** A ladle and a bath pail set down on top of a block. */
    public static final DeferredBlock<net.createhotsprings.sauna.LadleBlock> SAUNA_LADLE = BLOCKS.register("sauna_ladle",
        () -> new net.createhotsprings.sauna.LadleBlock(tool()));
    public static final DeferredBlock<net.createhotsprings.block.YuokeBlock> YUOKE = BLOCKS.register("yuoke",
        () -> new net.createhotsprings.block.YuokeBlock(tool()));

    private static BlockBehaviour.Properties tool() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.SAND).instabreak().sound(SoundType.WOOD).noOcclusion().noCollission()
            .pushReaction(net.minecraft.world.level.material.PushReaction.DESTROY);
    }

    private static BlockBehaviour.Properties towel(MapColor color) {
        return BlockBehaviour.Properties.of().mapColor(color).instabreak().sound(SoundType.WOOL).noOcclusion().noCollission()
            .pushReaction(net.minecraft.world.level.material.PushReaction.DESTROY);
    }

    private HSBlocks() { }

    public static void register(IEventBus bus) {
        Timber.register(BLOCKS, bus);
        // The stone heads of the artesian wells of worlds saved before 0.6.182.
        BLOCKS.addAlias(CreateHotSprings.id("artesian_well"), ResourceLocation.withDefaultNamespace("mossy_cobblestone"));
        // The collection baskets of the yumori, gone since 0.6.204: they stand on as changing baskets and keep what is in them.
        BLOCKS.addAlias(CreateHotSprings.id("yumori_basket"), CreateHotSprings.id("dressing_basket"));
        BLOCKS.register(bus);
    }
}
