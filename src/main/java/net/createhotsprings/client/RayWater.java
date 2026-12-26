package net.createhotsprings.client;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

import com.google.common.collect.ImmutableList;

/** Ray sees the bath in the image, but its voxel map has only the floor beneath it. */
public final class RayWater {
    static final byte SURFACE = 61;
    static final byte FOAM = 62;
    private static final String NEAREST = "viewToScreen(vec3(0.0, 0.0, -2.5)).z";
    private static final String MARK = "decodeId8(unpack2x8(texelFetch(colortex5, %s, 0).a).y) == " + SURFACE;
    private static final String TOP = "    if (blockId == BLOCK_WATER && isEyeInWater <= 1) {";
    private static final String LIGHT = "    vec3 block = getBlockLightForward(p.playerPos, p.normal, p.lightmap.x);";
    private static final String LAYER = "        outData = encodeTranslucentDataTint(normal, lmcoord, MAT_WATER, 0);";
    private static final String FOCUS = "        if (glassHit || isFocusTranslucent(mat)) d = d0;";
    private static final String DEPTH = "    int mat = int(data & 255u);";
    private static final String SIMPLE = "    int mat = decodeId8(data.x);";
    private static final String LIMIT = " depth0 = max(depth0, " + NEAREST + ");";

    private static final Map<String, Map<String, String>> FILES = Map.of(
        "/program/surface/gbuffers_translucent.vsh", Map.of(
            "    in vec2 mc_Entity;", "    in vec2 mc_Entity;\n    flat out int springLayer;",
            TOP, "    springLayer = int(round(mc_Entity.y));\n" + TOP),
        "/program/surface/gbuffers_translucent.fsh", Map.of(
            "flat in int blockId;", "flat in int blockId;\n#ifdef GBUF_WATER\nflat in int springLayer;\n#endif",
            LIGHT, LIGHT + "\n#ifdef GBUF_WATER\n    if (springLayer == " + FOAM + ") {"
                + "\n        vec3 lamp = blockLightmapFallback(sqrt(p.lightmap.x));"
                + "\n        block = max(block, mix(lamp, vec3(lamp.r), 0.25));\n    }\n#endif",
            LAYER, LAYER.replace("MAT_WATER, 0", "MAT_WATER, springLayer == " + SURFACE + " ? " + SURFACE + " : 0")),
        // Use Ray's bounded screen refraction even at the edges, where a voxel trace would see through the minerals.
        "/program/surface/water_trace.fsh", Map.of(
            "        if (checkHeight) {", "        if (checkHeight && !(" + MARK.formatted("texel") + ")) {"),
        // Measure and blur against the same plane when looking just over the water.
        "/lib/post/autofocus.glsl", Map.of(
            FOCUS, "        if (glassHit || isFocusTranslucent(mat)) {\n            d = mat == MAT_WATER && " + MARK.formatted("p")
                + " ? max(d0, " + NEAREST + ") : d0;\n        }"),
        "/lib/post/dof.glsl", Map.of(
            DEPTH, DEPTH + "\n    if (mat == MAT_WATER && (data >> 8u) == " + SURFACE + "u)" + LIMIT,
            SIMPLE, SIMPLE + "\n    if (mat == MAT_WATER && decodeId8(data.y) == " + SURFACE + ")" + LIMIT));

    private RayWater() { }

    public static boolean matches(Function<String, List<String>> files) {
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
