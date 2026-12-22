package net.createhotsprings.spa;

import java.util.ArrayList;
import java.util.List;

import net.createhotsprings.bath.BathShape;
import net.createhotsprings.bath.BlockCache;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;

/** The jet nozzles and the pairs of electrode plates in the walls of a bath. The bath looks for them about once a second. */
public record BathFittings(List<Jet> jets, List<Field> fields) {
    public static final BathFittings NONE = new BathFittings(List.of(), List.of());

    /** A jet nozzle and the way it blows. */
    public record Jet(BlockPos pos, Direction facing) { }

    /** Two plates that face each other across {@code gap} cells of water; {@code along} points from the first to the second. */
    public record Field(BlockPos first, BlockPos second, Direction along, int gap) { }

    public boolean isEmpty() {
        return jets.isEmpty() && fields.isEmpty();
    }

    private static boolean fitting(BlockState state) {
        return state.getBlock() instanceof JetNozzleBlock || state.getBlock() instanceof ElectrodeBlock;
    }

    public static BathFittings survey(Level level, BathShape shape) {
        if (!shape.whole()) {
            return NONE;
        }
        // Hardly any bath has fittings, and the chunks can tell so without a look at every wall.
        var blocks = new BlockCache(level);
        var bounds = shape.bounds();
        int top = shape.columns().getFirst().getY();
        if (!blocks.mayHold((int) bounds.minX - 1, (int) Math.floor(bounds.minY) - 1, (int) bounds.minZ - 1, (int) bounds.maxX, top, (int) bounds.maxZ,
            BathFittings::fitting)) {
            return NONE;
        }
        List<Jet> jets = new ArrayList<>();
        List<Field> fields = new ArrayList<>();
        for (var column : shape.columns()) {
            int bottom = shape.bottomY(column);
            for (int y = bottom; y <= column.getY(); y++) {
                for (var side : Direction.Plane.HORIZONTAL) {
                    int x = column.getX() + side.getStepX();
                    int z = column.getZ() + side.getStepZ();
                    if (shape.contains(x, z) && shape.bottomY(x, z) <= y) {
                        continue;
                    }
                    var state = blocks.state(x, y, z);
                    if (!fitting(state)) {
                        continue;
                    }
                    var wall = new BlockPos(x, y, z);
                    var facing = state.getValue(HorizontalDirectionalBlock.FACING);
                    if (facing != side.getOpposite()) {
                        continue;
                    }
                    if (state.getBlock() instanceof JetNozzleBlock) {
                        jets.add(new Jet(wall, facing));
                    } else if (facing.getAxisDirection() == Direction.AxisDirection.POSITIVE) {
                        var partner = ElectrodeBlock.partner(level, wall, state);
                        if (partner != null) {
                            fields.add(new Field(wall, partner, facing, wall.distManhattan(partner) - 1));
                        }
                    }
                }
            }
        }
        return jets.isEmpty() && fields.isEmpty() ? NONE : new BathFittings(List.copyOf(jets), List.copyOf(fields));
    }
}
