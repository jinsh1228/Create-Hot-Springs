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
        // Skip the collision iterator only if the entire swept box stays in a single
        // empty cell. Check below for tall shapes (fences and sloped troughs).
        if (!touched) {
            int bx = Mth.floor(box.minX);
            int by = Mth.floor(box.minY);
            int bz = Mth.floor(box.minZ);
            if (box.maxX + Math.max(dx, 0) < bx + 1 && box.minX + dx > bx
                    && box.maxY + Math.max(dy, 0) < by + 1 && box.minY + dy > by
                    && box.maxZ + Math.max(dz, 0) < bz + 1 && box.minZ + dz > bz) {
                var cell = new BlockPos(bx, by, bz);
                if (level.isEmptyBlock(cell) && level.isEmptyBlock(cell.below())) {
                    setBoundingBox(box.move(dx, dy, dz));
                    setLocationFromBoundingbox();
                    return;
                }
            }
        }
        super.move(dx, dy, dz);
        if (onGround || Math.abs(getBoundingBox().minY - box.minY - dy) > 1.0e-6) {
            touched = true;
        }
    }
}
