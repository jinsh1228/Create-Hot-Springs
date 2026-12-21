package net.createhotsprings.bath;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** Virtual lake water is not a vanilla fluid. Predict resistance for the local player too. */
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
            var velocity = body.getDeltaMovement();
            double drag = 1 - .43 * Math.min(1, depth / .8);
            double vertical = velocity.y;
            if (depth > .45) {
                body.resetFallDistance();
                vertical = Math.max(-.12, vertical * .8);
                if (depth > body.getEyeHeight() && !body.isShiftKeyDown()) {
                    vertical = Math.max(.09, vertical);
                }
            }
            body.setDeltaMovement(velocity.x * drag, vertical, velocity.z * drag);
        }
    }
}
