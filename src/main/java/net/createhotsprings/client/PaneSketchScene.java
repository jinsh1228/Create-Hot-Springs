package net.createhotsprings.client;

import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Lets a Ponder scene draw on the windows of its bathroom. */
public final class PaneSketchScene {
    private PaneSketchScene() {
    }

    public static void draw(Level level, BlockPos spout, Direction side, Vec3 from, Vec3 to) {
        if (level.getBlockEntity(spout) instanceof BathSpoutBlockEntity bath) {
            IndoorSteam.sketch(bath, side, from, to);
        }
    }
}
