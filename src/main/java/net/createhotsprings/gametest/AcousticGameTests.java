package net.createhotsprings.gametest;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.flow.AcousticTrace;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class AcousticGameTests {
    private static final BlockPos WALL = new BlockPos(6, 2, 2);

    @GameTest(template = "empty")
    public static void wallsFilterByMaterialThicknessAndShape(GameTestHelper h) {
        var trace = new AcousticTrace(h.getLevel());
        var a = Vec3.atCenterOf(h.absolutePos(WALL.west(4)));
        var b = Vec3.atCenterOf(h.absolutePos(WALL.east(4)));
        h.assertTrue(trace.trace(a, b, false).gain() == 1, "Clear air");
        h.setBlock(WALL, Blocks.GLASS);
        var glass = trace.trace(a, b, false);
        h.setBlock(WALL, Blocks.OAK_PLANKS);
        var wood = trace.trace(b, a, false);
        h.setBlock(WALL, Blocks.STONE);
        var stone = trace.trace(a, b, false);
        h.assertTrue(glass.high() < 1 && glass.gain() < 1 && wood.gain() > stone.gain(), "Glass, wood and stone");
        h.assertTrue(stone.high() < stone.gain() && trace.trace(b, a, false).gain() == stone.gain(), "Reciprocal low pass");
        h.setBlock(WALL.south(), Blocks.STONE);
        var across = trace.trace(a, b.add(0, 0, 1), false);
        var within = trace.trace(a.add(0, 0, -.5), b.add(0, 0, .5), false);
        h.assertTrue(across.gain() == within.gain() && across.high() == within.high(), "One continuous wall across a block seam");
        h.setBlock(WALL.south(), Blocks.AIR);
        h.setBlock(WALL.east(), Blocks.STONE);
        h.setBlock(WALL.west(), Blocks.STONE);
        var thick = trace.trace(a, b, false);
        h.assertTrue(thick.gain() < stone.gain() && thick.high() < stone.high(), "Thicker stone");
        h.setBlock(WALL.east(), Blocks.AIR);
        h.setBlock(WALL.west(), Blocks.AIR);
        h.setBlock(WALL, Blocks.STONE_SLAB);
        h.assertTrue(trace.trace(a.add(0, .25, 0), b.add(0, .25, 0), false).gain() == 1, "Above slab");
        h.assertTrue(trace.trace(a.add(0, -.25, 0), b.add(0, -.25, 0), false).gain() < 1, "Through slab");
        h.setBlock(WALL.below(), Blocks.STONE);
        var door = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.EAST);
        h.setBlock(WALL, door);
        h.assertTrue(trace.trace(a, b, false).gain() < 1, "Closed door");
        h.setBlock(WALL, door.setValue(DoorBlock.OPEN, true));
        h.assertTrue(trace.trace(a, b, false).gain() == 1, "Open door");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "ridge", skyAccess = true)
    public static void waterfallsCarryOverARidgeButNotThroughARoof(GameTestHelper h) {
        var trace = new AcousticTrace(h.getLevel());
        var ridge = new AcousticTrace.Ridge();
        var a = Vec3.atCenterOf(h.absolutePos(new BlockPos(1, 2, 2)));
        var b = Vec3.atCenterOf(h.absolutePos(new BlockPos(13, 2, 2)));
        h.assertTrue(trace.trace(a, b, false).gain() == 1, "Clear ground");
        for (int x = 4; x <= 10; x++) {
            for (int z = 0; z < 5; z++) {
                h.setBlock(new BlockPos(x, 2, z), Blocks.STONE);
                h.setBlock(new BlockPos(x, 3, z), Blocks.STONE);
            }
        }
        var wall = trace.trace(a, b, false, ridge);
        var over = trace.over(a, b, wall, ridge);
        h.assertTrue(wall.gain() < .001f && over.gain() > .1f && over.gain() < .6f && over.high() < over.gain(), "Over the ridge");
        var reverse = trace.trace(b, a, false, ridge);
        h.assertTrue(Math.abs(trace.over(b, a, reverse, ridge).gain() - over.gain()) < .0001f, "Both directions");
        h.setBlock(new BlockPos(13, 3, 2), Blocks.STONE);
        h.setBlock(new BlockPos(12, 3, 2), Blocks.STONE);
        var roof = trace.trace(a, b, false, ridge);
        h.assertTrue(trace.over(a, b, roof, ridge).equals(roof), "Roof above the listener");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void soundCanBendOnlyThroughAnOpening(GameTestHelper h) {
        var trace = new AcousticTrace(h.getLevel());
        var a = Vec3.atCenterOf(h.absolutePos(WALL.west(4)));
        var b = Vec3.atCenterOf(h.absolutePos(WALL.east(4)));
        h.setBlock(WALL, Blocks.STONE);
        var blocked = trace.trace(a, b, false);
        var bend = trace.around(a, b, blocked, 0);
        h.assertTrue(bend.gain() > blocked.gain() && bend.gain() < 1 && bend.high() < 1, "Around a corner");
        h.setBlock(WALL.south(), Blocks.STONE);
        h.assertTrue(trace.around(a, b, blocked, 0).equals(blocked), "No opening");
        while (trace.raysLeft() > 0) {
            trace.trace(a, b, false);
        }
        h.assertTrue(trace.trace(a, b, false) == null, "Ray limit");
        trace.reset();
        h.assertTrue(trace.trace(a, b, true).middle() == 3.5, "Distance to first wall");
        h.succeed();
    }
}
