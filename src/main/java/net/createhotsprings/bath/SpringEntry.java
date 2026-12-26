package net.createhotsprings.bath;

import net.createhotsprings.registry.HSSounds;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

public record SpringEntry(SoundEvent sound, float volume, float pitch) {
    public static SpringEntry of(Vec3 motion) {
        double down = Math.max(0, -motion.y);
        float speed = (float) Math.sqrt(down * down + .64 * motion.horizontalDistanceSqr());
        var sound = speed < .215f ? HSSounds.SPRING_STEP : speed < .39f ? HSSounds.SPRING_SPLASH : HSSounds.SPRING_PLUNGE;
        float strength = Math.min(1, speed / .8f);
        return new SpringEntry(sound.get(), Mth.lerp(strength, .26f, 1), Mth.lerp(strength, 1.06f, .93f));
    }

    public static void play(Player player, double surface, Vec3 motion) {
        if (player.isSilent() || player.level().isClientSide && !player.isLocalPlayer()) {
            return;
        }
        // Match the displacement sent to the server, before ground friction or a shallow floor slows the player.
        if (player.isLocalPlayer()) {
            Vec3 moved = player.position().subtract(player.xo, player.yo, player.zo);
            if (moved.lengthSqr() > 0 && moved.lengthSqr() <= 16) {
                motion = moved;
            }
        }
        var entry = of(motion);
        float pitch = entry.pitch + (player.getRandom().nextFloat() - .5f) * .06f;
        player.level().playSound(player, player.getX(), surface + .03, player.getZ(), entry.sound, player.getSoundSource(), entry.volume, pitch);
    }
}
