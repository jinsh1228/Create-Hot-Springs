package net.createhotsprings.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

/** Vapour and spray tend to share the same air cells. Keep a tick-local light and collision cache, and remember each particle's light across frames. */
abstract class WaterParticle extends TextureSheetParticle {
    private static final int SIZE = 8192;
    private static final long[] POSITIONS = new long[SIZE];
    private static final long[] TICKS = new long[SIZE];
    private static final int[] LEVELS = new int[SIZE];
    private static final int[] LIGHT = new int[SIZE];
    /** What the cells hold that many particles pass through in a tick. */
    private static final long[] CELLS = new long[SIZE];
    private static final long[] CELL_TICKS = new long[SIZE];
    private static final int[] CELL_LEVELS = new int[SIZE];
    private static final byte[] HOLDS = new byte[SIZE];
    private static final byte SOLID = 1;
    private static final byte TALL = 2;
    /** Particles move and render on the render thread alone. */
    private static final BlockPos.MutableBlockPos CELL = new BlockPos.MutableBlockPos();
    private boolean touched;
    private long lightTick = Long.MIN_VALUE;
    private int cachedLight;

    WaterParticle(ClientLevel level, double x, double y, double z) {
        super(level, x, y, z);
    }

    static int lightAt(ClientLevel level, int bx, int by, int bz) {
        long cell = BlockPos.asLong(bx, by, bz);
        int slot = (int) it.unimi.dsi.fastutil.HashCommon.mix(cell) & (SIZE - 1);
        int world = System.identityHashCode(level);
        long tick = level.getGameTime();
        if (POSITIONS[slot] != cell || TICKS[slot] != tick || LEVELS[slot] != world) {
            LIGHT[slot] = LevelRenderer.getLightColor(level, CELL.set(bx, by, bz));
            POSITIONS[slot] = cell;
            TICKS[slot] = tick;
            LEVELS[slot] = world;
        }
        return LIGHT[slot];
    }

    @Override
    protected int getLightColor(float partial) {
        long tick = level.getGameTime();
        if (lightTick != tick) {
            lightTick = tick;
            cachedLight = lightAt(level, Mth.floor(x), Mth.floor(y), Mth.floor(z));
        }
        return cachedLight;
    }

    @Override
    public void move(double dx, double dy, double dz) {
        if (dx == 0 && dy == 0 && dz == 0) {
            return;
        }
        var box = getBoundingBox();
        if (!touched && clear(level, box, dx, dy, dz)) {
            setBoundingBox(box.move(dx, dy, dz));
            setLocationFromBoundingbox();
            return;
        }
        super.move(dx, dy, dz);
        if (onGround || Math.abs(getBoundingBox().minY - box.minY - dy) > 1.0e-6) {
            touched = true;
        }
    }

    /**
     * Whether the entire swept box holds nothing to run into, and the cells below it no tall shape (fences and sloped troughs), so that the
     * search for collisions can be left out.
     */
    static boolean clear(ClientLevel level, AABB box, double dx, double dy, double dz) {
        int x0 = Mth.floor(box.minX + Math.min(dx, 0));
        int y0 = Mth.floor(box.minY + Math.min(dy, 0)) - 1;
        int z0 = Mth.floor(box.minZ + Math.min(dz, 0));
        int x1 = Mth.floor(box.maxX + Math.max(dx, 0));
        int y1 = Mth.floor(box.maxY + Math.max(dy, 0));
        int z1 = Mth.floor(box.maxZ + Math.max(dz, 0));
        if (x1 - x0 > 1 || y1 - y0 > 2 || z1 - z0 > 1) {
            return false;
        }
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                for (int y = y0; y <= y1; y++) {
                    if ((holds(level, x, y, z) & (y == y0 ? TALL : SOLID)) != 0) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    private static byte holds(ClientLevel level, int x, int y, int z) {
        long cell = BlockPos.asLong(x, y, z);
        int slot = (int) it.unimi.dsi.fastutil.HashCommon.mix(cell) & (SIZE - 1);
        int world = System.identityHashCode(level);
        long tick = level.getGameTime();
        if (CELLS[slot] != cell || CELL_TICKS[slot] != tick || CELL_LEVELS[slot] != world) {
            var state = level.getBlockState(CELL.set(x, y, z));
            HOLDS[slot] = state.isAir() ? 0
                : (byte) ((state.hasLargeCollisionShape() ? TALL : 0) | (state.getCollisionShape(level, CELL).isEmpty() ? 0 : SOLID));
            CELLS[slot] = cell;
            CELL_TICKS[slot] = tick;
            CELL_LEVELS[slot] = world;
        }
        return HOLDS[slot];
    }
}
