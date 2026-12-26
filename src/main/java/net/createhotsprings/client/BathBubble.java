package net.createhotsprings.client;

import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.BubbleParticle;
import net.minecraft.client.particle.ParticleRenderType;

/**
 * A bubble in the water of a bath, which is no fluid of the game. Particles are drawn after all water, so a bubble in cloudy water has to fade by
 * itself: it shows only as far down as one can see.
 */
abstract class BathBubble extends BubbleParticle {
    /** Fainter bubbles are not worth drawing. */
    private static final float FAINT = .03f;
    final double surface;
    private final float murk;
    private final boolean ray = ShaderPacks.rayOverlay();

    BathBubble(ClientLevel level, double x, double y, double z, double lift, double surface) {
        super(level, x, y, z, 0, lift, 0);
        this.surface = surface;
        murk = JetFoot.murk(level, x, z, surface);
    }

    @Override
    public void move(double dx, double dy, double dz) {
        var box = getBoundingBox();
        if (WaterParticle.clear(level, box, dx, dy, dz)) {
            setBoundingBox(box.move(dx, dy, dz));
            setLocationFromBoundingbox();
        } else {
            super.move(dx, dy, dz);
        }
    }

    @Override
    public void render(VertexConsumer out, Camera camera, float partial) {
        // Under water the fog does the same.
        alpha = murk == 0 || camera.getPosition().y < surface ? 1 : (float) Math.exp(-murk * Math.max(0, surface - y));
        if (ray) {
            double distanceSqr = camera.getPosition().distanceToSqr(x, y, z);
            alpha *= .45f * (float) Math.min(1, distanceSqr * 4);
        }
        if (alpha > FAINT) {
            super.render(out, camera, partial);
        }
    }

    @Override
    public ParticleRenderType getRenderType() {
        return murk == 0 && !ray ? super.getRenderType() : ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }
}
