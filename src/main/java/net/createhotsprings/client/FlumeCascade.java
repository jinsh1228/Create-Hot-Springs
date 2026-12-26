package net.createhotsprings.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;

import net.createhotsprings.client.ChannelRenderer.Section;
import net.createhotsprings.flow.FlumeFall;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;

/** The outline stays put. Only the streaks of entrained air travel down the sheet. */
final class FlumeCascade {
    private static final int LANES = 9;
    private static final int FRAMES = 32;
    private static final int LIMIT = 64;
    private static final Object2ObjectLinkedOpenHashMap<Key, FlumeCascade> SHEETS = new Object2ObjectLinkedOpenHashMap<>();

    private record Key(TextureAtlasSprite sprite, int color, int lipColor, FlumeFall fall, float floor, float width) { }

    private final Mesh mesh = new Mesh();
    private final int[][] colors = new int[FRAMES][];
    private final int steps;
    private final float[] air;
    private final float[] peak;

    static void draw(PoseStack.Pose pose, VertexConsumer out, TextureAtlasSprite sprite, int light, int color, int lipColor, FlumeFall fall, float floor, float width, long tick) {
        var key = new Key(sprite, color, lipColor, fall, floor, width);
        var sheet = SHEETS.getAndMoveToLast(key);
        if (sheet == null) {
            sheet = new FlumeCascade(key);
            SHEETS.putAndMoveToLast(key, sheet);
            if (SHEETS.size() > LIMIT) {
                SHEETS.removeFirst();
            }
        }
        int frame = (int) (tick & (FRAMES - 1));
        if (sheet.colors[frame] == null) {
            sheet.colors[frame] = sheet.shade(key, frame);
        }
        sheet.mesh.draw(pose, out, light, sheet.colors[frame]);
    }

    private FlumeCascade(Key key) {
        var fall = key.fall();
        steps = Mth.clamp(Mth.ceil(fall.height() * 9), 24, 96);
        air = new float[steps + 1];
        peak = new float[steps + 1];
        var rows = new Section[steps + 1];
        float reach = fall.reach();
        float bend = fall.height() - fall.grade() * reach;
        float strength = fall.strength();
        float lip = fall.lip() + FlumeCurrent.LIFT;
        float depth = (lip - key.floor()) * .5f;
        float steepness = fall.grade() + 2 * bend / reach;
        float thickness = Math.min(reach / 6, .041f + .026f * strength);
        float endY = thickness / Mth.sqrt(1 + steepness * steepness);
        float endZ = endY * steepness;
        for (int j = 0; j <= steps; j++) {
            float t = j / (float) steps;
            float d = 1 - (float) Math.exp(-3.2f * t);
            float radius = Mth.lerp(d, key.width(), fall.half());
            // The underside starts at the edge of the board and bends out without doubling back into the trough.
            float dy = Mth.lerp(t * t, depth, endY);
            float dz = -endZ * (1 - Mth.square(1 - t) * (1 - t));
            float y = lip - fall.grade() * reach * t - (bend + FlumeCurrent.LIFT) * t * t;
            rows[j] = new Section(0, y, -.5f - reach * t, radius, dy, dz);
            air[j] = 1 - (float) Math.exp(-t * t * fall.height() * (.54f + 1.2f * strength) - t * (.55f + 1.4f * strength));
            peak[j] = .21f * Mth.square(Mth.clamp((t - .73f) * 3.7f, 0, 1));
        }
        var pose = new PoseStack().last();
        for (int lane = 0; lane < LANES; lane++) {
            float left = edge(lane);
            float right = edge(lane + 1);
            int shift = (int) (31 * seed(lane));
            for (int j = 0; j < steps; j++) {
                int v = (j + shift) % steps;
                float lo = ChannelRenderer.cascadeV(v / (float) steps);
                float hi = ChannelRenderer.cascadeV((v + 1f) / steps);
                // Opaque palette indices keep the strip builder from dropping a transparent-looking index.
                int a = 0xFF000000 | lane * (steps + 1) + j;
                int b = a + 1;
                ChannelRenderer.strip(pose, mesh, key.sprite(), 0, a, b, rows[j], rows[j + 1], left, 0, right, 0, lo, hi);
                ChannelRenderer.strip(pose, mesh, key.sprite(), 0, a, b, rows[j], rows[j + 1], right, -2, left, -2, lo, hi);
                if (lane == 0) {
                    ChannelRenderer.strip(pose, mesh, key.sprite(), 0, a, b, rows[j], rows[j + 1], left, -2, left, 0, lo, hi);
                }
                if (lane == LANES - 1) {
                    ChannelRenderer.strip(pose, mesh, key.sprite(), 0, a, b, rows[j], rows[j + 1], right, 0, right, -2, lo, hi);
                }
            }
        }
    }

    private int[] shade(Key key, int frame) {
        int[] palette = new int[LANES * (steps + 1)];
        float time = frame * (Mth.TWO_PI / FRAMES);
        float strength = key.fall().strength();
        int water = FastColor.ARGB32.lerp(.36f, key.color(), 0xFF9BD4DB);
        float travel = Math.max(1, Mth.sqrt(key.fall().height() / 3));
        for (int lane = 0; lane < LANES; lane++) {
            float x = (edge(lane) + edge(lane + 1)) / 2;
            float seed = seed(lane);
            float line = Mth.frac(4.726f * seed) - .5f;
            for (int j = 0; j <= steps; j++) {
                float t = j * travel / steps;
                float curl = Mth.sin(23 * t - 3 * time + seed * 9) * .5f
                    + Mth.sin(36.5f * t - 5 * time + seed * 24) * .29f
                    + Mth.sin(56 * t - 7 * time + 13 * x) * .16f;
                float white = Mth.clamp(peak[j] + air[j] * (.32f + .62f * strength + .315f * curl + .38f * line + .15f * x * x), 0, 1);
                int color = FastColor.ARGB32.lerp(white, water, 0xFFF5FCFF);
                int alpha = Math.round(Mth.clamp(95 + 35 * strength + 98 * white + air[j] * (51 * curl + 38 * line), 64, 245));
                int sheet = alpha << 24 | color & 0xFFFFFF;
                palette[lane * (steps + 1) + j] = air[j] < .5f ? FastColor.ARGB32.lerp(2 * air[j], key.lipColor(), sheet) : sheet;
            }
        }
        return palette;
    }

    private static float seed(int lane) {
        return Mth.frac(lane * .7264f + .328f);
    }

    private static float edge(int i) {
        float slip = i == 0 || i == LANES ? 0 : .29f * Mth.sin(i * 7.9f);
        return 2 * (i + slip) / LANES - 1;
    }
}
