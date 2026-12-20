package net.createhotsprings.registry;

import java.util.function.Supplier;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathDrainBlockEntity;
import net.createhotsprings.bath.BathFilterBlockEntity;
import net.createhotsprings.bath.NoticeBoardBlockEntity;
import net.createhotsprings.yubatake.YubatakeBlockEntity;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.well.WellheadBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class HSBlockEntities {
    private static final DeferredRegister<BlockEntityType<?>> TYPES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, CreateHotSprings.MOD_ID);

    @SuppressWarnings("DataFlowIssue")
    public static final Supplier<BlockEntityType<WellheadBlockEntity>> WELLHEAD = TYPES.register("wellhead",
        () -> BlockEntityType.Builder.of(WellheadBlockEntity::new, HSBlocks.WELLHEAD.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final Supplier<BlockEntityType<BathSpoutBlockEntity>> BATH_SPOUT = TYPES.register("bath_spout",
        () -> BlockEntityType.Builder.of(BathSpoutBlockEntity::new, HSBlocks.BATH_SPOUT.get(), HSBlocks.SPRING_VENT.get()).build(null));
    @SuppressWarnings("DataFlowIssue")
    public static final Supplier<BlockEntityType<BathDrainBlockEntity>> BATH_DRAIN = TYPES.register("bath_drain",
        () -> BlockEntityType.Builder.of(BathDrainBlockEntity::new, HSBlocks.BATH_DRAIN.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final Supplier<BlockEntityType<BathFilterBlockEntity>> BATH_FILTER = TYPES.register("bath_filter",
        () -> BlockEntityType.Builder.of(BathFilterBlockEntity::new, HSBlocks.BATH_FILTER.get()).build(null));
    @SuppressWarnings("DataFlowIssue")
    public static final Supplier<BlockEntityType<NoticeBoardBlockEntity>> NOTICE_BOARD = TYPES.register("notice_board",
        () -> BlockEntityType.Builder.of(NoticeBoardBlockEntity::new, HSBlocks.NOTICE_BOARD.get()).build(null));
    @SuppressWarnings("DataFlowIssue")
    public static final Supplier<BlockEntityType<YubatakeBlockEntity>> YUBATAKE = TYPES.register("yubatake",
        () -> BlockEntityType.Builder.of(YubatakeBlockEntity::new, HSBlocks.YUBATAKE.get()).build(null));

    private HSBlockEntities() { }

    public static void register(IEventBus bus) {
        TYPES.register(bus);
    }
}
