package net.createhotsprings.bath;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.level.Level;

/**
 * Virtual bath and lake water is not a vanilla fluid, so what water does to a swimmer is done here: resistance at any depth, slow sinking, swimming up
 * with the jump key, and hopping out onto the rim. The local player is predicted too. Dropped items and floats come up, and burning things go out.
 */
public final class SpringDrag {
    /** How deep a dropped item lies in the water. */
    private static final double FLOATS = .2;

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
            if (entity instanceof ItemEntity || entity instanceof FishingHook) {
                lift(entity, depth);
            }
            if (!(entity instanceof LivingEntity body) || body.isFallFlying() || level.isClientSide && !body.isControlledByLocalInstance()
                    || body instanceof Player player && player.getAbilities().flying) {
                continue;
            }
            var velocity = body.getDeltaMovement();
            // Any depth of water resists, however little the bath holds; it is the full resistance from knee depth.
            double drag = 1 - .43 * Math.min(1, depth / .4);
            double vertical = velocity.y;
            if (depth > .1) {
                body.resetFallDistance();
                // Sinks slowly, and a held jump key swims up, as in vanilla water.
                vertical = Math.max(-.1, vertical * .8);
                if (body.jumping) {
                    vertical += .09;
                }
                if (depth > body.getEyeHeight() && !body.isShiftKeyDown()) {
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
