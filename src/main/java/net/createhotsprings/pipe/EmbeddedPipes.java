package net.createhotsprings.pipe;

import java.util.function.Supplier;

import com.simibubi.create.content.fluids.pipes.EncasedPipeBlock;
import com.simibubi.create.content.fluids.pipes.FluidPipeBlock;
import com.simibubi.create.content.fluids.pipes.GlassFluidPipeBlock;
import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.registry.HSItems;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jetbrains.annotations.Nullable;

/** The filled-in pipes. They are made of Create's own classes, so this class may be touched only where Create is installed. */
public final class EmbeddedPipes {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(CreateHotSprings.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> TYPES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, CreateHotSprings.MOD_ID);

    public static final DeferredBlock<EmbeddedPipeBlock> BLOCK = BLOCKS.register("embedded_pipe", () -> new EmbeddedPipeBlock(
        BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(1.5f, 6).sound(SoundType.WOOD).pushReaction(PushReaction.BLOCK)
            .isValidSpawn((state, level, pos, type) -> false)
            .isRedstoneConductor((state, level, pos) -> state.getValue(EmbeddedPipeBlock.FILL) == EmbeddedPipeBlock.Fill.SOLID)
            .isViewBlocking((state, level, pos) -> state.getValue(EmbeddedPipeBlock.FILL) == EmbeddedPipeBlock.Fill.SOLID)));
    public static final DeferredItem<PipeFrameItem> FRAME = HSItems.PIPE_FRAME;
    @SuppressWarnings("DataFlowIssue")
    public static final Supplier<BlockEntityType<EmbeddedPipeBlockEntity>> ENTITY = TYPES.register("embedded_pipe",
        () -> BlockEntityType.Builder.of(EmbeddedPipeBlockEntity::new, BLOCK.get()).build(null));

    private EmbeddedPipes() { }

    /** The framed pipe that joins the same sides as a bare one, or null for anything else. */
    @Nullable
    static BlockState framed(BlockState pipe) {
        var frame = EmbeddedPipes.BLOCK.get().defaultBlockState();
        if (pipe.getBlock() instanceof FluidPipeBlock) {
            return EncasedPipeBlock.transferSixWayProperties(pipe, frame);
        }
        if (pipe.getBlock() instanceof GlassFluidPipeBlock) {
            for (var side : Direction.values()) {
                frame = frame.setValue(EncasedPipeBlock.FACING_TO_PROPERTY_MAP.get(side), side.getAxis() == pipe.getValue(GlassFluidPipeBlock.AXIS));
            }
            return frame;
        }
        return null;
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        TYPES.register(bus);
    }
}
