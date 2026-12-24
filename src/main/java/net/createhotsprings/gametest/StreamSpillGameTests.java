package net.createhotsprings.gametest;

import io.netty.buffer.Unpooled;
import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathSpoutBlock;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.registry.HSAttachments;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.river.HotStreamBlock;
import net.createhotsprings.river.HotStreams;
import net.createhotsprings.river.SpillChunk;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The water of a hot river where its banks and its bed have been dug away. */
@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class StreamSpillGameTests {
    /** Longer than water takes to run as far as it can. */
    private static final int SETTLED = 60;

    private static void fill(GameTestHelper h, int x0, int y0, int z0, int x1, int y1, int z1, Block block) {
        for (var pos : BlockPos.betweenClosed(x0, y0, z0, x1, y1, z1)) {
            h.setBlock(pos.immutable(), block);
        }
    }

    /** A river running east along one side of a block of stone, two blocks over the floor of the test. */
    private static BlockPos river(GameTestHelper h, int length) {
        fill(h, 0, 1, 0, length - 1, 3, 4, Blocks.STONE);
        var at = new BlockPos(0, 3, 0);
        HotRiverGameTests.lay(h, at, length, 41);
        return at;
    }

    private static void dig(GameTestHelper h, BlockPos pos) {
        h.getLevel().destroyBlock(h.absolutePos(pos), false);
    }

    private static int amount(GameTestHelper h, BlockPos pos) {
        var state = h.getBlockState(pos);
        return state.is(HSBlocks.HOT_STREAM.get()) ? state.getFluidState().getAmount() : 0;
    }

    private static boolean falls(GameTestHelper h, BlockPos pos) {
        return HotStreamBlock.spilledFall(h.getBlockState(pos));
    }

    @GameTest(template = "empty", batch = "stream_spill", timeoutTicks = 300)
    public static void aRiverRunsIntoWhatIsDugBesideItAndDriesUpAgain(GameTestHelper h) {
        var river = river(h, 7);
        var bank = river.offset(3, 0, 1);
        h.startSequence()
            .thenIdle(5)
            .thenExecute(() -> {
                for (int i = 0; i < 4; i++) {
                    dig(h, bank.south(i));
                }
            })
            .thenIdle(SETTLED)
            .thenExecute(() -> {
                for (int i = 0; i < 4; i++) {
                    h.assertTrue(amount(h, bank.south(i)) == 7 - i, "One eighth less with every block: " + i + " " + h.getBlockState(bank.south(i)));
                    h.assertTrue(!h.getBlockState(bank.south(i)).getFluidState().isSource(), "And no source for a bucket or a pump");
                }
                h.assertTrue(amount(h, river.east(3)) == 8 && HotStreamBlock.river(h.getBlockState(river.east(3))), "The river itself stays as it is");
                h.setBlock(bank, Blocks.STONE);
            })
            .thenIdle(SETTLED)
            .thenExecute(() -> {
                for (int i = 1; i < 4; i++) {
                    h.assertBlockPresent(Blocks.AIR, bank.south(i));
                }
                dig(h, bank);
            })
            .thenIdle(SETTLED)
            .thenExecute(() -> h.assertTrue(amount(h, bank.south(3)) == 4, "And comes again when the way is free"))
            .thenSucceed();
    }

    /** The commands fill and setblock say that air has changed, not what was there before. */
    @GameTest(template = "empty", batch = "stream_spill", timeoutTicks = 200)
    public static void aRiverRunsIntoWhatACommandClears(GameTestHelper h) {
        var river = river(h, 7);
        var bank = river.offset(3, 0, 1);
        h.startSequence()
            .thenIdle(5)
            .thenExecute(() -> {
                h.getLevel().setBlock(h.absolutePos(bank), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                h.getLevel().blockUpdated(h.absolutePos(bank), Blocks.AIR);
            })
            .thenIdle(SETTLED)
            .thenExecute(() -> h.assertTrue(amount(h, bank) == 7, "It runs there too: " + h.getBlockState(bank)))
            .thenSucceed();
    }

    @GameTest(template = "empty", batch = "stream_spill", timeoutTicks = 300)
    public static void aRiverFallsThroughAHoleAndRunsOnBelow(GameTestHelper h) {
        fill(h, 0, 1, 0, 6, 4, 4, Blocks.STONE);
        var river = new BlockPos(0, 4, 1);
        // A cave under the river, closed all around.
        fill(h, 3, 2, 1, 3, 2, 4, Blocks.AIR);
        HotRiverGameTests.lay(h, river, 7, 41);
        var hole = river.offset(3, -1, 0);
        h.startSequence()
            .thenIdle(5)
            .thenExecute(() -> dig(h, hole))
            .thenIdle(SETTLED)
            .thenExecute(() -> {
                h.assertTrue(falls(h, hole) && falls(h, hole.below()), "Down the hole: " + h.getBlockState(hole) + " " + h.getBlockState(hole.below()));
                for (int i = 1; i <= 3; i++) {
                    h.assertTrue(amount(h, hole.below().south(i)) == 8 - i, "And along the cave: " + h.getBlockState(hole.below().south(i)));
                }
                h.assertTrue(HotStreamBlock.river(h.getBlockState(river.east(3))), "The river goes on above");
                h.setBlock(hole, Blocks.STONE);
            })
            .thenIdle(SETTLED)
            .thenExecute(() -> {
                for (int i = 0; i <= 3; i++) {
                    h.assertBlockPresent(Blocks.AIR, hole.below().south(i));
                }
            })
            .thenSucceed();
    }

    @GameTest(template = "empty", batch = "stream_spill", timeoutTicks = 200)
    public static void waterLooksForTheNearestEdge(GameTestHelper h) {
        var river = river(h, 9);
        fill(h, 1, 3, 2, 7, 3, 3, Blocks.AIR);
        fill(h, 6, 2, 2, 6, 2, 2, Blocks.AIR);
        h.startSequence()
            .thenIdle(20)
            .thenExecute(() -> {
                dig(h, river.offset(4, 0, 1));
            })
            .thenIdle(SETTLED)
            .thenExecute(() -> {
                h.assertTrue(falls(h, new BlockPos(6, 2, 2)), "It finds the hole");
                h.assertBlockPresent(Blocks.AIR, new BlockPos(1, 3, 3));
                h.assertBlockPresent(Blocks.AIR, new BlockPos(2, 3, 2));
            })
            .thenSucceed();
    }

    @GameTest(template = "empty", batch = "stream_spill", timeoutTicks = 200)
    public static void aGapThatWasThereBeforeStaysDry(GameTestHelper h) {
        var river = river(h, 7);
        var gap = river.offset(3, 0, 1);
        h.setBlock(gap, Blocks.SNOW);
        h.startSequence()
            .thenIdle(5)
            .thenExecute(() -> h.getLevel().setBlockAndUpdate(h.absolutePos(gap), Blocks.AIR.defaultBlockState()))
            .thenIdle(30)
            .thenExecute(() -> h.assertBlockPresent(Blocks.AIR, gap))
            .thenSucceed();
    }

    @GameTest(template = "empty", batch = "stream_spill", timeoutTicks = 200)
    public static void waterBetweenTwoArmsOfARiverStandsFull(GameTestHelper h) {
        fill(h, 0, 1, 0, 6, 2, 4, Blocks.STONE);
        HotRiverGameTests.lay(h, new BlockPos(0, 2, 0), 7, 41);
        HotRiverGameTests.lay(h, new BlockPos(0, 2, 2), 7, 41);
        var middle = new BlockPos(3, 2, 1);
        h.startSequence()
            .thenIdle(5)
            .thenExecute(() -> dig(h, middle))
            .thenIdle(30)
            .thenExecute(() -> h.assertTrue(amount(h, middle) == 8 && !falls(h, middle), "Fed from two sides: " + h.getBlockState(middle)))
            .thenSucceed();
    }

    @GameTest(template = "empty", batch = "stream_spill", timeoutTicks = 200)
    public static void waterThatLeftTheRiverIsTheSameWater(GameTestHelper h) {
        var river = river(h, 7);
        var bank = river.offset(3, 0, 1);
        h.startSequence()
            .thenIdle(5)
            .thenExecute(() -> dig(h, bank))
            .thenIdle(20)
            .thenExecute(() -> {
                var level = h.getLevel();
                var pos = h.absolutePos(bank);
                var reach = HotStreams.reach(level, h.absolutePos(river)).orElseThrow();
                h.assertTrue(HotStreams.reach(level, pos).filter(reach::equals).isPresent(), "As hot and as rich as the stretch it comes from");
                var player = h.makeMockPlayer(GameType.SURVIVAL);
                player.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, 0, 90);
                HotStreams.soak(player);
                h.assertTrue(player.getData(HSAttachments.BATHING).soakTicks() > 0, "One can bathe in it");
                player.moveTo(pos.getX() + .5, pos.getY() + 1, pos.getZ() + .5, 0, 90);
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GLASS_BOTTLE));
                HotStreams.onUseItem(new PlayerInteractEvent.RightClickItem(player, InteractionHand.MAIN_HAND));
                var sample = player.getMainHandItem();
                h.assertTrue(sample.is(HSItems.HOT_SPRING_SAMPLE.get()) && reach.water().equals(sample.get(HSComponents.SPRING.get())), "And take a sample: " + sample);
            })
            .thenSucceed();
    }

    @GameTest(template = "empty", batch = "stream_spill", timeoutTicks = 200)
    public static void whereTheWaterHasGoneIsSavedAndSentPieceByPiece(GameTestHelper h) {
        var river = river(h, 7);
        var bank = river.offset(3, 0, 1);
        var pos = h.absolutePos(bank);
        var level = h.getLevel();
        h.startSequence()
            .thenIdle(5)
            .thenExecute(() -> dig(h, bank))
            .thenIdle(20)
            .thenExecute(() -> {
                var spill = SpillChunk.at(level, pos).orElseThrow();
                var reach = spill.reach(pos).orElseThrow();
                var saved = SpillChunk.CODEC.encodeStart(NbtOps.INSTANCE, spill).getOrThrow();
                h.assertTrue(SpillChunk.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow().reach(pos).filter(reach::equals).isPresent(), "Saved with the chunk");
                var chunk = new Object() {
                    SpillChunk client;
                };
                var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
                SpillChunk.SYNC.write(buffer, spill, true);
                chunk.client = SpillChunk.SYNC.read(null, buffer, null);
                h.assertTrue(buffer.readableBytes() == 0 && chunk.client.reach(pos).filter(reach::equals).isPresent(), "Sent whole at first");
                var beside = pos.offset(pos.getX() % 16 == 0 ? 1 : -1, 0, 0);
                var server = SpillChunk.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow();
                h.assertTrue(server.set(beside, reach) && !server.set(beside, reach), "A new place, and then a known one");
                SpillChunk.SYNC.write(buffer, server, false);
                h.assertTrue(buffer.readableBytes() < 8, "Then only what is new: " + buffer.readableBytes());
                chunk.client = SpillChunk.SYNC.read(null, buffer, chunk.client);
                h.assertTrue(chunk.client.reach(beside).filter(reach::equals).isPresent() && chunk.client.reach(pos).isPresent(), "Added to the rest");
            })
            .thenSucceed();
    }

    @GameTest(template = "empty", batch = "stream_spill", timeoutTicks = 300)
    public static void aRiverDoesNotRunIntoABath(GameTestHelper h) {
        for (int x = 1; x <= 5; x++) {
            for (int z = 0; z <= 4; z++) {
                h.setBlock(new BlockPos(x, 1, z), Blocks.CALCITE);
                h.setBlock(new BlockPos(x, 2, z), x == 1 || x == 5 || z == 0 || z == 4 ? Blocks.CALCITE : Blocks.AIR);
            }
        }
        var vent = new BlockPos(1, 2, 2);
        h.setBlock(vent, HSBlocks.SPRING_VENT.get().defaultBlockState().setValue(BathSpoutBlock.FACING, Direction.EAST));
        fill(h, 6, 1, 1, 8, 2, 3, Blocks.STONE);
        HotRiverGameTests.lay(h, new BlockPos(7, 2, 2), 1, 60);
        var gap = new BlockPos(6, 2, 2);
        h.startSequence()
            .thenIdle(5)
            .thenExecute(() -> {
                h.assertTrue(((BathSpoutBlockEntity) h.getBlockEntity(vent)).shape().whole(), "A pool");
                dig(h, gap);
            })
            .thenIdle(40)
            .thenExecute(() -> {
                h.assertTrue(amount(h, gap) == 7, "Up to the wall: " + h.getBlockState(gap));
                h.assertTrue(((BathSpoutBlockEntity) h.getBlockEntity(vent)).shape().whole(), "The pool is whole");
                h.assertBlockPresent(Blocks.AIR, new BlockPos(3, 2, 2));
            })
            .thenSucceed();
    }

    @GameTest(template = "empty", batch = "stream_spill", timeoutTicks = 200)
    public static void lavaTurnsToStoneInTheWaterOfASpring(GameTestHelper h) {
        var river = river(h, 7);
        var bank = river.offset(3, 0, 1);
        h.startSequence()
            .thenIdle(5)
            .thenExecute(() -> {
                h.setBlock(bank.south(), Blocks.LAVA.defaultBlockState().setValue(LiquidBlock.LEVEL, 0));
                dig(h, bank);
            })
            .thenIdle(20)
            .thenExecute(() -> h.assertBlockPresent(Blocks.OBSIDIAN, bank.south()))
            .thenSucceed();
    }

    /** Taking plants and torches along is what ordinary water does; doors, signs and ladders hold it back. */
    @GameTest(template = "empty", batch = "stream_spill", timeoutTicks = 200)
    public static void itWashesAwayWhatOrdinaryWaterDoes(GameTestHelper h) {
        var river = river(h, 9);
        for (int x : new int[] {2, 4, 6}) {
            fill(h, x, 3, 2, x, 3, 2, Blocks.AIR);
        }
        h.setBlock(new BlockPos(2, 3, 2), Blocks.TORCH);
        h.setBlock(new BlockPos(4, 3, 2), Blocks.LADDER);
        h.setBlock(new BlockPos(6, 3, 2), Blocks.WATER);
        h.startSequence()
            .thenIdle(5)
            .thenExecute(() -> {
                for (int x : new int[] {2, 4, 6}) {
                    dig(h, river.offset(x, 0, 1));
                }
            })
            .thenIdle(30)
            .thenExecute(() -> {
                h.assertTrue(amount(h, new BlockPos(2, 3, 2)) == 6, "The torch is gone");
                h.assertItemEntityPresent(Items.TORCH, new BlockPos(2, 3, 2), 3);
                h.assertBlockPresent(Blocks.LADDER, new BlockPos(4, 3, 2));
                h.assertBlockPresent(Blocks.WATER, new BlockPos(6, 3, 2));
            })
            .thenSucceed();
    }
}
