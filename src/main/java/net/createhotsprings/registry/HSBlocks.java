package net.createhotsprings.registry;

import java.util.EnumMap;
import java.util.Map;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.flow.ChannelBlock;
import net.createhotsprings.flow.FlumeWood;
import net.createhotsprings.bath.BathCoverBlock;
import net.createhotsprings.bath.BathDrainBlock;
import net.createhotsprings.bath.BathFilterBlock;
import net.createhotsprings.bath.NoticeBoardBlock;
import net.createhotsprings.yubatake.YubatakeBlock;
import net.createhotsprings.bath.BathSpoutBlock;
import net.createhotsprings.bath.SpringVentBlock;
import net.createhotsprings.bath.SpringColumnBlock;
import net.createhotsprings.well.WellheadBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class HSBlocks {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(CreateHotSprings.MOD_ID);

    public static final DeferredBlock<WellheadBlock> WELLHEAD = BLOCKS.register("wellhead", () -> new WellheadBlock(BlockBehaviour.Properties.of()
        .mapColor(MapColor.COLOR_ORANGE).strength(3.0f, 6.0f).sound(SoundType.COPPER).requiresCorrectToolForDrops().noOcclusion()));

    public static final DeferredBlock<BathSpoutBlock> BATH_SPOUT = BLOCKS.register("bath_spout", () -> new BathSpoutBlock(BlockBehaviour.Properties.of()
        .mapColor(MapColor.STONE).strength(2.0f, 6.0f).sound(SoundType.STONE).requiresCorrectToolForDrops()));
    /** Placed only by the world generator, at natural pools; drops nothing. */
    public static final DeferredBlock<SpringVentBlock> SPRING_VENT = BLOCKS.register("spring_vent", () -> new SpringVentBlock(BlockBehaviour.Properties.of()
        .mapColor(MapColor.TERRACOTTA_WHITE).strength(3.0f, 6.0f).sound(SoundType.CALCITE).requiresCorrectToolForDrops()));
    public static final DeferredBlock<BathDrainBlock> BATH_DRAIN = BLOCKS.register("bath_drain", () -> new BathDrainBlock(BlockBehaviour.Properties.of()
        .mapColor(MapColor.STONE).strength(2.0f, 6.0f).sound(SoundType.STONE).requiresCorrectToolForDrops()));

    public static final DeferredBlock<BathCoverBlock> BATH_COVER = BLOCKS.register("bath_cover", () -> new BathCoverBlock(BlockBehaviour.Properties.of()
        .mapColor(MapColor.WOOD).strength(1.0f).sound(SoundType.WOOD).ignitedByLava()));
    public static final DeferredBlock<BathFilterBlock> BATH_FILTER = BLOCKS.register("bath_filter", () -> new BathFilterBlock(BlockBehaviour.Properties.of()
        .mapColor(MapColor.COLOR_ORANGE).strength(3.0f, 6.0f).sound(SoundType.COPPER).requiresCorrectToolForDrops()));
    public static final DeferredBlock<NoticeBoardBlock> NOTICE_BOARD = BLOCKS.register("notice_board", () -> new NoticeBoardBlock(BlockBehaviour.Properties.of()
        .mapColor(MapColor.WOOD).strength(1.0f).sound(SoundType.WOOD).noCollission().ignitedByLava()));
    public static final DeferredBlock<YubatakeBlock> YUBATAKE = BLOCKS.register("yubatake", () -> new YubatakeBlock(BlockBehaviour.Properties.of()
        .mapColor(MapColor.WOOD).strength(2.0f).sound(SoundType.WOOD).noOcclusion().ignitedByLava()));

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
    public static final DeferredBlock<ChannelBlock.Heater> SPRING_HEATER = BLOCKS.register("spring_heater", () ->
        new ChannelBlock.Heater(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_ORANGE).strength(3).sound(SoundType.COPPER)
            .noOcclusion().lightLevel(state -> state.getValue(ChannelBlock.LIT) ? 10 : 0)));
    public static final DeferredBlock<net.createhotsprings.bath.PoolInletBlock> POOL_INLET = BLOCKS.register("pool_inlet", () ->
        new net.createhotsprings.bath.PoolInletBlock(BlockBehaviour.Properties.of().noCollission().noOcclusion().noLootTable().replaceable()));

    public static final DeferredBlock<SpringColumnBlock> SPRING_COLUMN = BLOCKS.register("spring_column", () ->
        new SpringColumnBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WATER).noCollission().noOcclusion()
            .liquid().noLootTable().replaceable().strength(100.0f)));

    private static BlockBehaviour.Properties flumeProperties() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.5f).sound(SoundType.WOOD).noOcclusion();
    }

    public static final DeferredBlock<net.createhotsprings.bath.HerbBagBlock> HERB_BAG = BLOCKS.register("herb_bag",
        () -> new net.createhotsprings.bath.HerbBagBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GREEN)
            .strength(.3f).noCollission().noOcclusion().sound(SoundType.WOOL)));

    private HSBlocks() { }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
    }
}
