package net.createhotsprings.registry;

import java.util.ArrayList;
import java.util.function.Supplier;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.flow.ChannelBlock;
import net.createhotsprings.flow.ChannelEntity;
import net.createhotsprings.flow.FlumeWood;
import net.createhotsprings.bath.BathDrainBlockEntity;
import net.createhotsprings.bath.BathFilterBlockEntity;
import net.createhotsprings.bath.NoticeBoardBlockEntity;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.well.WellheadBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class HSBlockEntities {
    private static final DeferredRegister<BlockEntityType<?>> TYPES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, CreateHotSprings.MOD_ID);
    public static final Supplier<BlockEntityType<net.createhotsprings.town.BasketEntity>> BASKET = TYPES.register("dressing_basket",
        () -> BlockEntityType.Builder.of(net.createhotsprings.town.BasketEntity::new, HSBlocks.FURNISHINGS.get(net.createhotsprings.town.BathFurniture.Kind.DRESSING_BASKET).get(),
            HSBlocks.FURNISHINGS.get(net.createhotsprings.town.BathFurniture.Kind.YUMORI_BASKET).get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final Supplier<BlockEntityType<net.createhotsprings.decor.LockerEntity>> LOCKER = TYPES.register("locker",
        () -> BlockEntityType.Builder.of(net.createhotsprings.decor.LockerEntity::new, HSDecor.get("clothes_locker"), HSDecor.get("shoe_locker")).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final Supplier<BlockEntityType<WellheadBlockEntity>> WELLHEAD = TYPES.register("wellhead",
        () -> BlockEntityType.Builder.<WellheadBlockEntity>of((pos, state) -> CreateHotSprings.hasCreate()
            ? Goggles.makeWellhead(pos, state) : new WellheadBlockEntity(pos, state), HSBlocks.WELLHEAD.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final Supplier<BlockEntityType<net.createhotsprings.sauna.SaunaStoveBlockEntity>> SAUNA_STOVE = TYPES.register("sauna_stove",
        () -> BlockEntityType.Builder.of(net.createhotsprings.sauna.SaunaStoveBlockEntity::new, HSBlocks.SAUNA_STOVE.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final Supplier<BlockEntityType<net.createhotsprings.well.WellHandleBlockEntity>> WELL_HANDLE = TYPES.register("well_handle",
        () -> BlockEntityType.Builder.of(net.createhotsprings.well.WellHandleBlockEntity::new, HSBlocks.WELL_HANDLE.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final Supplier<BlockEntityType<BathSpoutBlockEntity>> BATH_SPOUT = TYPES.register("bath_spout",
        () -> BlockEntityType.Builder.<BathSpoutBlockEntity>of((pos, state) -> CreateHotSprings.hasCreate()
            ? Goggles.makeBathSpout(pos, state) : new BathSpoutBlockEntity(pos, state), HSBlocks.BATH_SPOUT.get(), HSBlocks.SPRING_VENT.get(),
                HSBlocks.UPWARD_SPRING_VENT.get(), HSBlocks.POOL_INLET.get(), HSBlocks.HOT_SPRING_GRAVEL.get()).build(null));
    @SuppressWarnings("DataFlowIssue")
    public static final Supplier<BlockEntityType<BathDrainBlockEntity>> BATH_DRAIN = TYPES.register("bath_drain",
        () -> BlockEntityType.Builder.<BathDrainBlockEntity>of((pos, state) -> CreateHotSprings.hasCreate()
            ? Goggles.makeBathDrain(pos, state) : new BathDrainBlockEntity(pos, state), HSBlocks.BATH_DRAIN.get()).build(null));

    public static final Supplier<BlockEntityType<net.createhotsprings.flow.NozzleEntity>> NOZZLE = TYPES.register("shower_spout",
        () -> BlockEntityType.Builder.of(net.createhotsprings.flow.NozzleEntity::new, java.util.stream.Stream.of(HSBlocks.SHOWER_SPOUTS, HSBlocks.OUTLET_BLOCKS, HSBlocks.SITTING_BATHS,
            java.util.Map.of("cold_spring", HSBlocks.COLD_SPRING)).flatMap(blocks -> blocks.values().stream()).map(java.util.function.Supplier::get).toArray(net.minecraft.world.level.block.Block[]::new)).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final Supplier<BlockEntityType<BathFilterBlockEntity>> BATH_FILTER = TYPES.register("bath_filter",
        () -> BlockEntityType.Builder.<BathFilterBlockEntity>of((pos, state) -> CreateHotSprings.hasCreate()
            ? Goggles.makeBathFilter(pos, state) : new BathFilterBlockEntity(pos, state), HSBlocks.BATH_FILTER.get()).build(null));
    @SuppressWarnings("DataFlowIssue")
    public static final Supplier<BlockEntityType<NoticeBoardBlockEntity>> NOTICE_BOARD = TYPES.register("notice_board",
        () -> BlockEntityType.Builder.<NoticeBoardBlockEntity>of((pos, state) -> CreateHotSprings.hasCreate()
            ? Goggles.makeNoticeBoard(pos, state) : new NoticeBoardBlockEntity(pos, state), HSBlocks.NOTICE_BOARD.get()).build(null));
    @SuppressWarnings("DataFlowIssue")
    public static final Supplier<BlockEntityType<ChannelEntity>> CHANNEL = TYPES.register("channel",
        () -> BlockEntityType.Builder.<ChannelEntity>of((pos, state) -> CreateHotSprings.hasCreate()
            ? Goggles.channel(pos, state) : new ChannelEntity(pos, state),
            channelBlocks()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final Supplier<BlockEntityType<net.createhotsprings.food.FoodSteamerBlockEntity>> FOOD_STEAMER = TYPES.register("food_steamer",
        () -> BlockEntityType.Builder.of(net.createhotsprings.food.FoodSteamerBlockEntity::new, HSBlocks.FOOD_STEAMER.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final Supplier<BlockEntityType<net.createhotsprings.spa.StoneBathEntity>> STONE_BATH = TYPES.register("stone_bath",
        () -> BlockEntityType.Builder.of(net.createhotsprings.spa.StoneBathEntity::new, HSBlocks.STONE_BATH.get()).build(null));

    /** Every flume of every wood, then the sluice gate. */
    private static Block[] channelBlocks() {
        var blocks = new ArrayList<Block>();
        for (var wood : FlumeWood.values()) {
            blocks.add(HSBlocks.FLUMES.get(wood).get());
            blocks.add(HSBlocks.SLOPED_FLUMES.get(wood).get());
            blocks.add(HSBlocks.HALF_SLOPED_FLUMES.get(wood).get());
        }
        blocks.add(HSBlocks.SLUICE_GATE.get());
        return blocks.toArray(Block[]::new);
    }

    private HSBlockEntities() { }

    public static void register(IEventBus bus) {
        TYPES.register(bus);
    }
}
