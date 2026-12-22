package net.createhotsprings.block;

import net.createhotsprings.StateShapes;
import net.createhotsprings.flow.ChannelEffects;
import net.createhotsprings.registry.HSMobEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A local spray only. It neither draws nor places fluid in the world. */
public final class ShowerBlock extends Block {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    private static final int REACH = 4;
    private static final VoxelShape HEAD = box(3, 9, 3, 13, 15, 13);

    public ShowerBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(OPEN, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, OPEN);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var face = context.getClickedFace();
        return defaultBlockState().setValue(FACING, face.getAxis().isHorizontal() ? face : context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    private final StateShapes shapes = new StateShapes(this::outline);

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapes.of(state);
    }

    private VoxelShape outline(BlockState state) {
        return Shapes.or(HEAD, switch (state.getValue(FACING)) {
            case SOUTH -> box(5, 0, 0, 11, 15, 6);
            case WEST -> box(10, 0, 5, 16, 15, 11);
            case EAST -> box(0, 0, 5, 6, 15, 11);
            default -> box(5, 0, 10, 11, 15, 16);
        });
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide) {
            level.setBlock(pos, state.cycle(OPEN), UPDATE_ALL);
            if (!state.getValue(OPEN)) level.scheduleTick(pos, this, 1);
            level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, .55f, state.getValue(OPEN) ? .65f : .95f);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        if (!level.isClientSide && state.getValue(OPEN)) {
            level.scheduleTick(pos, this, 1);
        }
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!state.getValue(OPEN)) {
            return;
        }
        level.scheduleTick(pos, this, 4);
        int depth = 0;
        while (depth < REACH && level.getBlockState(pos.below(depth + 1)).isAir()) {
            depth++;
        }
        var area = new AABB(pos.getX() + .2, pos.getY() - depth, pos.getZ() + .2,
                pos.getX() + .8, pos.getY() + .55, pos.getZ() + .8);
        for (var bather : level.getEntitiesOfClass(LivingEntity.class, area, e -> e.hasEffect(HSMobEffects.MUDDY))) {
            bather.removeEffect(HSMobEffects.MUDDY);
        }
        level.blockEvent(pos, this, 1, depth);
    }

    @Override
    protected boolean triggerEvent(BlockState state, Level level, BlockPos pos, int event, int depth) {
        if (event != 1 || !state.getValue(OPEN)) {
            return false;
        }
        if (level.isClientSide) {
            var head = Vec3.atBottomCenterOf(pos).add(0, .55, 0);
            ChannelEffects.audio.emit(level, head, ChannelEffects.WaterSound.SHOWER, 5, depth + .55f);
            var random = level.random;
            for (int i = 0; i < 20; i++) {
                double angle = i * 2.4;
                double radius = .05 + random.nextDouble() * .18;
                double offset = random.nextDouble() * Math.min(1.25, depth + .5);
                double x = Math.cos(angle) * radius;
                double z = Math.sin(angle) * radius;
                level.addParticle(ChannelEffects.SHOWER_DROP.get(), head.x + x, head.y - offset, head.z + z,
                        x * .07, depth + .55 - offset, z * .07);
            }
            if (depth < REACH) {
                for (int i = 0; i < 5; i++) {
                    level.addParticle(ChannelEffects.SPRAY.get(), head.x + random.nextDouble() * .5 - .25,
                            pos.getY() - depth + .04, head.z + random.nextDouble() * .5 - .25,
                            random.nextGaussian() * .06, .07 + random.nextDouble() * .06, random.nextGaussian() * .06);
                }
            }
        }
        return true;
    }
}
