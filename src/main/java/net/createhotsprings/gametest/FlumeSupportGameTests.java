package net.createhotsprings.gametest;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.flow.FlumeSupportBlock;
import net.createhotsprings.flow.FlumeSupportBlock.Part;
import net.createhotsprings.registry.HSBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class FlumeSupportGameTests {
    private static void assertPart(GameTestHelper h, BlockPos pos, Part expected) {
        var state = h.getBlockState(pos);
        h.assertTrue(state.is(HSBlocks.FLUME_SUPPORT.get()) && state.getValue(FlumeSupportBlock.PART) == expected,
            "Expected support part " + expected.getSerializedName() + " at " + pos);
        var shape = state.getCollisionShape(h.getLevel(), h.absolutePos(pos));
        h.assertTrue(!shape.isEmpty() && shape.bounds().minY == 0 && shape.bounds().maxY == 1,
            "Support must have collision throughout its height");
    }

    @GameTest(template = "empty", batch = "flume_support")
    public static void supportsUpdateWhenStackedAndSplit(GameTestHelper h) {
        var base = new BlockPos(4, 1, 2);
        var middle = base.above();
        var top = middle.above();
        var support = HSBlocks.FLUME_SUPPORT.get().defaultBlockState();

        h.setBlock(base, support);
        assertPart(h, base, Part.SINGLE);
        h.setBlock(top, support);
        assertPart(h, top, Part.SINGLE);
        h.setBlock(middle, support);
        assertPart(h, base, Part.BASE);
        assertPart(h, middle, Part.MIDDLE);
        assertPart(h, top, Part.TOP);

        h.destroyBlock(middle);
        assertPart(h, base, Part.SINGLE);
        assertPart(h, top, Part.SINGLE);
        h.setBlock(middle, support);
        h.destroyBlock(top);
        assertPart(h, base, Part.BASE);
        assertPart(h, middle, Part.TOP);
        h.destroyBlock(base);
        assertPart(h, middle, Part.SINGLE);
        h.succeed();
    }
}
