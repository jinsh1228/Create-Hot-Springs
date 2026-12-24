package net.createhotsprings.spa;

import com.mojang.serialization.MapCodec;
import net.createhotsprings.registry.HSSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.BlockHitResult;

/**
 * An electrode plate of an electric bath (電気風呂), set into the wall of a bath. Two of them that face each other across one to four cells of water
 * pass a weak alternating current between them. A click on either sets both; the current comes on three seconds later, as in the real ones.
 */
public class ElectrodeBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<ElectrodeBlock> CODEC = simpleCodec(ElectrodeBlock::new);
    /** 0 is off, 4 the full ten volts. */
    public static final IntegerProperty STRENGTH = IntegerProperty.create("strength", 0, 4);
    /** Whether the current flows: false for {@link #START_TICKS} after the strength was set. */
    public static final BooleanProperty LIVE = BlockStateProperties.POWERED;
    /** Volts by strength. The law allows a source of ten volts at most. */
    private static final int[] VOLTS = {0, 3, 5, 7, 10};
    /** The current comes on three seconds after it is set. */
    public static final int START_TICKS = 60;
    /** Cells of water between two plates, at most. */
    public static final int MAX_GAP = 4;

    public ElectrodeBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(STRENGTH, 0).setValue(LIVE, false));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, STRENGTH, LIVE);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    public static int volts(int strength) {
        return VOLTS[strength];
    }

    /** The plate that faces this one across the water, or null. */
    public static BlockPos partner(BlockGetter level, BlockPos pos, BlockState state) {
        var facing = state.getValue(FACING);
        for (int step = 1; step <= MAX_GAP + 1; step++) {
            var next = pos.relative(facing, step);
            var other = level.getBlockState(next);
            if (other.getBlock() instanceof ElectrodeBlock) {
                return step > 1 && other.getValue(FACING) == facing.getOpposite() ? next : null;
            }
            if (!other.getCollisionShape(level, next).isEmpty()) {
                return null;
            }
        }
        return null;
    }

    /** Sets a plate and its partner; the current stops at once and comes on again {@link #START_TICKS} later. */
    public static void set(Level level, BlockPos pos, int strength) {
        var state = level.getBlockState(pos);
        var partner = partner(level, pos, state);
        for (var plate : partner == null ? new BlockPos[] {pos} : new BlockPos[] {pos, partner}) {
            var next = level.getBlockState(plate).setValue(STRENGTH, strength).setValue(LIVE, false);
            level.setBlock(plate, next, UPDATE_ALL);
            if (level instanceof ServerLevel server && server.getBlockTicks().hasScheduledTick(plate, next.getBlock())) {
                server.getBlockTicks().clearArea(new BoundingBox(plate));
            }
            if (strength > 0) {
                level.scheduleTick(plate, next.getBlock(), START_TICKS);
            }
        }
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(STRENGTH) > 0 && !state.getValue(LIVE)) {
            level.setBlock(pos, state.setValue(LIVE, true), UPDATE_ALL);
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide) {
            int strength = player.isShiftKeyDown() ? 0 : (state.getValue(STRENGTH) + 1) % VOLTS.length;
            set(level, pos, strength);
            level.playSound(null, pos, HSSounds.POWER_DIAL.get(), SoundSource.BLOCKS, .45f, .9f + strength * .05f);
            boolean paired = partner(level, pos, state) != null;
            player.displayClientMessage(!paired ? Component.translatable("japanese_hot_springs.electric.no_partner", MAX_GAP).withStyle(ChatFormatting.GOLD)
                : strength == 0 ? Component.translatable("japanese_hot_springs.electric.off")
                : Component.translatable("japanese_hot_springs.electric.set", Component.translatable("japanese_hot_springs.electric.strength." + strength),
                    VOLTS[strength]).withStyle(strength == 4 ? ChatFormatting.RED : ChatFormatting.WHITE), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, java.util.List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("japanese_hot_springs.electric.tooltip").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("japanese_hot_springs.electric.warning").withStyle(ChatFormatting.GOLD));
    }
}
