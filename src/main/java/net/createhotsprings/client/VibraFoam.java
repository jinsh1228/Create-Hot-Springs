package net.createhotsprings.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Set;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;

/** Shared wave samples simulate the scattering of many sub-pixel bubbles without spawning each one. */
final class VibraFoam {
    private final float[] height = new float[17 * 17];
    private final int[] tint = new int[17 * 17];

    void draw(VertexConsumer out, PoseStack.Pose pose, TextureAtlasSprite sprite, int light,
              BlockPos cell, Set<BlockPos> area, float x, float y, float z, float time, int n) {
        boolean west = !area.contains(cell.west()), east = !area.contains(cell.east());
        boolean north = !area.contains(cell.north()), south = !area.contains(cell.south());
        float t = time * .15707963f;
        for (int i = 0; i <= n; i++) {
            for (int j = 0; j <= n; j++) {
                float u = (float)i / n, v = (float)j / n;
                float edge = Math.min(west ? u : 1, east ? 1-u : 1);
                edge = Math.min(edge, Math.min(north ? v : 1, south ? 1-v : 1));
                float a = x + u, b = z + v;
                // Bend crossing ripples around slow moving eddies; bright capillaries follow the crests.
                float swell = Mth.sin(a*7 + t + Mth.cos(b*6-t)) + Mth.cos(b*9 - t + Mth.sin(a*4+t));
                float ripple = Mth.sin(a*22 + b*11 + 2*t + swell*2) + Mth.cos(b*26 - a*13 - 3*t + swell);
                float fleck = Mth.sin(a*39 - b*31 + 4*t + ripple);
                float density = Mth.clamp(.62f + .14f*swell + .15f*ripple + .15f*fleck, .15f, 1);
                float fade = Mth.clamp(edge*3 + .22f*swell, 0, 1);
                int k = i*17+j;
                height[k] = y + .003f + fade * (.012f + .072f*density*density);
                int alpha = (int)(fade*(154 + 100*density));
                int shade = (int)(110 + density*139);
                tint[k] = alpha << 24 | shade << 16 | Math.min(255, shade+22) << 8 | Math.min(255, shade+22);
            }
        }
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                for (int c = 0; c < 4; c++) {
                    int p = i + (c >= 2 ? 1 : 0), q = j + (c == 1 || c == 2 ? 1 : 0);
                    int k = p*17+q;
                    float u = (float)p / n, v = (float)q / n;
                    out.addVertex(pose, x+u, height[k], z+v).setColor(tint[k])
                        .setUv(sprite.getU(u), sprite.getV(v)).setLight(light).setNormal(pose, 0, 1, 0);
                }
            }
        }
    }
}
