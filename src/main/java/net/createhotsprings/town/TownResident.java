package net.createhotsprings.town;

import java.util.Map;
import java.util.WeakHashMap;
import net.createhotsprings.bath.BathHygiene;
import net.createhotsprings.flow.Landing;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/** Only residents assigned to an inn by the town generator follow the bathing schedule. */
public final class TownResident {
    private static final String KEY = "japanese_hot_springs:lodging";
    private static final Map<Villager, Long> TEST_CLOCK = new WeakHashMap<>();

    private TownResident() {}

    public static void assign(Villager villager, BlockPos bed, BlockPos bath) {
        var plan = new CompoundTag();
        plan.putLong("Bed", bed.asLong());
        plan.putLong("Bath", bath.asLong());
        plan.putString("Dimension", villager.level().dimension().location().toString());
        villager.getPersistentData().put(KEY, plan);
    }

    public static void setDayTimeForTest(Villager villager, long time) {
        TEST_CLOCK.put(villager, time);
    }

    private static boolean safe(ServerLevel world, BlockPos pos) {
        var bath = Landing.existing(world, pos);
        if (bath == null || bath.water().isEmpty() || bath.water().mainSpring().isEmpty()) {
            return false;
        }
        var water = bath.water();
        return water.kelvin() >= 307.15 && water.kelvin() < 317.15
            && water.quality() != BathHygiene.Quality.ROTTEN
            && bath.shape().surface(water.amount()) >= pos.getY() + .5;
    }

    public static void tick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Villager v) || !(v.level() instanceof ServerLevel world)
                || (!v.isSleeping() && (v.tickCount + v.getId()) % 10 != 0) || v.isNoAi() || !v.isAlive()
                || !v.getPersistentData().contains(KEY)) {
            return;
        }
        var plan = v.getPersistentData().getCompound(KEY);
        var brain = v.getBrain();
        if (!world.dimension().location().toString().equals(plan.getString("Dimension"))
                || v.isTrading() || v.isPassenger() || brain.isActive(Activity.PANIC)
                || brain.isActive(Activity.RAID) || brain.isActive(Activity.HIDE)) {
            return;
        }
        var bed = BlockPos.of(plan.getLong("Bed"));
        if (!world.hasChunkAt(bed) || !v.blockPosition().closerThan(bed, 80)) {
            return;
        }
        var state = world.getBlockState(bed);
        if (!(state.getBlock() instanceof BedBlock) || state.getValue(BedBlock.PART) != BedPart.HEAD) {
            return;
        }
        var home = GlobalPos.of(world.dimension(), bed);
        if (!brain.getMemory(MemoryModuleType.HOME).filter(home::equals).isPresent()) {
            brain.setMemory(MemoryModuleType.HOME, home);
        }
        long time = Math.floorMod(TEST_CLOCK.getOrDefault(v, world.getDayTime()), 24000L);
        boolean night = time >= 12000 && time < 23500;
        if (v.isSleeping()) {
            if (!night || !v.getSleepingPos().filter(bed::equals).isPresent()) {
                v.stopSleeping();
            } else {
                // Navigation and social tasks can still move a sleeping mob. Keep the
                // vanilla sleeping position until it wakes or the bed is removed.
                stop(v);
                v.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
                v.setPos(bed.getX() + .5, bed.getY() + .6875, bed.getZ() + .5);
            }
            return;
        }
        long start = 2500 + Math.floorMod(bed.hashCode(), 4) * 1100L;
        long offset = Math.floorMod(v.getUUID().hashCode(), 600);
        boolean outing = time >= 200 + offset && time < start - 600
            || time >= start + 3900 + offset && time < 11000 + offset;
        if (TownStroll.tick(world, v, bed, plan, outing)) {
            return;
        }
        if (night) {
            if (!state.getValue(BedBlock.OCCUPIED)) {
                if (v.distanceToSqr(bed.getCenter()) <= 2.56) {
                    stop(v);
                    v.startSleeping(bed);
                } else {
                    walk(v, bed);
                }
            }
            return;
        }
        var bath = BlockPos.of(plan.getLong("Bath"));
        if (time >= start && time < start + 3900 && world.hasChunkAt(bath) && safe(world, bath)) {
            if (v.blockPosition().equals(bath)) {
                stop(v);
            } else {
                walk(v, bath);
            }
            plan.putBoolean("Visiting", true);
        } else if (plan.getBoolean("Visiting") || v.distanceToSqr(bed.getCenter()) > 32 * 32) {
            if (v.distanceToSqr(bed.getCenter()) < 9) {
                plan.remove("Visiting");
            } else {
                walk(v, bed);
            }
        }
    }

    static void walk(Villager v, BlockPos target) {
        var brain = v.getBrain();
        var current = brain.getMemory(MemoryModuleType.WALK_TARGET);
        if (current.isEmpty() || !current.get().getTarget().currentBlockPosition().equals(target)) {
            brain.setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(target, .55f, 0));
        }
    }

    static void stop(Villager v) {
        v.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
        v.getNavigation().stop();
    }
}
