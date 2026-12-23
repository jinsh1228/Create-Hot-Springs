package net.createhotsprings.gametest;

import java.util.ArrayList;
import java.util.List;
import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.PaneSketch;
import net.createhotsprings.bath.RoomClimate;
import net.createhotsprings.bath.SteamRoom;
import net.createhotsprings.bath.Wetness;
import net.createhotsprings.network.PaneSketchPayload;
import net.createhotsprings.registry.HSAttachments;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSMobEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class CondensationGameTests {
    private static final BlockPos BATH = new BlockPos(3, 1, 2);
    private static final BlockPos WINDOW = new BlockPos(1, 2, 2);
    private static final BlockPos PARTITION = new BlockPos(5, 2, 2);
    private static final BlockPos NEIGHBOUR = new BlockPos(9, 2, 2);

    /** Two closed rooms side by side: a window to the west, one in the wall between them and one in the east wall of the second. */
    private static void rooms(GameTestHelper h) {
        for (int x = 1; x <= 9; x++) {
            for (int y = 1; y <= 4; y++) {
                for (int z = 0; z <= 4; z++) {
                    boolean wall = x == 1 || x == 5 || x == 9 || z == 0 || z == 4 || y == 4;
                    h.setBlock(new BlockPos(x, y, z), wall ? Blocks.SPRUCE_PLANKS : Blocks.AIR);
                }
            }
        }
        h.setBlock(WINDOW, Blocks.GLASS_PANE);
        h.setBlock(PARTITION, Blocks.WHITE_STAINED_GLASS);
        h.setBlock(NEIGHBOUR, Blocks.GLASS);
    }

    private static SteamRoom survey(GameTestHelper h) {
        return SteamRoom.survey(h.getLevel(), h.absolutePos(BATH));
    }

    @GameTest(template = "empty", batch = "condensation", skyAccess = true)
    public static void onlyTheInsideOfTheBathroomsOwnWindowsFogs(GameTestHelper h) {
        rooms(h);
        var room = survey(h);
        h.assertTrue(room.panes().size() == 2, "The window and the partition face the bathroom, got " + room.panes());
        h.assertTrue(room.panes().contains(new SteamRoom.Pane(h.absolutePos(WINDOW), h.getTestRotation().rotate(Direction.EAST))), "The window fogs on its inside");
        h.assertTrue(room.panes().contains(new SteamRoom.Pane(h.absolutePos(PARTITION), h.getTestRotation().rotate(Direction.WEST))),
            "The partition fogs on the side of the bath");
        h.assertTrue(room.roofed().length == 9, "Drops hang under the nine blocks of the ceiling, got " + room.roofed().length);

        // A skylight looks down into the room; one with a hole beside it does not fog at all.
        h.setBlock(new BlockPos(3, 4, 2), Blocks.GLASS);
        h.assertTrue(survey(h).panes().contains(new SteamRoom.Pane(h.absolutePos(new BlockPos(3, 4, 2)), Direction.DOWN)), "A skylight fogs from below");
        h.setBlock(new BlockPos(2, 4, 2), Blocks.AIR);
        h.assertTrue(survey(h).panes().isEmpty() && survey(h).roofed().length == 0, "Nothing condenses in a vented room");
        h.setBlock(new BlockPos(2, 4, 2), HSBlocks.VENTILATION_FAN.get().defaultBlockState().setValue(DirectionalBlock.FACING, Direction.DOWN));
        h.assertTrue(survey(h).panes().isEmpty(), "Nor under a fan");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "condensation")
    public static void coldFogsTheWindowsAndWarmthDoesNot(GameTestHelper h) {
        float steam = SteamRoom.settled(41);
        var winter = RoomClimate.of(-5, .6, 41, steam);
        var spring = RoomClimate.of(15, .55, 41, steam);
        var desert = RoomClimate.of(35, .25, 41, steam);
        h.assertTrue(winter.humidity() > .9 && winter.humidity() < 1 && winter.celsius() > 10 && winter.celsius() < 41, "A bathroom is damp and warm: " + winter);
        h.assertTrue(winter.window(-5) > .8, "Windows fog over on a cold day, got " + winter.window(-5));
        h.assertTrue(spring.window(15) > .2 && spring.window(15) < winter.window(-5), "Less on a mild one, got " + spring.window(15));
        h.assertTrue(desert.window(35) == 0, "Not at all in the heat, got " + desert.window(35));
        h.assertTrue(winter.window(12) < winter.window(-5), "A pane to a room of the house fogs less than one to the open");
        h.assertTrue(winter.window(winter.celsius()) < .15f, "Glass with the bathroom on both sides stays clear, got " + winter.window(winter.celsius()));
        h.assertTrue(winter.ceiling() > desert.ceiling() && desert.ceiling() >= 0, "A cold ceiling drips more");
        var aired = RoomClimate.of(-5, .6, 41, 0);
        h.assertTrue(aired.celsius() == -5 && aired.humidity() == .6, "Without steam the air is that of outside");
        h.assertTrue(aired.window(-5) == 0 && aired.ceiling() == 0, "Dry air leaves nothing");
        h.assertTrue(Math.abs(new RoomClimate(20, .5, 20).dewPoint() - 9.3) < .1, "The dew point of 20 °C at 50 % is 9.3 °C");
        h.assertTrue(Math.abs(new RoomClimate(25, 1, 25).dewPoint() - 25) < 1e-6, "Saturated air is at its dew point");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "condensation")
    public static void fogAndDropsOutlastTheSteam(GameTestHelper h) {
        float steam = 1;
        float fog = 1;
        float drops = 1;
        int seconds = 0;
        while (steam > 0) {
            steam = SteamRoom.advance(steam, 41, true);
            fog = RoomClimate.fog(fog, 0);
            drops = RoomClimate.drip(drops, 0);
            seconds++;
        }
        h.assertTrue(fog > .6 && drops > .6, "Once the steam is gone after " + seconds + " s the panes are still wet");
        while (fog > 0) {
            float before = fog;
            fog = RoomClimate.fog(fog, 0);
            h.assertTrue(before - fog < .03, "The panes clear little by little");
            seconds++;
        }
        h.assertTrue(seconds >= RoomClimate.CLEARING_SECONDS && seconds <= RoomClimate.CLEARING_SECONDS + 1, "Clear after " + seconds + " s");
        for (int i = 0; i < RoomClimate.FOGGING_SECONDS + 1; i++) {
            fog = RoomClimate.fog(fog, .5f);
        }
        h.assertTrue(fog == .5f, "Fog settles where the air keeps it, got " + fog);
        h.succeed();
    }

    @GameTest(template = "empty", batch = "condensation")
    public static void aWetPlayerLooksWetUntilWipedOrDry(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        h.assertTrue(Wetness.of(player) == 0, "Dry at first");
        player.addEffect(new MobEffectInstance(HSMobEffects.WET, 2400, 0));
        h.assertTrue(Wetness.of(player) == 1, "Dripping right after the bath, got " + Wetness.of(player));
        player.addEffect(new MobEffectInstance(HSMobEffects.WET, 100, 0));
        h.assertTrue(player.getData(HSAttachments.WET_UNTIL) == h.getLevel().getGameTime() + 2400, "A shorter effect does not dry the body");
        player.removeEffect(HSMobEffects.WET);
        h.assertTrue(Wetness.of(player) == 0 && !player.hasData(HSAttachments.WET_UNTIL), "Wiping ends the look");
        h.assertTrue(Wetness.at(2400) == 1 && Wetness.at(600) < 1 && Wetness.at(1) > .2 && Wetness.at(0) == 0, "The look fades as the body dries");
        player.addEffect(new MobEffectInstance(HSMobEffects.CHILL, 100, 0));
        h.assertTrue(Wetness.of(player) == 0, "Other effects do not wet");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "condensation")
    public static void aFingerDrawsWithoutGapsAcrossPanes(GameTestHelper h) {
        int[][] ends = {{0, 0, 40, 13}, {5, 9, 5, 9}, {3, 20, -30, -4}, {-17, 2, -17, 33}, {8, 8, -9, 25}};
        for (int[] end : ends) {
            var squares = new ArrayList<int[]>();
            PaneSketch.line(end[0], end[1], end[2], end[3], (across, up) -> squares.add(new int[] {across, up}));
            h.assertTrue(squares.getFirst()[0] == end[0] && squares.getFirst()[1] == end[1], "A line begins at its first point");
            h.assertTrue(squares.getLast()[0] == end[2] && squares.getLast()[1] == end[3], "and ends at its last");
            h.assertTrue(squares.size() == 1 + Math.abs(end[2] - end[0]) + Math.abs(end[3] - end[1]), "It passes no square twice, got " + squares.size());
            for (int i = 1; i < squares.size(); i++) {
                int step = Math.abs(squares.get(i)[0] - squares.get(i - 1)[0]) + Math.abs(squares.get(i)[1] - squares.get(i - 1)[1]);
                h.assertTrue(step == 1, "Each square touches the next");
            }
        }
        // The square under a point, and back to its block, on all six sides and beyond the origin.
        for (var side : Direction.values()) {
            for (var pos : new BlockPos[] {new BlockPos(5, 70, 9), new BlockPos(-3, -60, -8)}) {
                var at = Vec3.atLowerCornerWithOffset(pos, .3, .8, .55);
                int across = PaneSketch.across(side, at);
                int up = PaneSketch.up(side, at);
                h.assertTrue(PaneSketch.pane(pos, side, across, up).equals(pos), "The square lies in its block, side " + side);
                int column = side.getAxis() == Direction.Axis.X ? 17 : 9;
                int row = side.getAxis().isVertical() ? 17 : 25;
                h.assertTrue(PaneSketch.square(across, up) == row * PaneSketch.SQUARES + column, "The square within the pane, side " + side);
            }
        }
        h.succeed();
    }

    @GameTest(template = "empty", batch = "condensation")
    public static void onlyGlassWithinReachIsDrawnOn(GameTestHelper h) {
        rooms(h);
        var player = FakePlayerFactory.getMinecraft(h.getLevel());
        player.setPos(h.absoluteVec(new Vec3(3.5, 1, 2.5)));
        var mark = List.of(1, 2);
        h.assertTrue(PaneSketch.allowed(player, new PaneSketchPayload(h.absolutePos(WINDOW), Direction.EAST, mark)), "Glass within reach");
        h.assertFalse(PaneSketch.allowed(player, new PaneSketchPayload(h.absolutePos(WINDOW).above(), Direction.EAST, mark)), "Not wood");
        h.assertFalse(PaneSketch.allowed(player, new PaneSketchPayload(h.absolutePos(WINDOW), Direction.EAST, List.of())), "Not without a mark");
        h.assertFalse(PaneSketch.allowed(player, new PaneSketchPayload(h.absolutePos(WINDOW), Direction.EAST, List.of(1, 1024))), "Not beside the pane");
        player.setPos(h.absoluteVec(new Vec3(3.5, 40, 2.5)));
        h.assertFalse(PaneSketch.allowed(player, new PaneSketchPayload(h.absolutePos(WINDOW), Direction.EAST, mark)), "Not from afar");
        h.succeed();
    }
}
