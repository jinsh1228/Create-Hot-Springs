package net.createhotsprings.gametest;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.bath.Cloud;
import net.createhotsprings.bath.Treatment;
import net.createhotsprings.flow.ChannelEntity;
import net.createhotsprings.flow.ColdSpring;
import net.createhotsprings.item.HotSpringBucketItem;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.registry.HSFluids;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.river.HotStreamBlock;
import net.createhotsprings.river.HotStreams;
import net.createhotsprings.river.SpillChunk;
import net.createhotsprings.river.StreamChunk;
import net.createhotsprings.river.StreamSpill;
import net.createhotsprings.spring.WaterTemperature;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Hot spring water taken in a bucket is the water it was taken from, and none of it is made or lost on the way. */
@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class HotSpringBucketGameTests {
    /** A player over {@code at}, looking straight down. */
    private static Player over(GameTestHelper h, BlockPos at, ItemStack held) {
        var pos = h.absolutePos(at);
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        player.moveTo(pos.getX() + .5, pos.getY() + 1, pos.getZ() + .5, 0, 90);
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        return player;
    }

    /** Uses the held item in the air, as the game does: the event first, then the item. */
    private static void use(GameTestHelper h, Player player) {
        if (CommonHooks.onItemRightClick(player, InteractionHand.MAIN_HAND) == null) {
            var result = player.getMainHandItem().use(h.getLevel(), player, InteractionHand.MAIN_HAND);
            player.setItemInHand(InteractionHand.MAIN_HAND, result.getObject());
        }
    }

    private static void holds(GameTestHelper h, Player player, Item item, String what) {
        h.assertTrue(player.getMainHandItem().is(item) && player.getMainHandItem().getCount() == 1, what + ": " + player.getMainHandItem());
    }

    private static final BlockPos INSIDE = new BlockPos(3, 2, 2);

    @GameTest(template = "empty", batch = "bucket", timeoutTicks = 100)
    public static void aBucketCarriesBathWaterAndPoursItBack(GameTestHelper h) {
        BathGameTests.buildBath(h);
        h.runAfterDelay(2, () -> {
            var bath = BathGameTests.spout(h);
            bath.pour(BathGameTests.hotSpringWater(BathGameTests.chloride(h, 60), 4000, 318.15), FluidAction.EXECUTE);
            bath.pour(BathGameTests.water(1000, 288.15), FluidAction.EXECUTE);
            bath.soil(20, 10);
            var before = bath.water().stack(HotSpringBucketItem.VOLUME);
            var player = over(h, INSIDE, new ItemStack(Items.BUCKET));
            use(h, player);
            holds(h, player, HSItems.HOT_SPRING_WATER_BUCKET.get(), "The bucket is filled from the water");
            h.assertTrue(bath.water().amount() == 4000 && bath.ledger().drained() == 1000, "The bath gives a bucketful: " + bath.ledger());
            BathGameTests.assertBalanced(h, bath);
            var carried = HotSpringBucketItem.contents(player.getMainHandItem());
            h.assertTrue(FluidStack.matches(before, carried), "Temperature, minerals and dirt go along: " + carried);
            use(h, player);
            holds(h, player, Items.BUCKET, "Poured into the water, the bucket is empty");
            h.assertTrue(bath.water().amount() == 5000, "and the water is back: " + bath.water().amount());
            BathGameTests.near(h, bath.water().dirt(), 20, .1, "as dirty as it was");
            BathGameTests.near(h, bath.water().addedWaterShare(), .2, .01, "with its share of added water");
            use(h, player);
            h.useBlock(BathGameTests.SPOUT, player);
            holds(h, player, Items.BUCKET, "The spout takes a bucketful");
            h.assertTrue(bath.water().amount() == 5000, "all of it");
            h.useBlock(BathGameTests.SPOUT, player);
            holds(h, player, HSItems.HOT_SPRING_WATER_BUCKET.get(), "and gives one");
            BathGameTests.assertBalanced(h, bath);

            bath.drain(3500, FluidAction.EXECUTE);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET));
            use(h, player);
            holds(h, player, Items.BUCKET, "Half a bucketful does not fill a bucket");
            h.assertTrue(bath.water().amount() == 500, "and stays in the bath");

            bath.drain(500, FluidAction.EXECUTE);
            bath.pour(BathGameTests.water(2000, 298.15), FluidAction.EXECUTE);
            use(h, player);
            holds(h, player, Items.WATER_BUCKET, "A bath of plain water gives plain water");
            h.succeed();
        });
    }

    /** Longer than water takes to run as far as it can, or to dry up. */
    private static final int SETTLED = 80;

    /** Water that has been in a bath, so that there is something to lose of it. */
    private static ItemStack used(GameTestHelper h, double celsius) {
        var water = BathGameTests.hotSpringWater(BathGameTests.chloride(h, 60), 1000, celsius + 273.15);
        water.set(HSComponents.TREATMENT.get(), Treatment.rounded(.2, 0, 12, 7, .1, celsius + 273.15, 0).withCloud(new Cloud(.5f, 0xF0E8C0)));
        return HotSpringBucketItem.of(water);
    }

    /** Walls round the floor of the test, for the water would run to its edge. */
    private static void wall(GameTestHelper h) {
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 5; z++) {
                if (x == 0 || x == 15 || z == 0 || z == 4) {
                    h.setBlock(new BlockPos(x, 2, z), Blocks.STONE);
                }
            }
        }
    }

    private static int amount(GameTestHelper h, BlockPos pos) {
        var state = h.getBlockState(pos);
        return state.is(HSBlocks.HOT_STREAM.get()) ? state.getFluidState().getAmount() : 0;
    }

    @GameTest(template = "empty", batch = "bucket_ground", timeoutTicks = 300)
    public static void aBucketIsPouredOnTheGroundAndTakenUpAgain(GameTestHelper h) {
        var at = new BlockPos(8, 2, 2);
        wall(h);
        var bucket = used(h, 45);
        var before = HotSpringBucketItem.contents(bucket);
        var player = over(h, at, bucket);
        h.setBlock(at, Blocks.SHORT_GRASS);
        h.startSequence()
            .thenIdle(5)
            .thenExecute(() -> {
                use(h, player);
                holds(h, player, Items.BUCKET, "Poured on the ground");
                h.assertTrue(HotStreamBlock.poured(h.getBlockState(at)), "in the place of the grass: " + h.getBlockState(at));
            })
            .thenIdle(SETTLED)
            .thenExecute(() -> {
                h.assertTrue(amount(h, at) == 8, "It stays");
                h.assertTrue(amount(h, at.east()) == 7 && amount(h, at.east(3)) == 5, "and runs out from there");
                h.assertTrue(!h.getBlockState(at).getFluidState().isSource(), "No pump gets it without its analysis");
                var level = h.getLevel();
                h.assertTrue(HotStreams.reach(level, h.absolutePos(at.east(3))).equals(HotStreams.reach(level, h.absolutePos(at))), "All of it is the same water");
                HotStreams.soak(player);
                var edge = over(h, at.east(3), new ItemStack(Items.BUCKET));
                use(h, edge);
                holds(h, edge, Items.BUCKET, "What has run off fills no bucket");
                use(h, player);
                holds(h, player, HSItems.HOT_SPRING_WATER_BUCKET.get(), "Where it was poured it is taken up");
                h.assertTrue(FluidStack.matches(before, HotSpringBucketItem.contents(player.getMainHandItem())), "as it was: "
                    + HotSpringBucketItem.contents(player.getMainHandItem()));
            })
            .thenIdle(SETTLED)
            .thenExecute(() -> {
                for (int x = 0; x < 16; x++) {
                    for (int z = 0; z < 5; z++) {
                        h.assertTrue(amount(h, new BlockPos(x, 2, z)) == 0, "Nothing is left at " + x + ", " + z);
                    }
                }
                player.setShiftKeyDown(true);
                use(h, player);
                holds(h, player, Items.BUCKET, "Sneaking throws it away");
                h.assertTrue(amount(h, at) == 0, "and puts no water in the world");
            })
            .thenSucceed();
    }

    @GameTest(template = "empty", batch = "bucket_ground", timeoutTicks = 300)
    public static void pouredWaterNeverMakesMoreOfItself(GameTestHelper h) {
        var west = new BlockPos(6, 2, 2);
        var east = west.east(2);
        wall(h);
        h.startSequence()
            .thenIdle(5)
            .thenExecute(() -> {
                use(h, over(h, west, used(h, 45)));
                use(h, over(h, east, used(h, 45)));
            })
            .thenIdle(SETTLED)
            .thenExecute(() -> {
                h.assertTrue(amount(h, west.east()) == 7, "Between two bucketfuls it is no third: " + amount(h, west.east()));
                h.setBlock(west, Blocks.STONE);
                h.assertTrue(SpillChunk.at(h.getLevel(), h.absolutePos(west)).orElseThrow()
                    .poured(h.absolutePos(west).getX(), h.absolutePos(west).getY(), h.absolutePos(west).getZ()) < 0, "What a block has buried is forgotten");
                use(h, over(h, east, new ItemStack(Items.BUCKET)));
            })
            .thenIdle(SETTLED)
            .thenExecute(() -> h.assertTrue(amount(h, west.east()) == 0 && amount(h, east) == 0, "It all goes with them"))
            .thenSucceed();
    }

    @GameTest(template = "empty", batch = "bucket_ground", timeoutTicks = 300)
    public static void waterPouredBesideARiverDoesNotLetTheRiverOut(GameTestHelper h) {
        // The bank was open when the river was made.
        HotRiverGameTests.lay(h, new BlockPos(0, 2, 0), 7, 41);
        var at = new BlockPos(3, 2, 2);
        var player = over(h, at, used(h, 60));
        h.startSequence()
            .thenIdle(5)
            .thenExecute(() -> use(h, player))
            .thenIdle(SETTLED)
            .thenExecute(() -> {
                h.assertTrue(amount(h, at.north()) == 7, "It runs up to the river: " + amount(h, at.north()));
                use(h, player);
                holds(h, player, HSItems.HOT_SPRING_WATER_BUCKET.get(), "Taken up");
            })
            .thenIdle(SETTLED)
            .thenExecute(() -> h.assertTrue(amount(h, at.north()) == 0 && amount(h, at) == 0, "The river stays in its bed: " + amount(h, at.north())))
            .thenSucceed();
    }

    @GameTest(template = "empty", batch = "bucket_ground")
    public static void everyBucketfulKeepsItsOwnWater(GameTestHelper h) {
        var level = h.getLevel();
        var low = new BlockPos(12, 2, 2);
        h.setBlock(low.above(), Blocks.STONE);
        var high = low.above(2);
        var reaches = new java.util.ArrayList<StreamChunk.Reach>();
        for (double celsius : new double[] {40, 70}) {
            var water = HotSpringBucketItem.contents(used(h, celsius));
            reaches.add(new StreamChunk.Reach(WaterTemperature.kelvin(water), 0, water.get(HSComponents.SPRING.get()),
                java.util.Optional.ofNullable(water.get(HSComponents.TREATMENT.get()))));
        }
        StreamSpill.pour(level, h.absolutePos(low), reaches.get(0));
        StreamSpill.pour(level, h.absolutePos(high), reaches.get(1));
        var spill = SpillChunk.at(level, h.absolutePos(low)).orElseThrow();
        var saved = SpillChunk.CODEC.parse(NbtOps.INSTANCE, SpillChunk.CODEC.encodeStart(NbtOps.INSTANCE, spill).getOrThrow()).getOrThrow();
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
        SpillChunk.SYNC.write(buffer, saved, true);
        var client = SpillChunk.SYNC.read(null, buffer, null);
        for (var known : java.util.List.of(spill, saved, client)) {
            h.assertTrue(known.reach(h.absolutePos(low)).filter(reaches.get(0)::equals).isPresent()
                && known.reach(h.absolutePos(high)).filter(reaches.get(1)::equals).isPresent(), "One over the other, saved and sent");
        }
        // One place filled with ever other water does not fill the record of the chunk.
        var place = h.absolutePos(high).above();
        for (int i = 0; i < 400; i++) {
            saved.pour(place, new StreamChunk.Reach(300 + i * .1, 0, reaches.get(0).water()));
            SpillChunk.SYNC.write(buffer, saved, false);
            client = SpillChunk.SYNC.read(null, buffer, client);
        }
        h.assertTrue(saved.reaches().size() <= 64 && client.reaches().equals(saved.reaches()), "Waters that are gone are dropped: " + saved.reaches().size());
        for (var known : java.util.List.of(saved, client)) {
            h.assertTrue(known.reach(h.absolutePos(low)).filter(reaches.get(0)::equals).isPresent()
                && known.reach(place).orElseThrow().kelvin() == 300 + 399 * .1, "and the others stay what they are");
        }
        saved.forget(place);
        SpillChunk.SYNC.write(buffer, saved, false);
        client = SpillChunk.SYNC.read(null, buffer, client);
        h.assertTrue(client.poured(place.getX(), place.getY(), place.getZ()) < 0, "Also for those who see it");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "bucket", timeoutTicks = 200)
    public static void aBucketIsFilledFromAFlume(GameTestHelper h) {
        var block = HSBlocks.FLUMES.values().iterator().next().get();
        var standing = new BlockPos(3, 1, 0);
        h.setBlock(standing, block);
        var player = over(h, standing, new ItemStack(Items.BUCKET));
        h.useBlock(standing, player);
        holds(h, player, Items.BUCKET, "A dry flume gives nothing");
        var flume = new BlockPos(2, 1, 3);
        for (int x = 2; x <= 5; x++) {
            h.setBlock(new BlockPos(x, 1, 3), block.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.EAST));
        }
        ChannelEntity channel = h.getBlockEntity(flume);
        var water = HotSpringBucketItem.contents(used(h, 45)).copyWithAmount(40);
        var bather = over(h, flume, new ItemStack(Items.BUCKET));
        h.onEachTick(() -> {
            if (h.getTick() < 40 && h.getTick() % 5 == 0) {
                channel.fill(water, 0, false);
            }
        });
        h.startSequence()
            .thenIdle(39)
            .thenExecute(() -> {
                int held = channel.amount();
                h.assertTrue(held < 1000, "A running flume holds little: " + held);
                h.useBlock(flume, bather);
                holds(h, bather, HSItems.HOT_SPRING_WATER_BUCKET.get(), "but fills a bucket");
                var taken = HotSpringBucketItem.contents(bather.getMainHandItem());
                h.assertTrue(water.get(HSComponents.SPRING.get()).equals(taken.get(HSComponents.SPRING.get()))
                    && taken.get(HSComponents.TREATMENT.get()) != null, "with the water in it");
                h.assertTrue(channel.amount() == 0 && channel.owes(), "The rest is owed");
                bather.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET));
                h.useBlock(flume, bather);
                holds(h, bather, Items.BUCKET, "No second one before that has come");
                int come = 0;
                while (channel.owes()) {
                    h.assertTrue(channel.amount() == 0, "Nothing runs on meanwhile");
                    come += channel.fill(water, 0, false);
                }
                h.assertTrue(held + come == 1000 + channel.amount(), "None is made: " + held + " and " + come + ", left " + channel.amount());
            })
            .thenIdle(40)
            .thenExecute(() -> {
                h.useBlock(flume, bather);
                holds(h, bather, Items.BUCKET, "Where nothing runs any more there is none to take");
            })
            .thenSucceed();
    }

    @GameTest(template = "empty", batch = "bucket")
    public static void tanksFillAndEmptyTheBucket(GameTestHelper h) {
        var spring = BathGameTests.chloride(h, 60);
        var water = BathGameTests.hotSpringWater(spring, 1000, 318.15);
        var bucket = FluidUtil.getFilledBucket(water);
        h.assertTrue(bucket.is(HSItems.HOT_SPRING_WATER_BUCKET.get()), "A tank fills a bucket: " + bucket);
        var handler = bucket.getCapability(Capabilities.FluidHandler.ITEM);
        h.assertTrue(handler.drain(999, FluidAction.EXECUTE).isEmpty(), "Never by part");
        h.assertTrue(FluidStack.matches(handler.drain(1000, FluidAction.SIMULATE), water) && handler.getContainer() == bucket, "A dry run takes nothing");
        h.assertTrue(FluidStack.matches(handler.drain(1000, FluidAction.EXECUTE), water), "The same water comes out");
        h.assertTrue(handler.getContainer().is(Items.BUCKET) && handler.drain(1000, FluidAction.EXECUTE).isEmpty(), "once");
        var empty = new ItemStack(Items.BUCKET).getCapability(Capabilities.FluidHandler.ITEM);
        h.assertTrue(empty.fill(water, FluidAction.EXECUTE) == 1000 && empty.getContainer().is(HSItems.HOT_SPRING_WATER_BUCKET.get()), "An empty one takes it in");
        h.assertTrue(HotSpringBucketItem.of(new FluidStack(HSFluids.HOT_SPRING_WATER.source().get(), 1000)).isEmpty(), "Water of no spring fills none");
        h.assertTrue(HotSpringBucketItem.of(new FluidStack(Fluids.WATER, 1000)).isEmpty(), "nor does plain water");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "bucket_river", timeoutTicks = 100)
    public static void aHotRiverFillsBucketsButWhatRanOutOfItDoesNot(GameTestHelper h) {
        var at = new BlockPos(2, 2, 2);
        HotRiverGameTests.lay(h, at, 1, 41);
        var level = h.getLevel();
        var pos = h.absolutePos(at);
        var reach = HotStreams.reach(level, pos).orElseThrow();
        var state = level.getBlockState(pos);
        var player = over(h, at, new ItemStack(Items.BUCKET));
        use(h, player);
        holds(h, player, HSItems.HOT_SPRING_WATER_BUCKET.get(), "Filled from the river");
        var water = HotSpringBucketItem.contents(player.getMainHandItem());
        h.assertTrue(reach.water().equals(water.get(HSComponents.SPRING.get())), "with the water of the stretch");
        BathGameTests.near(h, WaterTemperature.kelvin(water), reach.kelvin(), 1e-6, "as hot as there");
        h.assertTrue(level.getBlockState(pos).equals(state), "The river runs on");
        level.setBlockAndUpdate(pos, state.setValue(HotStreamBlock.SPILLED, true));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET));
        use(h, player);
        holds(h, player, Items.BUCKET, "Water that has left the river fills none");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "bucket", timeoutTicks = 100)
    public static void aBucketIsFilledAtAColdSpringAndPouredIntoAFlume(GameTestHelper h) {
        var vent = new BlockPos(3, 2, 2);
        h.setBlock(vent, HSBlocks.COLD_SPRING.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.EAST));
        var player = over(h, new BlockPos(6, 1, 2), new ItemStack(Items.BUCKET));
        h.useBlock(vent, player);
        holds(h, player, HSItems.HOT_SPRING_WATER_BUCKET.get(), "Filled at the cleft");
        var spring = ColdSpring.source(h.getLevel(), h.absolutePos(vent));
        h.assertTrue(spring.equals(player.getMainHandItem().get(HSComponents.SPRING.get())), "with the water of the spring");
        var flume = new BlockPos(9, 1, 2);
        h.setBlock(flume, HSBlocks.FLUMES.values().iterator().next().get());
        h.useBlock(flume, player);
        holds(h, player, Items.BUCKET, "The flume takes it");
        ChannelEntity channel = h.getBlockEntity(flume);
        h.assertTrue(channel.amount() == 1000, "all of it: " + channel.amount());
        h.succeed();
    }

    @GameTest(template = "river", batch = "bucket_kawayu", timeoutTicks = 200)
    public static void aRiverPoolGivesItsOwnWaterUnlessSneaking(GameTestHelper h) {
        RiverSpringGameTests.ringed(h, java.util.List.of(RiverSpringGameTests.MIDDLE.below()), pool -> {
            var player = RiverSpringGameTests.onlooker(h);
            RiverSpringGameTests.settle(h, pool, 200);
            int held = pool.water().amount();
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET));
            use(h, player);
            holds(h, player, HSItems.HOT_SPRING_WATER_BUCKET.get(), "The pool's water, not plain water");
            h.assertTrue(pool.water().amount() == held - 1000, "comes out of the pool: " + pool.water().amount() + " of " + held);
            player.setShiftKeyDown(true);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET));
            h.assertTrue(CommonHooks.onItemRightClick(player, InteractionHand.MAIN_HAND) == null, "Sneaking leaves the water block to the bucket itself");
            holds(h, player, Items.BUCKET, "and to nothing of the mod");
            h.succeed();
        }, RiverSpringGameTests.MIDDLE.west(2));
    }
}
