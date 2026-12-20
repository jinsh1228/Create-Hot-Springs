package net.createhotsprings.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.util.Mth;

/** Soft vapour expands while rising and disperses into the local breeze. Uses standard scene lighting. */
final class SteamParticle extends TextureSheetParticle {
    private final float radius;
    private final float opacity;
    private final float spin;

    SteamParticle(ClientLevel level, double x, double y, double z, double dx, double dy, double dz, SpriteSet sprites) {
        super(level, x, y, z);
        pickSprite(sprites);
        lifetime = 42 + random.nextInt(32);
        radius = .55f + random.nextFloat() * .6f;
        opacity = .21f + .15f * random.nextFloat();
        spin = (random.nextFloat() - .5f) * .022f;
        roll = oRoll = random.nextFloat() * Mth.TWO_PI;
        xd = dx;
        yd = dy;
        zd = dz;
        friction = .991f;
        alpha = 0;
        setSize(.08f, .08f);
    }

    @Override
    public float getQuadSize(float partial) {
        return radius * (.24f + 1.24f * Mth.sqrt((age + partial) / lifetime));
    }

    @Override
    public void tick() {
        super.tick();
        oRoll = roll;
        roll += spin;
        float t = age / (float) lifetime;
        alpha = opacity * Math.min(1, 7 * t) * (1 - t * t);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }
}
