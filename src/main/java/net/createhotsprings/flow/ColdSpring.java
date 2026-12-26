package net.createhotsprings.flow;

import java.util.Optional;

import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.registry.HSFluids;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.registry.HSSounds;
import net.createhotsprings.spring.SpringData;
import net.createhotsprings.spring.SpringGenerator;
import net.createhotsprings.spring.WaterTemperature;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * The water of a cold mineral spring that runs out of a mountainside (docs/springs.md): a {@link NozzleBlock} of the kind SPRING, which pours
 * like a bath outlet without anything feeding it. A glass bottle held to the cleft or into the falling water comes back as mineral water;
 * a bucket is filled by {@link net.createhotsprings.item.HotSpringBucketItem}.
 */
public final class ColdSpring {
    private ColdSpring() { }

    /** The analysis of the spring behind the cleft at {@code pos}, the same however often it is asked. */
    public static SpringData source(ServerLevel level, BlockPos pos) {
        return SpringGenerator.mountainColdSpring(level.getSeed(), level.dimension(), new ChunkPos(pos));
    }

    static FluidStack water(SpringData spring, int amount) {
        var water = new FluidStack(HSFluids.HOT_SPRING_WATER.source().get(), amount);
        water.set(HSComponents.SPRING.get(), spring);
        return WaterTemperature.with(water, spring.sourceKelvin());
    }

    /** Swaps one of the bottles in {@code hand} for mineral water of the spring at {@code pos}. */
    static void fillBottle(Level level, BlockPos pos, Player player, InteractionHand hand) {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        var water = new ItemStack(HSItems.MINERAL_WATER.get());
        water.set(HSComponents.SPRING.get(), source(server, pos));
        player.setItemInHand(hand, ItemUtils.createFilledResult(player.getItemInHand(hand), player, water));
        level.playSound(null, pos, HSSounds.SAMPLE_BOTTLE.get(), SoundSource.PLAYERS, 1, 1);
    }

    /** The falling water is no block, so a bottle held into it is an item used in the air or on what lies behind. */
    public static void onUseItem(PlayerInteractEvent.RightClickItem event) {
        if (!event.getItemStack().is(Items.GLASS_BOTTLE)) {
            return;
        }
        var player = event.getEntity();
        var level = event.getLevel();
        var start = player.getEyePosition();
        var end = start.add(player.calculateViewVector(player.getXRot(), player.getYRot()).scale(player.blockInteractionRange()));
        var hit = level.clip(new ClipContext(start, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, player));
        var spring = pointed(level, start, hit.getLocation());
        if (spring.isEmpty() || !level.mayInteract(player, spring.get())) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
        fillBottle(level, spring.get(), player, event.getHand());
    }

    /** The cold spring whose falling water lies between two points, the nearer first. */
    public static Optional<BlockPos> pointed(Level level, Vec3 start, Vec3 end) {
        BlockPos found = null;
        double nearest = Double.MAX_VALUE;
        for (int x = Mth.floor(Math.min(start.x, end.x)) - 1 >> 4; x <= Mth.floor(Math.max(start.x, end.x)) + 1 >> 4; x++) {
            for (int z = Mth.floor(Math.min(start.z, end.z)) - 1 >> 4; z <= Mth.floor(Math.max(start.z, end.z)) + 1 >> 4; z++) {
                var chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) {
                    continue;
                }
                for (var entity : chunk.getBlockEntities().values()) {
                    if (!(entity instanceof NozzleEntity nozzle) || nozzle.kind() != NozzleBlock.Kind.SPRING || nozzle.flow() <= 0) {
                        continue;
                    }
                    var fall = fall(nozzle);
                    var at = fall.contains(start) ? Optional.of(start) : fall.clip(start, end);
                    if (at.isPresent() && at.get().distanceToSqr(start) < nearest) {
                        nearest = at.get().distanceToSqr(start);
                        found = nozzle.getBlockPos();
                    }
                }
            }
        }
        return Optional.ofNullable(found);
    }

    /** The room the arc takes from the lip to where it lands. */
    private static AABB fall(NozzleEntity nozzle) {
        var pos = nozzle.getBlockPos();
        var front = nozzle.facing();
        double lip = pos.getY() + nozzle.kind().waterY();
        double reach = NozzleEntity.reach(nozzle.flow(), lip - nozzle.bottom());
        double half = nozzle.kind().streamHalf() + .06;
        var middle = pos.getBottomCenter();
        var from = middle.add(front.getStepX() * .5, 0, front.getStepZ() * .5);
        var to = middle.add(front.getStepX() * (.5 + reach + half), 0, front.getStepZ() * (.5 + reach + half));
        return new AABB(from.x, nozzle.bottom(), from.z, to.x, lip + .05, to.z)
            .inflate(Math.abs(front.getStepZ()) * half, 0, Math.abs(front.getStepX()) * half);
    }
}
