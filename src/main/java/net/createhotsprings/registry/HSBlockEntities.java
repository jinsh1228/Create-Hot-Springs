package net.createhotsprings.registry;

import java.util.function.Supplier;

import net.createhotsprings.CreateHotSprings;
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

    private HSBlockEntities() { }

    public static void register(IEventBus bus) {
        TYPES.register(bus);
    }
}
