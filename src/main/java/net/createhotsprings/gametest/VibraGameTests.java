package net.createhotsprings.gametest;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.VibraBlock;
import net.createhotsprings.registry.HSBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class VibraGameTests {
    @GameTest(template = "empty")
    public static void submergedJetsToggleIndependently(GameTestHelper h) {
        BathGameTests.buildBath(h);
        var plate = new BlockPos(3, 1, 2);
        h.setBlock(plate, HSBlocks.VIBRA.get());
        h.setBlock(plate.east(), HSBlocks.VIBRA.get());
        h.runAfterDelay(5, () -> {
            var spout = BathGameTests.spout(h);
            var shape = spout.shape();
            h.assertTrue(shape.whole() && shape.capacity() == 9000 && shape.drains().isEmpty(), "Sealed floor");
            h.assertTrue(!VibraBlock.active(h.getBlockState(plate), 0), "Dry jet is silent");
            spout.pour(BathGameTests.hotSpringWater(BathGameTests.chloride(h, 39), 4500, 312.15),
                IFluidHandler.FluidAction.EXECUTE);
            var pos = h.absolutePos(plate);
            double depth = shape.surface(spout.water().amount()) - pos.getY() - 1;
            h.assertTrue(depth == .5 && VibraBlock.active(h.getBlockState(plate), depth), "Half-filled bath");
            var before = spout.water().save();
            var player = h.makeMockPlayer(GameType.SURVIVAL);
            var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
            h.getBlockState(plate).useWithoutItem(h.getLevel(), player, hit);
            h.assertTrue(!VibraBlock.active(h.getBlockState(plate), depth)
                && VibraBlock.active(h.getBlockState(plate.east()), depth), "Switch is local");
            h.getBlockState(plate).useWithoutItem(h.getLevel(), player, hit);
            h.assertTrue(VibraBlock.active(h.getBlockState(plate), depth), "Restarted");
            h.assertTrue(before.equals(spout.water().save()), "Jets leave bath contents alone");
            h.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void woodenBathWithJet(GameTestHelper h) {
        BathGameTests.buildBath(h);
        for (int x = 1; x <= 5; x++) {
            for (int z = 0; z <= 4; z++) {
                h.setBlock(new BlockPos(x, 1, z), Blocks.OAK_PLANKS);
                var rim = new BlockPos(x, 2, z);
                if (h.getBlockState(rim).is(Blocks.STONE_BRICKS)) {
                    h.setBlock(rim, Blocks.OAK_PLANKS);
                }
            }
        }
        h.setBlock(new BlockPos(3, 1, 2), HSBlocks.VIBRA.get());
        h.runAfterDelay(5, () -> {
            h.assertTrue(BathGameTests.spout(h).shape().hinoki(), "Jet keeps the wooden bath bonus");
            h.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void bubbleFootprintIsClippedToTheBath(GameTestHelper h) {
        BathGameTests.buildBath(h);
        var center = new BlockPos(3, 1, 2);
        var corner = center.north().west();
        h.setBlock(center, HSBlocks.VIBRA.get());
        h.runAfterDelay(5, () -> {
            var bath = BathGameTests.spout(h);
            var level = h.getLevel();
            double bottom = bath.shape().bottomY();
            h.assertTrue(VibraBlock.bubblingColumns(level, bath, bottom).isEmpty(), "Dry floor");
            double surface = bottom + .6;
            h.assertTrue(VibraBlock.bubblingColumns(level, bath, surface).size() == 9, "Small bath clips the circle");
            h.setBlock(corner, HSBlocks.VIBRA.get());
            h.assertTrue(VibraBlock.bubblingColumns(level, bath, surface).size() == 9, "No duplicated streams");
            h.setBlock(center, Blocks.SMOOTH_STONE);
            var jets = java.util.List.of(corner);
            h.assertTrue(VibraBlock.density(jets, corner.east(2), .5f, .5f) > 0, "Spreads beyond 3x3");
            h.assertTrue(VibraBlock.density(jets, corner.east(2).south(2), .5f, .5f) == 0, "No square corners");
            h.assertTrue(VibraBlock.density(jets, corner.east(2), 1, .5f) == 0, "Radial boundary");
            var clipped = VibraBlock.bubblingColumns(level, bath, surface);
            h.assertTrue(clipped.size() == 9 && clipped.containsKey(h.absolutePos(center.above())), "Corner circle intersects nine cells");
            h.setBlock(center.above(2), HSBlocks.BATH_COVER.get());
            h.assertTrue(VibraBlock.bubblingColumns(level, bath, surface).size() == 8, "Covered water excluded");
            h.succeed();
        });
    }
}
