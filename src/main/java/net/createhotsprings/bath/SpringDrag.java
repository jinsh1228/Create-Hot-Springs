package net.createhotsprings.bath;

import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.entity.living.LivingBreatheEvent;

/**
 * Virtual bath and lake water is not a vanilla fluid, so what water does to a swimmer is done here: resistance at any depth, slow sinking, swimming up
 * with the jump key and diving with the sneak key, swimming headlong, and hopping out onto the rim. The local player is predicted too. Dropped items go
 * down, floats come up, and burning things go out.
 */
public final class SpringDrag {
    /** How deep a float lies in the water. */
    private static final double FLOATS = .2;
    /** How far a dropped item goes down in a tick. */
    private static final double SINKS = .05;
    /** From this depth on a player who does not stand on the ground is carried by the water. */
    private static final double CARRIES = .4;

    private SpringDrag() {
    }

    public static void apply(Level level, BathShape shape, int amount) {
        double surface = shape.surface(amount);
        for (var entity : level.getEntities((Entity) null, shape.bounds(), entity -> !entity.isSpectator() && !entity.isPassenger() && !entity.isInWater())) {
            var feet = entity.blockPosition();
            double depth = surface - entity.getY();
            if (depth <= .02 || !shape.containsWater(feet.getX(), entity.getY(), feet.getZ(), surface)) {
                continue;
            }
            SpringBody.touch(entity, surface);
            if (!level.isClientSide && depth > .1 && entity.isOnFire()) {
                entity.clearFire();
            }
            if (entity instanceof FishingHook) {
                lift(entity, depth);
            } else if (entity instanceof ItemEntity && depth > .1) {
                var falling = entity.getDeltaMovement();
                entity.setDeltaMovement(falling.x * .97, sinking(falling.y) + entity.getGravity(), falling.z * .97);
            }
            if (!(entity instanceof LivingEntity body) || body.isFallFlying() || level.isClientSide && !body.isControlledByLocalInstance()
                    || body instanceof Player player && player.getAbilities().flying) {
                continue;
            }
            var velocity = body.getDeltaMovement();
            // Any depth of water resists, however little the bath holds; it is the full resistance from knee depth.
            double drag = 1 - .43 * Math.min(1, depth / .4);
            double vertical = velocity.y;
            if (body instanceof Player swimmer && depth > CARRIES && !body.onGround()) {
                body.resetFallDistance();
                vertical = swim(swimmer, depth);
                drag = swimmer.isSwimming() ? HEADLONG : AFLOAT;
            } else if (depth > .1) {
                body.resetFallDistance();
                // Sinks slowly, and a held jump key swims up. Animals keep their heads up.
                vertical = Math.max(-.1, vertical * .8);
                if (body.jumping) {
                    vertical += .09;
                }
                if (depth > body.getEyeHeight() && !(body instanceof Player)) {
                    vertical = Math.max(.09, vertical);
                }
            }
            // Climbing out: against a ledge no higher than the surface, a swimmer hops onto it, as out of vanilla water.
            if (body.horizontalCollision && depth <= 1.25
                && level.noCollision(body, body.getBoundingBox().move(velocity.x, depth + .05, velocity.z))) {
                vertical = Math.max(vertical, body.jumping ? .42 : .3);
            }
            body.setDeltaMovement(velocity.x * drag, vertical, velocity.z * drag);
        }
    }

    /** The game has moved the body through air. These leave it with the speed it would have in water, headlong and otherwise. */
    private static final double HEADLONG = .956;
    private static final double AFLOAT = .88;

    /** The upward speed of a player in deep water, by the rules of the game's own water. */
    private static double swim(Player body, double depth) {
        // Take back what the weight and the air have done since the last tick.
        double speed = body.getDeltaMovement().y / .98;
        if (!body.hasEffect(MobEffects.LEVITATION)) {
            speed += speed <= 0 && body.hasEffect(MobEffects.SLOW_FALLING) ? Math.min(body.getGravity(), .01) : body.getGravity();
        }
        if (body.isSwimming()) {
            double up = body.getLookAngle().y;
            // The game steers a swimmer down by itself, but up only where it finds its own water overhead.
            if (up > 0 && !body.jumping && depth > .9) {
                speed += (up - speed) * .06;
            }
        }
        speed *= .8;
        if (!body.isSprinting()) {
            speed -= .005;
        }
        if (body.jumping) {
            speed += .04;
        }
        return body.isShiftKeyDown() ? speed - .04 : speed;
    }

    /** The next vertical speed of an item in hot spring water: it soon goes down evenly, however it got in. */
    public static double sinking(double speed) {
        return speed + (-SINKS - speed) * .25;
    }

    /** Players under water hold their breath, as in the water of the game. */
    public static void breathe(LivingBreatheEvent event) {
        if (!(event.getEntity() instanceof Player player) || !event.canBreathe() || !SpringBody.submerged(player) || player.isPassenger()) {
            return;
        }
        if (player.getAbilities().invulnerable || MobEffectUtil.hasWaterBreathing(player)) {
            event.setRefillAirAmount(0);
        } else {
            event.setCanBreathe(false);
        }
    }

    /** Light things come up and lie in the surface. They have to outdo the weight that they get as they move. */
    private static void lift(Entity entity, double depth) {
        if (depth < FLOATS / 2) {
            return;
        }
        var velocity = entity.getDeltaMovement();
        double up = Math.clamp((depth - FLOATS) * .2, -.06, .06);
        entity.setDeltaMovement(velocity.x * .97, up + entity.getGravity(), velocity.z * .97);
    }
}
