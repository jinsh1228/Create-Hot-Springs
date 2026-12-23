package net.createhotsprings.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.createhotsprings.flow.ChannelEffects;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;

/** A drop that grows under a ceiling, or on a wet body, and may let go. It lands on the height it was given. */
final class DewDrop extends WaterParticle {
    /** What a drop lands on. One from a body makes no sound. */
    static final int FLOOR = 0;
    static final int WATER = 1;
    static final int BODY = 2;
    /** Not a drop but the ring it leaves on the water. */
    static final int RING = 3;

    private static final int SHRINK = 50;
    private static final float[] X = {1, .5f, -.5f, -1, -.5f, .5f, 1};
    private static final float[] Z = {0, .8660254f, .8660254f, 0, -.8660254f, -.8660254f, 0};

    private final double landing;
    private final int kind;
    private final int hang;
    private final boolean falls;
    private final float size;
    private float grown;
    private float grownBefore;
    private boolean falling;

    /** Falls {@code height} blocks after {@code hang} ticks; with a negative {@code hang} it stays that long and dries. */
    DewDrop(ClientLevel level, double x, double y, double z, double height, int kind, double hang, SpriteSet sprites) {
        // Just clear of the ceiling, where the light is that of the room.
        super(level, x, y - .004, z);
        setSprite(sprites.get(0, 1));
        this.kind = kind;
        this.falls = hang >= 0;
        this.hang = (int) Math.abs(hang);
        landing = y - height;
        size = kind == BODY ? .012f + random.nextFloat() * .008f : falls ? .04f + random.nextFloat() * .01f : .02f + random.nextFloat() * .018f;
        lifetime = this.hang + (falls ? 100 : SHRINK);
        hasPhysics = false;
        setSize(.03f, .03f);
        alpha = .85f;
    }

    @Override
    public void tick() {
        xo = x;
        yo = y;
        zo = z;
        grownBefore = grown;
        if (age++ >= lifetime) {
            remove();
            return;
        }
        if (!falling) {
            grown = Math.min(1, age / Math.max(1f, hang * .8f));
            if (!falls && age > hang) {
                grown = Math.max(0, 1 - (age - hang) / (float) SHRINK);
            }
            falling = falls && age >= hang;
            return;
        }
        yd = (yd - .04) * .98;
        setPos(x, y + yd, z);
        if (y <= landing) {
            setPos(x, landing, z);
            land();
            remove();
        }
    }

    private void land() {
        if (kind == BODY) {
            return;
        }
        boolean water = kind == WATER;
        for (int i = 0; i < (water ? 3 : 4); i++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double speed = .02 + random.nextDouble() * (water ? .02 : .035);
            level.addParticle(ChannelEffects.SPRAY.get(), x, landing + .03, z, Math.cos(angle) * speed, water ? .1 + random.nextDouble() * .05
                : .05 + random.nextDouble() * .04, Math.sin(angle) * speed);
        }
        if (water) {
            level.addParticle(ChannelEffects.DEW.get(), x, landing + .012, z, 0, RING, 0);
        }
        level.playLocalSound(x, landing, z, water ? ChannelEffects.DRIP.get() : ChannelEffects.DRIP_FLOOR.get(), SoundSource.BLOCKS,
            water ? .38f : .34f, .9f + random.nextFloat() * .2f, false);
    }

    @Override
    public void render(VertexConsumer out, Camera camera, float partial) {
        var eye = camera.getPosition();
        float cx = (float) (x - eye.x);
        float cy = (float) (Mth.lerp(partial, yo, y) - eye.y);
        float cz = (float) (z - eye.z);
        float full = Mth.lerp(partial, grownBefore, grown);
        float r = size * full;
        // It hangs flat at first and is drawn out by its own weight; the falling one is longer still.
        float below = falling ? r * 1.1f : r * (.5f + (falls ? 1.3f : .5f) * full * full);
        float above = falling ? r * 1.4f + (float) Math.min(.09, -yd * .3) : 0;
        int light = getLightColor(partial);
        float u = sprite.getU(10.5f / 16);
        float v = sprite.getV(2.5f / 16);
        for (int i = 0; i < 6; i++) {
            float ax = r * X[i];
            float az = r * Z[i];
            float bx = r * X[i + 1];
            float bz = r * Z[i + 1];
            boolean bright = i == 1;
            int shade = bright ? 246 : 150 + 14 * i;
            int opacity = (int) (alpha * (bright ? 210 : 120));
            if (above > 0) {
                side(out, u, v, opacity, light, cx + ax, cy, cz + az, shade, cx, cy + above, cz, 255, cx, cz, cx + bx, cz + bz);
            }
            float waist = cy - below * .8f;
            side(out, u, v, opacity, light, cx + ax, cy, cz + az, shade - 34, cx + ax * .55f, waist, cz + az * .55f, shade, cx + bx * .55f,
                cz + bz * .55f, cx + bx, cz + bz);
            side(out, u, v, opacity, light, cx + ax * .55f, waist, cz + az * .55f, shade, cx, cy - below, cz, 255, cx, cz, cx + bx * .55f,
                cz + bz * .55f);
        }
    }

    /** A facet between two heights, from one edge to the next. Clear water shows it from both sides. */
    private static void side(VertexConsumer out, float u, float v, int opacity, int light, float x0, float y0, float z0, int shade0, float x1,
            float y1, float z1, int shade1, float x2, float z2, float x3, float z3) {
        for (int corner = 0; corner < 8; corner++) {
            int i = corner < 4 ? corner : 7 - corner;
            boolean first = i == 0 || i == 3;
            int shade = first ? shade0 : shade1;
            out.addVertex(i == 0 ? x0 : i == 1 ? x1 : i == 2 ? x2 : x3, first ? y0 : y1, i == 0 ? z0 : i == 1 ? z1 : i == 2 ? z2 : z3)
                .setUv(u, v).setColor(shade, Math.min(255, shade + 34), Math.min(255, shade + 48), opacity).setLight(light);
        }
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    /** The ring that spreads on the water where a drop fell in. */
    static final class Ring extends WaterParticle {
        Ring(ClientLevel level, double x, double y, double z, SpriteSet sprites) {
            super(level, x, y, z);
            setSprite(sprites.get(1, 1));
            lifetime = 14;
            hasPhysics = false;
        }

        @Override
        public void tick() {
            if (age++ >= lifetime) {
                remove();
            }
        }

        @Override
        public void render(VertexConsumer out, Camera camera, float partial) {
            var eye = camera.getPosition();
            float cx = (float) (x - eye.x);
            float cy = (float) (y - eye.y);
            float cz = (float) (z - eye.z);
            float share = Math.min(1, (age + partial) / lifetime);
            float r = .05f + .3f * Mth.sqrt(share);
            int opacity = (int) (190 * (1 - share));
            int light = getLightColor(partial);
            // Both faces: the ring is also seen from under the water.
            for (int face = -1; face <= 1; face += 2) {
                out.addVertex(cx - r * face, cy, cz - r).setUv(sprite.getU0(), sprite.getV0()).setColor(255, 255, 255, opacity).setLight(light);
                out.addVertex(cx - r * face, cy, cz + r).setUv(sprite.getU0(), sprite.getV1()).setColor(255, 255, 255, opacity).setLight(light);
                out.addVertex(cx + r * face, cy, cz + r).setUv(sprite.getU1(), sprite.getV1()).setColor(255, 255, 255, opacity).setLight(light);
                out.addVertex(cx + r * face, cy, cz - r).setUv(sprite.getU1(), sprite.getV0()).setColor(255, 255, 255, opacity).setLight(light);
            }
        }

        @Override
        public ParticleRenderType getRenderType() {
            return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
        }
    }
}
