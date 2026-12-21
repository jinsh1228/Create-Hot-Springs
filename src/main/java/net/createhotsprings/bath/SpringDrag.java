package net.createhotsprings.bath;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**\n * Virtual bath and lake water is not a vanilla fluid, so what water does to a swimmer is done here: resistance at any depth, slow sinking,\n * swimming up with the jump key, and hopping out onto the rim. The local player is predicted too.\n */
public final class SpringDrag {
    private SpringDrag() {
    }

    public static void apply(Level level, BathShape shape, int amount) {
        double surface = shape.surface(amount);
        for (var body : level.getEntitiesOfClass(LivingEntity.class, shape.bounds())) {
            if (body.isSpectator() || body.isPassenger() || body.isInWater() || body.isFallFlying()
                    || level.isClientSide && !body.isControlledByLocalInstance()
                    || body instanceof Player player && player.getAbilities().flying) {
                continue;
            }
            var feet = body.blockPosition();
            if (!shape.containsWater(feet.getX(), body.getY(), feet.getZ(), surface)) {
                continue;
            }
            double depth = surface - body.getY();
            if (depth <= .02) {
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
}
