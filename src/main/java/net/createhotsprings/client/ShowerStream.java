package net.createhotsprings.client;

import java.util.HashMap;
import java.util.Map;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;

/**
 * The water of a wall shower: one thin jet out of every hole of the head, spreading as it falls, breaking into beads and splashing where it
 * lands. A single particle draws all of it and stays while the shower keeps asking for it, so the jets run on without gaps.
 *
 * <p>The particle does not look at the block: Ponder builds its particles in the real level, where its shower does not stand.
 */
final class ShowerStream extends WaterParticle {
    /** The holes of the head's face, in pixels from its middle; see art/shower/generate.py. */
    private static final float[][] HOLES = {{-3.5f, -1.5f}, {-3.5f, 1.5f}, {3.5f, -1.5f}, {3.5f, 1.5f}, {-1.5f, -3.5f}, {1.5f, -3.5f},
            {-1.5f, 3.5f}, {1.5f, 3.5f}, {-1.5f, -1.5f}, {-1.5f, 1.5f}, {1.5f, -1.5f}, {1.5f, 1.5f}};
    /** The face of the head above the block's floor. */
    private static final float HEAD = 9.5f / 16;
    /** How much farther from the middle a jet is a block below the head. */
    private static final float SPREAD = .22f;
    /** The length of the pieces a jet is drawn in, and how far the water falls in a tick. */
    private static final float PIECE = 1.5f / 16;
    private static final float SPEED = .29f;
    private static final int DROPS = 16;
    private static final int DROP_LIFE = 7;
    private static final Map<BlockPos, ShowerStream> RUNNING = new HashMap<>();

    private final BlockPos pos;
    private final boolean glow;
    private float length;
    private boolean lands;
    private int stays;
    private long seen;

    private ShowerStream(ClientLevel level, double x, double y, double z, int stays, float length, boolean lands, SpriteSet sprites) {
        super(level, x, y, z);
        pos = BlockPos.containing(x, y, z);
        glow = stays > 0;
        this.stays = stays > 0 ? stays : 5;
        this.length = length;
        this.lands = lands;
        seen = level.getGameTime();
        pickSprite(sprites);
    }

    /**
     * The particle provider. The "speed" carries how long a Ponder shower runs (0 for a block, which asks again every few ticks), the length
     * of the fall and whether it lands on something. Returns nothing when the shower's jets are already running.
     */
    static ShowerStream of(ClientLevel level, double x, double y, double z, int stays, float length, boolean lands, SpriteSet sprites) {
        if (stays > 0) {
            return new ShowerStream(level, x, y, z, stays, length, lands, sprites);
        }
        var at = BlockPos.containing(x, y, z);
        var running = RUNNING.get(at);
        if (running != null && running.level == level && running.isAlive() && level.getGameTime() - running.seen <= 10) {
            running.age = 0;
            running.length = length;
            running.lands = lands;
            return null;
        }
        var stream = new ShowerStream(level, x, y, z, 0, length, lands, sprites);
        RUNNING.put(at, stream);
        return stream;
    }

    static void clear() {
        RUNNING.clear();
    }

    @Override
    public void tick() {
        seen = level.getGameTime();
        if (++age > stays) {
            remove();
            RUNNING.remove(pos, this);
        }
    }

    @Override
    public void render(VertexConsumer out, Camera camera, float partial) {
        var eye = camera.getPosition();
        float cx = (float) (x - eye.x);
        float top = (float) (y - eye.y) + HEAD;
        float cz = (float) (z - eye.z);
        int light = glow ? 0xF000F0 : getLightColor(partial);
        float u = sprite.getU(10.5f / 16);
        float v = sprite.getV(2.5f / 16);
        double time = (level.getGameTime() % 24000) + partial;
        double run = time * SPEED / PIECE;
        long passed = (long) Math.floor(run);
        float slide = (float) (run - passed);
        for (int jet = 0; jet < HOLES.length; jet++) {
            float ox = HOLES[jet][0] / 16;
            float oz = HOLES[jet][1] / 16;
            // The pieces slide down with the water; each keeps its own look on the way.
            for (int i = 0; (i - 1 + slide) * PIECE < length; i++) {
                float from = Math.max(0, (i - 1 + slide) * PIECE);
                float to = Math.min(length, (i + slide) * PIECE);
                if (to <= from) {
                    continue;
                }
                long piece = i - passed;
                float tone = noise(jet, piece);
                // A smooth jet under the head, which comes apart into beads on the way down.
                float broken = Mth.clamp((from - .35f) / 1.4f, 0, 1);
                boolean gap = noise(jet + 31, piece) < broken * .5f;
                float alpha = gap ? .08f : .42f + .28f * tone;
                if (!lands) {
                    alpha *= Mth.clamp((length - from) / .9f, 0, 1);
                }
                float half = (gap ? .14f : .23f + broken * .12f * tone) / 16;
                boolean bright = tone > .75f;
                ribbon(out, cx + ox * (1 + SPREAD * from), top - from, cz + oz * (1 + SPREAD * from),
                        cx + ox * (1 + SPREAD * to), top - to, cz + oz * (1 + SPREAD * to), half, u, v,
                        bright ? 232 : 184, bright ? 244 : 214, bright ? 255 : 246, (int) (alpha * 255), light);
            }
        }
        if (lands) {
            splash(out, camera, cx, top - length, cz, time, u, v, light);
        }
    }

    /** A strip from the upper point to the lower one, turned to face the eye, which is at the origin. */
    private static void ribbon(VertexConsumer out, float x0, float y0, float z0, float x1, float y1, float z1, float half, float u, float v,
            int red, int green, int blue, int alpha, int light) {
        float ax = x1 - x0;
        float ay = y1 - y0;
        float az = z1 - z0;
        // Across the jet, to the right as seen from the eye: the direction to the eye crossed with the fall.
        float rx = -y0 * az + z0 * ay;
        float ry = -z0 * ax + x0 * az;
        float rz = -x0 * ay + y0 * ax;
        float size = Mth.sqrt(rx * rx + ry * ry + rz * rz);
        if (size < 1.0e-5f) {
            return;
        }
        float k = half / size;
        rx *= k;
        ry *= k;
        rz *= k;
        out.addVertex(x1 + rx, y1 + ry, z1 + rz).setUv(u, v).setColor(red, green, blue, alpha).setLight(light);
        out.addVertex(x0 + rx, y0 + ry, z0 + rz).setUv(u, v).setColor(red, green, blue, alpha).setLight(light);
        out.addVertex(x0 - rx, y0 - ry, z0 - rz).setUv(u, v).setColor(red, green, blue, alpha).setLight(light);
        out.addVertex(x1 - rx, y1 - ry, z1 - rz).setUv(u, v).setColor(red, green, blue, alpha).setLight(light);
    }

    /** The wet glint under every jet, and the small drops that jump up from there. */
    private void splash(VertexConsumer out, Camera camera, float cx, float floor, float cz, double time, float u, float v, int light) {
        float wide = 1 + SPREAD * length;
        long beat = (long) Math.floor(time / 2);
        for (int jet = 0; jet < HOLES.length; jet++) {
            float px = cx + HOLES[jet][0] / 16 * wide;
            float pz = cz + HOLES[jet][1] / 16 * wide;
            float tone = noise(jet + 61, beat);
            float half = (.6f + .8f * tone) / 16;
            int alpha = (int) (70 + 80 * noise(jet + 83, beat));
            float level = floor + .004f;
            out.addVertex(px - half, level, pz - half).setUv(u, v).setColor(214, 235, 252, alpha).setLight(light);
            out.addVertex(px - half, level, pz + half).setUv(u, v).setColor(214, 235, 252, alpha).setLight(light);
            out.addVertex(px + half, level, pz + half).setUv(u, v).setColor(214, 235, 252, alpha).setLight(light);
            out.addVertex(px + half, level, pz - half).setUv(u, v).setColor(214, 235, 252, alpha).setLight(light);
        }
        var right = new Vector3f(1, 0, 0).rotate(camera.rotation());
        var up = new Vector3f(0, 1, 0).rotate(camera.rotation());
        for (int drop = 0; drop < DROPS; drop++) {
            double turn = time + drop * DROP_LIFE / (double) DROPS;
            long life = (long) Math.floor(turn / DROP_LIFE);
            float t = (float) (turn - life * DROP_LIFE);
            float height = (.05f + .04f * noise(drop + 7, life)) * t - .011f * t * t;
            if (height < 0) {
                continue;
            }
            int jet = (int) (noise(drop + 97, life) * HOLES.length);
            float angle = noise(drop + 113, life) * Mth.TWO_PI;
            float out2 = (.012f + .022f * noise(drop + 131, life)) * t;
            float px = cx + HOLES[jet][0] / 16 * wide + Mth.cos(angle) * out2;
            float py = floor + .02f + height;
            float pz = cz + HOLES[jet][1] / 16 * wide + Mth.sin(angle) * out2;
            float half = .32f / 16;
            int alpha = (int) (200 * (1 - t / DROP_LIFE));
            float rx = right.x * half;
            float ry = right.y * half;
            float rz = right.z * half;
            float ux = up.x * half;
            float uy = up.y * half;
            float uz = up.z * half;
            out.addVertex(px + rx - ux, py + ry - uy, pz + rz - uz).setUv(u, v).setColor(222, 240, 255, alpha).setLight(light);
            out.addVertex(px + rx + ux, py + ry + uy, pz + rz + uz).setUv(u, v).setColor(222, 240, 255, alpha).setLight(light);
            out.addVertex(px - rx + ux, py - ry + uy, pz - rz + uz).setUv(u, v).setColor(222, 240, 255, alpha).setLight(light);
            out.addVertex(px - rx - ux, py - ry - uy, pz - rz - uz).setUv(u, v).setColor(222, 240, 255, alpha).setLight(light);
        }
    }

    /** A value from 0 up to 1 that stays with one piece of one jet. */
    private static float noise(int lane, long step) {
        return (float) (it.unimi.dsi.fastutil.HashCommon.mix(step * 1_000_003L + lane) >>> 40) / (1 << 24);
    }

    @Override
    public AABB getRenderBoundingBox(float partial) {
        return new AABB(x - 1, y + HEAD - length - .1, z - 1, x + 1, y + HEAD, z + 1);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }
}
