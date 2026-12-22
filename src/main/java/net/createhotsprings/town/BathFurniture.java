package net.createhotsprings.town;

import net.createhotsprings.StateShapes;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

public class BathFurniture extends HorizontalDirectionalBlock {
    public enum Kind {
        NOREN, MEN_NOREN, WOMEN_NOREN, BAMBOO_BLIND, BAMBOO_FENCE, STONE_LANTERN, DUCKBOARD, BATH_STOOL,
        WOODEN_TUB, DRESSING_BASKET, FUJI_MURAL, BATH_CLOCK, BATH_COUNTER, SHISHI_ODOSHI, YUMORI_BASKET, SHOP_COUNTER;

        boolean curtain() {
            return this == NOREN || this == MEN_NOREN || this == WOMEN_NOREN;
        }
    }

    private static final String SEAT = "create_hot_springs.stool";
    private final Kind kind;

    public static BathFurniture create(Kind kind) {
        boolean stone = kind == Kind.STONE_LANTERN;
        var props = Properties.of().strength(stone ? 1.5f : .8f).noOcclusion()
            .sound(stone ? SoundType.STONE : kind.curtain() ? SoundType.WOOL : SoundType.WOOD);
        if (stone) {
            props.lightLevel(state -> 14);
        }
        if (kind.curtain()) {
            props.noCollission();
        }
        return kind == Kind.DRESSING_BASKET || kind == Kind.YUMORI_BASKET ? new BasketBlock(props, kind) : new BathFurniture(props, kind);
    }

    BathFurniture(Properties properties, Kind kind) {
        super(properties);
        this.kind = kind;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(BlockStateProperties.OPEN, false));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return simpleCodec(props -> new BathFurniture(props, kind));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, BlockStateProperties.OPEN);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return rotate(state, mirror.getRotation(state.getValue(FACING)));
    }

    private final StateShapes shapes = new StateShapes(this::outline);

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapes.of(state);
    }

    private VoxelShape outline(BlockState state) {
        return switch (kind) {
            case DUCKBOARD -> box(0, 0, 0, 16, 2, 16);
            case BATH_STOOL -> box(3, 0, 3, 13, 8, 13);
            case WOODEN_TUB -> box(3, 0, 3, 13, 7, 13);
            case DRESSING_BASKET, YUMORI_BASKET -> box(1, 0, 1, 15, 8, 15);
            case STONE_LANTERN -> box(2, 0, 2, 14, 16, 14);
            case BATH_COUNTER, SHOP_COUNTER -> box(0, 0, 0, 16, 15, 16);
            case SHISHI_ODOSHI -> box(1, 0, 1, 15, 11, 15);
            default -> {
                int inset = kind == Kind.BATH_CLOCK ? 3 : 0;
                int top = kind == Kind.BATH_CLOCK ? 16 : 16 - inset;
                int bottom = 0;
                int depth = kind == Kind.BAMBOO_FENCE ? 4 : 2;
                yield switch (state.getValue(FACING)) {
                    case EAST -> box(0, bottom, inset, depth, top, 16-inset);
                    case WEST -> box(16-depth, bottom, inset, 16, top, 16-inset);
                    case SOUTH -> box(inset, bottom, 0, 16-inset, top, depth);
                    default -> box(inset, bottom, 16-depth, 16-inset, top, 16);
                };
            }
        };
    }

    @Override
    protected void entityInside(BlockState state, Level world, BlockPos pos, Entity entity) {
        if (!world.isClientSide && kind.curtain() && !state.getValue(BlockStateProperties.OPEN)) {
            world.setBlock(pos, state.setValue(BlockStateProperties.OPEN, true), UPDATE_CLIENTS);
            world.scheduleTick(pos, this, 12);
        }
    }

    @Override
    protected void onPlace(BlockState state, Level world, BlockPos pos, BlockState old, boolean moving) {
        if (!world.isClientSide && kind == Kind.SHISHI_ODOSHI && !old.is(this)) {
            world.scheduleTick(pos, this, 60);
        }
    }

    @Override
    protected void tick(BlockState state, ServerLevel world, BlockPos pos, RandomSource random) {
        if (kind.curtain()) {
            world.setBlock(pos, state.setValue(BlockStateProperties.OPEN, false), UPDATE_CLIENTS);
        } else if (kind == Kind.SHISHI_ODOSHI) {
            boolean tipping = state.getValue(BlockStateProperties.OPEN);
            boolean wet = world.getFluidState(pos.above()).is(net.minecraft.tags.FluidTags.WATER);
            for (var direction : Direction.Plane.HORIZONTAL) {
                var adjacent = pos.relative(direction);
                if (world.hasChunkAt(adjacent) && world.getFluidState(adjacent).is(net.minecraft.tags.FluidTags.WATER)) {
                    wet = true;
                }
            }
            if (tipping || wet) {
                world.setBlock(pos, state.cycle(BlockStateProperties.OPEN), UPDATE_CLIENTS);
                if (tipping) {
                    world.playSound(null, pos, net.minecraft.sounds.SoundEvents.BAMBOO_WOOD_HIT,
                        net.minecraft.sounds.SoundSource.BLOCKS, .85f, .65f);
                }
            }
            world.scheduleTick(pos, this, !tipping && wet ? 8 : 75 + random.nextInt(45));
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (kind == Kind.BATH_CLOCK) {
            long minutes = Math.floorMod(level.getDayTime() + 6000, 24000) * 60 / 1000;
            player.displayClientMessage(Component.literal(String.format(java.util.Locale.ROOT, "%02d:%02d", minutes/60, minutes%60)), true);
        } else if (kind == Kind.BATH_STOOL) {
            if (!level.isClientSide && !player.isPassenger() && level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()
                    && level.getEntitiesOfClass(Interaction.class, new AABB(pos), e -> e.getTags().contains(SEAT)).isEmpty()) {
                var seat = new Interaction(EntityType.INTERACTION, level);
                // Interaction defaults to a full block, which would seat the player above the stool.
                var dimensions = seat.saveWithoutId(new net.minecraft.nbt.CompoundTag());
                dimensions.putFloat("width", 0.1f);
                dimensions.putFloat("height", 0.02f);
                seat.load(dimensions);
                seat.setPos(pos.getX()+.5, pos.getY()+.48, pos.getZ()+.5);
                seat.addTag(SEAT);
                if (level.addFreshEntity(seat) && !player.startRiding(seat, true)) {
                    seat.discard();
                }
            }
        } else {
            return InteractionResult.PASS;
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    public static void seatTick(EntityTickEvent.Post event) {
        if (event.getEntity() instanceof Interaction seat && !seat.level().isClientSide && seat.getTags().contains(SEAT)) {
            var block = seat.level().getBlockState(seat.blockPosition()).getBlock();
            if (!seat.isVehicle() || !(block instanceof BathFurniture furniture) || furniture.kind != Kind.BATH_STOOL) {
                seat.discard();
            }
        }
    }
}
