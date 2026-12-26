package net.createhotsprings.client;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

import com.google.common.collect.ImmutableList;

/** Ray sees the bath in the image, but its voxel map has only the floor beneath it. */
public final class RayWater {
    static final byte PLAIN = 1;
    static final byte SURFACE = 61;
    static final byte FOAM = 62;
    static final byte CLOUD = 63;
    private static volatile boolean loaded;
    private static final String NEAREST = "viewToScreen(vec3(0.0, 0.0, -2.5)).z";
    private static final String MARK = "decodeId8(unpack2x8(texelFetch(colortex5, %s, 0).a).y) >= " + SURFACE;
    private static final String TOP = "    if (blockId == BLOCK_WATER && isEyeInWater <= 1) {";
    private static final String LIGHT = "    vec3 block = getBlockLightForward(p.playerPos, p.normal, p.lightmap.x);";
    private static final String LAYER = "        outData = encodeTranslucentDataTint(normal, lmcoord, MAT_WATER, 0);";
    private static final String FOCUS = "        if (glassHit || isFocusTranslucent(mat)) d = d0;";
    private static final String DEPTH = "    int mat = int(data & 255u);";
    private static final String SIMPLE = "    int mat = decodeId8(data.x);";
    private static final String LIMIT = " depth0 = max(depth0, " + NEAREST + ");";
    private static final String DECODE = "    materialId = int(round(unpack2x8(d.a).x * UNORM8_MAX));";
    private static final String SCATTER = "        behind = behind * T + inscatter;";

    // Only mineral water uses RGB565 in the low bits of the two normals and the two light levels.
    private static final String ENCODE = """
            if (springLayer == %d) {
                uvec3 c = uvec3(round(glcolor.rgb * vec3(31.0, 63.0, 31.0)));
                uint tint = (c.r << 11u) | (c.g << 5u) | c.b;
                int density = int(round(saturate((glcolor.a - 0.4) / 0.6) * 127.0));
                outData.a = pack2x8(vec2(float(MAT_WATER), float(128 + density)) / 255.0);
                outData.rg = (round(outData.rg * 4095.0) * 16.0 + vec2(tint & 15u, (tint >> 4u) & 15u)) / 65535.0;
                outData.b = pack2x8((floor(saturate(lmcoord) * 15.0 + dither) * 16.0 + vec2((tint >> 8u) & 15u, tint >> 12u)) / 255.0);
            }""".formatted(CLOUD).indent(8).stripTrailing();

    private static final String MINERALS = """
            if (water && !below && surfaceFlags >= 128 && decodeId8(unpack2x8(data.a).x) == MAT_WATER) {
                uvec3 bits = uvec3(round(data.rgb * 65535.0));
                uint tint = (bits.x & 15u) | ((bits.y & 15u) << 4u) | ((bits.z & 15u) << 8u) | ((bits.z & 3840u) << 4u);
                vec3 mineral = srgbToLinear(vec3(tint >> 11u, (tint >> 5u) & 63u, tint & 31u) / vec3(31.0, 63.0, 31.0));
                float q = float(surfaceFlags - 128) / 127.0;
                vec2 p = surfPlayer.xz + cameraPosition.xz;
                float drift = sin(dot(p, vec2(1.7, 0.9)) + frameTimeCounter * 0.23)
                            * sin(dot(p, vec2(0.7, -2.1)) - frameTimeCounter * 0.16);
                float opacity = 1.0 - exp(-38.0 * sqr(sqr(q)) * pathLen * (1.0 + 0.17 * drift));
                LightSample springSun = unshadowedSun();
                vec3 lamp = max(lights.block, vec3(0.0));
                float bounce = mix(0.85, 0.08, smoothstep(0.0, 1.0, lmT.y));
                vec3 light = springSun.irradiance * max(springSun.direction.y, 0.0) * sunVis
                    + secondaryHitSky(lightN, lmT.y) + minAmbientIrradiance() + handIrradiance(lights, lightN)
                    + lamp + bounce * sqrt(mix(lamp, vec3(maxOf(lamp)), 0.45) * BLOCKLIGHT_ILLUMINANCE);
                T *= 1.0 - opacity;
                inscatter = mix(inscatter, mineral * light * RCP_PI * (0.75 + 0.06 * drift), opacity);
            }""".indent(8).stripTrailing();

    private static final Map<String, Map<String, String>> FILES = Map.of(
        "/program/surface/gbuffers_translucent.vsh", Map.of(
            "    in vec2 mc_Entity;", "    in vec2 mc_Entity;\n    flat out int springLayer;",
            TOP, "    springLayer = int(round(mc_Entity.y));\n" + TOP),
        "/program/surface/gbuffers_translucent.fsh", Map.of(
            "flat in int blockId;", "flat in int blockId;\n#ifdef GBUF_WATER\nflat in int springLayer;\n#endif",
            LIGHT, LIGHT + "\n#ifdef GBUF_WATER\n    if (springLayer == " + FOAM + ") {"
                + "\n        vec3 lamp = blockLightmapFallback(sqrt(p.lightmap.x));"
                + "\n        block = max(block, mix(lamp, vec3(lamp.r), 0.25));\n    }\n#endif",
            LAYER, LAYER.replace("MAT_WATER, 0", "MAT_WATER, springLayer == " + SURFACE + " ? " + SURFACE + " : 0") + "\n" + ENCODE,
            "        outWaterBehind = vec4(0.0);", "        if (springLayer == " + CLOUD + ") albedo.a *= 1.0 - smoothstep(0.4, 0.65, glcolor.a);\n        outWaterBehind = vec4(0.0);"),
        "/lib/common/gbuffer.glsl", Map.of(
            DECODE, DECODE + "\n    if (materialId == 10 && d.a >= 0.5) {"
                + "\n        normal = octDecode(floor(round(d.rg * 65535.0) / 16.0) / 4095.0);"
                + "\n        lightmap = floor(round(lightmap * 255.0) / 16.0) / 15.0;\n    }"),
        "/program/surface/translucent_composite.fsh", Map.of(
            "        tintIndex = translucentTintIndex(surfaceFlags);", "        tintIndex = water && decodeId8(unpack2x8(data.a).x) == MAT_WATER ? 0 : translucentTintIndex(surfaceFlags);",
            SCATTER, MINERALS + "\n" + SCATTER),
        // Use Ray's bounded screen refraction even at the edges, where a voxel trace would see through the minerals.
        "/program/surface/water_trace.fsh", Map.of(
            "        if (checkHeight) {", "        vec2 springData = unpack2x8(texelFetch(colortex5, texel, 0).a);"
                + "\n        if (checkHeight && !(decodeId8(springData.x) == MAT_WATER && decodeId8(springData.y) >= " + SURFACE + ")) {"),
        // Measure and blur against the same plane when looking just over the water.
        "/lib/post/autofocus.glsl", Map.of(
            FOCUS, "        if (glassHit || isFocusTranslucent(mat)) {\n            d = mat == MAT_WATER && " + MARK.formatted("p")
                + " ? max(d0, " + NEAREST + ") : d0;\n        }"),
        "/lib/post/dof.glsl", Map.of(
            DEPTH, DEPTH + "\n    if (mat == MAT_WATER && (data >> 8u) >= " + SURFACE + "u)" + LIMIT,
            SIMPLE, SIMPLE + "\n    if (mat == MAT_WATER && decodeId8(data.y) >= " + SURFACE + ")" + LIMIT));

    private RayWater() { }

    public static void loaded(boolean value) {
        loaded = value;
    }

    static boolean loaded() {
        return loaded;
    }

    public static boolean matches(Function<String, List<String>> files) {
        var ids = files.apply("/lib/ids/material_ids.glsl");
        if (ids == null || !ids.contains("const int MAT_WATER = 10;")) {
            return false;
        }
        for (var part : FILES.entrySet()) {
            var lines = files.apply(part.getKey());
            if (lines == null || !lines.containsAll(part.getValue().keySet())) {
                return false;
            }
        }
        return true;
    }

    public static ImmutableList<String> adapt(String path, ImmutableList<String> lines) {
        var changes = FILES.get(path);
        if (changes == null) {
            return lines;
        }
        var result = ImmutableList.<String>builderWithExpectedSize(lines.size());
        for (var line : lines) {
            result.add(changes.getOrDefault(line, line));
        }
        return result.build();
    }
}
