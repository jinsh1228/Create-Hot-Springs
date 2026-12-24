package net.createhotsprings.item;

import java.util.List;

import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.bath.Bathing;
import net.createhotsprings.block.YuokeBlock;
import net.createhotsprings.block.YuokeBlock.Water;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.registry.HSFluids;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.registry.HSSounds;
import net.createhotsprings.river.StreamChunk;
import net.createhotsprings.sauna.Sweat;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.phys.HitResult;

/**
 * The bath pail (湯桶). It scoops water from any water, a cauldron, a bath or a stream of the mod, and pours it over its holder (かけ湯), which
 * washes the sweat of a sauna off. Empty it is set down like any block; full, only while sneaking.
 */
public class YuokeItem extends BlockItem {
    private static final String KEY = "japanese_hot_springs.yuoke.";

    public YuokeItem(Block block, Properties properties) {
        super(block, properties);
    }

    public static Water water(ItemStack stack) {
        Boolean hot = stack.get(HSComponents.YUOKE_HOT.get());
        return hot == null ? Water.NONE : hot ? Water.HOT : Water.COLD;
    }

    public static void fill(ItemStack stack, Water water) {
        if (water == Water.NONE) {
            stack.remove(HSComponents.YUOKE_HOT.get());
        } else {
            stack.set(HSComponents.YUOKE_HOT.get(), water == Water.HOT);
        }
    }

    /** A pail holding {@code water}. */
    public static ItemStack holding(Water water) {
        var stack = new ItemStack(HSItems.YUOKE.get());
        fill(stack, water);
        return stack;
    }

    /** Water of {@code kelvin} is 湯 from 34 ℃, as a bath is. */
    public static Water of(double kelvin) {
        return Bathing.Band.of(kelvin) == Bathing.Band.COOL ? Water.COLD : Water.HOT;
    }

    /** {@code player} pours the pail over themself. */
    public static void pour(ServerLevel level, Player player) {
        level.playSound(null, player.blockPosition(), SoundEvents.BUCKET_EMPTY, SoundSource.PLAYERS, .8f, 1.3f);
        level.sendParticles(ParticleTypes.FALLING_WATER, player.getX(), player.getY(.95), player.getZ(), 40, .25, .15, .25, 0);
        level.sendParticles(ParticleTypes.SPLASH, player.getX(), player.getY() + .1, player.getZ(), 40, .3, .05, .3, 0);
        Sweat.rinse(player);
    }

    private static void scooped(Level level, Player player, ItemStack stack, Water water) {
        fill(stack, water);
        level.playSound(null, player.blockPosition(), HSSounds.LADLE_SCOOP.get(), SoundSource.PLAYERS, 1, .85f);
    }

    /** Fills the empty pail in the hand from water of {@code kelvin}, on the server. */
    public static void fillFrom(Level level, Player player, ItemStack stack, double kelvin) {
        if (!level.isClientSide) {
            scooped(level, player, stack, of(kelvin));
        }
    }

    /** The water the player looks at, nearer than any block: a bath or stream of the mod, or a water block. */
    private static Water lookedAt(Level level, Player player) {
        var hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.ANY);
        var start = player.getEyePosition();
        var end = hit.getType() == HitResult.Type.MISS ? start.add(player.getViewVector(1).scale(player.blockInteractionRange())) : hit.getLocation();
        var bath = BathSpoutBlockEntity.pointed(level, start, end);
        if (bath.isPresent()) {
            return level.mayInteract(player, bath.get().getBlockPos()) ? of(bath.get().water().kelvin()) : Water.NONE;
        }
        if (hit.getType() != HitResult.Type.BLOCK || !level.mayInteract(player, hit.getBlockPos())) {
            return Water.NONE;
        }
        BlockPos pos = hit.getBlockPos();
        var fluid = level.getFluidState(pos);
        if (HSFluids.spring(fluid.getType())) {
            return level.getBlockState(pos).is(HSBlocks.HOT_STREAM.get())
                ? StreamChunk.at(level, pos).flatMap(water -> water.reach(pos)).map(reach -> of(reach.kelvin())).orElse(Water.HOT) : Water.HOT;
        }
        return fluid.is(FluidTags.WATER) ? Water.COLD : Water.NONE;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        var level = context.getLevel();
        var player = context.getPlayer();
        var stack = context.getItemInHand();
        var state = level.getBlockState(context.getClickedPos());
        if (player != null && water(stack) == Water.NONE && state.is(Blocks.WATER_CAULDRON)) {
            if (!level.isClientSide) {
                LayeredCauldronBlock.lowerFillLevel(state, level, context.getClickedPos());
                scooped(level, player, stack, Water.COLD);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        // A full pail is poured rather than set down, and an empty one held at water is dipped into it; sneaking sets it down all the same.
        if (player != null && !player.isShiftKeyDown() && (water(stack) != Water.NONE || lookedAt(level, player) != Water.NONE)) {
            return InteractionResult.PASS;
        }
        return super.useOn(context);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (water(stack) != Water.NONE) {
            if (level instanceof ServerLevel server) {
                pour(server, player);
                fill(stack, Water.NONE);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        var found = lookedAt(level, player);
        if (found == Water.NONE) {
            return InteractionResultHolder.pass(stack);
        }
        if (!level.isClientSide) {
            scooped(level, player, stack, found);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(KEY + water(stack).getSerializedName()).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable(KEY + "hint").withStyle(ChatFormatting.DARK_GRAY));
    }
}
