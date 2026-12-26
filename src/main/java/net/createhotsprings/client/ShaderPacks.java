package net.createhotsprings.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.ModList;
import org.joml.Vector3f;

/**
 * What the shader pack in use is, without depending on Iris: all that knows its classes is {@link IrisLink}. With a pack the water, the white
 * water and the vapour of this mod go through {@link ShaderWater} and {@link SteamLayer} to the programs with which the pack draws its own.
 */
final class ShaderPacks {
    private static final boolean IRIS = ModList.get().isLoaded("iris");
    private static boolean failed;

    private ShaderPacks() { }

    /** Whether a shader pack draws the world. */
    static boolean active() {
        if (!IRIS || failed) {
            return false;
        }
        try {
            return IrisLink.active();
        } catch (LinkageError e) {
            failed = true;
            return false;
        }
    }

    /** Whether the world is being drawn as the sun sees it. Block entities are drawn once more then. */
    static boolean shadows() {
        return active() && IrisLink.shadows();
    }

    /** Whether the pack in use draws particles as if they were solid, so that vapour would hide what is behind it. */
    static boolean solidParticles() {
        try {
            return active() && IrisLink.solidParticles();
        } catch (LinkageError e) {
            return false;
        }
    }

    static boolean rayOverlay() {
        try {
            return IRIS && IrisLink.rayOverlay();
        } catch (LinkageError e) {
            return false;
        }
    }

    /** Whether the pack in use spoils vapour however it is drawn, so that it has to wait for {@link LateVapour}. */
    static boolean spoilsVapour() {
        return named("nostalgia") || named("seus") || named("noble");
    }

    /** The texture in which the pack in use reads how far what lies behind water is, or 0. */
    static int behindWater() {
        try {
            return active() ? IrisLink.behindWater() : 0;
        } catch (LinkageError e) {
            return 0;
        }
    }

    /** How much of the breadth and height of the screen the pack draws the world in, before it enlarges the picture. */
    static float depthScale() {
        try {
            if (named("nostalgia")) {
                return IrisLink.option("ResolutionScale", 1);
            }
            // In hundredths, and three quarters in the lower profiles of Noble.
            return named("noble") ? IrisLink.option("RENDER_SCALE_OPTION", 100) / 100 : 1;
        } catch (LinkageError e) {
            return 1;
        }
    }

    /** Whether particles are drawn as thin as the square of their opacity, as Solas does. */
    static boolean thinsParticles() {
        return named("solas");
    }

    /**
     * Whether the pack in use turns round every face of its water program that is seen from behind, as Complementary and those made from it do.
     * What looks up would then be lit from below above the height of the eye, and the horizon be drawn across every fall.
     */
    static boolean turnsFaces() {
        return named("complementary") || named("rethinking");
    }

    /** Whether pale ground under water shines so in the sun that the cloudy body of a shallow river looks like a white floor. */
    static boolean glaresUnderWater() {
        return turnsFaces();
    }

    /**
     * Whether the pack in use paints all water its own way, whatever its colour: as BSL does with its own water colour, Sildur's with a half
     * of the sky laid over it, and Solas. What makes a hot spring cloudy then has to lie on the water.
     */
    static boolean paintsWater() {
        return named("bsl") || named("sildur") || named("solas");
    }

    /**
     * Whether the pack in use darkens all that lies behind a film of water by the whole colour of the film, however faint it is, as Nostalgia
     * and Bliss do. A film over a wall would dye it and hide it.
     */
    static boolean stainsGlass() {
        return named("nostalgia") || named("bliss");
    }

    /**
     * The way falling water, foam and mist face for the pack in use. A pack that turns faces round is given one level and square to the
     * sun and moon: that is lit the same from both sides, whatever the hour.
     */
    static Vector3f facing(Level level, float partial) {
        if (level == null || !turnsFaces()) {
            return new Vector3f(0, 1, 0);
        }
        float hour = level.getTimeOfDay(partial) * Mth.TWO_PI;
        float tilt;
        try {
            tilt = IrisLink.sunTilt() * Mth.DEG_TO_RAD;
        } catch (LinkageError e) {
            tilt = 0;
        }
        float sunX = -Mth.sin(hour);
        float sunZ = -Mth.sin(tilt) * Mth.cos(hour);
        float length = Mth.sqrt(sunX * sunX + sunZ * sunZ);
        return length < 1e-3f ? new Vector3f(1, 0, 0) : new Vector3f(sunZ / length, 0, -sunX / length);
    }

    private static boolean named(String word) {
        try {
            return active() && IrisLink.named(word);
        } catch (LinkageError e) {
            return false;
        }
    }

    /**
     * The same for water that is given to a chunk mesh vertex by vertex. Iris only marks what Sodium's own renderers write, and what is written like
     * this would be drawn as coloured glass beside the water of the game.
     */
    static void asWater(VertexConsumer out, BlockState block, BlockPos pos) {
        if (active()) {
            IrisLink.mark(out, IrisLink.water(block), (byte) 1, (byte) block.getLightEmission(), pos);
        }
    }

    static void asBefore(VertexConsumer out) {
        if (active()) {
            IrisLink.mark(out, 0, (byte) 0, (byte) 0, BlockPos.ZERO);
        }
    }

    static boolean springTint() {
        try {
            return active() && IrisLink.springTint();
        } catch (LinkageError e) {
            return false;
        }
    }

    /** Marks the layer and tells whether the surface opacity carries the strength of the mineral tint. */
    static boolean markWater(BufferBuilder builder, boolean foam, boolean bath) {
        try {
            return IrisLink.markWater(builder, foam, bath);
        } catch (LinkageError | ClassCastException e) {
            return false;
        }
    }
}
