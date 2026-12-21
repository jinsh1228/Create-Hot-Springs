package net.createhotsprings.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.BubbleParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.particles.ParticleTypes;

/** Vanilla bubbles normally check water blocks. A bath instead has a fractional, virtual waterline. */
final class VibraBubble extends BubbleParticle {
    private final double surface;

    VibraBubble(ClientLevel level, double x, double y, double z, double surface, SpriteSet sprites) {
        super(level, x, y, z, 0, .21, 0);
        pickSprite(sprites);
        scale(.25f + random.nextFloat() * .28f);
        this.surface = surface;
        lifetime = 60;
        // Stagger the streams between the bath's four-tick updates.
        this.y = yo = y + Math.min((surface - y) * .45, random.nextDouble() * .36);
        setPos(x, this.y, z);
    }

    @Override
    public void tick() {
        xo = x;
        yo = y;
        zo = z;
        if (++age > lifetime) {
            remove();
            return;
        }
        double t = (level.getGameTime() % 24000) * .24;
        double swirl = t + x * 4 + z * 5 + y * 3;
        xd = xd * .66 + .011 * Math.cos(swirl) + .004 * Math.sin(age);
        zd = zd * .66 + .011 * Math.sin(swirl) + .004 * Math.cos(age);
        yd = Math.min(.095, yd + .006 + .004 * Math.sin(swirl));
        move(xd, yd, zd);
        if (y >= surface) {
            remove();
            if (random.nextInt(24) == 0) {
                level.addParticle(ParticleTypes.BUBBLE_POP, x, surface + .07, z, xd, .025, zd);
            }
        }
    }
}
