package net.createhotsprings.decor;

import java.util.EnumMap;
import java.util.Map;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Shapes drawn for a block that faces north, turned to the other sides. */
final class Shapes16 {
    private Shapes16() { }

    static Map<Direction, VoxelShape> turned(VoxelShape north) {
        var out = new EnumMap<Direction, VoxelShape>(Direction.class);
        var shape = north;
        for (var side : new Direction[] {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST}) {
            out.put(side, shape);
            var next = new VoxelShape[] {Shapes.empty()};
            // A quarter turn clockwise, seen from above, takes (x, z) to (1 - z, x).
            shape.forAllBoxes((x1, y1, z1, x2, y2, z2) -> next[0] = Shapes.or(next[0], Shapes.box(1 - z2, y1, x1, 1 - z1, y2, x2)));
            shape = next[0];
        }
        return out;
    }
}
