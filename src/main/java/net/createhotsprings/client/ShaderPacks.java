package net.createhotsprings.client;

import com.mojang.blaze3d.vertex.BufferBuilder;

import net.neoforged.fml.ModList;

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

    /** Whether the pack in use spoils vapour however it is drawn, so that it has to wait for {@link LateVapour}. */
    static boolean spoilsVapour() {
        return named("nostalgia") || named("seus");
    }

    /** How much of the breadth and height of the screen the pack draws the world in, before it enlarges the picture. */
    static float depthScale() {
        try {
            return named("nostalgia") ? IrisLink.option("ResolutionScale", 1) : 1;
        } catch (LinkageError e) {
            return 1;
        }
    }

    /** Whether particles are drawn as thin as the square of their opacity, as Solas does. */
    static boolean thinsParticles() {
        return named("solas");
    }

    private static boolean named(String word) {
        try {
            return active() && IrisLink.named(word);
        } catch (LinkageError e) {
            return false;
        }
    }

    /** What is built next is marked as the water of the game, which the packs give waves, reflections and depth. */
    static void asWater(BufferBuilder builder) {
        try {
            IrisLink.asWater(builder);
        } catch (LinkageError | ClassCastException e) {
            // Another version of Iris: the water is then drawn like coloured glass.
        }
    }
}
