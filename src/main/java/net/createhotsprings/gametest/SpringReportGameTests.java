package net.createhotsprings.gametest;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.NoticeBoardBlockEntity;
import net.createhotsprings.item.SpringMeterItem;
import net.createhotsprings.item.SpringWaterReading;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.registry.HSItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class SpringReportGameTests {
    @GameTest(template = "empty")
    public static void reportsPrintOneBoardAndKeepTheReading(GameTestHelper h) {
        BathGameTests.buildBath(h);
        var bath = BathGameTests.spout(h);
        bath.refreshShape();
        var player = reader(h, GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(HSItems.NOTICE_BOARD.get(), 2));

        read(h, player);
        h.assertTrue(player.getOffhandItem().getCount() == 2, "Empty bath costs no board");
        ready(player);
        bath.pour(BathGameTests.hotSpringWater(BathGameTests.chloride(h, 70), 4500, 343.15), IFluidHandler.FluidAction.EXECUTE);
        bath.pour(BathGameTests.water(4500, 283.15), IFluidHandler.FluidAction.EXECUTE);
        var reading = SpringWaterReading.find(h.getLevel(), player).orElseThrow();
        var ledger = bath.ledger();
        read(h, player);
        h.assertTrue(player.getOffhandItem().getCount() == 1 && !player.getOffhandItem().has(HSComponents.SPRING.get()),
            "Exactly one of two blank boards was used");
        var printed = reportStack(reading);
        h.assertTrue(player.getInventory().contains(printed), "The measured composition and temperature are in the inventory");

        ready(player);
        read(h, player);
        h.assertTrue(ItemStack.isSameItemSameComponents(player.getOffhandItem(), printed), "The last board is converted in the off hand");
        ready(player);
        read(h, player);
        h.assertTrue(ItemStack.isSameItemSameComponents(player.getOffhandItem(), printed), "Filled boards cannot be printed again");
        h.assertTrue(player.getMainHandItem().is(HSItems.SPRING_ANALYZER.get()) && player.getMainHandItem().getDamageValue() == 0,
            "Analyzer is reusable");
        h.assertTrue(bath.water().amount() == 9000 && bath.ledger().equals(ledger), "Printing consumes no water");

        var wall = new BlockPos(7, 2, 2);
        var pos = wall.south();
        h.setBlock(wall, Blocks.STONE);
        h.setBlock(wall.east(), Blocks.STONE);
        h.setBlock(pos.east(), Blocks.GLASS);
        var hitWall = new BlockHitResult(Vec3.atCenterOf(h.absolutePos(wall)), Direction.SOUTH, h.absolutePos(wall), false);
        var blocked = new BlockPlaceContext(player, InteractionHand.OFF_HAND, printed.copy(), hitWall);
        h.assertTrue(HSBlocks.NOTICE_BOARD.get().getStateForPlacement(blocked) == null, "Occupied right half prevents placement");
        h.setBlock(pos.east(), Blocks.AIR);
        place(h, player, printed.copy(), wall);
        h.assertBlockPresent(HSBlocks.NOTICE_BOARD.get(), pos.east());
        var board = (NoticeBoardBlockEntity) h.getBlockEntity(pos);
        h.assertTrue(board.report().orElseThrow().equals(reading), "Placed board has exactly the printed reading");
        h.assertTrue(player.getOffhandItem().isEmpty(), "Placement consumes the printed item");
        bath.pour(BathGameTests.water(1000, 283.15), IFluidHandler.FluidAction.EXECUTE);
        h.assertTrue(bath.water().kelvin() != reading.kelvin(), "Bath temperature has changed");
        board.look();
        board.post(BathGameTests.chloride(h, 25));
        board.takeDown();
        h.assertTrue(board.report().orElseThrow().equals(reading) && board.posted().isEmpty() && board.bath().isEmpty(),
            "Report stays independent of bath updates and analysis sheets");

        var right = h.absolutePos(pos.east());
        var hitRight = new BlockHitResult(Vec3.atCenterOf(right), Direction.SOUTH, right, false);
        var material = new ItemStack(Blocks.BIRCH_PLANKS);
        player.setItemInHand(InteractionHand.MAIN_HAND, material);
        h.getBlockState(pos.east()).useItemOn(material, h.getLevel(), player, InteractionHand.MAIN_HAND, hitRight);
        h.assertTrue(board.background().is(Blocks.BIRCH_PLANKS) && material.getCount() == 1, "Right half copies texture only");
        printed.set(HSComponents.BACKGROUND.get(), "minecraft:birch_planks");
        var registries = h.getLevel().registryAccess();
        var restored = new NoticeBoardBlockEntity(board.getBlockPos(), board.getBlockState());
        restored.loadWithComponents(board.saveWithoutMetadata(registries), registries);
        h.assertTrue(restored.report().orElseThrow().equals(reading), "Saved NBT retains the snapshot");
        restored.loadWithComponents(board.getUpdateTag(registries), registries);
        h.assertTrue(restored.report().orElseThrow().equals(reading), "Update tag syncs the snapshot");

        var drops = Block.getDrops(board.getBlockState(), h.getLevel(), board.getBlockPos(), board);
        h.assertTrue(drops.size() == 1 && ItemStack.isSameItemSameComponents(drops.getFirst(), printed),
            "Loot returns one board with the snapshot");
        h.assertTrue(Block.getDrops(h.getBlockState(pos.east()), h.getLevel(), right, h.getBlockEntity(pos.east())).isEmpty(),
            "Right half does not duplicate drops");
        h.setBlock(pos, Blocks.AIR);
        h.assertBlockPresent(Blocks.AIR, pos.east());
        place(h, player, drops.getFirst(), wall);
        var replaced = (NoticeBoardBlockEntity) h.getBlockEntity(pos);
        h.assertTrue(replaced.report().orElseThrow().equals(reading), "Replaced board has the same snapshot");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        h.assertTrue(replaced.background().is(Blocks.BIRCH_PLANKS), "Replaced pattern preserved");
        player.setShiftKeyDown(true);
        h.getBlockState(pos.east()).useWithoutItem(h.getLevel(), player, hitRight);
        h.assertTrue(replaced.background().isAir(), "Sneaking resets paper");
        player.setShiftKeyDown(false);
        var boardHit = new BlockHitResult(Vec3.atCenterOf(replaced.getBlockPos()), Direction.SOUTH, replaced.getBlockPos(), false);
        var opened = replaced.getBlockState().useWithoutItem(h.getLevel(), player, boardHit);
        h.assertTrue(opened.consumesAction(), "Empty hand opens the report on the client and consumes the server interaction");
        h.getLevel().destroyBlock(right, true);
        h.assertBlockPresent(Blocks.AIR, pos);
        var dropsInWorld = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
            new net.minecraft.world.phys.AABB(h.absolutePos(pos)).inflate(1),
            item -> item.getItem().is(HSItems.NOTICE_BOARD.get()));
        h.assertTrue(dropsInWorld.size() == 1 && dropsInWorld.getFirst().getItem().getCount() == 1
            && !dropsInWorld.getFirst().getItem().has(HSComponents.BACKGROUND.get())
            && dropsInWorld.getFirst().getItem().has(HSComponents.SPRING.get()), "Breaking right returns one reset report");
        place(h, player, printed.copy(), wall);
        h.setBlock(wall.east(), Blocks.AIR);
        h.assertBlockPresent(Blocks.AIR, pos);
        h.assertBlockPresent(Blocks.AIR, pos.east());
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void reportPrintingInCreativeUsesNormalAnalyzerRules(GameTestHelper h) {
        BathGameTests.buildBath(h);
        var bath = BathGameTests.spout(h);
        bath.refreshShape();
        bath.pour(BathGameTests.water(4500, 313.15), IFluidHandler.FluidAction.EXECUTE);
        var player = reader(h, GameType.CREATIVE);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(HSItems.NOTICE_BOARD.get()));
        read(h, player);
        h.assertTrue(!player.getOffhandItem().has(HSComponents.SPRING.get()), "Plain water cannot print a report");
        bath.pour(BathGameTests.hotSpringWater(BathGameTests.chloride(h, 60), 4500, 333.15), IFluidHandler.FluidAction.EXECUTE);
        var reading = SpringWaterReading.find(h.getLevel(), player).orElseThrow();
        ready(player);
        var thermometer = new ItemStack(HSItems.THERMOMETER.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, thermometer);
        HSItems.THERMOMETER.get().use(h.getLevel(), player, InteractionHand.MAIN_HAND);
        h.assertTrue(!player.getInventory().contains(reportStack(reading)), "Thermometer does not print");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(HSItems.SPRING_ANALYZER.get()));
        var hitPos = h.absolutePos(new BlockPos(3, 2, 2));
        var hit = new BlockHitResult(Vec3.atCenterOf(hitPos), Direction.UP, hitPos, false);
        var event = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, hitPos, hit);
        SpringMeterItem.inspect(event);
        h.assertTrue(event.isCanceled(), "Block clicks invoke the analyzer instead of placing a board");
        h.assertTrue(player.getOffhandItem().getCount() == 1 && !player.getOffhandItem().has(HSComponents.SPRING.get()),
            "Creative retains the blank board");
        h.assertTrue(player.getInventory().contains(reportStack(reading)), "Creative receives a report");
        ready(player);
        read(h, player);
        int count = 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            var stack = player.getInventory().getItem(slot);
            if (ItemStack.isSameItemSameComponents(stack, reportStack(reading))) {
                count += stack.getCount();
            }
        }
        h.assertTrue(count == 1, "Creative repeat does not duplicate an identical report");
        h.succeed();
    }

    private static Player reader(GameTestHelper h, GameType mode) {
        var player = h.makeMockPlayer(mode);
        player.getAbilities().instabuild = mode.isCreative();
        var center = Vec3.atCenterOf(h.absolutePos(new BlockPos(3, 2, 2)));
        player.moveTo(center.x, center.y + 1, center.z, 0, 90);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(HSItems.SPRING_ANALYZER.get()));
        return player;
    }

    private static void read(GameTestHelper h, Player player) {
        HSItems.SPRING_ANALYZER.get().use(h.getLevel(), player, InteractionHand.MAIN_HAND);
    }

    private static void ready(Player player) {
        for (int tick = 0; tick < 20; tick++) {
            player.getCooldowns().tick();
        }
    }

    private static ItemStack reportStack(SpringWaterReading reading) {
        var stack = new ItemStack(HSItems.NOTICE_BOARD.get());
        stack.set(HSComponents.SPRING.get(), reading.spring());
        stack.set(HSComponents.TEMPERATURE_K.get(), reading.kelvin());
        return stack;
    }

    private static void place(GameTestHelper h, Player player, ItemStack stack, BlockPos wall) {
        player.setItemInHand(InteractionHand.OFF_HAND, stack);
        var absolute = h.absolutePos(wall);
        var hit = new BlockHitResult(Vec3.atCenterOf(absolute), Direction.SOUTH, absolute, false);
        var result = HSItems.NOTICE_BOARD.get().place(new BlockPlaceContext(player, InteractionHand.OFF_HAND, stack, hit));
        h.assertTrue(result.consumesAction(), "Report board is directly placeable");
        h.assertBlockPresent(HSBlocks.NOTICE_BOARD.get(), wall.south());
    }
}
