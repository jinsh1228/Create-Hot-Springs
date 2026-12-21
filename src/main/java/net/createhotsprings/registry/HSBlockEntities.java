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
import net.createhotsprings.yubatake.YubatakeBlockEntity;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.well.WellheadBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class HSBlockEntities {
    private static final DeferredRegister<BlockEntityType<?>> TYPES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, CreateHotSprings.MOD_ID);

    @SuppressWarnings("DataFlowIssue")
    public static final Supplier<BlockEntityType<WellheadBlockEntity>> WELLHEAD = TYPES.register("wellhead",
        () -> BlockEntityType.Builder.<WellheadBlockEntity>of((pos, state) -> CreateHotSprings.hasCreate()
            ? Goggles.makeWellhead(pos, state) : new WellheadBlockEntity(pos, state), HSBlocks.WELLHEAD.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final Supplier<BlockEntityType<BathSpoutBlockEntity>> BATH_SPOUT = TYPES.register("bath_spout",
        () -> BlockEntityType.Builder.<BathSpoutBlockEntity>of((pos, state) -> CreateHotSprings.hasCreate()
            ? Goggles.makeBathSpout(pos, state) : new BathSpoutBlockEntity(pos, state), HSBlocks.BATH_SPOUT.get(), HSBlocks.SPRING_VENT.get(), HSBlocks.POOL_INLET.get()).build(null));
    @SuppressWarnings("DataFlowIssue")
    public static final Supplier<BlockEntityType<BathDrainBlockEntity>> BATH_DRAIN = TYPES.register("bath_drain",
        () -> BlockEntityType.Builder.<BathDrainBlockEntity>of((pos, state) -> CreateHotSprings.hasCreate()
            ? Goggles.makeBathDrain(pos, state) : new BathDrainBlockEntity(pos, state), HSBlocks.BATH_DRAIN.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final Supplier<BlockEntityType<BathFilterBlockEntity>> BATH_FILTER = TYPES.register("bath_filter",
        () -> BlockEntityType.Builder.<BathFilterBlockEntity>of((pos, state) -> CreateHotSprings.hasCreate()
            ? Goggles.makeBathFilter(pos, state) : new BathFilterBlockEntity(pos, state), HSBlocks.BATH_FILTER.get()).build(null));
    @SuppressWarnings("DataFlowIssue")
    public static final Supplier<BlockEntityType<NoticeBoardBlockEntity>> NOTICE_BOARD = TYPES.register("notice_board",
        () -> BlockEntityType.Builder.<NoticeBoardBlockEntity>of((pos, state) -> CreateHotSprings.hasCreate()
            ? Goggles.makeNoticeBoard(pos, state) : new NoticeBoardBlockEntity(pos, state), HSBlocks.NOTICE_BOARD.get()).build(null));
    @SuppressWarnings("DataFlowIssue")
    public static final Supplier<BlockEntityType<YubatakeBlockEntity>> YUBATAKE = TYPES.register("yubatake",
        () -> BlockEntityType.Builder.<YubatakeBlockEntity>of((pos, state) -> CreateHotSprings.hasCreate()
            ? Goggles.makeYubatake(pos, state) : new YubatakeBlockEntity(pos, state), HSBlocks.YUBATAKE.get()).build(null));

    public static final Supplier<BlockEntityType<ChannelEntity>> CHANNEL = TYPES.register("channel",
        () -> BlockEntityType.Builder.<ChannelEntity>of((pos, state) -> CreateHotSprings.hasCreate()
            ? Goggles.channel(pos, state) : new ChannelEntity(pos, state),
            channelBlocks()).build(null));

    /** Every flume of every wood, then the sluice gate and the spring heater. */
    private static Block[] channelBlocks() {
        var blocks = new ArrayList<Block>();
        for (var wood : FlumeWood.values()) {
            blocks.add(HSBlocks.FLUMES.get(wood).get());
            blocks.add(HSBlocks.SLOPED_FLUMES.get(wood).get());
            blocks.add(HSBlocks.HALF_SLOPED_FLUMES.get(wood).get());
        }
        blocks.add(HSBlocks.SLUICE_GATE.get());
        blocks.add(HSBlocks.SPRING_HEATER.get());
        return blocks.toArray(Block[]::new);
    }

    private HSBlockEntities() { }

    public static void register(IEventBus bus) {
        TYPES.register(bus);
    }
}
