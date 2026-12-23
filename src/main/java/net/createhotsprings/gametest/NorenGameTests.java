package net.createhotsprings.gametest;

import java.util.ArrayList;
import java.util.List;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.town.LongNorenBlock;
import net.createhotsprings.town.NorenBlock;
import net.createhotsprings.town.NorenBlock.Part;
import net.createhotsprings.town.NorenBlock.Swing;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The rows of the noren, their marks, and the long ones of two blocks. */
@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class NorenGameTests {
    private static BlockState noren(String name, Direction facing) {
        return HSBlocks.NOREN.get(name).get().defaultBlockState().setValue(NorenBlock.FACING, facing);
    }

    /** The parts from the left of someone looking at the front of a row facing north, whose left end is at {@code from}. */
    private static List<Part> row(GameTestHelper h, BlockPos from, int count) {
        var parts = new ArrayList<Part>();
        for (int i = 0; i < count; i++) {
            parts.add(h.getBlockState(from.west(i)).getValue(NorenBlock.PART));
        }
        return parts;
    }

    private static void expect(GameTestHelper h, BlockPos from, Part... parts) {
        var found = row(h, from, parts.length);
        h.assertTrue(found.equals(List.of(parts)), "The row should be " + List.of(parts) + " and is " + found);
    }

    @GameTest(template = "empty")
    public static void theMarkStandsInTheMiddleOfTheRow(GameTestHelper h) {
        var cloth = noren("men_noren", Direction.NORTH);
        var left = new BlockPos(9, 3, 2);
        h.setBlock(left, cloth);
        expect(h, left, Part.WHOLE);
        h.setBlock(left.west(), cloth);
        expect(h, left, Part.LEFT, Part.RIGHT);
        h.setBlock(left.west(3), cloth);
        expect(h, left.west(3), Part.WHOLE);
        // The missing one joins both sides.
        h.setBlock(left.west(2), cloth);
        expect(h, left, Part.NONE, Part.LEFT, Part.RIGHT, Part.NONE);
        h.setBlock(left.west(4), cloth);
        expect(h, left, Part.NONE, Part.NONE, Part.WHOLE, Part.NONE, Part.NONE);
        // Taken away, it leaves two rows.
        h.setBlock(left.west(), Blocks.AIR);
        expect(h, left, Part.WHOLE);
        expect(h, left.west(2), Part.NONE, Part.WHOLE, Part.NONE);
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void onlyTheSameNorenMakeARow(GameTestHelper h) {
        var left = new BlockPos(9, 3, 2);
        h.setBlock(left, noren("noren", Direction.NORTH));
        h.setBlock(left.west(), noren("red_noren", Direction.NORTH));
        h.setBlock(left.west(2), noren("noren", Direction.SOUTH));
        h.setBlock(left.west(3), noren("noren", Direction.NORTH));
        expect(h, left, Part.WHOLE, Part.WHOLE, Part.WHOLE, Part.WHOLE);
        // Another kind put in the place of one starts a new row, and so does one turned round.
        h.setBlock(left.west(), noren("noren", Direction.NORTH));
        expect(h, left, Part.LEFT, Part.RIGHT);
        h.setBlock(left.west(), noren("noren", Direction.EAST));
        expect(h, left, Part.WHOLE, Part.WHOLE);
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void theLeftIsTheLeftOfTheOneWhoLooksAtTheFront(GameTestHelper h) {
        var at = new BlockPos(7, 3, 2);
        for (var facing : Direction.Plane.HORIZONTAL) {
            var left = facing.getClockWise();
            h.setBlock(at, noren("women_noren", facing));
            h.setBlock(at.relative(left), noren("women_noren", facing));
            h.assertTrue(h.getBlockState(at.relative(left)).getValue(NorenBlock.PART) == Part.LEFT
                && h.getBlockState(at).getValue(NorenBlock.PART) == Part.RIGHT, "Left and right of a row facing " + facing);
            h.setBlock(at.relative(left), Blocks.AIR);
            h.setBlock(at, Blocks.AIR);
        }
        var half = noren("noren", Direction.NORTH).setValue(NorenBlock.PART, Part.LEFT);
        h.assertTrue(half.mirror(Mirror.FRONT_BACK).getValue(NorenBlock.PART) == Part.RIGHT, "A mirrored row has its halves the other way round");
        h.succeed();
    }

    private static void hang(GameTestHelper h, String name, BlockPos against, Direction face) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setYRot(0);
        player.setPos(Vec3.atCenterOf(h.absolutePos(new BlockPos(14, 2, 0))));
        var stack = new ItemStack(HSBlocks.NOREN.get(name).get());
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var at = h.absolutePos(against);
        stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at), face, at, false)));
    }

    private static void half(GameTestHelper h, BlockPos pos, DoubleBlockHalf half, Part part) {
        var state = h.getBlockState(pos);
        h.assertTrue(state.getBlock() instanceof LongNorenBlock && state.getValue(LongNorenBlock.HALF) == half && state.getValue(NorenBlock.PART) == part,
            "Expected the " + half + " half with " + part + ", found " + state);
    }

    @GameTest(template = "empty")
    public static void aLongNorenHangsDownAndJoinsInBothBlocks(GameTestHelper h) {
        var lintel = new BlockPos(7, 4, 2);
        h.setBlock(lintel, Blocks.STONE);
        hang(h, "long_men_noren", lintel, Direction.DOWN);
        half(h, lintel.below(), DoubleBlockHalf.UPPER, Part.WHOLE);
        half(h, lintel.below(2), DoubleBlockHalf.LOWER, Part.WHOLE);
        // Put against the lower block of the first one, the second hangs level with it.
        hang(h, "long_men_noren", lintel.below(2), Direction.EAST);
        half(h, lintel.below().east(), DoubleBlockHalf.UPPER, Part.LEFT);
        half(h, lintel.below(2).east(), DoubleBlockHalf.LOWER, Part.LEFT);
        half(h, lintel.below(), DoubleBlockHalf.UPPER, Part.RIGHT);
        half(h, lintel.below(2), DoubleBlockHalf.LOWER, Part.RIGHT);
        // On a floor there is room only above.
        hang(h, "long_noren", new BlockPos(3, 1, 2), Direction.UP);
        half(h, new BlockPos(3, 2, 2), DoubleBlockHalf.LOWER, Part.WHOLE);
        half(h, new BlockPos(3, 3, 2), DoubleBlockHalf.UPPER, Part.WHOLE);
        // Without room for both blocks it cannot be hung.
        h.setBlock(new BlockPos(11, 3, 2), Blocks.STONE);
        hang(h, "long_noren", new BlockPos(11, 1, 2), Direction.UP);
        h.assertBlockPresent(Blocks.AIR, new BlockPos(11, 2, 2));
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void aLongNorenBreaksWholeAndDropsOnce(GameTestHelper h) {
        var level = h.getLevel();
        for (var broken : DoubleBlockHalf.values()) {
            for (var mode : new GameType[] {GameType.SURVIVAL, GameType.CREATIVE}) {
                var lintel = new BlockPos(7, 4, 2);
                h.setBlock(lintel, Blocks.STONE);
                hang(h, "long_red_noren", lintel, Direction.DOWN);
                var pos = h.absolutePos(broken == DoubleBlockHalf.UPPER ? lintel.below() : lintel.below(2));
                var player = h.makeMockPlayer(mode);
                var state = level.getBlockState(pos);
                state.getBlock().playerWillDestroy(level, pos, state, player);
                level.removeBlock(pos, false);
                if (mode == GameType.SURVIVAL) {
                    Block.dropResources(state, level, pos, null, player, ItemStack.EMPTY);
                }
                h.assertBlockPresent(Blocks.AIR, lintel.below());
                h.assertBlockPresent(Blocks.AIR, lintel.below(2));
                var drops = h.getEntities(EntityType.ITEM);
                int count = drops.stream().mapToInt(item -> item.getItem().getCount()).sum();
                h.assertTrue(count == (mode == GameType.SURVIVAL ? 1 : 0), broken + " in " + mode + " dropped " + count);
                drops.forEach(net.minecraft.world.entity.Entity::discard);
            }
        }
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void theClothSwingsAwayAndFallsBack(GameTestHelper h) {
        var lintel = new BlockPos(7, 4, 2);
        h.setBlock(lintel, Blocks.STONE);
        hang(h, "long_women_noren", lintel, Direction.DOWN);
        var upper = lintel.below();
        var lower = upper.below();
        var pig = h.spawnWithNoFreeWill(EntityType.PIG, lower);
        pig.setNoGravity(true);
        h.startSequence().thenWaitUntil(() -> {
            for (var pos : List.of(upper, lower)) {
                h.assertTrue(h.getBlockState(pos).getValue(NorenBlock.SWING) == Swing.BACK, "Pushed from the front, both blocks swing back");
            }
        }).thenIdle(16).thenExecute(() -> h.assertTrue(h.getBlockState(lower).getValue(NorenBlock.SWING) == Swing.BACK, "It stays aside while someone stands in it"))
            .thenExecute(pig::discard).thenWaitUntil(() -> {
                for (var pos : List.of(upper, lower)) {
                    h.assertTrue(h.getBlockState(pos).getValue(NorenBlock.SWING) == Swing.NONE, "It falls back when nobody is in it");
                }
            }).thenSucceed();
    }

    @GameTest(template = "empty")
    public static void everyNorenCanBeMade(GameTestHelper h) {
        var recipes = h.getLevel().getServer().getRecipeManager();
        h.assertTrue(HSBlocks.NOREN.size() == 12, "Six kinds in two lengths");
        for (var name : HSBlocks.NOREN.keySet()) {
            h.assertTrue(recipes.byKey(CreateHotSprings.id(name)).isPresent(), "A recipe for " + name);
        }
        h.succeed();
    }
}
