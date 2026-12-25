package net.createhotsprings.client;

import java.util.Arrays;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.createhotsprings.flow.ChannelEntity;
import net.createhotsprings.flow.FlumePorts;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;

/**
 * The yunohana in a flume: a rough coat on its floor and its walls, never more than two pixels thick, so that the middle always stays open for
 * the water. It grows a pixel at a time. Every pixel has its turn, from the corners inward and upward, in lumps by a noise that runs on from
 * flume to flume. Several kinds lie side by side in lumps, each as many as its share.
 */
final class FlumeCrust {
    /** The inside of the flume in pixels: between its walls, above its floor, and a pixel below its rim. */
    private static final int NEAR = 3;
    private static final int FAR = 13;
    private static final int FLOOR = 2;
    private static final int TOP = 8;
    private static final int ROWS = TOP - FLOOR;
    private static final double NEVER = 9;

    private FlumeCrust() {
    }

    static void draw(ChannelEntity channel, PoseStack.Pose p, VertexConsumer out, TextureAtlasSprite[] sprites) {
        var deposits = channel.deposits();
        double all = Arrays.stream(deposits).sum();
        // The first yunohana should show, and the coat thickens ever more slowly.
        double grown = Math.sqrt(channel.depositFraction());
        var open = floor(channel);
        var at = channel.getBlockPos();
        long bx = at.getX() * 16L;
        long by = at.getY() * 16L;
        long bz = at.getZ() * 16L;
        // The kind of each pixel, from 1; 0 is open.
        var crust = new byte[16][ROWS][16];
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                if (!open[x][z]) {
                    continue;
                }
                for (int row = 0; row < ROWS; row++) {
                    if (turn(open, x, row, z, bx, by, bz) < grown) {
                        crust[x][row][z] = (byte) (1 + kind(deposits, all, bx + x, by + row, bz + z));
                    }
                }
            }
        }
        // The texture is turned another way in each flume, so that a long row does not repeat it.
        int turned = (int) (hash(at.getX(), at.getY(), at.getZ()) >>> 40 & 7);
        for (int row = 0; row < ROWS; row++) {
            var mask = new byte[256];
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    if (row == ROWS - 1 || crust[x][row + 1][z] == 0) {
                        mask[z * 16 + x] = crust[x][row][z];
                    }
                }
            }
            float y = (FLOOR + row + 1) / 16f;
            merge(mask, 16, (kind, x0, z0, x1, z1) -> face(p, out, sprites[kind], 1, turned, x0, z0, x1, z1,
                x0, y, z0, x0, y, z1, x1, y, z1, x1, y, z0));
        }
        for (var side : Direction.Plane.HORIZONTAL) {
            boolean alongZ = side.getAxis() == Direction.Axis.X;
            int step = side.getAxisDirection().getStep();
            for (int slice = 0; slice < 16; slice++) {
                var mask = new byte[16 * ROWS];
                boolean any = false;
                for (int along = 0; along < 16; along++) {
                    int x = alongZ ? slice : along;
                    int z = alongZ ? along : slice;
                    int nx = x + side.getStepX();
                    int nz = z + side.getStepZ();
                    boolean edge = nx < 0 || nx > 15 || nz < 0 || nz > 15;
                    if (!open[x][z] || !edge && !open[nx][nz]) {
                        continue;
                    }
                    for (int row = 0; row < ROWS; row++) {
                        if (crust[x][row][z] != 0 && (edge || crust[nx][row][nz] == 0)) {
                            mask[row * 16 + along] = crust[x][row][z];
                            any = true;
                        }
                    }
                }
                if (!any) {
                    continue;
                }
                float plane = (slice + (step > 0 ? 1 : 0)) / 16f;
                merge(mask, ROWS, (kind, a0, r0, a1, r1) -> {
                    float low = r0 + FLOOR / 16f;
                    float high = r1 + FLOOR / 16f;
                    // Seen from outside the near end is on the left for south and west, and on the right for north and east.
                    boolean left = side == Direction.SOUTH || side == Direction.WEST;
                    float from = left ? a0 : a1;
                    float to = left ? a1 : a0;
                    float shade = alongZ ? .68f : .82f;
                    if (alongZ) {
                        face(p, out, sprites[kind], shade, turned, from, 1 - high, to, 1 - low,
                            plane, high, from, plane, low, from, plane, low, to, plane, high, to);
                    } else {
                        face(p, out, sprites[kind], shade, turned, from, 1 - high, to, 1 - low,
                            from, high, plane, from, low, plane, to, low, plane, to, high, plane);
                    }
                });
            }
        }
    }

    /** The floor between the walls, with the arms that are open. */
    private static boolean[][] floor(ChannelEntity channel) {
        var open = new boolean[16][16];
        var front = channel.facing();
        for (int x = NEAR; x < FAR; x++) {
            Arrays.fill(open[x], NEAR, FAR, true);
        }
        for (var side : Direction.Plane.HORIZONTAL) {
            int bit = side == front ? 1 : side == front.getCounterClockWise() ? 2 : side == front.getClockWise() ? 4 : 8;
            if (!FlumePorts.open(channel.getBlockState(), bit)) {
                continue;
            }
            for (int along = NEAR; along < FAR; along++) {
                for (int deep = 0; deep < NEAR; deep++) {
                    int out = side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 15 - deep : deep;
                    open[side.getAxis() == Direction.Axis.X ? out : along][side.getAxis() == Direction.Axis.X ? along : out] = true;
                }
            }
        }
        return open;
    }

    /** When a pixel is covered, from 0 (first). Those past 1 never are, so that the thickest coat is still rough. What lies on another pixel comes after it. */
    private static double turn(boolean[][] open, int x, int row, int z, long bx, long by, long bz) {
        double turn = NEVER;
        if (row < 2) {
            int wall = 4;
            for (var side : Direction.Plane.HORIZONTAL) {
                for (int away = 0; away < wall; away++) {
                    if (wall(open, x + side.getStepX() * (away + 1), z + side.getStepZ() * (away + 1))) {
                        wall = away;
                    }
                }
            }
            if (row == 0 || wall < 3) {
                turn = wall * .09 + row * .42 + .55 * noise(bx + x, by, bz + z);
            }
        }
        for (var side : Direction.Plane.HORIZONTAL) {
            int dx = side.getStepX();
            int dz = side.getStepZ();
            if (wall(open, x + dx, z + dz)) {
                turn = Math.min(turn, row * .08 + .55 * noise(bx + x, by + row, bz + z));
            } else if (row < ROWS - 1 && wall(open, x + 2 * dx, z + 2 * dz)) {
                turn = Math.min(turn, row * .08 + .42 + .55 * noise(bx + x + dx, by + row, bz + z + dz));
            }
        }
        return turn;
    }

    private static boolean wall(boolean[][] open, int x, int z) {
        return x >= 0 && x < 16 && z >= 0 && z < 16 && !open[x][z];
    }

    /** Lumps three pixels across with a ragged edge, from 0 to 1. */
    private static double noise(long x, long y, long z) {
        double value = 0;
        long i = Math.floorDiv(x, 3);
        long j = Math.floorDiv(y, 3);
        long k = Math.floorDiv(z, 3);
        double u = Math.floorMod(x, 3) / 3.0;
        double v = Math.floorMod(y, 3) / 3.0;
        double w = Math.floorMod(z, 3) / 3.0;
        for (int corner = 0; corner < 8; corner++) {
            int a = corner & 1;
            int b = corner >> 1 & 1;
            int c = corner >> 2;
            value += (a == 0 ? 1 - u : u) * (b == 0 ? 1 - v : v) * (c == 0 ? 1 - w : w) * unit(hash(i + a, j + b, k + c));
        }
        return Mth.clamp((value - .5) * 1.4 + .5, 0, 1) * .8 + .2 * unit(hash(x, y - 7, z));
    }

    private static int kind(double[] deposits, double all, long x, long y, long z) {
        // The edges of a lump are ragged: a pixel may go with the lump beside its own.
        long ragged = hash(x, y, z) >>> 40;
        double left = unit(hash(Math.floorDiv(x + (ragged & 1), 4), Math.floorDiv(y + (ragged >> 1 & 1), 4) + 31, Math.floorDiv(z + (ragged >> 2 & 1), 4))) * all;
        int kind = 0;
        while (kind < deposits.length - 1 && left >= deposits[kind]) {
            left -= deposits[kind++];
        }
        return kind;
    }

    private static long hash(long x, long y, long z) {
        long h = (x * 73856093L ^ y * 19349663L ^ z * 83492791L) * 0x9E3779B97F4A7C15L;
        return (h ^ h >>> 32) * 0xD6E8FEB86659FD93L;
    }

    private static double unit(long hash) {
        return (hash >>> 34) / (double) (1L << 30);
    }

    private interface Patch {
        void add(int kind, float a0, float b0, float a1, float b1);
    }

    /** Lays the pixels of one kind together in rectangles, whose edges are given in blocks. The mask is sixteen pixels wide and is used up. */
    private static void merge(byte[] mask, int rows, Patch out) {
        for (int b = 0; b < rows; b++) {
            for (int a = 0; a < 16; a++) {
                byte kind = mask[b * 16 + a];
                if (kind == 0) {
                    continue;
                }
                int wide = 1;
                while (a + wide < 16 && mask[b * 16 + a + wide] == kind) {
                    wide++;
                }
                int high = 1;
                while (b + high < rows && same(mask, (b + high) * 16 + a, wide, kind)) {
                    high++;
                }
                for (int row = b; row < b + high; row++) {
                    Arrays.fill(mask, row * 16 + a, row * 16 + a + wide, (byte) 0);
                }
                out.add(kind - 1, a / 16f, b / 16f, (a + wide) / 16f, (b + high) / 16f);
            }
        }
    }

    private static boolean same(byte[] mask, int from, int wide, byte kind) {
        for (int i = from; i < from + wide; i++) {
            if (mask[i] != kind) {
                return false;
            }
        }
        return true;
    }

    /** One face: its place in the texture, and its corners from the upper left one down and round. */
    private static void face(PoseStack.Pose p, VertexConsumer out, TextureAtlasSprite sprite, float shade, int turned, float u0, float v0, float u1, float v1,
            float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz) {
        int tone = (int) (255 * shade);
        int color = 0xff000000 | tone << 16 | tone << 8 | tone;
        corner(p, out, sprite, color, turned, ax, ay, az, u0, v0);
        corner(p, out, sprite, color, turned, bx, by, bz, u0, v1);
        corner(p, out, sprite, color, turned, cx, cy, cz, u1, v1);
        corner(p, out, sprite, color, turned, dx, dy, dz, u1, v0);
    }

    private static void corner(PoseStack.Pose p, VertexConsumer out, TextureAtlasSprite sprite, int color, int turned,
            float x, float y, float z, float u, float v) {
        float s = (turned & 1) == 0 ? u : 1 - u;
        float t = (turned & 2) == 0 ? v : 1 - v;
        out.addVertex(p, x, y, z).setColor(color).setUv(sprite.getU((turned & 4) == 0 ? s : t), sprite.getV((turned & 4) == 0 ? t : s))
            .setLight(0).setNormal(p, 0, 1, 0);
    }
}
