package net.createhotsprings.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL30;

/**
 * The water of baths, flumes and spouts while a shader pack is in use. A pack draws what block entities show with the program of solid blocks,
 * in which thin colour over a floor is lost: a bath looks empty. So it is collected here and handed to the pack's own program for water,
 * marked as water, right before the water of the level is drawn. White water goes through the same program unmarked and with even light.
 */
public final class ShaderWater {
    /** Standing and running water: waves, reflections and depth as the pack gives the sea. */
    static final Batch SURFACE = new Batch("hot_spring_shader_surface", VertexFormat.Mode.QUADS, RenderStateShard.COLOR_DEPTH_WRITE, true);
    /** What the minerals have left on wood and stone. */
    private static final Batch CRUST = new Batch("hot_spring_shader_crust", VertexFormat.Mode.QUADS, RenderStateShard.COLOR_WRITE, false);
    /** The sheets that make baths cloudy, where the bottom is still to be seen. */
    static final Batch HAZE = new Batch("hot_spring_shader_haze", VertexFormat.Mode.QUADS, RenderStateShard.COLOR_WRITE, false);
    /** The colour of cloudy water, laid just over its surface for a pack for which {@link ShaderPacks#paintsWater} holds. */
    static final Batch SKIN = new Batch("hot_spring_shader_skin", VertexFormat.Mode.QUADS, RenderStateShard.COLOR_WRITE, false);
    /** Water that falls. */
    static final Batch FALLING = new Batch("hot_spring_shader_falling", VertexFormat.Mode.TRIANGLES, RenderStateShard.COLOR_DEPTH_WRITE, false);
    /** Foam, drawn after all water and without depth, as its layers lie over one another. */
    static final Batch FOAM = new Batch("hot_spring_shader_foam", VertexFormat.Mode.TRIANGLES, RenderStateShard.COLOR_WRITE, false);
    /** Takes what is not to be drawn. */
    private static final VertexConsumer NOTHING = new Nothing();

    private static final Vector3f UP = new Vector3f(0, 1, 0);

    /** How much hardly cloudy water hides of its bed at most, under the surface with its own colour and gleam. */
    private static final float VEIL = .6f;
    /** The sun shines on it as on white stone. */
    private static final int DULL = 0xFFB4B4B4;

    private static boolean hasCurrent;

    private ShaderWater() { }

    /** Where to put a surface of water that belongs to a level. */
    static VertexConsumer surface(Level level, MultiBufferSource buffers) {
        return out(level, buffers, SURFACE.layer(RayWater.PLAIN));
    }

    /** Where to put falling water that belongs to a level. */
    static VertexConsumer falling(Level level, MultiBufferSource buffers) {
        return out(level, buffers, FALLING);
    }

    static VertexConsumer current(Level level, MultiBufferSource buffers) {
        if (level == Minecraft.getInstance().level && !ShaderPacks.active()) {
            return WorldWater.current();
        }
        var current = out(level, buffers, SKIN);
        if (current == SKIN) {
            hasCurrent = true;
        }
        return current;
    }

    static VertexConsumer crust(Level level, MultiBufferSource buffers) {
        return level != Minecraft.getInstance().level || !ShaderPacks.active() ? BathSpoutRenderer.translucent(buffers)
            : ShaderPacks.shadows() ? NOTHING : CRUST;
    }

    private static VertexConsumer out(Level level, MultiBufferSource buffers, Batch batch) {
        if (level != Minecraft.getInstance().level) {
            return BathSpoutRenderer.translucent(buffers);
        }
        if (!ShaderPacks.active()) {
            return WorldWater.running();
        }
        // Water lets the sun through.
        return ShaderPacks.shadows() ? NOTHING : batch;
    }

    static void finishFalling() {
        if (ShaderPacks.active()) {
            FALLING.draw();
            SKIN.draw();
        } else {
            WorldWater.draw();
        }
    }

    static VertexConsumer foam(MultiBufferSource buffers) {
        return ShaderPacks.active() ? FOAM.layer(RayWater.PLAIN) : buffers.getBuffer(StreamFoot.LAYER);
    }

    static void finishFoam(MultiBufferSource.BufferSource buffers) {
        if (ShaderPacks.active()) {
            FOAM.draw();
        } else {
            buffers.endBatch(StreamFoot.LAYER);
        }
    }

    /** Called before the translucent blocks of the level are drawn, so that glass before a bath is laid over it. */
    public static void draw() {
        if (ShaderPacks.active() && !ShaderPacks.shadows()) {
            CRUST.draw();
            HAZE.draw();
            SURFACE.draw();
            SKIN.draw();
            FALLING.draw();
        }
    }

    /** How high over the water the veil lies: above the highest of the waves of the packs that paint water. */
    static final float VEIL_RISE = .07f;

    /** The opacity of the veil for water of an opacity, both from 0 to 255. Clear water has none, and the thickest keeps a gleam of the pack's. */
    static int veilAlpha(int opacity) {
        return Math.round(255 * Mth.clamp(opacity / 255f - .25f, 0, .75f));
    }

    private static final Thinned THINNED = new Thinned();

    /** Films of water fainter by half and nearly white, for a pack for which {@link ShaderPacks#stainsGlass} holds. */
    static VertexConsumer films(VertexConsumer out) {
        if (!ShaderPacks.stainsGlass()) {
            return out;
        }
        THINNED.out = out;
        return THINNED;
    }

    private static final class Thinned implements VertexConsumer {
        private VertexConsumer out;

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            out.addVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            out.setColor(pale(red), pale(green), pale(blue), alpha / 2);
            return this;
        }

        /** Three parts in four of the way to white: such a pack stains by the colour however faint the film is. */
        private static int pale(int part) {
            return (part + 3 * 255) / 4;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            out.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            out.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            out.setUv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            out.setNormal(x, y, z);
            return this;
        }
    }

    /**
     * How far one can see into water of a colour, in blocks. The packs colour all water much alike and see to the ground, so what makes a
     * hot spring cloudy is a body of its colour below the surface, and nothing shows further down than this.
     */
    static float clearness(int color) {
        float clear = 1 - (color >>> 24) / 255f;
        return clear > .6f ? Float.POSITIVE_INFINITY : cloudDepth(color >>> 24);
    }

    /** The same for water of any opacity, from 0 to 255. */
    static float cloudDepth(int alpha) {
        // The packs let the water heave, and it may not sink below the clouds.
        return .15f + 2.6f * Mth.square((1 - alpha / 255f) / .6f);
    }

    /** One block of the cloudy body, a little lighter or darker by place, as if the minerals drifted in it. */
    static void body(Matrix4f matrix, VertexConsumer out, TextureAtlasSprite sprite, BlockPos cell, float x, float y, float z, int color, int light) {
        for (int i = 0; i < 4; i++) {
            body(matrix, out, sprite, cell, i, x, y, z, color, light);
        }
    }

    /** How much the clouds in a river may hide under a pack for which {@link ShaderPacks#glaresUnderWater} holds. */
    static float veil(int opacity) {
        return Mth.lerp(thick(opacity), VEIL, 1);
    }

    /** The colour of the clouds for such a pack. The thickest are as bright as those of a lake, into which they pass over. */
    static int dull(int color, int opacity) {
        return FastColor.ARGB32.lerp(thick(opacity), FastColor.ARGB32.multiply(0xFF000000 | color, DULL), 0xFF000000 | color);
    }

    private static float thick(int opacity) {
        return Math.min(1, Haze.cover(opacity) / .75f);
    }

    /** One corner of it: north-west, south-west, south-east and north-east. */
    static void body(Matrix4f matrix, VertexConsumer out, TextureAtlasSprite sprite, BlockPos cell, int corner, float x, float y, float z, int color,
        int light) {
        int dx = corner >> 1;
        int dz = corner == 1 || corner == 2 ? 1 : 0;
        double drift = StreamFilm.noise((cell.getX() + dx) * .37, cell.getY(), (cell.getZ() + dz) * .37);
        int tint = FastColor.ARGB32.lerp((float) drift * .22f, 0xFF000000 | color, 0xFFFFFFFF);
        Mesh.vertex(matrix, out, x + dx, y, z + dz, tint, sprite.getU(dx), sprite.getV(dz), light, UP);
    }

    /** Gathers the corners of a quad. Every vertex has to end with its normal. */
    private abstract static class Quads implements VertexConsumer {
        private final float[] at = new float[4 * 8];
        private final int[] colors = new int[4];
        private final int[] lights = new int[4];
        private int count;

        abstract void quad();

        private FaintSprites.Fading last;

        /** Lets the texture fade in place of the vertices. Returns whether anything is left to see. */
        boolean fade() {
            int alpha = (colors[0] >>> 24) + (colors[1] >>> 24) + (colors[2] >>> 24) + (colors[3] >>> 24);
            float u = (at[3] + at[11] + at[19] + at[27]) / 4;
            float v = (at[4] + at[12] + at[20] + at[28]) / 4;
            if (last == null || !last.holds(u, v)) {
                last = null;
                for (var fading : FaintSprites.all()) {
                    if (fading.holds(u, v)) {
                        last = fading;
                        break;
                    }
                }
            }
            if (last == null) {
                return alpha > 0;
            }
            var step = last.at(alpha / 1020f);
            if (step == null) {
                return false;
            }
            for (int i = 0; i < 4; i++) {
                at[i * 8 + 3] = last.u(step, at[i * 8 + 3]);
                at[i * 8 + 4] = last.v(step, at[i * 8 + 4]);
            }
            solid();
            return true;
        }

        /** Nothing is left to the opacity of the vertices, which many packs take for the shade in a corner between blocks. */
        void solid() {
            for (int i = 0; i < 4; i++) {
                colors[i] |= 0xFF000000;
            }
        }

        void restart() {
            count = 0;
        }

        boolean visible() {
            return (colors[0] | colors[1] | colors[2] | colors[3]) >>> 24 != 0;
        }

        void corners(VertexConsumer out) {
            for (int i = 0; i < 4; i++) {
                int k = i * 8;
                out.addVertex(at[k], at[k + 1], at[k + 2], colors[i], at[k + 3], at[k + 4],
                    net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, lights[i], at[k + 5], at[k + 6], at[k + 7]);
            }
        }

        /** Iris lights each quad by the way it faces, which turns the strands of a fall into planks. Triangles keep the light they are given. */
        void evenly(VertexConsumer out, Vector3f facing) {
            for (int i : TWO) {
                int k = i * 8;
                out.addVertex(at[k], at[k + 1], at[k + 2], colors[i], at[k + 3], at[k + 4],
                    net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, lights[i], facing.x, facing.y, facing.z);
            }
        }

        /** The same vapour at full strength, of which only the outline matters. */
        void mark(VertexConsumer out) {
            float full = Vapour.toFull((at[4] + at[12] + at[20] + at[28]) / 4);
            if (full > .89f) {
                // Hardly to be seen, but the pack would darken what is behind it.
                return;
            }
            for (int i = 0; i < 4; i++) {
                int k = i * 8;
                out.addVertex(at[k], at[k + 1], at[k + 2]).setUv(at[k + 3], at[k + 4] + full).setColor(-1).setLight(lights[i]);
            }
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            put(count++, 0, x, y, z);
            return this;
        }

        private void put(int vertex, int offset, float a, float b, float c) {
            int i = vertex * 8 + offset;
            at[i] = a;
            at[i + 1] = b;
            at[i + 2] = c;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            colors[count - 1] = alpha << 24 | red << 16 | green << 8 | blue;
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            at[(count - 1) * 8 + 3] = u;
            at[(count - 1) * 8 + 4] = v;
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            lights[count - 1] = u & 0xFFFF | v << 16;
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            put(count - 1, 5, x, y, z);
            if (count == 4) {
                count = 0;
                quad();
            }
            return this;
        }
    }

    private static final int[] TWO = {0, 1, 2, 0, 2, 3};

    /** Turns quads into evenly lit triangles. */
    static VertexConsumer even(VertexConsumer out) {
        return new Quads() {
            @Override
            void quad() {
                if (fade()) {
                    evenly(out, UP);
                }
            }
        };
    }

    /** Turns quads of vapour, which end each vertex with its light, into evenly lit triangles, and marks where they are. */
    static VertexConsumer lit(VertexConsumer out, VertexConsumer depth) {
        return new Quads() {
            @Override
            public VertexConsumer setUv2(int u, int v) {
                super.setUv2(u, v);
                return setNormal(0, 1, 0);
            }

            @Override
            void quad() {
                evenly(out, UP);
                if (depth != null) {
                    mark(depth);
                }
            }
        };
    }

    /** Lets the texture of quads fade in place of their vertices. */
    static VertexConsumer faint(VertexConsumer out) {
        return new Quads() {
            @Override
            void quad() {
                if (fade()) {
                    corners(out);
                }
            }
        };
    }

    /** Ray keeps the surface normal and the layers behind water in the other targets. */
    static void overlay(boolean drawing) {
        for (int target = 1; target <= 3; target++) {
            GL30.glColorMaski(target, !drawing, !drawing, !drawing, !drawing);
        }
    }

    /** Collects quads and gives them to the pack in one go. */
    static final class Batch extends Quads {
        private final ByteBufferBuilder bytes = new ByteBufferBuilder(65536);
        private final RenderType type;
        private final boolean water;
        private byte layer;
        private boolean tinted;
        private boolean colorOnly;
        private BufferBuilder builder;
        private Vector3f facing = UP;

        Batch(String name, VertexFormat.Mode mode, RenderStateShard.WriteMaskStateShard writes, boolean water) {
            this.water = water;
            type = RenderType.create(name, DefaultVertexFormat.BLOCK, mode, 65536, false, false, RenderType.CompositeState.builder()
                .setShaderState(RenderStateShard.RENDERTYPE_TRANSLUCENT_SHADER)
                .setTextureState(RenderStateShard.BLOCK_SHEET_MIPPED)
                .setLightmapState(RenderStateShard.LIGHTMAP)
                .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                .setWriteMaskState(writes)
                .createCompositeState(false));
        }

        Batch layer(byte value) {
            if (layer != value) {
                layer = value;
                if (builder != null) {
                    mark();
                }
            }
            return this;
        }

        private void mark() {
            if (water || this == FOAM && colorOnly) {
                tinted = ShaderPacks.markWater(builder, this == FOAM, layer);
            }
        }

        void draw() {
            restart();
            if (this == SKIN && hasCurrent) {
                FaintSprites.keepMoving(ChannelRenderer.FLOW);
                hasCurrent = false;
            }
            if (builder == null) {
                return;
            }
            var mesh = builder.build();
            builder = null;
            if (mesh != null) {
                if (colorOnly) {
                    overlay(true);
                    try {
                        type.draw(mesh);
                    } finally {
                        overlay(false);
                    }
                } else {
                    type.draw(mesh);
                }
            }
        }

        @Override
        void quad() {
            if (builder == null) {
                colorOnly = (this == FOAM || this == SKIN) && ShaderPacks.rayOverlay();
            }
            // Ray reads vertex opacity directly, so the edges of foam can fade across each quad.
            if (water || colorOnly ? !visible() : !fade()) {
                return;
            }
            if (builder == null) {
                builder = new BufferBuilder(bytes, type.mode(), type.format());
                var mc = Minecraft.getInstance();
                facing = ShaderPacks.facing(mc.level, mc.getTimer().getGameTimeDeltaPartialTick(false));
                mark();
            }
            if (water && !tinted) {
                solid();
            }
            if (type.mode() == VertexFormat.Mode.QUADS) {
                corners(builder);
            } else {
                evenly(builder, facing);
            }
        }
    }

    private static final class Nothing implements VertexConsumer {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }
    }
}
