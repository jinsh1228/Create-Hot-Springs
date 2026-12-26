package net.createhotsprings.client;

import javax.annotation.Nullable;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.flow.FallCatch;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;

/**
 * The water of a fall that strikes the edge of the flume below it. The edge tears it: masses with ragged sides are thrown up and out from it, turn,
 * sway and fall apart among loose drops. They stand still and their texture runs, as in the tall falls of {@link StreamFall}.
 */
final class FallTear {
    private static final ResourceLocation MASS = CreateHotSprings.id("block/fall_mass");
    private static final ResourceLocation DROPS = CreateHotSprings.id("block/fall_drops");
    /** Blocks and seconds. */
    private static final float GRAVITY = 14;
    private static final float FASTEST = 9;
    /** Seconds in which the texture runs through once. */
    private static final float RUN = 1.6f;
    /** Seconds of a piece just over the edge, where the water turns over, and further down. */
    private static final float TURNING = .06f;
    private static final float FALLING = .2f;
    private static final float TURNED = .42f;
    private static final PoseStack.Pose PLAIN = new PoseStack().last();

    private FallTear() { }

    /** Adds what is torn at every edge to the fall, which leaves its flume towards -Z. */
    static void draw(Mesh out, FallCatch flume, Iterable<FallCatch.Spill> spills, int color) {
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        var mass = atlas.apply(MASS);
        var drops = atlas.apply(DROPS);
        int seed = 0;
        for (var spill : spills) {
            var edge = spill.edge();
            float length = (float) Math.hypot(edge.toAcross() - edge.fromAcross(), edge.toAway() - edge.fromAway());
            int masses = 2 + Math.round(length * 9);
            for (int i = 0; i < masses; i++) {
                ribbon(out, mass, flume.rim(), spill, (i + random(seed, 1)) / masses, seed++, color, false);
            }
            for (int i = 0; i < 1 + Math.round(length * 3); i++) {
                ribbon(out, drops, flume.rim(), spill, random(seed, 1), seed++, color, true);
            }
        }
    }

    /** Where to draw it. Its masses are full of gaps, through which what is drawn later has to be seen: it hides nothing. */
    @Nullable
    static VertexConsumer out(Level level, MultiBufferSource buffers, @Nullable FallCatch flume) {
        return flume == null || flume.held() ? null : ShaderWater.current(level, buffers);
    }

    private static float random(int seed, int of) {
        return Mth.frac(Mth.sin(seed * 12.9898f + of * 78.233f + 1.7f) * 43758.55f);
    }

    /** @param place where along the edge it comes from, from 0 to 1 */
    private static void ribbon(Mesh out, TextureAtlasSprite sprite, float rim, FallCatch.Spill spill, float place, int seed, int color, boolean loose) {
        var edge = spill.edge();
        float outAcross = edge.outAcross();
        float outAway = edge.outAway();
        float x = Mth.lerp(place, edge.fromAcross(), edge.toAcross());
        float away = Mth.lerp(place, edge.fromAway(), edge.toAway());
        // Some of it only slips over the edge, some is thrown well off it.
        float thrown = random(seed, 2);
        float off = (loose ? .9f : .25f) + 1.1f * thrown * thrown;
        float along = (random(seed, 3) - .5f) * (loose ? 1.6f : .9f);
        float rising = (loose ? 1.6f : .5f) + 1.5f * random(seed, 4);
        float start = (random(seed, 5) - .2f) * .12f;
        float phase = random(seed, 6) * Mth.TWO_PI;
        float turn = (random(seed, 7) - .5f) * 2.2f;
        float twist = (random(seed, 8) - .5f) * 3;
        float broad = loose ? .34f : .13f + .1f * random(seed, 9);
        float texture = random(seed, 10);
        boolean mirrored = random(seed, 11) < .5f;
        int light = (int) Mth.lerp(random(seed, 12), 214, 255);
        int tint = FastColor.ARGB32.lerp(.12f, FastColor.ARGB32.color(255, light, light, light), color);
        float height = rim - spill.bottom();
        float y = rim;
        float speed = rising;
        float time = 0;
        float[] before = null;
        float alphaBefore = 0;
        while (true) {
            float slowed = (1 - (float) Math.exp(-2.2f * time)) / 2.2f;
            float fallen = Math.max(0, rim - y);
            float free = Math.min(1, time * 2);
            float sway = free * (.07f * Mth.sin(time * 9 + phase) + .05f * Mth.sin(time * 17 + 2 * phase)) * (1 + .4f * Math.min(3, fallen));
            float outward = start + off * slowed + free * .05f * Mth.sin(time * 12 + 3 * phase);
            float aside = along * slowed + sway;
            float angle = turn + twist * Math.min(1.2f, time);
            float half = broad * (.7f + Math.min(1, fallen * .35f)) * (1 + .22f * free * Mth.sin(time * 14 + phase));
            // Across the ribbon: along the edge, turned about the way it falls.
            float dirX = -outAway * Mth.cos(angle) + outAcross * Mth.sin(angle);
            float dirAway = outAcross * Mth.cos(angle) + outAway * Mth.sin(angle);
            float midX = x + outAcross * outward - outAway * aside;
            float midAway = away + outAway * outward + outAcross * aside;
            // Bent along its middle, so that from no side it shrinks to a line.
            float bend = loose ? 0 : .4f * half;
            float[] now = { midX - dirX * half, -(midAway - dirAway * half), midX - dirAway * bend, -(midAway + dirX * bend),
                midX + dirX * half, -(midAway + dirAway * half), y };
            float alpha = (loose ? .95f : .92f - .2f * Math.min(1, fallen / 4)) * Math.min(1, .45f + time * 5)
                * Mth.lerp(Mth.clamp((height - fallen) / .8f, 0, 1), .55f, 1);
            if (before != null) {
                float step = time < TURNED + 1e-3f ? TURNING : FALLING;
                float v0 = Mth.frac(texture);
                float v1 = v0 + step / RUN;
                texture = v1;
                if (v1 > 1) {
                    // The picture goes on at its other end.
                    v0 -= v1 - 1;
                    v1 = 1;
                }
                half(out, sprite, before, now, 0, mirrored ? 1 : 0, v0, v1, FallLip.faded(tint, alphaBefore), FallLip.faded(tint, alpha));
                half(out, sprite, before, now, 2, mirrored ? 1 : 0, v0, v1, FallLip.faded(tint, alphaBefore), FallLip.faded(tint, alpha));
            }
            if (y <= spill.bottom()) {
                return;
            }
            before = now;
            alphaBefore = alpha;
            float step = time < TURNED - 1e-3f ? TURNING : FALLING;
            float next = Math.max(-FASTEST, speed - GRAVITY * step);
            float to = y + (speed + next) / 2 * step;
            if (to < spill.bottom()) {
                step *= (y - spill.bottom()) / (y - to);
                to = spill.bottom();
            }
            y = to;
            speed = next;
            time += step;
        }
    }

    /** One half of a piece, from either side. */
    private static void half(Mesh out, TextureAtlasSprite sprite, float[] a, float[] b, int from, int mirrored, float v0, float v1, int colorA, int colorB) {
        float u0 = sprite.getU(Math.abs(mirrored - from / 4f));
        float u1 = sprite.getU(Math.abs(mirrored - (from + 2) / 4f));
        float top = sprite.getV(Mth.lerp(v0, .002f, .998f));
        float bottom = sprite.getV(Mth.lerp(v1, .002f, .998f));
        for (int side = 0; side < 2; side++) {
            for (int i = 0; i < 4; i++) {
                int corner = side == 0 ? i : 3 - i;
                boolean lower = corner >= 2;
                boolean right = corner == 1 || corner == 2;
                var at = lower ? b : a;
                int place = from + (right ? 2 : 0);
                out.addVertex(PLAIN, at[place], at[6], at[place + 1]).setColor(lower ? colorB : colorA).setUv(right ? u1 : u0, lower ? bottom : top)
                    .setNormal(PLAIN, 0, 1, 0);
            }
        }
    }
}
