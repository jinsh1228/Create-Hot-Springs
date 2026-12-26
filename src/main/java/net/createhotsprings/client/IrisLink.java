package net.createhotsprings.client;

import java.lang.reflect.Field;
import java.util.Locale;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.createhotsprings.registry.HSBlocks;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.api.v0.IrisApi;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings;
import net.irisshaders.iris.targets.RenderTargets;
import net.irisshaders.iris.vertices.BlockSensitiveBufferBuilder;
import net.irisshaders.iris.vertices.sodium.terrain.ChunkVertexExtension;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** The parts of Iris this mod needs. Loaded only where Iris is installed. */
public final class IrisLink {
    private static final int RAY_WATER = 200;
    private static final int RAY_ICE = 201;
    private static final int RAY_GLASS = 202;
    private static final int RAY_TINTED_GLASS = 206;
    private static final int RAY_SPRING = 208;
    private static final int RAY_SHALLOW = 209;
    private static volatile WaterIds waterIds = new WaterIds(null, -1, false, false);

    private IrisLink() { }

    static boolean active() {
        return IrisApi.getInstance().isShaderPackInUse();
    }

    static boolean shadows() {
        return IrisApi.getInstance().isRenderingShadowPass();
    }

    private record WaterIds(Object2IntMap<BlockState> table, int surface, boolean tinted, boolean rayOverlay) { }

    /** Iris replaces the table on reload. The render thread and the chunk builders share one immutable snapshot. */
    private static WaterIds waterIds() {
        var table = WorldRenderingSettings.INSTANCE.getBlockStateIds();
        var known = waterIds;
        if (known.table() != table) {
            int water = table == null ? -1 : table.getInt(Blocks.WATER.defaultBlockState());
            boolean tinted = water == RAY_WATER && table.getInt(HSBlocks.HOT_STREAM.get().defaultBlockState()) == RAY_SPRING
                && table.getInt(HSBlocks.SPRING_COLUMN.get().defaultBlockState()) == RAY_SPRING;
            // Ordinary Ray has no spring IDs, but needs the same colour-only pass for vapour and foam.
            boolean ray = water == RAY_WATER && table.getInt(Blocks.ICE.defaultBlockState()) == RAY_ICE
                && table.getInt(Blocks.GLASS.defaultBlockState()) == RAY_GLASS
                && table.getInt(Blocks.TINTED_GLASS.defaultBlockState()) == RAY_TINTED_GLASS;
            known = new WaterIds(table, tinted ? RAY_SPRING : water, tinted, tinted || ray);
            waterIds = known;
        }
        return known;
    }

    public static boolean rayOverlay() {
        return ShaderPacks.active() && waterIds().rayOverlay();
    }

    static boolean springTint() {
        return waterIds().tinted();
    }

    public static int water(BlockState block) {
        var ids = waterIds();
        return ids.tinted() && ids.table().getInt(block) == RAY_SHALLOW ? RAY_SHALLOW : ids.surface();
    }

    static boolean solidParticles() {
        return GameRenderer.getParticleShader() instanceof BlendingShader shader && shader.hotSprings$solid();
    }

    private static String packName;
    private static String smallName;

    /** Whether the file of the pack in use has a word in its name, given in small letters. */
    static boolean named(String word) {
        String name = Iris.getCurrentPackName();
        if (name == null) {
            return false;
        }
        // Asked many times in every frame, so the name is put in small letters once.
        if (!name.equals(packName)) {
            packName = name;
            smallName = name.toLowerCase(Locale.ROOT);
        }
        return smallName.contains(word);
    }

    /** How far the pack in use tilts the way of the sun over the sky, in degrees. */
    static float sunTilt() {
        return IrisApi.getInstance().getSunPathRotation();
    }

    /** What a number among the settings of the pack in use is set to. */
    static float option(String name, float otherwise) {
        var pack = Iris.getCurrentPack().orElse(null);
        if (pack == null) {
            return otherwise;
        }
        var options = pack.getShaderPackOptions();
        if (!options.getOptionSet().getStringOptions().containsKey(name)) {
            return otherwise;
        }
        try {
            return Float.parseFloat(options.getOptionValues().getStringValueOrDefault(name));
        } catch (NumberFormatException e) {
            return otherwise;
        }
    }

    /** What a program of a pack does with the opacity of what it draws. */
    public interface BlendingShader {
        /** Whether it leaves it aside. */
        boolean hotSprings$solid();
    }

    private static Field targets;

    /** The texture in which the pack in use reads how far what lies behind water is, or 0 where there is none. */
    static int behindWater() {
        if (!(Iris.getPipelineManager().getPipelineNullable() instanceof IrisRenderingPipeline pipeline)) {
            return 0;
        }
        try {
            if (targets == null) {
                var field = IrisRenderingPipeline.class.getDeclaredField("renderTargets");
                field.setAccessible(true);
                targets = field;
            }
            return ((RenderTargets) targets.get(pipeline)).getDepthTextureNoTranslucents().getTextureId();
        } catch (ReflectiveOperationException | RuntimeException e) {
            return 0;
        }
    }

    static boolean markWater(BufferBuilder builder, boolean foam, boolean bath) {
        var ids = waterIds();
        var out = (BlockSensitiveBufferBuilder) builder;
        if (foam && !bath) {
            out.endBlock();
        } else {
            byte layer = bath && ids.rayOverlay() ? (foam ? RayWater.FOAM : RayWater.SURFACE) : 1;
            out.beginBlock(foam ? -1 : ids.surface(), layer, (byte) 0, 0, 0, 0);
        }
        return ids.tinted();
    }

    /** The four vertices that Sodium's consumer for foreign renderers fills in turn. Its own types are not on the class path. */
    private static final ClassValue<Field> VERTICES = new ClassValue<>() {
        @Override
        protected Field computeValue(Class<?> type) {
            try {
                var field = type.getDeclaredField("vertices");
                field.setAccessible(true);
                return field;
            } catch (ReflectiveOperationException | RuntimeException e) {
                return null;
            }
        }
    };

    /** Marks what is written to a consumer from now on. */
    static void mark(VertexConsumer out, int block, byte fluid, byte emission, BlockPos pos) {
        var field = VERTICES.get(out.getClass());
        if (field == null) {
            return;
        }
        try {
            if (field.get(out) instanceof Object[] vertices) {
                for (var vertex : vertices) {
                    if (vertex instanceof ChunkVertexExtension marked) {
                        marked.iris$setData(emission, fluid, block, pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
                    }
                }
            }
        } catch (IllegalAccessException e) {
            // Drawn like coloured glass then.
        }
    }
}
