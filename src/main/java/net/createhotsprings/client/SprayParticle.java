package net.createhotsprings.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;

/** The server's falling stream ends at the pool surface. Droplets return to that same plane. */
final class SprayParticle extends TextureSheetParticle {
    private final double surface;

    SprayParticle(ClientLevel level, double x, double y, double z, double dx, double dy, double dz, SpriteSet sprites) {
        super(level, x, y, z);
        pickSprite(sprites);
        surface = y - .04;
        xd = dx;
        yd = dy;
        zd = dz;
        gravity = .96f;
        friction = .97f;
        quadSize = .025f + random.nextFloat() * .062f;
        setSize(.035f, .035f);
        lifetime = 24;
        alpha = .88f;
    }

    @Override
    public void tick() {
        super.tick();
        if (y <= surface || onGround) remove();
        if (yd < 0) alpha *= .91f;
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }
}
