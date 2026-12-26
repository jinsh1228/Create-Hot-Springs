package net.createhotsprings.gametest;

import java.util.ArrayList;
import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.flow.ChannelBlock;
import net.createhotsprings.flow.ChannelEntity;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.town.TownPlanner;
import net.createhotsprings.town.TownRepair;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class TownRepairGameTests {
    /** A structure generated after the town digs a room through a line of troughs: they, their trestles and their beam are laid again. */
    @GameTest(template = "river")
    public static void townTroughsAreLaidAgainThroughLaterStructures(GameTestHelper h) {
        var level = h.getLevel();
        var troughs = new ArrayList<TownPlanner.Trough>();
        for (int i = 0; i < 6; i++) {
            boolean post = i != 3;
            troughs.add(new TownPlanner.Trough(h.absolutePos(new BlockPos(10 + i, 4, 10)), Direction.EAST, Direction.WEST, false, 0, 1, i == 2,
                post, !post, 0, 0, 2, 0));
        }
        h.assertTrue(TownRepair.mend(level, troughs) == 6, "Every trough is laid where none stands");
        var whole = new ArrayList<BlockState>();
        var cells = new ArrayList<BlockPos>();
        for (var trough : troughs) {
            for (int down = 0; down < 4; down++) {
                cells.add(trough.pos().below(down));
                whole.add(level.getBlockState(trough.pos().below(down)));
            }
        }
        h.assertTrue(whole.getFirst().getBlock() instanceof ChannelBlock && whole.get(1).is(HSBlocks.FLUME_SUPPORT.get()), "A trough on a trestle");
        h.assertTrue(TownRepair.mend(level, troughs) == 0, "Whole troughs are left alone");

        // A room of mossy bricks with a pot, dug into the middle of the line, and a wall over one trough.
        for (var cell : BlockPos.betweenClosed(new BlockPos(11, 2, 9), new BlockPos(13, 5, 11))) {
            h.setBlock(cell, Blocks.AIR);
        }
        h.setBlock(new BlockPos(12, 4, 10), Blocks.DECORATED_POT);
        h.setBlock(new BlockPos(13, 4, 10), Blocks.MOSSY_STONE_BRICKS);
        h.setBlock(new BlockPos(14, 5, 10), Blocks.MOSSY_STONE_BRICKS);
        // The foot of one more trestle is gone while its trough stays.
        h.setBlock(new BlockPos(15, 2, 10), Blocks.AIR);

        h.assertTrue(TownRepair.mend(level, troughs) > 0, "The line was cut");
        for (int i = 0; i < cells.size(); i++) {
            var now = level.getBlockState(cells.get(i));
            h.assertTrue(now == whole.get(i), "At " + cells.get(i) + ": " + now + " instead of " + whole.get(i));
        }
        h.assertTrue(level.getBlockState(troughs.get(4).pos().above()).isAir(), "Nothing is left standing in a trough");
        h.assertTrue(level.getBlockEntity(troughs.get(2).pos()) instanceof ChannelEntity channel && channel.covered(), "A lid comes back");
        h.assertTrue(TownRepair.mend(level, troughs) == 0, "Once is enough");
        h.succeed();
    }
}
