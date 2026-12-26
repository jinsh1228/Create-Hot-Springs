package net.createhotsprings.gametest;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.flow.ChannelBlock;
import net.createhotsprings.flow.ChannelEntity;
import net.createhotsprings.flow.FallCatch;
import net.createhotsprings.registry.HSBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The part of a tall fall that misses the flume below it. The outlet is only a place, always to the west of the flume. */
@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class FallCatchGameTests {
    private static final BlockPos FLUME = new BlockPos(6, 4, 2);
    private static final float LIP = .4f;
    private static final float WIDTH = .3125f;

    private static void flume(GameTestHelper h, BlockPos pos, Direction facing) {
        h.setBlock(pos, HSBlocks.FLUME.get().defaultBlockState().setValue(ChannelBlock.FACING, facing));
    }

    private static FallCatch look(GameTestHelper h, int drop) {
        var flume = h.absolutePos(FLUME);
        // The template may stand turned.
        var side = h.getTestRotation().rotate(Direction.EAST);
        return FallCatch.look(h.getLevel(), flume.relative(side.getOpposite()).above(drop), side, flume, LIP);
    }

    private static FallCatch.Part part(FallCatch flume, int across, int away) {
        return flume.parts().stream().filter(part -> part.across() == across && part.away() == away).findFirst().orElseThrow();
    }

    /** The height of a part's landing above the bottom of the flume. */
    private static double landing(FallCatch flume, int across, int away, int drop) {
        return part(flume, across, away).bottom() + drop;
    }

    private static java.util.List<FallCatch.Spill> spills(FallCatch flume, int drop) {
        float bottom = .19f - drop;
        return flume.spills(LIP, bottom, ChannelEntity.fallReach(20, LIP - bottom, 0), WIDTH);
    }

    private static boolean near(double a, double b) {
        return Math.abs(a - b) < .01;
    }

    @GameTest(template = "empty", batch = "fall_catch")
    public static void tallFallSpillsBesideAFlumeAcrossIt(GameTestHelper h) {
        flume(h, FLUME, Direction.NORTH);
        var caught = look(h, 10);
        h.assertTrue(caught != null && !caught.held(), "A tall fall is not cut at the flume");
        h.assertFalse(part(caught, 0, 1).spills(), "The flume itself lets water through");
        // The floor is the block at y 1, so its top lies two blocks below the flume.
        h.assertTrue(near(landing(caught, 0, 2, 10), -2) && near(landing(caught, 1, 1, 10), -2), "What misses the flume does not reach the floor: " + caught);
        var spills = spills(caught, 10);
        double share = spills.stream().mapToDouble(FallCatch.Spill::share).sum();
        h.assertTrue(share > .2 && share < .8, "The share beside the flume is " + share);
        for (var spill : spills) {
            h.assertTrue(spill.away() > 1.5 || Math.abs(spill.across()) > .5, "A spill lands in the flume: " + spill);
            var edge = spill.edge();
            h.assertTrue(near(Math.hypot(edge.outAcross(), edge.outAway()), 1), "The way off the edge has no length of 1: " + edge);
            h.assertTrue(near(Math.max(Math.abs(edge.fromAcross()) - .5, edge.fromAway() - 1.5), 0)
                && near(Math.max(Math.abs(edge.toAcross()) - .5, edge.toAway() - 1.5), 0), "The water is not torn at the edge of the flume: " + edge);
            h.assertTrue((spill.across() - edge.fromAcross()) * edge.outAcross() >= 0 && (spill.away() - edge.fromAway()) * edge.outAway() >= 0,
                "The water is thrown into the flume: " + spill);
        }
        h.assertTrue(caught.strike(1.38f) < 1.3f, "The caught water strikes the wall of the flume");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "fall_catch")
    public static void flumeRunningOnCatchesTheLeap(GameTestHelper h) {
        flume(h, FLUME, Direction.EAST);
        flume(h, FLUME.east(), Direction.EAST);
        var caught = look(h, 10);
        h.assertFalse(part(caught, 0, 2).spills(), "The next flume does not catch the leaping water");
        h.assertTrue(near(caught.strike(1.38f), 1.38), "The strike was moved though a flume lies there");
        h.assertTrue(spills(caught, 10).stream().allMatch(spill -> Math.abs(spill.across()) > .5), "Water falls through the next flume");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "fall_catch")
    public static void spillStopsAtWhatLiesBelow(GameTestHelper h) {
        flume(h, FLUME, Direction.NORTH);
        flume(h, FLUME.east().below(), Direction.NORTH);
        h.setBlock(FLUME.south().below(), Blocks.STONE);
        // A wall higher than the flume.
        h.setBlock(FLUME.north(), Blocks.STONE);
        var caught = look(h, 10);
        h.assertTrue(near(landing(caught, 0, 2, 10), -1 + .19), "The water does not fall into the lower flume: " + caught);
        h.assertTrue(near(landing(caught, 1, 1, 10), 0), "The water goes through a block: " + caught);
        h.assertTrue(near(part(caught, -1, 1).bottom(), caught.rim()), "The water goes through a wall: " + caught);
        h.assertTrue(spills(caught, 10).stream().noneMatch(spill -> spill.across() < -.5 && spill.away() < 1.5), "Water lands inside a wall");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "fall_catch")
    public static void lowFallKeepsTogether(GameTestHelper h) {
        h.assertTrue(look(h, 10) == null, "A fall onto no flume was cut");
        flume(h, FLUME, Direction.NORTH);
        var caught = look(h, 1);
        h.assertTrue(caught.held() && spills(caught, 1).isEmpty(), "A fall of one block spills");
        h.succeed();
    }

    /** What misses the flume goes on where it was, without a kink, and soon falls straight. */
    @GameTest(template = "empty", batch = "fall_catch")
    public static void missedWaterGoesOnWithoutAKink(GameTestHelper h) {
        float height = 10;
        float reach = .88f;
        for (float grade : new float[] {0, .5f, 1}) {
            h.assertTrue(near(FallCatch.time(height, height, reach, grade), 1), "The water is not at the flume at time 1");
            float time = FallCatch.time(18, height, reach, grade);
            h.assertTrue(near(grade * reach * time + (height - grade * reach) * time * time, 18), "Wrong time for a depth at grade " + grade);
        }
        float before = FallCatch.carried(1) - FallCatch.carried(.99f);
        float after = FallCatch.carried(1.01f) - FallCatch.carried(1);
        h.assertTrue(Math.abs(before - after) < 5e-4, "The water turns at the flume");
        h.assertTrue(FallCatch.carried(20) <= 1.5f, "The water never falls straight");
        h.succeed();
    }
}
