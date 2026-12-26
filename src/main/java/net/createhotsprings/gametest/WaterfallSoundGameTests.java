package net.createhotsprings.gametest;

import java.util.ArrayList;
import java.util.List;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.flow.FallAcoustics;
import net.createhotsprings.flow.FallAcoustics.Column;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.river.HotStreamBlock;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** How waterfalls are heard: by their size, and without a step over the distance to them. */
@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class WaterfallSoundGameTests {
    private static List<Column> wall(int x, int breadth, int height) {
        var columns = new ArrayList<Column>();
        for (int i = 0; i < breadth; i++) {
            columns.add(new Column(x + i, 0, 64, 64 + height - 1, 1, true));
        }
        return columns;
    }

    private static float loudness(List<Column> fall, double distance) {
        var heard = FallAcoustics.heard(fall, fall.getFirst().x() + .5, 66, distance + .5);
        return FallAcoustics.volume(heard.size())
            * FallAcoustics.carry(heard.distance(), FallAcoustics.reference(heard.size()), FallAcoustics.range(heard.size()));
    }

    @GameTest(template = "empty")
    public static void ordinaryWaterIsHeardOnlyWithItsNaturalLook(GameTestHelper h) {
        var ordinary = Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 8);
        h.assertTrue(!FallAcoustics.sounds(ordinary, false), "Falling ordinary water is heard without its look");
        h.assertTrue(FallAcoustics.sounds(ordinary, true), "Falling ordinary water is not heard with its look");
        h.assertTrue(!FallAcoustics.sounds(Blocks.WATER.defaultBlockState(), true), "Water that does not fall is heard");
        var hot = HSBlocks.HOT_STREAM.get().defaultBlockState().setValue(HotStreamBlock.FALLING, true);
        h.assertTrue(FallAcoustics.sounds(hot, false) && FallAcoustics.sounds(hot, true), "A hot fall is not heard");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void greaterFallsAreLouderAndCarryFurther(GameTestHelper h) {
        float before = 0;
        for (var fall : List.of(wall(0, 1, 2), wall(0, 1, 5), wall(0, 3, 10), wall(0, 6, 20), wall(0, 10, 30))) {
            var heard = FallAcoustics.heard(fall, .5, 66, 8.5);
            h.assertTrue(heard.size() > before, "A greater fall is not heard as greater: " + fall.size());
            before = heard.size();
        }
        h.assertTrue(loudness(wall(0, 1, 5), 4) >= .5, "A small fall close by is too faint: " + loudness(wall(0, 1, 5), 4));
        h.assertTrue(loudness(wall(0, 1, 5), 24) > .05, "A small fall is not heard at 24 blocks");
        h.assertTrue(loudness(wall(0, 6, 20), 64) > .05, "A great fall is not heard at 64 blocks");
        h.assertTrue(loudness(wall(0, 6, 20), 8) > loudness(wall(0, 1, 5), 8), "A great fall is not louder close by");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void loudnessHasNoStepOverTheDistance(GameTestHelper h) {
        for (var fall : List.of(wall(0, 1, 2), wall(0, 1, 6), wall(0, 8, 30))) {
            float before = loudness(fall, 0);
            float farthest = 0;
            for (double distance = .25; distance <= FallAcoustics.FARTHEST + 8; distance += .25) {
                float now = loudness(fall, distance);
                h.assertTrue(now <= before + 1e-6, "Louder further off at " + distance);
                // A quarter of a block is less than a player walks in a tick.
                h.assertTrue(before - now < .03, "A step of " + (before - now) + " at " + distance);
                if (now > 0) {
                    farthest = (float) distance;
                }
                before = now;
            }
            h.assertTrue(before == 0, "Still heard beyond every range");
            h.assertTrue(farthest >= 24, "Heard only up to " + farthest);
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void shelterDrawsTheRangeInLittleByLittle(GameTestHelper h) {
        h.assertTrue(FallAcoustics.range(1, 0) == FallAcoustics.SHELTERED, "A great fall in a cave carries " + FallAcoustics.range(1, 0));
        h.assertTrue(FallAcoustics.range(1, 1) == FallAcoustics.FARTHEST, "A great fall in the open carries " + FallAcoustics.range(1, 1));
        h.assertTrue(FallAcoustics.range(0, 0) == FallAcoustics.range(0), "A trickle carries less in a cave");
        float before = FallAcoustics.range(1, FallAcoustics.open(0));
        for (int light = 1; light <= 15; light++) {
            float now = FallAcoustics.range(1, FallAcoustics.open(light));
            h.assertTrue(now >= before && now - before <= 6.01f, "A step of " + (now - before) + " blocks at sky light " + light);
            before = now;
        }
        h.assertTrue(before == FallAcoustics.FARTHEST, "Full daylight is not the open");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void waterThatTouchesIsOneFall(GameTestHelper h) {
        var columns = new ArrayList<>(wall(0, 4, 8));
        // A strand that a gap of one block parts from the rest belongs to it.
        columns.add(new Column(5, 0, 64, 71, 1, true));
        // These do not: further off, and one far below.
        columns.add(new Column(12, 0, 64, 71, 1, true));
        columns.add(new Column(0, 1, 20, 27, 1, true));
        var falls = FallAcoustics.falls(columns);
        h.assertTrue(falls.size() == 3, "Falls: " + falls.size());
        h.assertTrue(falls.stream().anyMatch(fall -> fall.size() == 5), "The broad fall is in parts");
        h.assertTrue(FallAcoustics.falls(List.of()).isEmpty(), "A fall out of nothing");
        // The nearest water is where it is heard from, at the height of the ear.
        var heard = FallAcoustics.heard(wall(0, 4, 8), 10, 68, 3);
        h.assertTrue(heard.x() == 3.5 && heard.y() == 68 && heard.z() == .5, "Heard from " + heard.x() + " " + heard.y() + " " + heard.z());
        h.succeed();
    }
}
