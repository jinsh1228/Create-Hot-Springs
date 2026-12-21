package net.createhotsprings.gametest;

import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.state.properties.DripstoneThickness;
import net.neoforged.neoforge.gametest.GameTestHolder;

import net.createhotsprings.CreateHotSprings;

@GameTestHolder(CreateHotSprings.MOD_ID)
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class SeepGameTests {
    private SeepGameTests() { }

    /** A stalactite hanging under a sealed spring shaft drips hot spring water, as vanilla does for water above a stalactite. */
    @GameTest(template = "empty")
    public static void stalactiteUnderTheShaftDripsHotSpringWater(GameTestHelper h) {
        var root = new BlockPos(2, 3, 2);
        h.setBlock(root.above(), HSBlocks.SPRING_COLUMN.get());
        h.setBlock(root, Blocks.CALCITE);
        h.setBlock(root.below(), Blocks.POINTED_DRIPSTONE.defaultBlockState()
            .setValue(PointedDripstoneBlock.TIP_DIRECTION, Direction.DOWN).setValue(PointedDripstoneBlock.THICKNESS, DripstoneThickness.TIP));
        var fluid = PointedDripstoneBlock.getCauldronFillFluidType(h.getLevel(), h.absolutePos(root.below()));
        h.assertTrue(fluid == HSFluids.HOT_SPRING_WATER.source().get(), "The stalactite drips the spring's water, not " + fluid);
        h.succeed();
    }
}
