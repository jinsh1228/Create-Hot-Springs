package net.createhotsprings.worldgen;

import java.util.ArrayList;
import java.util.List;

import net.createhotsprings.bath.SmallVentBlock;
import net.createhotsprings.registry.HSBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;

/** The places besides its own vent where the spring of a lake comes up, in turn on the bed and in the shore. */
public final class SideVents {
    /** Water columns of a lake for each vent. */
    private static final int COLUMNS = 450;
    private static final int LEAST = 3;
    private static final int MOST = 8;
    /** Blocks between two vents of a lake. */
    public static final int APART = 7;
    /** Places compared for each vent; the one furthest from the others is taken. */
    private static final int COMPARED = 12;

    /** A block of the shore or the bed, and the side of it the water comes out of. */
    public record Mouth(BlockPos pos, Direction facing) { }

    private SideVents() { }

    /** How many a lake of this many water columns has. */
    public static int count(int columns) {
        return Math.clamp(columns / COLUMNS, LEAST, MOST);
    }

    /** Whether a vent may come up through a bed this deep: deep enough to be apart from the shore, and shallow enough to be seen from it. */
    static boolean bed(int depth) {
        return depth >= 2 && depth <= 4;
    }

    static List<Mouth> spread(List<Mouth> shore, List<Mouth> bed, BlockPos main, int count, RandomSource random) {
        var chosen = new ArrayList<Mouth>();
        for (int i = 0; i < count; i++) {
            var from = i % 2 == 0 && !bed.isEmpty() || shore.isEmpty() ? bed : shore;
            Mouth best = null;
            double furthest = APART * APART;
            for (int attempt = 0; attempt < COMPARED && !from.isEmpty(); attempt++) {
                var mouth = from.get(random.nextInt(from.size()));
                double nearest = mouth.pos().distSqr(main);
                for (var other : chosen) {
                    nearest = Math.min(nearest, mouth.pos().distSqr(other.pos()));
                }
                if (nearest >= furthest) {
                    furthest = nearest;
                    best = mouth;
                }
            }
            if (best != null) {
                chosen.add(best);
            }
        }
        return List.copyOf(chosen);
    }

    static void set(LevelAccessor level, Mouth mouth) {
        level.setBlock(mouth.pos(), HSBlocks.SMALL_SPRING_VENT.get().defaultBlockState().setValue(SmallVentBlock.FACING, mouth.facing()),
            Block.UPDATE_CLIENTS);
    }
}
