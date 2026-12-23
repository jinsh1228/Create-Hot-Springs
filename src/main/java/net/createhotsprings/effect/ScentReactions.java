package net.createhotsprings.effect;

import java.util.EnumSet;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.registry.HSMobEffects;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.FlyingMob;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/** Short-lived movement reactions to nearby fragrant players. */
@EventBusSubscriber(modid = CreateHotSprings.MOD_ID)
public final class ScentReactions {
    private static final int INTERVAL = 10;
    private static final int FRAGRANCE_RANGE = 10;
    private static final double APPROACH_SPEED = 1.0;

    private ScentReactions() {
    }

    @SubscribeEvent
    public static void onMobTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Mob mob) || !(mob.level() instanceof ServerLevel level)
            || !respondsToFragrance(mob)) {
            return;
        }
        if ((mob.tickCount + mob.getId()) % INTERVAL == 0) {
            react(mob, level.players().size() < 16 ? level.players()
                : level.getEntitiesOfClass(Player.class, mob.getBoundingBox().inflate(FRAGRANCE_RANGE)));
        } else if (usesCustomMovement(mob)) {
            ScentGoal goal = currentGoal(mob);
            if (goal != null && goal.canUse()) {
                goal.steer();
            }
        }
    }

    /** Runs one reaction update. The supplied players must belong to the mob's level. */
    public static void react(Mob mob, Iterable<? extends Player> players) {
        if (!respondsToFragrance(mob)) {
            return;
        }
        ScentGoal goal = currentGoal(mob);
        if (mob.isNoAi() || !mob.isAlive() || mob.isPassenger()
            || mob.getAttributeValue(Attributes.MOVEMENT_SPEED) <= 0) {
            removeGoal(mob, goal);
            return;
        }

        Player fragrance = null;
        double fragranceDistance = Double.POSITIVE_INFINITY;
        boolean friendly = mob.getTarget() == null;
        for (Player player : players) {
            if (!player.isAlive() || player.isSpectator() || player.level() != mob.level()) {
                continue;
            }
            double distance = mob.distanceToSqr(player);
            if (friendly && !player.hasEffect(HSMobEffects.BODY_ODOR) && player.hasEffect(HSMobEffects.FRAGRANCE)
                && distance <= FRAGRANCE_RANGE * FRAGRANCE_RANGE && distance < fragranceDistance) {
                fragrance = player;
                fragranceDistance = distance;
            }
        }

        if (fragrance == null) {
            removeGoal(mob, goal);
            return;
        }

        if (goal == null) {
            goal = new ScentGoal(mob);
            mob.goalSelector.addGoal(-1, goal);
        }
        // Update after vanilla AI, including mobs whose movement is driven by brain activities.
        goal.move(fragrance);
    }

    private static boolean respondsToFragrance(Mob mob) {
        return !(mob instanceof Villager) && mob.getType().getCategory().isFriendly();
    }

    private static boolean usesCustomMovement(Mob mob) {
        // These mobs drive motion independently of the wanted position in MoveControl.
        return mob instanceof Slime || mob instanceof Phantom || mob instanceof EnderDragon;
    }

    private static ScentGoal currentGoal(Mob mob) {
        for (var wrapped : mob.goalSelector.getAvailableGoals()) {
            if (wrapped.getGoal() instanceof ScentGoal goal) {
                return goal;
            }
        }
        return null;
    }

    private static void removeGoal(Mob mob, ScentGoal goal) {
        if (goal != null) {
            goal.stop();
            mob.goalSelector.removeGoal(goal);
        }
    }

    /** Claims movement while a scent is present, and releases only the path it owns. */
    private static final class ScentGoal extends Goal {
        private final Mob mob;
        private Path path;
        private Vec3 flightTarget;
        private Vec3 steeringTarget;

        private ScentGoal(Mob mob) {
            this.mob = mob;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return !mob.isNoAi() && !mob.isPassenger();
        }

        @Override
        public void stop() {
            if (path != null && mob.getNavigation().getPath() == path) {
                mob.getNavigation().stop();
            }
            path = null;
            var control = mob.getMoveControl();
            if (flightTarget != null && control.getWantedX() == flightTarget.x
                && control.getWantedY() == flightTarget.y && control.getWantedZ() == flightTarget.z) {
                control.setWantedPosition(mob.getX(), mob.getY(), mob.getZ(), 0);
            }
            flightTarget = null;
            steeringTarget = null;
        }

        private void move(Player source) {
            if (mob.distanceToSqr(source) <= 4) {
                stop();
                return;
            }

            Vec3 destination = source.position();
            if (usesCustomMovement(mob)) {
                steeringTarget = destination;
                steer();
                return;
            }

            var navigation = mob.getNavigation();
            Path next = navigation.createPath(destination.x, destination.y, destination.z, 0);
            if (useful(next, destination) && navigation.moveTo(next, APPROACH_SPEED)) {
                path = navigation.getPath();
                flightTarget = null;
            } else if (mob instanceof FlyingMob) {
                stop();
                flightTarget = destination;
                mob.getMoveControl().setWantedPosition(destination.x, destination.y, destination.z,
                    APPROACH_SPEED);
            } else {
                stop();
            }
        }

        private void steer() {
            if (steeringTarget == null) {
                return;
            }
            Vec3 direction = steeringTarget.subtract(mob.position());
            if (mob instanceof Slime) {
                direction = new Vec3(direction.x, 0, direction.z).normalize().scale(0.35);
                mob.setDeltaMovement(direction.x, mob.getDeltaMovement().y, direction.z);
                if (mob.onGround()) {
                    mob.getJumpControl().jump();
                }
            } else {
                mob.setDeltaMovement(direction.normalize().scale(0.6));
            }
        }

        private boolean useful(Path candidate, Vec3 source) {
            if (candidate == null || candidate.getEndNode() == null) {
                return false;
            }
            var end = candidate.getEndNode();
            double before = mob.distanceToSqr(source);
            double after = source.distanceToSqr(end.x + 0.5, end.y, end.z + 0.5);
            return after < before;
        }
    }
}
