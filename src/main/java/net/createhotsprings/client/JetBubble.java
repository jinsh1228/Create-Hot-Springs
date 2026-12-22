package net.createhotsprings.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.BubbleParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.particles.ParticleTypes;

/** A bubble of a jet bath: it shoots out with the stream, slows down and rises to the surface of the bath, which is no fluid of the game. */
final class JetBubble extends BubbleParticle {
    private final double surface;

    JetBubble(ClientLevel level, double x, double y, double z, double dx, double surface, double dz, SpriteSet sprites) {
        super(level, x, y, z, 0, 0, 0);
        pickSprite(sprites);
        scale(.16f + random.nextFloat() * .3f);
        this.surface = surface;
        xd = dx;
        yd = (random.nextDouble() - .4) * .012;
        zd = dz;
        lifetime = 34 + random.nextInt(14);
        // The bath sends bubbles every four ticks: spread them along the stream.
        double ahead = random.nextDouble() * 4;
        this.x += dx * ahead;
        this.z += dz * ahead;
        setPos(this.x, this.y, this.z);
        xo = this.x;
        zo = this.z;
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
        xd = xd * .91 + (random.nextDouble() - .5) * .012;
        zd = zd * .91 + (random.nextDouble() - .5) * .012;
        yd = Math.min(.07, yd + .0028);
        move(xd, yd, zd);
        if (y >= surface) {
            remove();
            if (random.nextInt(10) == 0) {
                level.addParticle(ParticleTypes.BUBBLE_POP, x, surface + .06, z, xd * .3, .02, zd * .3);
            }
        }
    }
}
