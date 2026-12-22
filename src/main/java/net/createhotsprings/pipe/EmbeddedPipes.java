package net.createhotsprings.pipe;

import java.util.function.Supplier;

import net.createhotsprings.CreateHotSprings;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The filled-in pipes. They are made of Create's own classes, so this class may be touched only where Create is installed. */
public final class EmbeddedPipes {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(CreateHotSprings.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(CreateHotSprings.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> TYPES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, CreateHotSprings.MOD_ID);

    public static final DeferredBlock<EmbeddedPipeBlock> BLOCK = BLOCKS.register("embedded_pipe", () -> new EmbeddedPipeBlock(
        BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(1.5f, 6).sound(SoundType.WOOD).pushReaction(PushReaction.BLOCK)
            .isValidSpawn((state, level, pos, type) -> false)
            .isRedstoneConductor((state, level, pos) -> state.getValue(EmbeddedPipeBlock.FILL) == EmbeddedPipeBlock.Fill.SOLID)
            .isViewBlocking((state, level, pos) -> state.getValue(EmbeddedPipeBlock.FILL) == EmbeddedPipeBlock.Fill.SOLID)));
    public static final DeferredItem<Item> FRAME = ITEMS.registerItem("pipe_frame", PipeFrameItem::new);
    @SuppressWarnings("DataFlowIssue")
    public static final Supplier<BlockEntityType<EmbeddedPipeBlockEntity>> ENTITY = TYPES.register("embedded_pipe",
        () -> BlockEntityType.Builder.of(EmbeddedPipeBlockEntity::new, BLOCK.get()).build(null));

    private EmbeddedPipes() { }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        TYPES.register(bus);
    }
}
