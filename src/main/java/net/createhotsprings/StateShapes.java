package net.createhotsprings;

import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The outlines of a block, made once for each of its states: the game asks for them on every move of anything beside it. */
public final class StateShapes {
    private final Function<BlockState, VoxelShape> outline;
    private final ConcurrentHashMap<BlockState, VoxelShape> made = new ConcurrentHashMap<>();

    public StateShapes(Function<BlockState, VoxelShape> outline) {
        this.outline = outline;
    }

    public VoxelShape of(BlockState state) {
        var shape = made.get(state);
        return shape != null ? shape : made.computeIfAbsent(state, outline);
    }
}
