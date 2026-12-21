package net.createhotsprings.effect;

import java.util.EnumSet;
import java.util.Map;
import java.util.WeakHashMap;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.registry.HSMobEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.FlyingMob;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/** Short-lived movement reactions to nearby scented players. */
@EventBusSubscriber(modid = CreateHotSprings.MOD_ID)
public final class ScentReactions {
    private static final int INTERVAL = 10;
    private static final int MAX_ODOR_RANGE = 14;
    private static final int FRAGRANCE_RANGE = 10;
    private static final double FLEE_SPEED = 1.5;
    private static final double APPROACH_SPEED = 1.0;
    private static final Map<Villager, Long> COMPLAINT_COOLDOWNS = new WeakHashMap<>();

    private ScentReactions() {
    }

    @SubscribeEvent
    public static void onMobTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Mob mob) || !(mob.level() instanceof ServerLevel level)) {
            return;
        }
        if ((mob.tickCount + mob.getId()) % INTERVAL == 0) {
            react(mob, level.players().size() < 16 ? level.players()
                : level.getEntitiesOfClass(Player.class, mob.getBoundingBox().inflate(MAX_ODOR_RANGE)));
        } else if (usesCustomMovement(mob)) {
            ScentGoal goal = currentGoal(mob);
            if (goal != null && goal.canUse()) {
                goal.steer();
            }
        }
    }

    /** Runs one reaction update. The supplied players must belong to the mob's level. */
    public static void react(Mob mob, Iterable<? extends Player> players) {
        ScentGoal goal = currentGoal(mob);
        if (mob.isNoAi() || !mob.isAlive() || mob.isPassenger()
            || !(mob instanceof Shulker) && mob.getAttributeValue(Attributes.MOVEMENT_SPEED) <= 0) {
            removeGoal(mob, goal);
            return;
        }

        Player odor = null;
        Player fragrance = null;
        double odorDistance = Double.POSITIVE_INFINITY;
        double fragranceDistance = Double.POSITIVE_INFINITY;
        boolean friendly = mob.getType().getCategory().isFriendly() && mob.getTarget() == null;
        for (Player player : players) {
            if (!player.isAlive() || player.isSpectator() || player.level() != mob.level()) {
                continue;
            }
            double distance = mob.distanceToSqr(player);
            var effect = player.getEffect(HSMobEffects.BODY_ODOR);
            if (effect != null) {
                int range = 6 + 4 * Math.min(2, Math.max(0, effect.getAmplifier()));
                if (distance <= range * range && distance < odorDistance) {
                    odor = player;
                    odorDistance = distance;
                }
            } else if (friendly && player.hasEffect(HSMobEffects.FRAGRANCE)
                && distance <= FRAGRANCE_RANGE * FRAGRANCE_RANGE && distance < fragranceDistance) {
                fragrance = player;
                fragranceDistance = distance;
            }
        }

        if (odor != null && mob instanceof Shulker shulker) {
            avoidByTeleporting(shulker, odor);
            return;
        }
        if (odor != null && mob instanceof Villager villager) {
            removeGoal(mob, goal);
            long now = mob.level().getGameTime();
            if (now >= COMPLAINT_COOLDOWNS.getOrDefault(villager, Long.MIN_VALUE)) {
                villager.playSound(SoundEvents.VILLAGER_NO, 1.0F, 1.0F);
                COMPLAINT_COOLDOWNS.put(villager, now + 100 + villager.getRandom().nextInt(41));
            }
            return;
        }

        Player source = odor != null ? odor : fragrance;
        if (source == null) {
            removeGoal(mob, goal);
            return;
        }

        if (goal == null) {
            goal = new ScentGoal(mob);
            mob.goalSelector.addGoal(-1, goal);
        }
        // Update after vanilla AI, including mobs whose movement is driven by brain activities.
        goal.move(source, odor != null);
    }

    // A shulker has no walk speed. Keep its attachment face and look for support farther away.
    private static void avoidByTeleporting(Shulker mob, Player source) {
        var level = mob.level();
        var face = mob.getAttachFace();
        var from = mob.blockPosition();
        var random = mob.getRandom();
        for (int attempt = 0; attempt < 16; attempt++) {
            var to = from.offset(random.nextInt(17) - 8, attempt < 8 ? 0 : random.nextInt(9) - 4, random.nextInt(17) - 8);
            if (source.distanceToSqr(Vec3.atBottomCenterOf(to)) <= mob.distanceToSqr(source) + 8 || !level.hasChunkAt(to)) {
                continue;
            }
            var support = to.relative(face);
            var opening = to.relative(face.getOpposite());
            if (!level.getWorldBorder().isWithinBounds(to) || !level.hasChunkAt(support) || !level.hasChunkAt(opening)
                || !level.isEmptyBlock(to) || !level.isEmptyBlock(opening)
                || !level.getBlockState(support).isFaceSturdy(level, support, face.getOpposite())
                || !level.noCollision(mob, new net.minecraft.world.phys.AABB(to).deflate(.001))) {
                continue;
            }
            var event = net.neoforged.neoforge.event.EventHooks.onEnderTeleport(mob, to.getX(), to.getY(), to.getZ());
            if (event.isCanceled() || !to.equals(BlockPos.containing(event.getTargetX(), event.getTargetY(), event.getTargetZ()))) {
                return;
            }
            mob.setTarget(null);
            mob.playSound(SoundEvents.SHULKER_TELEPORT, 1, 1);
            mob.setPos(Vec3.atBottomCenterOf(to));
            return;
        }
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

        private void move(Player source, boolean flee) {
            if (flee && mob.getTarget() != null) {
                mob.setTarget(null);
            }
            if (!flee && mob.distanceToSqr(source) <= 4) {
                stop();
                return;
            }

            Vec3 sourcePos = source.position();
            Vec3 destination = sourcePos;
            if (flee) {
                Vec3 away = mob.position().subtract(sourcePos);
                if (!(mob instanceof FlyingMob) && !(mob instanceof EnderDragon)) {
                    away = new Vec3(away.x, 0, away.z);
                }
                if (away.lengthSqr() < 0.0001) {
                    double angle = mob.getRandom().nextDouble() * Math.PI * 2;
                    away = new Vec3(Math.cos(angle), 0, Math.sin(angle));
                }
                destination = mob.position().add(away.normalize().scale(6));
            }

            if (usesCustomMovement(mob)) {
                steeringTarget = destination;
                steer();
                return;
            }

            var navigation = mob.getNavigation();
            Path next = navigation.createPath(destination.x, destination.y, destination.z, 0);
            if (!useful(next, sourcePos, flee) && flee && mob instanceof PathfinderMob pathfinder) {
                Vec3 alternate = DefaultRandomPos.getPosAway(pathfinder, 8, 4, sourcePos);
                if (alternate != null) {
                    next = navigation.createPath(alternate.x, alternate.y, alternate.z, 0);
                }
            }
            if (useful(next, sourcePos, flee) && navigation.moveTo(next, flee ? FLEE_SPEED : APPROACH_SPEED)) {
                path = navigation.getPath();
                flightTarget = null;
            } else if (mob instanceof FlyingMob) {
                stop();
                flightTarget = destination;
                mob.getMoveControl().setWantedPosition(destination.x, destination.y, destination.z,
                    flee ? FLEE_SPEED : APPROACH_SPEED);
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

        private boolean useful(Path candidate, Vec3 source, boolean flee) {
            if (candidate == null || candidate.getEndNode() == null) {
                return false;
            }
            var end = candidate.getEndNode();
            double before = mob.distanceToSqr(source);
            double after = source.distanceToSqr(end.x + 0.5, end.y, end.z + 0.5);
            return flee ? after > before : after < before;
        }
    }
}
