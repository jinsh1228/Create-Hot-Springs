package net.createhotsprings.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;

/** Vapour and spray tend to share the same air cells. Keep a small, tick-local light cache. */
abstract class WaterParticle extends TextureSheetParticle {
    private static final int SIZE = 2048;
    private static final long[] POSITIONS = new long[SIZE];
    private static final long[] TICKS = new long[SIZE];
    private static final int[] LEVELS = new int[SIZE];
    private static final int[] LIGHT = new int[SIZE];
    /** Particles move on the render thread alone. */
    private static final BlockPos.MutableBlockPos CELL = new BlockPos.MutableBlockPos();
    private boolean touched;

    WaterParticle(ClientLevel level, double x, double y, double z) {
        super(level, x, y, z);
    }

    @Override
    protected int getLightColor(float partial) {
        long cell = BlockPos.asLong(Mth.floor(x), Mth.floor(y), Mth.floor(z));
        int slot = (int) it.unimi.dsi.fastutil.HashCommon.mix(cell) & (SIZE - 1);
        int world = System.identityHashCode(level);
        long tick = level.getGameTime();
        if (POSITIONS[slot] != cell || TICKS[slot] != tick || LEVELS[slot] != world) {
            LIGHT[slot] = super.getLightColor(partial);
            POSITIONS[slot] = cell;
            TICKS[slot] = tick;
            LEVELS[slot] = world;
        }
        return LIGHT[slot];
    }

    @Override
    public void move(double dx, double dy, double dz) {
        var box = getBoundingBox();
        // Skip the collision iterator only if the entire swept box holds nothing to run into, and the
        // cells below it no tall shape (fences and sloped troughs).
        if (!touched && clear(Mth.floor(box.minX + Math.min(dx, 0)), Mth.floor(box.minY + Math.min(dy, 0)) - 1, Mth.floor(box.minZ + Math.min(dz, 0)),
                Mth.floor(box.maxX + Math.max(dx, 0)), Mth.floor(box.maxY + Math.max(dy, 0)), Mth.floor(box.maxZ + Math.max(dz, 0)))) {
            setBoundingBox(box.move(dx, dy, dz));
            setLocationFromBoundingbox();
            return;
        }
        super.move(dx, dy, dz);
        if (onGround || Math.abs(getBoundingBox().minY - box.minY - dy) > 1.0e-6) {
            touched = true;
        }
    }

    private boolean clear(int x0, int y0, int z0, int x1, int y1, int z1) {
        if (x1 - x0 > 1 || y1 - y0 > 2 || z1 - z0 > 1) {
            return false;
        }
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                for (int y = y0; y <= y1; y++) {
                    var state = level.getBlockState(CELL.set(x, y, z));
                    if (state.isAir()) {
                        continue;
                    }
                    if (y == y0 ? state.hasLargeCollisionShape() : !state.getCollisionShape(level, CELL).isEmpty()) {
                        return false;
                    }
                }
            }
        }
        return true;
    }
}
