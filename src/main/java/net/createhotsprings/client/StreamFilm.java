package net.createhotsprings.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.createhotsprings.bath.MineralDeposit;
import net.createhotsprings.river.StreamChunk;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.BlockAndTintGetter;

/**
 * What the minerals of a hot river have left on the rock around it. How thick the crust is follows from how near the water is, at every corner
 * of every face, so it covers the bed, the banks and the wall behind a fall and fades away over a few blocks without showing where one block
 * ends. Drawn once into the mesh of the chunk.
 */
final class StreamFilm {
    /** How far from the water rock is looked at, in blocks. */
    static final int RANGE = 3;
    /** How far the crust reaches beside the water, above it (splashes) and below its bed (seepage). */
    private static final double BESIDE = 2.4;
    private static final double ABOVE = 1.7;
    private static final double BELOW = 2.6;
    /**
     * Clear of the face of the rock. A chunk is seen from much further away than a flume and its mesh stays as it is, so this has to be enough to
     * tell the two apart from a hundred blocks away. Still below the water that runs over the rim of a pool.
     */
    private static final float GAP = 0.018f;
    /** Each face is cut into this many pieces each way. */
    private static final int PIECES = 2;

    /** A column of water with what it leaves. */
    record Source(StreamChunk.Water water, MineralDeposit deposit) { }

    @FunctionalInterface
    interface Sources {
        Source at(int x, int z);
    }

    private record Near(int x, int z, int floor, double top, float strength, int color) { }

    private final BlockAndTintGetter level;
    private final PoseStack.Pose pose;
    private final VertexConsumer out;
    private final BlockPos origin;
    private final Sources sources;
    private final TextureAtlasSprite sprite;
    /** Where there is a world: a Ponder scene is cut out of one, and its cut sides stay clean. */
    private final Predicate<BlockPos> inside;

    StreamFilm(BlockAndTintGetter level, PoseStack.Pose pose, VertexConsumer out, BlockPos origin, Sources sources, Predicate<BlockPos> inside) {
        this.level = level;
        this.pose = pose;
        this.out = out;
        this.origin = origin;
        this.sources = sources;
        this.inside = inside;
        sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(MineralFilm.STAIN);
    }

    /** The crust on the rock of one column of the world between two heights. */
    void column(int x, int z, int from, int to) {
        var near = new ArrayList<Near>();
        int low = Integer.MAX_VALUE;
        int high = Integer.MIN_VALUE;
        for (int dx = -RANGE; dx <= RANGE; dx++) {
            for (int dz = -RANGE; dz <= RANGE; dz++) {
                var source = sources.at(x + dx, z + dz);
                if (source == null || source.deposit().stage() == 0) {
                    continue;
                }
                var water = source.water();
                near.add(new Near(x + dx, z + dz, water.floor(), water.top() + 0.9, source.deposit().stage() / 3f, MineralFilm.tint(source.deposit())));
                low = Math.min(low, water.floor() - (int) BELOW);
                high = Math.max(high, water.top() + 1 + (int) ABOVE);
            }
        }
        if (near.isEmpty()) {
            return;
        }
        var rock = new BlockPos.MutableBlockPos();
        var beside = new BlockPos.MutableBlockPos();
        for (int y = Math.max(low, from); y <= Math.min(high, to - 1); y++) {
            if (!MineralDeposit.holds(level.getBlockState(rock.set(x, y, z)))) {
                continue;
            }
            for (var side : Direction.values()) {
                if (side != Direction.DOWN && inside.test(beside.setWithOffset(rock, side)) && !level.getBlockState(beside).canOcclude()
                        // The water of a pool is drawn before this, and would have the crust on top. It has a crust of its own.
                        && !RiverMouth.covered(beside.getX(), beside.getY(), beside.getZ())) {
                    face(rock, side, near, LevelRenderer.getLightColor(level, beside));
                }
            }
        }
    }

    private void face(BlockPos rock, Direction side, List<Near> near, int light) {
        // Two directions across the face, chosen so that the pieces wind counterclockwise as seen from outside.
        boolean top = side == Direction.UP;
        var across = top ? Direction.SOUTH : side.getCounterClockWise();
        var up = top ? Direction.EAST : Direction.UP;
        int[][] colors = new int[PIECES + 1][PIECES + 1];
        for (int i = 0; i <= PIECES; i++) {
            for (int j = 0; j <= PIECES; j++) {
                var at = corner(side, across, up, (float) i / PIECES, (float) j / PIECES);
                colors[i][j] = crust(rock.getX() + at[0], rock.getY() + at[1], rock.getZ() + at[2], near, top);
            }
        }
        float shade = level.getShade(side, true);
        for (int i = 0; i < PIECES; i++) {
            for (int j = 0; j < PIECES; j++) {
                int[][] corners = { { i, j }, { i + 1, j }, { i + 1, j + 1 }, { i, j + 1 } };
                int most = 0;
                for (int[] corner : corners) {
                    most = Math.max(most, FastColor.ARGB32.alpha(colors[corner[0]][corner[1]]));
                }
                if (most < 6) {
                    continue;
                }
                for (int[] corner : corners) {
                    float u = (float) corner[0] / PIECES;
                    float v = (float) corner[1] / PIECES;
                    var at = corner(side, across, up, u, v);
                    int color = colors[corner[0]][corner[1]];
                    out.addVertex(pose, rock.getX() - origin.getX() + at[0] + side.getStepX() * GAP, rock.getY() - origin.getY() + at[1]
                        + side.getStepY() * GAP, rock.getZ() - origin.getZ() + at[2] + side.getStepZ() * GAP)
                        .setColor(FastColor.ARGB32.color(FastColor.ARGB32.alpha(color), Math.round(FastColor.ARGB32.red(color) * shade),
                            Math.round(FastColor.ARGB32.green(color) * shade), Math.round(FastColor.ARGB32.blue(color) * shade)))
                        .setUv(sprite.getU(u), sprite.getV(1 - v)).setLight(light)
                        .setNormal(pose, side.getStepX(), side.getStepY(), side.getStepZ());
                }
            }
        }
    }

    private static float[] corner(Direction side, Direction across, Direction up, float i, float j) {
        return new float[] {
            .5f + .5f * side.getStepX() + (i - .5f) * across.getStepX() + (j - .5f) * up.getStepX(),
            .5f + .5f * side.getStepY() + (j - .5f) * up.getStepY(),
            .5f + .5f * side.getStepZ() + (i - .5f) * across.getStepZ() + (j - .5f) * up.getStepZ()
        };
    }

    /** The colour and thickness of the crust at a point: the marks of all water near it, mixed by how near each is. */
    private static int crust(double x, double y, double z, List<Near> near, boolean top) {
        double thickest = 0;
        double total = 0;
        double[] mixed = new double[4];
        for (var water : near) {
            double dx = Math.max(0, Math.max(water.x() - x, x - water.x() - 1)) / BESIDE;
            double dz = Math.max(0, Math.max(water.z() - z, z - water.z() - 1)) / BESIDE;
            double dy = y > water.top() ? (y - water.top()) / ABOVE : y < water.floor() + 1 ? (water.floor() + 1 - y) / BELOW : 0;
            double wet = 1 - Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (wet <= 0) {
                continue;
            }
            double weight = wet * wet * wet;
            thickest = Math.max(thickest, wet * water.strength());
            total += weight;
            mixed[0] += weight * FastColor.ARGB32.alpha(water.color());
            mixed[1] += weight * FastColor.ARGB32.red(water.color());
            mixed[2] += weight * FastColor.ARGB32.green(water.color());
            mixed[3] += weight * FastColor.ARGB32.blue(water.color());
        }
        if (total == 0) {
            return 0;
        }
        // Down a wall the uneven places are drawn out into streaks.
        double uneven = 0.65 * noise(x * 0.55, y * (top ? 0.55 : 0.2), z * 0.55) + 0.35 * noise(x * 1.3 + 40, y * (top ? 1.3 : 0.45), z * 1.3 + 17);
        double cover = Mth.clamp(thickest * (0.35 + 1.25 * uneven), 0, 1);
        cover = cover * cover * (3 - 2 * cover);
        return FastColor.ARGB32.color((int) Math.round(mixed[0] / total * cover), (int) (mixed[1] / total), (int) (mixed[2] / total),
            (int) (mixed[3] / total));
    }

    /** Smooth noise of a place, 0 to 1. */
    static double noise(double x, double y, double z) {
        int ix = Mth.floor(x);
        int iy = Mth.floor(y);
        int iz = Mth.floor(z);
        double fx = Mth.smoothstep(x - ix);
        double fy = Mth.smoothstep(y - iy);
        double fz = Mth.smoothstep(z - iz);
        return Mth.lerp3(fx, fy, fz, hash(ix, iy, iz), hash(ix + 1, iy, iz), hash(ix, iy + 1, iz), hash(ix + 1, iy + 1, iz),
            hash(ix, iy, iz + 1), hash(ix + 1, iy, iz + 1), hash(ix, iy + 1, iz + 1), hash(ix + 1, iy + 1, iz + 1));
    }

    private static double hash(int x, int y, int z) {
        long h = Mth.getSeed(x, y, z) * 0x9E3779B97F4A7C15L;
        return (h >>> 40) / (double) (1 << 24);
    }
}
