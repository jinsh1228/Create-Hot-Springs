package net.createhotsprings.client;

import java.util.Arrays;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;

/** Vertices that stay the same from frame to frame, kept in the space of their block. The light is given when they are drawn, or stored per vertex. */
final class Mesh implements VertexConsumer {
    private static final int STRIDE = 8;
    private static final Vector3f AT = new Vector3f();
    private static final Vector3f NORMAL = new Vector3f();

    private float[] values = new float[64 * STRIDE];
    private int[] colors = new int[64];
    private int[] lights;
    private int count;

    @Override
    public VertexConsumer addVertex(float x, float y, float z) {
        if (count == colors.length) {
            int nextSize = count * 2;
            colors = Arrays.copyOf(colors, nextSize);
            values = Arrays.copyOf(values, nextSize * STRIDE);
            if (lights != null) {
                lights = Arrays.copyOf(lights, nextSize);
            }
        }
        put(0, x, y, z);
        count++;
        return this;
    }

    private void put(int offset, float a, float b, float c) {
        int at = count * STRIDE + offset;
        values[at] = a;
        values[at + 1] = b;
        values[at + 2] = c;
    }

    @Override
    public VertexConsumer setColor(int red, int green, int blue, int alpha) {
        colors[count - 1] = alpha << 24 | red << 16 | green << 8 | blue;
        return this;
    }

    @Override
    public VertexConsumer setUv(float u, float v) {
        int at = (count - 1) * STRIDE;
        values[at + 3] = u;
        values[at + 4] = v;
        return this;
    }

    @Override
    public VertexConsumer setUv1(int u, int v) {
        return this;
    }

    @Override
    public VertexConsumer setUv2(int u, int v) {
        if (lights == null) {
            lights = new int[colors.length];
        }
        lights[count - 1] = u & 0xFFFF | v << 16;
        return this;
    }

    @Override
    public VertexConsumer setNormal(float x, float y, float z) {
        int at = (count - 1) * STRIDE;
        values[at + 5] = x;
        values[at + 6] = y;
        values[at + 7] = z;
        return this;
    }

    /** Empty again, keeping its room. */
    void clear() {
        count = 0;
    }

    boolean isEmpty() {
        return count == 0;
    }

    int quads() {
        return count / 4;
    }

    /** The corners of a quad one after the other, each as {@link FallCut} lays it out. */
    float[] quad(int index) {
        var corners = new float[4 * FallCut.SIZE];
        for (int i = 0; i < 4; i++) {
            int from = index * 4 + i;
            int to = i * FallCut.SIZE;
            System.arraycopy(values, from * STRIDE, corners, to, STRIDE);
            for (int part = 0; part < 4; part++) {
                corners[to + STRIDE + part] = colors[from] >>> 24 - 8 * part & 255;
            }
        }
        return corners;
    }

    /** A convex polygon, as quads that share its first corner. */
    void add(float[] corners) {
        int last = corners.length / FallCut.SIZE - 1;
        for (int i = 1; i < last; i += 2) {
            corner(corners, 0);
            corner(corners, i);
            corner(corners, i + 1);
            corner(corners, Math.min(i + 2, last));
        }
    }

    private void corner(float[] corners, int index) {
        int at = index * FallCut.SIZE;
        addVertex(corners[at], corners[at + 1], corners[at + 2]);
        System.arraycopy(corners, at + 3, values, (count - 1) * STRIDE + 3, STRIDE - 3);
        for (int part = 0; part < 4; part++) {
            colors[count - 1] = colors[count - 1] << 8 | Math.round(corners[at + STRIDE + part]);
        }
    }

    void drawLit(PoseStack.Pose pose, VertexConsumer out) {
        drawInternal(pose, out, 0, null, true);
    }

    void draw(PoseStack.Pose pose, VertexConsumer out, int light) {
        drawInternal(pose, out, light, null, false);
    }

    void draw(PoseStack.Pose pose, VertexConsumer out, int light, int[] palette) {
        drawInternal(pose, out, light, palette, false);
    }

    private void drawInternal(PoseStack.Pose pose, VertexConsumer out, int light, int[] palette, boolean useStoredLights) {
        if (count == 0) {
            return;
        }
        var matrix = pose.pose();
        boolean perVertexLight = useStoredLights && lights != null;
        if ((matrix.properties() & Matrix4fc.PROPERTY_TRANSLATION) != 0) {
            float tx = matrix.m30();
            float ty = matrix.m31();
            float tz = matrix.m32();
            for (int i = 0, at = 0; i < count; i++, at += STRIDE) {
                int color = palette == null ? colors[i] : palette[colors[i] & 0xFFFFFF];
                int vertexLight = perVertexLight ? lights[i] : light;
                out.addVertex(values[at] + tx, values[at + 1] + ty, values[at + 2] + tz, color, values[at + 3], values[at + 4],
                    OverlayTexture.NO_OVERLAY, vertexLight, values[at + 5], values[at + 6], values[at + 7]);
            }
            return;
        }
        float nx = Float.NaN;
        float ny = 0;
        float nz = 0;
        for (int i = 0, at = 0; i < count; i++, at += STRIDE) {
            if (values[at + 5] != nx || values[at + 6] != ny || values[at + 7] != nz) {
                nx = values[at + 5];
                ny = values[at + 6];
                nz = values[at + 7];
                pose.transformNormal(nx, ny, nz, NORMAL);
            }
            int color = palette == null ? colors[i] : palette[colors[i] & 0xFFFFFF];
            int vertexLight = perVertexLight ? lights[i] : light;
            matrix.transformPosition(values[at], values[at + 1], values[at + 2], AT);
            out.addVertex(AT.x(), AT.y(), AT.z(), color, values[at + 3], values[at + 4], OverlayTexture.NO_OVERLAY, vertexLight,
                NORMAL.x(), NORMAL.y(), NORMAL.z());
        }
    }

    /** One vertex in a single call, which the game writes straight into its buffer. Only on the render thread. */
    static void vertex(Matrix4f matrix, VertexConsumer out, float x, float y, float z, int color, float u, float v, int light, Vector3f normal) {
        if ((matrix.properties() & Matrix4fc.PROPERTY_TRANSLATION) != 0) {
            out.addVertex(x + matrix.m30(), y + matrix.m31(), z + matrix.m32(), color, u, v, OverlayTexture.NO_OVERLAY, light,
                normal.x(), normal.y(), normal.z());
            return;
        }
        matrix.transformPosition(x, y, z, AT);
        out.addVertex(AT.x(), AT.y(), AT.z(), color, u, v, OverlayTexture.NO_OVERLAY, light, normal.x(), normal.y(), normal.z());
    }
}
