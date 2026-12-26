package net.createhotsprings.gametest;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.flow.ChannelEntity;
import net.createhotsprings.flow.ColdSpring;
import net.createhotsprings.item.HotSpringBucketItem;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.registry.HSFluids;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.river.HotStreamBlock;
import net.createhotsprings.river.HotStreams;
import net.createhotsprings.spring.WaterTemperature;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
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

    @GameTest(template = "empty", batch = "bucket")
    public static void theWaterIsThrownAwayOnlyOnPurpose(GameTestHelper h) {
        var bucket = HotSpringBucketItem.of(BathGameTests.hotSpringWater(BathGameTests.chloride(h, 60), 1000, 318.15));
        var player = over(h, new BlockPos(8, 1, 2), bucket);
        use(h, player);
        holds(h, player, HSItems.HOT_SPRING_WATER_BUCKET.get(), "Used on the ground it stays full");
        player.setShiftKeyDown(true);
        use(h, player);
        holds(h, player, Items.BUCKET, "Sneaking throws it away");
        h.assertTrue(h.getLevel().getFluidState(h.absolutePos(new BlockPos(8, 1, 2))).isEmpty(), "and puts no water in the world");
        h.succeed();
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
