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
    /** Drawn by SteamLayer after the clouds. With a shader pack the pack's own particle pipeline draws it. */
    private final boolean deferred = !ShaderPacks.active();

    SteamParticle(ClientLevel level, double x, double y, double z, double dx, double dy, double dz, SpriteSet sprites, boolean plume) {
        super(level, x, y, z);
        pickSprite(sprites);
        lifetime = plume ? 86 + random.nextInt(35) : 42 + random.nextInt(32);
        boolean distant = plume && net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera()
            .getPosition().distanceToSqr(x, y, z) > 32 * 32;
        radius = distant ? 3.3f + random.nextFloat() * 2.1f
            : plume ? 1.6f + random.nextFloat() * 1.3f : .55f + random.nextFloat() * .6f;
        opacity = plume ? .62f + .23f * random.nextFloat() : .21f + .15f * random.nextFloat();
        spin = (random.nextFloat() - .5f) * .022f;
        roll = oRoll = random.nextFloat() * Mth.TWO_PI;
        xd = dx;
        yd = dy;
        zd = dz;
        friction = plume ? .987f : .991f;
        alpha = 0;
        setSize(.08f, .08f);
        if (deferred) {
            SteamLayer.add(this);
        }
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
        var eye = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        float near = Mth.clamp(((float) eye.distanceToSqr(x, y, z) / (radius * radius) - .8f) / 4, 0, 1);
        alpha = opacity * near * Math.min(1, 7 * t) * (1 - t * t);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return deferred ? ParticleRenderType.NO_RENDER : ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }
}
