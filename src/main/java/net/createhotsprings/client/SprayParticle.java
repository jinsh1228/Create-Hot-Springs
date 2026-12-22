package net.createhotsprings.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.util.Mth;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;

/** The server's falling stream ends at the pool surface. Droplets return to that same plane. */
final class SprayParticle extends WaterParticle {
    private final double surface;
    private static final float[] X = {1, .5f, -.5f, -1, -.5f, .5f, 1};
    private static final float[] Z = {0, .8660254f, .8660254f, 0, -.8660254f, -.8660254f, 0};

    SprayParticle(ClientLevel level, double x, double y, double z, double dx, double dy, double dz, SpriteSet sprites, boolean shower) {
        super(level, x, y, z);
        pickSprite(sprites);
        surface = shower ? y - dy : y - .04;
        xd = dx;
        yd = shower ? -.29 - random.nextDouble() * .08 : dy;
        zd = dz;
        gravity = .96f;
        friction = .97f;
        quadSize = .016f + random.nextFloat() * .032f;
        setSize(.035f, .035f);
        lifetime = 24;
        alpha = .88f;
    }

    @Override
    public void tick() {
        super.tick();
        if (y <= surface || onGround) {
            remove();
        }
        if (yd < 0) {
            alpha *= .95f;
        }
    }

    // A tapered, velocity-stretched drop. Each face reflects a different amount of sky.
    @Override
    public void render(VertexConsumer out, Camera camera, float partial) {
        var eye = camera.getPosition();
        float cx = (float) (Mth.lerp(partial, xo, x) - eye.x);
        float cy = (float) (Mth.lerp(partial, yo, y) - eye.y);
        float cz = (float) (Mth.lerp(partial, zo, z) - eye.z);
        float r = quadSize;
        float lean = (float) (yd * .23);
        float ry = r + Math.abs(lean);
        float rx = (float) (xd * .16) * Math.signum(lean);
        float rz = (float) (zd * .16) * Math.signum(lean);
        int light = getLightColor(partial);
        float u = sprite.getU(10.5f / 16);
        float v = sprite.getV(2.5f / 16);
        for (int i = 0; i < 6; i++) {
            float ax = r * X[i];
            float az = r * Z[i];
            float bx = r * X[i + 1];
            float bz = r * Z[i + 1];
            int shade = i == 1 ? 242 : 132 + 15 * i;
            int opacity = (int) (alpha * (i == 1 ? 250 : 164));
            out.addVertex(cx + ax, cy, cz + az).setUv(u, v).setColor(shade, 222, 248, opacity).setLight(light);
            out.addVertex(cx + rx, cy + ry, cz + rz).setUv(u, v).setColor(255, 255, 255, opacity).setLight(light);
            out.addVertex(cx + bx, cy, cz + bz).setUv(u, v).setColor(shade, 230, 250, opacity).setLight(light);
            out.addVertex(cx - rx, cy - ry, cz - rz).setUv(u, v).setColor(119, 182, 203, opacity / 2).setLight(light);
        }
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }
}
