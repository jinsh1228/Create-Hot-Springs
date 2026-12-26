package net.createhotsprings.client;

import java.util.Arrays;

import net.createhotsprings.flow.FallCatch;
import net.minecraft.util.Mth;

/**
 * Cuts a finished fall where it comes down on a flume: what lies over the flume ends in it, and what lies beside it strikes the edge, from where
 * {@link FallTear} draws it on.
 */
final class FallCut {
    /** Place, texture, normal and colour of a corner. */
    static final int SIZE = 12;
    private static final int X = 0;
    private static final int Y = 1;
    private static final int Z = 2;
    private static final int ALPHA = 8;
    /** The strands are lost in the torn water within this distance below the edge. */
    static final float LOST = .5f;

    private FallCut() { }

    /** @param bottom where the water ends that the flume catches */
    static Mesh cut(Mesh fall, FallCatch flume, float bottom) {
        var cut = new Mesh();
        for (int quad = 0; quad < fall.quads(); quad++) {
            var whole = fall.quad(quad);
            float lowest = Float.MAX_VALUE;
            for (int at = Y; at < whole.length; at += SIZE) {
                lowest = Math.min(lowest, whole[at]);
            }
            if (lowest >= flume.rim()) {
                cut.add(whole);
                continue;
            }
            cut.add(clip(whole, Y, 1, flume.rim()));
            var below = clip(whole, Y, -1, flume.rim());
            for (var part : flume.parts()) {
                var piece = clip(clip(below, X, 1, part.left()), X, -1, part.right());
                piece = clip(clip(piece, Z, -1, -part.near()), Z, 1, -part.far());
                cut.add(part.spills() ? lost(clip(piece, Y, 1, Math.max(part.bottom(), flume.rim() - LOST)), flume.rim()) : clip(piece, Y, 1, bottom));
            }
        }
        return cut;
    }

    private static float[] lost(float[] corners, float rim) {
        for (int at = 0; at < corners.length; at += SIZE) {
            corners[at + ALPHA] *= Mth.clamp(1 - (rim - corners[at + Y]) / LOST, 0, 1);
        }
        return corners;
    }

    /** The part of a convex polygon that lies beyond a limit on one axis, or before it where {@code way} is -1. */
    static float[] clip(float[] corners, int axis, int way, float limit) {
        if (corners.length == 0) {
            return corners;
        }
        var kept = new float[corners.length + 2 * SIZE];
        int length = 0;
        int before = corners.length - SIZE;
        for (int at = 0; at < corners.length; at += SIZE) {
            float from = way * (corners[before + axis] - limit);
            float to = way * (corners[at + axis] - limit);
            if (from > 0 && to < 0 || from < 0 && to > 0) {
                float share = from / (from - to);
                for (int i = 0; i < SIZE; i++) {
                    kept[length + i] = corners[before + i] + share * (corners[at + i] - corners[before + i]);
                }
                length += SIZE;
            }
            if (to >= 0) {
                System.arraycopy(corners, at, kept, length, SIZE);
                length += SIZE;
            }
            before = at;
        }
        return length < 3 * SIZE ? new float[0] : Arrays.copyOf(kept, length);
    }
}
