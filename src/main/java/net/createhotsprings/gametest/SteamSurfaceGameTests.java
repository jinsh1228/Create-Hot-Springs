package net.createhotsprings.gametest;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.spring.SteamSurface;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class SteamSurfaceGameTests {
    @GameTest(template = "empty", skyAccess = true)
    public static void openGroundKeepsTheHeightmapOrigin(GameTestHelper h) {
        var ground = new BlockPos(8, 1, 2);
        h.setBlock(ground, Blocks.GRASS_BLOCK);
        var expected = h.absolutePos(ground.above());
        var level = h.getLevel();
        h.assertTrue(level.getHeight(Heightmap.Types.MOTION_BLOCKING, expected.getX(), expected.getZ()) == expected.getY(),
            "Open ground has the expected heightmap height");
        h.assertTrue(SteamSurface.find(level, expected.getX(), expected.getZ()).orElseThrow().equals(expected),
            "Open ground keeps its original steam origin");
        h.succeed();
    }

    @GameTest(template = "empty", skyAccess = true)
    public static void leafyCanopyDoesNotRaiseTheOrigin(GameTestHelper h) {
        var ground = new BlockPos(8, 1, 2);
        h.setBlock(ground, Blocks.DIRT);
        h.setBlock(ground.above(3), Blocks.OAK_LEAVES);
        h.setBlock(ground.above(4), Blocks.SNOW);
        h.assertTrue(h.getBlockState(ground.above(4)).is(Blocks.SNOW), "Snow remains above the leaves");
        var expected = h.absolutePos(ground.above());
        var level = h.getLevel();
        h.assertTrue(level.getHeight(Heightmap.Types.MOTION_BLOCKING, expected.getX(), expected.getZ()) > expected.getY(),
            "The canopy is above the intended ground origin");
        h.assertTrue(SteamSurface.find(level, expected.getX(), expected.getZ()).orElseThrow().equals(expected),
            "Steam starts beneath the snowy leaf canopy at ground level");
        h.succeed();
    }

    @GameTest(template = "empty", skyAccess = true)
    public static void trunkMovesTheOriginToNearbyGroundInTheSameChunk(GameTestHelper h) {
        var ground = new BlockPos(8, 1, 2);
        h.setBlock(ground, Blocks.DIRT);
        for (int y = 1; y <= 3; y++) {
            h.setBlock(ground.above(y), Blocks.OAK_LOG);
        }
        h.setBlock(ground.above(4), Blocks.OAK_LEAVES);
        var trunk = h.absolutePos(ground.above());
        var level = h.getLevel();
        var origin = SteamSurface.find(level, trunk.getX(), trunk.getZ()).orElseThrow();
        h.assertTrue(!origin.equals(trunk) && origin.getY() == trunk.getY(), "Steam moves off the trunk to ground level");
        h.assertTrue(new ChunkPos(origin).equals(new ChunkPos(trunk)), "The hint stays within its source chunk");
        h.assertTrue(level.getBlockState(origin).isAir() && level.getBlockState(origin.above()).isAir(),
            "The entire wisp can start in air");
        h.assertTrue(SteamSurface.find(level, trunk.getX(), trunk.getZ()).orElseThrow().equals(origin),
            "The nearby ground origin is deterministic");
        h.succeed();
    }

    @GameTest(template = "empty", skyAccess = true)
    public static void roofsAreNotGeothermalSurfaces(GameTestHelper h) {
        var centre = new BlockPos(8, 3, 2);
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                h.setBlock(centre.offset(dx, 0, dz), Blocks.OAK_PLANKS);
            }
        }
        var roof = h.absolutePos(centre);
        h.assertTrue(SteamSurface.find(h.getLevel(), roof.getX(), roof.getZ()).isEmpty(),
            "A roof covering the search area has no geothermal surface origin");
        h.succeed();
    }
}
