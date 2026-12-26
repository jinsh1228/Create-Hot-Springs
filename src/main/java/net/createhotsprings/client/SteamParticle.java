package net.createhotsprings.client;

import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.util.Mth;

/** Soft vapour expands while rising and disperses into the local breeze. Uses standard scene lighting. */
final class SteamParticle extends WaterParticle {
    private float radius;
    private float opacity;
    private final float spin;
    private final int look = random.nextInt(Vapour.LOOKS);
    /** Whether to draw {@link Vapour} and not a puff of the game's own pixels. */
    boolean soft;
    /** {@link SteamLayer} tick when this particle was registered or last ticked. */
    long seen;
    boolean ticked;
    private float strength;
    /** The height at which it set out: that of the water, most often. */
    private final double base;
    /** How much of the lower half of a puff has to stay above that. Its edge is hardly to be seen. */
    private static final float ABOVE = .6f;

    SteamParticle(ClientLevel level, double x, double y, double z, double dx, double dy, double dz, SpriteSet sprites, boolean plume) {
        super(level, x, y, z);
        base = y - .06;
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
        SteamLayer.add(this, level);
    }

    /** The dense, lively steam off the stones of a sauna stove: smaller than a cloud over a spring, but much thicker than its wisps. */
    void loyly() {
        lifetime = 50 + random.nextInt(50);
        radius = .45f + random.nextFloat() * .55f;
        opacity = .34f + .2f * random.nextFloat();
        friction = .96f;
    }

    boolean visible(boolean packs) {
        return packs ? Vapour.shows(alpha) : alpha >= .004f;
    }

    float cullRadius() {
        return radius * 1.55f + .65f;
    }

    double renderX(float partial) {
        return Mth.lerp(partial, xo, x);
    }

    double renderY(float partial) {
        return Mth.lerp(partial, yo, y);
    }

    double renderZ(float partial) {
        return Mth.lerp(partial, zo, z);
    }

    @Override
    public void render(VertexConsumer out, Camera camera, float partial) {
        double at = y;
        double before = yo;
        if (camera.getPosition().y > base) {
            // The water writes no depth, so a puff that hangs down below its surface would seem to be blown out within it.
            double up = Math.max(0, base + ABOVE * getQuadSize(partial) * Mth.cos(camera.getXRot() * Mth.DEG_TO_RAD) - Mth.lerp(partial, yo, y));
            y += up;
            yo += up;
        }
        puff(out, camera, partial);
        y = at;
        yo = before;
    }

    private void puff(VertexConsumer out, Camera camera, float partial) {
        if (!soft) {
            super.render(out, camera, partial);
        } else if (Vapour.shows(alpha)) {
            float shown = alpha;
            strength = shown;
            alpha = 1;
            super.render(out, camera, partial);
            alpha = shown;
        }
    }

    @Override
    protected float getU0() {
        return soft ? Vapour.u(look, 0) : super.getU0();
    }

    @Override
    protected float getU1() {
        return soft ? Vapour.u(look, 1) : super.getU1();
    }

    @Override
    protected float getV0() {
        return soft ? Vapour.v(strength, 0) : super.getV0();
    }

    @Override
    protected float getV1() {
        return soft ? Vapour.v(strength, 1) : super.getV1();
    }

    @Override
    public float getQuadSize(float partial) {
        return radius * (.24f + 1.24f * Mth.sqrt((age + partial) / lifetime));
    }

    @Override
    public void tick() {
        SteamLayer.seen(this);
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
        // SteamLayer draws it after the clouds.
        return ParticleRenderType.NO_RENDER;
    }
}
