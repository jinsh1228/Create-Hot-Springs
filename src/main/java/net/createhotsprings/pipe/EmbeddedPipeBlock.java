package net.createhotsprings.pipe;

import java.util.ArrayList;
import java.util.List;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.fluids.FluidTransportBehaviour;
import com.simibubi.create.content.fluids.pipes.EncasedPipeBlock;
import com.simibubi.create.content.fluids.pipes.FluidPipeBlockEntity;
import com.simibubi.create.content.schematics.requirement.ItemRequirement;
import net.createhotsprings.registry.HSDecor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * A length of Create pipe with the space around it filled in (埋め込み配管): a frame put over the pipe, which then takes the look of any full
 * block, like a copycat. It is one of Create's encased pipes, so the water runs on through it. Registered only with Create.
 */
public class EmbeddedPipeBlock extends EncasedPipeBlock {
    /** What stands round the pipe: the bare frame, a block one can see through, or a solid one. */
    public enum Fill implements StringRepresentable {
        FRAME, CLEAR, SOLID;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final EnumProperty<Fill> FILL = EnumProperty.create("fill", Fill.class);

    public EmbeddedPipeBlock(Properties properties) {
        super(properties, () -> net.minecraft.world.level.block.Blocks.AIR);
        registerDefaultState(defaultBlockState().setValue(FILL, Fill.FRAME));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(FILL);
    }

    @Override
    public BlockEntityType<? extends FluidPipeBlockEntity> getBlockEntityType() {
        return EmbeddedPipes.ENTITY.get();
    }

    /** The block set in the frame, or null for a bare frame. */
    @Nullable
    public static BlockState material(BlockGetter level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof EmbeddedPipeBlockEntity pipe ? pipe.material() : null;
    }

    /** The state a block takes in the frame, or null when it cannot fill it: only blocks that fill their whole cube and hold no data can, and the boulder of an open-air bath. */
    @Nullable
    public static BlockState accepted(ItemStack stack, UseOnContext context) {
        if (!(stack.getItem() instanceof BlockItem item) || item.getBlock() instanceof EntityBlock) {
            return null;
        }
        var state = item.getBlock().getStateForPlacement(new BlockPlaceContext(context));
        return fills(state, context.getLevel(), context.getClickedPos()) ? state : null;
    }

    static boolean fills(@Nullable BlockState state, BlockGetter level, BlockPos pos) {
        return state != null && !state.isAir() && !state.hasBlockEntity() && state.getFluidState().isEmpty()
            && (Block.isShapeFullBlock(state.getShape(level, pos)) && Block.isShapeFullBlock(state.getCollisionShape(level, pos))
                || state.is(HSDecor.get("bath_boulder")));
    }

    /** Puts a frame over a pipe without stopping the water in it. */
    static void frame(Level level, BlockPos pos, BlockState pipe) {
        swap(level, pos, pipe);
    }

    private static void swap(Level level, BlockPos pos, BlockState state) {
        FluidTransportBehaviour.cacheFlows(level, pos);
        level.setBlockAndUpdate(pos, state);
        FluidTransportBehaviour.loadFlows(level, pos);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
        BlockHitResult hit) {
        if (state.getValue(FILL) != Fill.FRAME || !(level.getBlockEntity(pos) instanceof EmbeddedPipeBlockEntity pipe)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        var material = accepted(stack, new UseOnContext(player, hand, hit));
        if (material == null) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide) {
            pipe.fill(material, stack.copyWithCount(1));
            stack.consume(1, player);
            level.playSound(null, pos, material.getSoundType(level, pos, player).getPlaceSound(), SoundSource.BLOCKS, 1, .8f);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    /** A wrench takes the block out of the frame, and then the frame off the pipe. */
    @Override
    public InteractionResult onWrenched(BlockState state, UseOnContext context) {
        var level = context.getLevel();
        var pos = context.getClickedPos();
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        level.levelEvent(2001, pos, Block.getId(state));
        ItemStack back;
        if (state.getValue(FILL) != Fill.FRAME && level.getBlockEntity(pos) instanceof EmbeddedPipeBlockEntity pipe) {
            back = pipe.empty();
        } else {
            back = new ItemStack(EmbeddedPipes.FRAME.get());
            super.onWrenched(state, context);
        }
        var player = context.getPlayer();
        if (player == null) {
            Block.popResource(level, pos, back);
        } else if (!player.isCreative()) {
            player.getInventory().placeItemBackInInventory(back);
        }
        return InteractionResult.SUCCESS;
    }

    /** The pipe, the frame and the block in it. */
    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        var drops = new ArrayList<ItemStack>();
        drops.add(AllBlocks.FLUID_PIPE.asStack());
        drops.add(new ItemStack(EmbeddedPipes.FRAME.get()));
        if (params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof EmbeddedPipeBlockEntity pipe && !pipe.item().isEmpty()) {
            drops.add(pipe.item().copy());
        }
        return drops;
    }

    @Override
    public ItemRequirement getRequiredItems(BlockState state, net.minecraft.world.level.block.entity.BlockEntity entity) {
        var needed = new ItemRequirement(ItemRequirement.ItemUseType.CONSUME,
            List.of(AllBlocks.FLUID_PIPE.asStack(), new ItemStack(EmbeddedPipes.FRAME.get())));
        return entity instanceof EmbeddedPipeBlockEntity pipe && !pipe.item().isEmpty()
            ? needed.union(new ItemRequirement(ItemRequirement.ItemUseType.CONSUME, pipe.item())) : needed;
    }

    @Override
    public ItemStack getCloneItemStack(BlockState state, HitResult target, LevelReader level, BlockPos pos, Player player) {
        return level.getBlockEntity(pos) instanceof EmbeddedPipeBlockEntity pipe && !pipe.item().isEmpty()
            ? pipe.item().copy() : new ItemStack(EmbeddedPipes.FRAME.get());
    }

    /** Only a solid block hides what is behind it and stops the light. */
    @Override
    protected VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
        return state.getValue(FILL) == Fill.SOLID ? Shapes.block() : Shapes.empty();
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return state.getValue(FILL) != Fill.SOLID;
    }

    @Override
    protected VoxelShape getVisualShape(BlockState state, BlockGetter level, BlockPos pos, net.minecraft.world.phys.shapes.CollisionContext context) {
        return state.getValue(FILL) == Fill.SOLID ? Shapes.block() : Shapes.empty();
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return state.getValue(FILL) == Fill.SOLID ? .2f : 1;
    }

    @Override
    public SoundType getSoundType(BlockState state, LevelReader level, BlockPos pos, @Nullable Entity entity) {
        var material = material(level, pos);
        return material == null ? super.getSoundType(state, level, pos, entity) : material.getSoundType(level, pos, entity);
    }

    @Override
    public float getFriction(BlockState state, LevelReader level, BlockPos pos, @Nullable Entity entity) {
        var material = material(level, pos);
        return material == null ? super.getFriction(state, level, pos, entity) : material.getFriction(level, pos, entity);
    }

    /** It breaks as fast as the block it looks like, and is never harder than that. */
    @Override
    protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        var material = material(level, pos);
        return material == null || material.getDestroySpeed(level, pos) < 0 ? super.getDestroyProgress(state, player, level, pos)
            : material.getDestroyProgress(player, level, pos);
    }

    @Override
    public float getExplosionResistance(BlockState state, BlockGetter level, BlockPos pos, net.minecraft.world.level.Explosion explosion) {
        var material = material(level, pos);
        return material == null ? super.getExplosionResistance(state, level, pos, explosion) : material.getExplosionResistance(level, pos, explosion);
    }

    @Override
    public boolean hasDynamicLightEmission(BlockState state) {
        return true;
    }

    @Override
    public int getLightEmission(BlockState state, BlockGetter level, BlockPos pos) {
        var lights = level.getAuxLightManager(pos);
        return lights == null ? 0 : lights.getLightAt(pos);
    }

    @Override
    public boolean addLandingEffects(BlockState state, net.minecraft.server.level.ServerLevel level, BlockPos pos, BlockState same, LivingEntity entity, int particles) {
        var material = material(level, pos);
        if (material == null) {
            return false;
        }
        level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, material),
            entity.getX(), entity.getY(), entity.getZ(), particles, 0, 0, 0, .15);
        return true;
    }

    @Override
    public boolean addRunningEffects(BlockState state, Level level, BlockPos pos, Entity entity) {
        var material = material(level, pos);
        if (material == null) {
            return false;
        }
        level.addParticle(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, material),
            entity.getX() + (level.random.nextDouble() - .5) * entity.getBbWidth(), entity.getY() + .1,
            entity.getZ() + (level.random.nextDouble() - .5) * entity.getBbWidth(), entity.getDeltaMovement().x * -4, 1.5, entity.getDeltaMovement().z * -4);
        return true;
    }

    /** Connected textures of other mods see the block in the frame. */
    @Override
    public BlockState getAppearance(BlockState state, BlockAndTintGetter level, BlockPos pos, Direction side, @Nullable BlockState query, @Nullable BlockPos queryPos) {
        var material = level.getModelData(pos).get(EmbeddedPipeBlockEntity.MATERIAL);
        return material == null ? state : material;
    }
}
