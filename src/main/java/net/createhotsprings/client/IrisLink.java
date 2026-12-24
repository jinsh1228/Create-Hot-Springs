package net.createhotsprings.client;

import java.util.Locale;

import com.mojang.blaze3d.vertex.BufferBuilder;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.api.v0.IrisApi;
import net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings;
import net.irisshaders.iris.vertices.BlockSensitiveBufferBuilder;
import net.minecraft.client.renderer.GameRenderer;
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

    /** Whether the file of the pack in use has a word in its name, given in small letters. */
    static boolean named(String word) {
        String name = Iris.getCurrentPackName();
        return name != null && name.toLowerCase(Locale.ROOT).contains(word);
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

    static void asWater(BufferBuilder builder) {
        ((BlockSensitiveBufferBuilder) builder).beginBlock(water(), (byte) 1, (byte) 0, 0, 0, 0);
    }
}
