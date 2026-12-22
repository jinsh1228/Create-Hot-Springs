package net.createhotsprings.gametest;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.SteamRoom;
import net.createhotsprings.registry.HSBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DirectionalBlock;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class SteamRoomGameTests {
    private static boolean sealed(GameTestHelper h) {
        return SteamRoom.survey(h.getLevel(), h.absolutePos(new BlockPos(3, 1, 2))).cells().length != 0;
    }

    @GameTest(template = "empty", batch = "ventilation", skyAccess = true)
    public static void highVentsAndFansReleaseSteam(GameTestHelper h) {
        for (int x = 1; x <= 5; x++) {
            for (int y = 1; y <= 4; y++) {
                for (int z = 0; z <= 4; z++) {
                    if (x == 1 || x == 5 || z == 0 || z == 4 || y == 4) {
                        h.setBlock(new BlockPos(x, y, z), Blocks.GLASS);
                    } else {
                        h.setBlock(new BlockPos(x, y, z), Blocks.AIR);
                    }
                }
            }
        }
        h.assertTrue(sealed(h), "Glass ceiling traps steam");
        var vent = new BlockPos(2, 4, 2);
        h.setBlock(vent, Blocks.AIR);
        h.assertTrue(!sealed(h), "Offset roof opening vents the room");
        var fan = HSBlocks.VENTILATION_FAN.get().defaultBlockState();
        h.setBlock(vent, fan.setValue(DirectionalBlock.FACING, Direction.DOWN));
        h.assertTrue(!sealed(h), "Downward ceiling fan vents the room");
        h.setBlock(vent, Blocks.GLASS);
        var low = new BlockPos(1, 1, 2);
        h.setBlock(low, Blocks.AIR);
        h.assertTrue(sealed(h), "Low opening leaves the upper pocket");
        h.setBlock(low, fan.setValue(DirectionalBlock.FACING, Direction.EAST));
        h.assertTrue(sealed(h), "Low fan does not reach steam");
        var wall = low.above(2);
        h.setBlock(wall, fan.setValue(DirectionalBlock.FACING, Direction.WEST));
        h.assertTrue(sealed(h), "Intake must face the room");
        h.setBlock(wall, fan.setValue(DirectionalBlock.FACING, Direction.EAST));
        h.assertTrue(!sealed(h), "High wall fan vents the room");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "steam_density")
    public static void steamBuildsAndClearsGradually(GameTestHelper h) {
        float warm = SteamRoom.advance(0, 40, false);
        float hot = SteamRoom.advance(0, 55, false);
        h.assertTrue(0 < warm && warm < hot && hot < 1, "Heat accelerates buildup");
        h.assertTrue(SteamRoom.advance(0, 20, false) == 0, "Cold water stays clear");
        float density = 0;
        for (int i = 0; i < 60; i++) {
            density = SteamRoom.advance(density, 55, false);
        }
        h.assertTrue(density == 1, "Density is bounded");
        for (int i = 0; i < 10; i++) {
            density = SteamRoom.advance(density, 55, true);
            h.assertTrue(i == 9 || density > 0, "Ventilation takes time");
        }
        h.assertTrue(density == 0, "Ventilation clears the room");
        h.succeed();
    }
}
