package net.createhotsprings.client;

import java.util.ArrayList;
import java.util.List;

import com.mojang.serialization.MapCodec;

import net.createhotsprings.CreateHotSprings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.client.renderer.texture.atlas.SpriteSourceType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.inventory.InventoryMenu;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.RegisterSpriteSourceTypesEvent;

/**
 * The textures of foam, falling water and mineral crusts, thinned out in steps. The game fades these by the opacity of the vertices. Most shader
 * packs read that as the shade in the corner between blocks and draw the texture as solid as it is, so for them it has to be the texture that
 * fades. Only made where Iris is installed.
 */
final class FaintSprites implements SpriteSource {
    /** The last step is the texture itself. */
    private static final int STEPS = 8;
    /** Of finer textures from resource packs no copies are made, as they would fill the atlas. */
    private static final int BROADEST = 64;
    private static final List<ResourceLocation> FADING = fading();
    private static final MapCodec<FaintSprites> CODEC = MapCodec.unit(FaintSprites::new);
    private static final SpriteSourceType TYPE = new SpriteSourceType(CODEC);

    private static List<ResourceLocation> fading() {
        var names = new ArrayList<ResourceLocation>();
        for (var name : new String[] { "thermal_cascade", "flume_current", "fall_mass", "fall_drops", "fall_mist", "stream_foam", "overflow_ripple", "overflow_run",
            "mineral_stain", "mineral_film_1", "mineral_film_2", "mineral_film_3", "window_fog", "window_drop" }) {
            names.add(CreateHotSprings.id("block/" + name));
        }
        for (int i = 0; i < 6; i++) {
            names.add(CreateHotSprings.id("block/mineral_scale_" + i));
        }
        for (int i = 0; i < 3; i++) {
            names.add(CreateHotSprings.id("block/mineral_scale_corner_" + i));
        }
        for (var name : new String[] { "water_still", "water_flow", "snow", "white_concrete" }) {
            names.add(ResourceLocation.withDefaultNamespace("block/" + name));
        }
        return List.copyOf(names);
    }

    static void onRegister(RegisterSpriteSourceTypesEvent event) {
        event.register(CreateHotSprings.id("faint"), TYPE);
    }

    private static ResourceLocation name(ResourceLocation of, int step) {
        return CreateHotSprings.id("faint/" + of.getPath() + "_" + step);
    }

    private static int steps(ResourceLocation sprite) {
        return sprite.equals(FlumeCurrent.SPRITE) ? 4 : STEPS;
    }

    @Override
    public void run(ResourceManager resources, Output output) {
        if (!ModList.get().isLoaded("iris")) {
            return;
        }
        for (var sprite : FADING) {
            var found = resources.getResource(TEXTURE_ID_CONVERTER.idToFile(sprite));
            if (found.isEmpty()) {
                continue;
            }
            int count = steps(sprite);
            for (int i = 1; i < count; i++) {
                int step = i;
                var name = name(sprite, step);
                output.add(name, loader -> loader.loadSprite(name, found.get(), (id, size, image, metadata) -> {
                    if (size.width() > BROADEST) {
                        image.close();
                        return null;
                    }
                    image.applyToAllPixels(color -> (color >>> 24) * step / count << 24 | color & 0xFFFFFF);
                    return new SpriteContents(id, size, image, metadata);
                }));
            }
        }
    }

    @Override
    public SpriteSourceType type() {
        return TYPE;
    }

    /** One texture in all its steps from the faintest to itself. */
    record Fading(TextureAtlasSprite[] steps) {
        private TextureAtlasSprite whole() {
            return steps[steps.length - 1];
        }

        boolean holds(float u, float v) {
            var whole = whole();
            return u >= whole.getU0() && u <= whole.getU1() && v >= whole.getV0() && v <= whole.getV1();
        }

        /** The texture for an opacity from 0 to 1, or null where nothing is left to see. */
        TextureAtlasSprite at(float opacity) {
            int step = Math.round(opacity * steps.length);
            return step == 0 ? null : steps[Math.min(step, steps.length) - 1];
        }

        float u(TextureAtlasSprite step, float u) {
            return step == whole() ? u : step.getU((u - whole().getU0()) / (whole().getU1() - whole().getU0()));
        }

        float v(TextureAtlasSprite step, float v) {
            return step == whole() ? v : step.getV((v - whole().getV0()) / (whole().getV1() - whole().getV0()));
        }
    }

    /** Also read by the threads that build meshes. */
    private static volatile List<Fading> known = List.of();

    /** All of them as they lie in the atlas now. */
    static List<Fading> all() {
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        var all = known;
        if (all.isEmpty() || all.getFirst().whole() != atlas.apply(FADING.getFirst())) {
            var found = new ArrayList<Fading>();
            for (var name : FADING) {
                int count = steps(name);
                var steps = new TextureAtlasSprite[count];
                var whole = atlas.apply(name);
                for (int i = 0; i < count; i++) {
                    var step = i == count - 1 ? whole : atlas.apply(name(name, i + 1));
                    // Without copies what is more than half gone is left out.
                    steps[i] = i == count - 1 || step.contents().name().equals(name(name, i + 1)) ? step : i < count / 2 - 1 ? null : whole;
                }
                found.add(new Fading(steps));
            }
            all = List.copyOf(found);
            known = all;
        }
        return all;
    }

    /** Sodium only moves the sprites that were asked for since the last frame. */
    static void keepMoving(ResourceLocation... sprites) {
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        for (var sprite : sprites) {
            int count = steps(sprite);
            for (int i = 1; i < count; i++) {
                atlas.apply(name(sprite, i));
            }
        }
    }
}
