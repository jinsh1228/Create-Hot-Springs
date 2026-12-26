package net.createhotsprings.river;

import com.mojang.serialization.MapCodec;

import net.createhotsprings.bath.BathSpoutBlock;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.flow.ChannelEffects;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.registry.HSSounds;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Gravel in the bed of a river or a hole beside one, with hot spring water rising through it (川湯). The pool above it is ordinary water:
 * {@link RiverPool} finds how far it is shut off from the river, and the block entity it shares with the bath spouts mixes the two waters.
 */
public class HotSpringGravelBlock extends BathSpoutBlock {
    public static final MapCodec<HotSpringGravelBlock> CODEC = simpleCodec(HotSpringGravelBlock::new);

    public HotSpringGravelBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    /** A river pool is as deep as the river, so it is never set as a foot bath. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        return InteractionResult.PASS;
    }

    /** Samples, analyses and yunohana go to the block that keeps the pool's water. */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
        BlockHitResult hit) {
        var lead = level.getBlockEntity(pos) instanceof BathSpoutBlockEntity seep ? seep.lead().getBlockPos() : pos;
        return super.useItemOn(stack, level.getBlockState(lead), level, lead, player, hand, hit);
    }

    /**
     * A river pool is ordinary water, so a bottle held to it would draw plain water and the block that keeps the pool lies out of sight below.
     * A bottle, an analysis sheet or a yunohana used on the water itself goes to that block; over hot gravel that is open to the river, a
     * bottle takes what wells up there.
     */
    public static void onUseItem(PlayerInteractEvent.RightClickItem event) {
        var stack = event.getItemStack();
        boolean bottle = stack.is(Items.GLASS_BOTTLE);
        if (!bottle && !stack.is(HSItems.ANALYSIS_SHEET.get()) && !(stack.getItem() instanceof net.createhotsprings.item.CloudyMineralItem)) {
            return;
        }
        var player = event.getEntity();
        var level = event.getLevel();
        var start = player.getEyePosition();
        var end = start.add(player.getViewVector(1).scale(player.blockInteractionRange()));
        var hit = level.clip(new ClipContext(start, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, player));
        var pos = hit.getBlockPos();
        if (hit.getType() != HitResult.Type.BLOCK || !level.getFluidState(pos).is(FluidTags.WATER) || !level.mayInteract(player, pos)) {
            return;
        }
        var pool = RiverPool.at(level, pos);
        BlockPos gravel = null;
        if (pool.isEmpty()) {
            for (var below = pos.below(); bottle && gravel == null && below.getY() >= pos.getY() - RiverPool.MAX_DEPTH; below = below.below()) {
                if (level.getBlockState(below).is(HSBlocks.HOT_SPRING_GRAVEL.get())) {
                    gravel = below;
                }
            }
            if (gravel == null) {
                return;
            }
        }
        event.setCanceled(true);
        if (pool.isPresent()) {
            var lead = pool.get().getBlockPos();
            var used = level.getBlockState(lead).useItemOn(stack, level, player, event.getHand(), new BlockHitResult(hit.getLocation(), Direction.UP,
                lead, false));
            event.setCancellationResult(used.result());
            return;
        }
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
        if (level instanceof ServerLevel server) {
            var sample = new ItemStack(HSItems.HOT_SPRING_SAMPLE.get());
            sample.set(HSComponents.SPRING.get(), RiverSprings.spring(server, gravel));
            player.setItemInHand(event.getHand(), ItemUtils.createFilledResult(stack, player, sample));
            level.playSound(null, pos, HSSounds.SAMPLE_BOTTLE.get(), SoundSource.PLAYERS, 1, 1);
        }
    }

    /** Bubbles rise from it, and steam where they break the surface: how a hot river bed is found. */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        super.animateTick(state, level, pos, random);
        var surface = pos.mutable();
        int depth = 0;
        while (depth < RiverPool.MAX_DEPTH && level.getFluidState(surface.move(0, 1, 0)).is(Fluids.WATER)) {
            depth++;
        }
        double steamShare = ChannelEffects.steamShare.applyAsDouble(level);
        if (depth == 0) {
            if (steamShare >= 1 || steamShare > 0 && random.nextDouble() < steamShare) {
                level.addParticle(ChannelEffects.STEAM.get(), pos.getX() + random.nextDouble(), pos.getY() + 1.05, pos.getZ() + random.nextDouble(), 0, 0.03, 0);
            }
            return;
        }
        for (int i = 0; i < 3; i++) {
            level.addParticle(ParticleTypes.BUBBLE_COLUMN_UP, pos.getX() + random.nextDouble(), pos.getY() + 1.05 + random.nextDouble() * 0.3,
                pos.getZ() + random.nextDouble(), 0, 0.04, 0);
        }
        double top = pos.getY() + depth + 0.9;
        level.addParticle(ParticleTypes.BUBBLE_POP, pos.getX() + random.nextDouble(), top, pos.getZ() + random.nextDouble(), 0, 0.02, 0);
        for (int i = 0; i < 2; i++) {
            if (steamShare >= 1 || steamShare > 0 && random.nextDouble() < steamShare) {
                level.addParticle(ChannelEffects.STEAM.get(), pos.getX() + random.nextDouble(), top + 0.05, pos.getZ() + random.nextDouble(),
                    random.nextGaussian() * 0.01, 0.025 + random.nextDouble() * 0.03, random.nextGaussian() * 0.01);
            }
        }
        if (random.nextInt(90) == 0) {
            level.playLocalSound(pos.getX() + 0.5, top, pos.getZ() + 0.5, HSSounds.RIVER_BUBBLES.get(), SoundSource.BLOCKS,
                0.25f + random.nextFloat() * 0.15f, 0.8f + random.nextFloat() * 0.3f, false);
        }
    }
}
