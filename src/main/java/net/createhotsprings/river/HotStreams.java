package net.createhotsprings.river;

import java.util.Optional;

import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.bath.Bathing;
import net.createhotsprings.bath.Chill;
import net.createhotsprings.effect.Hygiene;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.registry.HSSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/** What a hot river does to those who step into it, and taking a sample of it. */
public final class HotStreams {
    private static final int INTERVAL = 10;

    private HotStreams() { }

    /** The stretch of river that the water at a place belongs to, in its bed or where it has run out of it. */
    public static Optional<StreamChunk.Reach> reach(Level level, BlockPos pos) {
        var river = StreamChunk.at(level, pos).flatMap(water -> water.reach(pos));
        return river.isPresent() ? river : SpillChunk.at(level, pos).flatMap(spill -> spill.reach(pos));
    }

    private static Optional<Bathing.Conditions> conditions(Level level, BlockPos pos) {
        var river = StreamChunk.at(level, pos).flatMap(water -> water.conditions(pos));
        return river.isPresent() ? river : SpillChunk.at(level, pos).flatMap(spill -> spill.conditions(pos));
    }

    /** A river is a bath that runs: whoever stands in it soaks in the water of that stretch. */
    public static void onEntityTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof LivingEntity entity) || entity.level().isClientSide
            || (entity.tickCount + entity.getId()) % INTERVAL != 0 || !entity.isAlive() || entity.isSpectator()
            || !entity.getInBlockState().is(HSBlocks.HOT_STREAM.get())) {
            return;
        }
        soak(entity);
    }

    public static void soak(LivingEntity entity) {
        var level = entity.level();
        var pos = entity.blockPosition();
        var conditions = conditions(level, pos);
        if (conditions.isEmpty()) {
            return;
        }
        long now = level.getGameTime();
        if (entity instanceof Player player) {
            double depth = surface(entity) - entity.getY();
            if (depth < BathSpoutBlockEntity.FOOT_DEPTH) {
                return;
            }
            boolean foot = depth < BathSpoutBlockEntity.SOAK_DEPTH;
            Bathing.soak(player, conditions.get(), INTERVAL, now, foot);
            if (!foot) {
                Hygiene.bathe(player, now, INTERVAL, false);
                Chill.dipTowel(player);
            }
        } else if (entity instanceof Animal || entity instanceof AbstractVillager) {
            Bathing.soakAnimal(entity, conditions.get(), INTERVAL, now);
        }
    }

    private static double surface(LivingEntity entity) {
        var level = entity.level();
        var pos = entity.blockPosition();
        while (level.getBlockState(pos.above()).is(HSBlocks.HOT_STREAM.get())) {
            pos = pos.above();
        }
        return pos.getY() + level.getFluidState(pos).getHeight(level, pos);
    }

    /** An empty bottle dipped into the stream takes a sample of the stretch. */
    public static void onUseItem(PlayerInteractEvent.RightClickItem event) {
        var player = event.getEntity();
        var level = event.getLevel();
        if (!event.getItemStack().is(Items.GLASS_BOTTLE)) {
            return;
        }
        var start = player.getEyePosition();
        var end = start.add(player.getViewVector(1).scale(player.blockInteractionRange()));
        var hit = level.clip(new ClipContext(start, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, player));
        if (hit.getType() != HitResult.Type.BLOCK || !level.getBlockState(hit.getBlockPos()).is(HSBlocks.HOT_STREAM.get())) {
            return;
        }
        var pos = hit.getBlockPos();
        var reach = reach(level, pos);
        if (reach.isEmpty() || !level.mayInteract(player, pos)) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
        if (level.isClientSide) {
            return;
        }
        var sample = new ItemStack(HSItems.HOT_SPRING_SAMPLE.get());
        sample.set(HSComponents.SPRING.get(), reach.get().water());
        player.setItemInHand(event.getHand(), ItemUtils.createFilledResult(event.getItemStack(), player, sample));
        level.playSound(null, pos, HSSounds.SAMPLE_BOTTLE.get(), SoundSource.PLAYERS, 1, 1);
    }
}
