package net.createhotsprings.gametest;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.flow.ChannelBlock;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Which way a block set down by hand looks: its front, and the water of a flume, turn to whoever places it. */
@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class PlacementGameTests {
    /** Sets the item on top of the block under {@code pos}, as a player looking along {@code yaw} does. */
    private static BlockState put(GameTestHelper h, Item item, BlockPos pos, float yaw) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setYRot(yaw);
        player.setPos(Vec3.atCenterOf(h.absolutePos(new BlockPos(14, 2, 0))));
        var stack = new ItemStack(item);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var below = h.absolutePos(pos.below());
        var hit = new BlockHitResult(Vec3.atCenterOf(below).add(0, .5, 0), Direction.UP, below, false);
        stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        return h.getBlockState(pos);
    }

    @GameTest(template = "empty")
    public static void frontsAndRampsTurnToWhoPlacesThem(GameTestHelper h) {
        var items = new Item[] {
            HSItems.FLUME.get(), HSItems.SLOPED_FLUME.get(), HSItems.HALF_SLOPED_FLUME.get(), HSItems.SLUICE_GATE.get(),
            HSItems.REST_CHAIR.get(), HSItems.BATH_FILTER.get(), HSItems.BATH_SPOUT.get(),
            HSBlocks.SHOWER_SPOUT.get().asItem()};
        var pos = new BlockPos(7, 2, 2);
        for (var side : Direction.Plane.HORIZONTAL) {
            for (var item : items) {
                var state = put(h, item, pos, side.toYRot());
                h.assertTrue(state.hasProperty(HorizontalDirectionalBlock.FACING)
                    && state.getValue(HorizontalDirectionalBlock.FACING) == side.getOpposite(),
                    item + " set down looking " + side + " should face the player, got " + state);
                h.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR);
            }
            // The corner outlet's mouth is between FACING and its clockwise side; it looks back along the player's diagonal.
            var corner = put(h, HSBlocks.CORNER_OUTLETS.values().iterator().next().get().asItem(), pos, side.toYRot() + 45);
            var facing = corner.getValue(HorizontalDirectionalBlock.FACING);
            // Looking half way between a side and the next one clockwise, the mouth opens half way between their opposites.
            h.assertTrue(facing == side.getOpposite(), "The corner outlet turns its mouth back, got " + facing + " looking " + side);
            h.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR);
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void halfRampsTakeTurnsInEitherOrder(GameTestHelper h) {
        var half = HSItems.HALF_SLOPED_FLUME.get();
        // Looking east, so the water runs west, down to the player. From the top down: the far one first.
        float east = Direction.EAST.toYRot();
        put(h, half, new BlockPos(6, 2, 1), east);
        put(h, half, new BlockPos(5, 2, 1), east);
        h.assertTrue(upper(h, new BlockPos(6, 2, 1)) && !upper(h, new BlockPos(5, 2, 1)), "Laid from the top down");
        // From the bottom up: the near one first, the next a block higher behind it.
        put(h, half, new BlockPos(2, 2, 3), east);
        h.setBlock(new BlockPos(3, 2, 3), net.minecraft.world.level.block.Blocks.STONE);
        put(h, half, new BlockPos(3, 3, 3), east);
        h.setBlock(new BlockPos(4, 2, 3), net.minecraft.world.level.block.Blocks.STONE);
        put(h, half, new BlockPos(4, 3, 3), east);
        h.assertTrue(upper(h, new BlockPos(2, 2, 3)) && !upper(h, new BlockPos(3, 3, 3)) && upper(h, new BlockPos(4, 3, 3)),
            "Laid from the bottom up");
        h.succeed();
    }

    private static boolean upper(GameTestHelper h, BlockPos pos) {
        return h.getBlockState(pos).getValue(ChannelBlock.UPPER);
    }
}
