package net.createhotsprings.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongFunction;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.createhotsprings.river.FallFan;
import net.createhotsprings.river.StreamChunk;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.model.pipeline.VertexConsumerWrapper;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL20;

/**
 * The water of the falls. Its film, strands and ribbons lie over one another and over the river and are partly clear, so they may not write any depth while
 * they are drawn, or each would cut what is drawn later behind it out of the picture. No layer of the chunk meshes allows that, so every chunk with a fall
 * has a mesh of its own here, drawn before all other water and again on it, see {@link BehindWater}.
 * It is built again only when the water around it, a block or the light has changed.
 */
final class FallCurtains {
    private static final RenderType LAYER = RenderType.create("hot_spring_fall", DefaultVertexFormat.BLOCK, VertexFormat.Mode.QUADS, 1536, false, false,
        RenderType.CompositeState.builder()
            .setShaderState(RenderStateShard.RENDERTYPE_TRANSLUCENT_SHADER)
            .setTextureState(RenderStateShard.BLOCK_SHEET_MIPPED)
            .setLightmapState(RenderStateShard.LIGHTMAP)
            .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
            .setOutputState(RenderStateShard.TRANSLUCENT_TARGET)
            .setWriteMaskState(RenderStateShard.COLOR_WRITE)
            .setCullState(RenderStateShard.NO_CULL)
            .createCompositeState(false));
    /** The dense parts of the finished falls, which hide the white water, spray and steam of others behind them. */
    private static final RenderType DEPTH = RenderType.create("hot_spring_fall_depth", DefaultVertexFormat.BLOCK, VertexFormat.Mode.QUADS, 1536, false,
        false, RenderType.CompositeState.builder()
            .setShaderState(RenderStateShard.RENDERTYPE_CUTOUT_MIPPED_SHADER)
            .setTextureState(RenderStateShard.BLOCK_SHEET_MIPPED)
            .setLightmapState(RenderStateShard.LIGHTMAP)
            .setOutputState(RenderStateShard.TRANSLUCENT_TARGET)
            .setWriteMaskState(RenderStateShard.DEPTH_WRITE)
            .setCullState(RenderStateShard.NO_CULL)
            .createCompositeState(false));
    /**
     * A fall hides only what is this many times as far away as itself, or its strands would cut jagged edges into the white water at its own foot.
     */
    private static final float BEHIND = 1.12f;
    /** Chunks worked on at the same time at most. */
    private static final int AT_ONCE = 4;

    /** What a fall looks like depends on the water of the chunks around it. */
    @FunctionalInterface
    interface Colors {
        int at(BlockPos pos);
    }

    private record Curtain(VertexBuffer mesh, VertexBuffer solid, BlockPos origin, AABB box) {
        void close() {
            mesh.close();
            solid.close();
        }
    }

    /** A finished mesh on its way from the thread that built it to the graphics card. */
    private record Built(ByteBufferBuilder bytes, ByteBufferBuilder more, MeshData mesh, MeshData solid, BlockPos origin, AABB box,
            List<StreamChunk.Water> ordinary) {
        void close() {
            if (mesh != null) {
                mesh.close();
            }
            if (solid != null) {
                solid.close();
            }
            bytes.close();
            more.close();
        }

        Curtain upload() {
            if (mesh == null || solid == null) {
                close();
                return null;
            }
            // Uploading closes the data, and what held it can go then.
            var curtain = new Curtain(FallCurtains.upload(mesh), FallCurtains.upload(solid), origin, box);
            bytes.close();
            more.close();
            return curtain;
        }
    }

    /** Water as clear as that of a river hides what lies behind it as well as white water does; only what has nearly faded does not. */
    private static final class Hiding extends VertexConsumerWrapper {
        private static final int FADED = 64;

        Hiding(VertexConsumer parent) {
            super(parent);
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            parent.setColor(red, green, blue, alpha < FADED ? 0 : 255);
            return this;
        }
    }

    private static final Map<Long, Curtain> CURTAINS = new HashMap<>();
    private static final Map<Long, CompletableFuture<Built>> BUILDING = new HashMap<>();
    /** Chunks whose falls have to be built again. Also filled by the threads that build chunk meshes. */
    private static final Set<Long> CHANGED = ConcurrentHashMap.newKeySet();

    /** Whether the meshes are made for a shader pack. */
    private static boolean packs;
    private static int cachedProgramId = -1;
    private static int cachedNormalsLoc = -1;

    private FallCurtains() { }

    /** The falls of a chunk may look different now. */
    static void changed(long chunk) {
        CHANGED.add(chunk);
    }

    /** The water of a chunk has come or gone. */
    static void changedAround(ChunkPos pos) {
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                changed(ChunkPos.asLong(pos.x + x, pos.z + z));
            }
        }
    }

    static void clear() {
        CURTAINS.values().forEach(Curtain::close);
        CURTAINS.clear();
        BUILDING.values().forEach(building -> building.thenAccept(Built::close));
        BUILDING.clear();
        CHANGED.clear();
    }

    /**
     * Has what changed built by other threads and takes over what they have finished; until then the old mesh stays. The falls of a chunk are
     * looked up by its key and empty where it is not loaded.
     */
    static void update(ClientLevel level, LongFunction<List<StreamChunk.Water>> falls, FallFan.Columns columns, Colors colors) {
        if (packs != ShaderPacks.active()) {
            // The meshes hold what the programs of a shader pack read, or do not.
            var known = new java.util.HashSet<>(CURTAINS.keySet());
            known.addAll(BUILDING.keySet());
            known.addAll(CHANGED);
            clear();
            CHANGED.addAll(known);
            packs = !packs;
        }
        boolean even = packs;
        for (var each = BUILDING.entrySet().iterator(); each.hasNext();) {
            var building = each.next();
            if (building.getValue().isDone()) {
                each.remove();
                var built = building.getValue().join();
                replace(building.getKey(), built.upload());
                OrdinaryFalls.drawn(level, building.getKey(), built.ordinary);
            }
        }
        for (var each = CHANGED.iterator(); each.hasNext() && BUILDING.size() < AT_ONCE;) {
            long key = each.next();
            if (BUILDING.containsKey(key)) {
                continue;
            }
            var here = falls.apply(key);
            if (!here.isEmpty() && !lit(level, new ChunkPos(key), here.getFirst().surface())) {
                continue;
            }
            each.remove();
            if (here.isEmpty()) {
                replace(key, null);
                OrdinaryFalls.drawn(level, key, List.of());
            } else {
                // As they are now, however far the water runs on in the meantime.
                var ordinary = OrdinaryFalls.fans();
                BUILDING.put(key, CompletableFuture.supplyAsync(() -> build(level, new ChunkPos(key), here, columns, ordinary, colors, even),
                    Util.backgroundExecutor()));
            }
        }
    }

    /** Whether the light of a chunk has arrived, which comes after its blocks. Until then a fall would stand there black. */
    private static boolean lit(ClientLevel level, ChunkPos chunk, int y) {
        return level.getLightEngine().lightOnInSection(SectionPos.of(chunk, SectionPos.blockToSectionCoord(y)));
    }

    private static void replace(long key, Curtain curtain) {
        var old = curtain == null ? CURTAINS.remove(key) : CURTAINS.put(key, curtain);
        if (old != null) {
            old.close();
        }
    }

    private static Built build(ClientLevel level, ChunkPos chunk, List<StreamChunk.Water> here, FallFan.Columns columns,
            FallFan.Falls ordinary, Colors colors, boolean even) {
        int low = here.stream().mapToInt(StreamChunk.Water::surface).min().orElseThrow();
        int high = here.stream().mapToInt(StreamChunk.Water::top).max().orElseThrow();
        var origin = new BlockPos(chunk.getMinBlockX(), low, chunk.getMinBlockZ());
        var fans = new FallFan.Falls(columns);
        var bytes = new ByteBufferBuilder(LAYER.bufferSize());
        var more = new ByteBufferBuilder(DEPTH.bufferSize());
        try {
            var mesh = new BufferBuilder(bytes, even ? VertexFormat.Mode.TRIANGLES : LAYER.mode(), LAYER.format());
            var out = even ? ShaderWater.even(mesh) : mesh;
            var solid = new BufferBuilder(more, DEPTH.mode(), DEPTH.format());
            var hiding = new Hiding(even ? ShaderWater.faint(solid) : solid);
            var pose = new PoseStack();
            var drawn = new ArrayList<StreamChunk.Water>();
            for (var fall : here) {
                int x = chunk.getBlockX(fall.x());
                int z = chunk.getBlockZ(fall.z());
                if (fall.reach() == OrdinaryFalls.NO_REACH) {
                    drawn.add(fall);
                    StreamFall.tear(level, pose, out, hiding, origin, ordinary, x, z, fall, OrdinaryFalls.color(level, x, z, fall), even);
                    continue;
                }
                StreamFall.tear(level, pose, out, hiding, origin, fans, x, z, fall, colors.at(new BlockPos(x, fall.surface(), z)), even);
            }
            float wide = FallFan.WIDEST + 6;
            var box = new AABB(origin.getX() - wide, low, origin.getZ() - wide, origin.getX() + 16 + wide, high + 1, origin.getZ() + 16 + wide);
            return new Built(bytes, more, mesh.build(), solid.build(), origin, box, drawn);
        } catch (RuntimeException e) {
            bytes.close();
            more.close();
            throw e;
        }
    }

    private static VertexBuffer upload(MeshData data) {
        var mesh = new VertexBuffer(VertexBuffer.Usage.STATIC);
        mesh.bind();
        mesh.upload(data);
        VertexBuffer.unbind();
        return mesh;
    }

    /** Whether any fall is in the picture. */
    static boolean seen(RenderLevelStageEvent event) {
        return !CURTAINS.isEmpty() && !inSight(event).isEmpty();
    }

    /** The falls in the picture, the furthest first. */
    private static List<Curtain> inSight(RenderLevelStageEvent event) {
        var eye = event.getCamera().getPosition();
        double range = Minecraft.getInstance().gameRenderer.getRenderDistance() + SectionPos.SECTION_SIZE;
        return CURTAINS.values().stream()
            .filter(curtain -> event.getFrustum().isVisible(curtain.box) && curtain.box.distanceToSqr(eye) <= range * range)
            .sorted(Comparator.comparingDouble((Curtain curtain) -> curtain.box.getCenter().distanceToSqr(eye)).reversed()).toList();
    }

    static void draw(RenderLevelStageEvent event) {
        draw(event, LAYER);
    }

    /** Has the falls hide what is drawn after them. */
    static void hide(RenderLevelStageEvent event) {
        draw(event, DEPTH);
    }

    private static void draw(RenderLevelStageEvent event, RenderType layer) {
        var seen = CURTAINS.isEmpty() ? List.<Curtain>of() : inSight(event);
        if (!seen.isEmpty()) {
            StreamFall.keepMoving();
            draw(event, seen, layer, event.getCamera().getPosition());
            VertexBuffer.unbind();
        }
    }

    /** Turns what faces up the way the pack in use lights evenly, as seen by the camera. */
    private static float[] turned(RenderLevelStageEvent event) {
        var way = ShaderPacks.facing(Minecraft.getInstance().level, event.getPartialTick().getGameTimeDeltaPartialTick(false));
        event.getModelViewMatrix().transformDirection(way);
        return new float[] {0, 0, 0, way.x, way.y, way.z, 0, 0, 0};
    }

    private static void draw(RenderLevelStageEvent event, List<Curtain> seen, RenderType layer, Vec3 eye) {
        layer.setupRenderState();
        // Larger about the eye, a fall stands at the same place of the screen, but further away.
        var view = layer == DEPTH ? new Matrix4f(event.getModelViewMatrix()).scale(BEHIND) : event.getModelViewMatrix();
        var shader = RenderSystem.getShader();
        // The meshes are kept while the sun moves on, so where the light depends on it they are turned as they are drawn.
        float[] facing = layer == LAYER && ShaderPacks.turnsFaces() ? turned(event) : null;
        for (var curtain : seen) {
            var origin = curtain.origin;
            if (shader.CHUNK_OFFSET != null) {
                shader.CHUNK_OFFSET.set((float) (origin.getX() - eye.x), (float) (origin.getY() - eye.y), (float) (origin.getZ() - eye.z));
            }
            var mesh = layer == DEPTH ? curtain.solid : curtain.mesh;
            mesh.bind();
            if (facing == null) {
                mesh.drawWithShader(view, event.getProjectionMatrix(), shader);
                continue;
            }
            shader.setDefaultUniforms(VertexFormat.Mode.TRIANGLES, view, event.getProjectionMatrix(), Minecraft.getInstance().getWindow());
            shader.apply();
            // All of these meshes face up, whichever way that is said to be.
            if (shader.getId() != cachedProgramId) {
                cachedProgramId = shader.getId();
                cachedNormalsLoc = GL20.glGetUniformLocation(cachedProgramId, "iris_NormalMat");
            }
            if (cachedNormalsLoc >= 0) {
                GL20.glUniformMatrix3fv(cachedNormalsLoc, false, facing);
            }
            mesh.draw();
            shader.clear();
        }
        if (shader.CHUNK_OFFSET != null) {
            shader.CHUNK_OFFSET.set(0f, 0f, 0f);
        }
        layer.clearRenderState();
    }
}
