package net.createhotsprings.client;

import java.lang.reflect.Field;
import java.util.Locale;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;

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

/** The parts of Iris this mod needs. Loaded only where Iris is installed. */
public final class IrisLink {
    private IrisLink() { }

    static boolean active() {
        return IrisApi.getInstance().isShaderPackInUse();
    }

    static boolean shadows() {
        return IrisApi.getInstance().isRenderingShadowPass();
    }

    /** The number the pack in use gives water, or -1 where it has none. */
    public static int water() {
        var ids = WorldRenderingSettings.INSTANCE.getBlockStateIds();
        return ids == null ? -1 : ids.getInt(Blocks.WATER.defaultBlockState());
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

    static void asWater(BufferBuilder builder) {
        ((BlockSensitiveBufferBuilder) builder).beginBlock(water(), (byte) 1, (byte) 0, 0, 0, 0);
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
