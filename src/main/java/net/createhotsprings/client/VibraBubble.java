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
        this.surface = surface;
        lifetime = 60;
        // Stagger the streams between the bath's four-tick updates.
        this.y = yo = y + Math.min((surface - y) * .45, random.nextDouble() * .16);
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
        yd = Math.min(.115, yd + .005);
        move(xd, yd, zd);
        xd *= .86;
        zd *= .86;
        if (y >= surface) {
            remove();
            level.addParticle(ParticleTypes.BUBBLE_POP, x, surface + .015, z, 0, .01, 0);
        }
    }
}
