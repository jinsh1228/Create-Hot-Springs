package net.createhotsprings.gametest;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.NoticeBoardBlock;
import net.createhotsprings.bath.NoticeBoardBlockEntity;
import net.createhotsprings.item.AnalysisSheetItem;
import net.createhotsprings.item.SpringMeterItem;
import net.createhotsprings.item.SpringWaterReading;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.registry.HSItems;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.DyeColor;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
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
    public static void theAnalyzerWritesASheetThatABoardShows(GameTestHelper h) {
        BathGameTests.buildBath(h);
        var bath = BathGameTests.spout(h);
        bath.refreshShape();
        var player = reader(h, GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(HSItems.REPORT_BOARD.get()));

        read(h, player);
        h.assertTrue(sheets(player) == 0, "An empty bath writes no sheet");
        ready(player);
        bath.pour(BathGameTests.hotSpringWater(BathGameTests.chloride(h, 70), 4500, 343.15), IFluidHandler.FluidAction.EXECUTE);
        bath.pour(BathGameTests.water(4500, 283.15), IFluidHandler.FluidAction.EXECUTE);
        var reading = SpringWaterReading.find(h.getLevel(), player).orElseThrow();
        var sheet = AnalysisSheetItem.of(reading);
        var ledger = bath.ledger();
        read(h, player);
        h.assertTrue(sheets(player) == 1 && player.getInventory().contains(sheet),
            "A sheet with the measured composition and temperature is in the inventory");
        h.assertTrue(player.getOffhandItem().is(HSItems.REPORT_BOARD.get()) && !player.getOffhandItem().has(HSComponents.SPRING.get()),
            "The board in the off hand is left alone");
        ready(player);
        read(h, player);
        h.assertTrue(sheets(player) == 1, "The same reading is not written twice");
        h.assertTrue(player.getMainHandItem().is(HSItems.SPRING_ANALYZER.get()) && player.getMainHandItem().getDamageValue() == 0,
            "Analyzer is reusable");
        h.assertTrue(bath.water().amount() == 9000 && bath.ledger().equals(ledger), "Measuring consumes no water");
        var printed = reportStack(reading);

        var wall = new BlockPos(7, 2, 2);
        var pos = wall.south();
        h.setBlock(wall, Blocks.STONE);
        h.setBlock(wall.east(), Blocks.STONE);
        h.setBlock(pos.east(), Blocks.GLASS);
        var hitWall = new BlockHitResult(Vec3.atCenterOf(h.absolutePos(wall)), Direction.SOUTH, h.absolutePos(wall), false);
        var blocked = new BlockPlaceContext(player, InteractionHand.OFF_HAND, new ItemStack(HSItems.REPORT_BOARD.get()), hitWall);
        h.assertTrue(HSBlocks.NOTICE_BOARD.get().getStateForPlacement(blocked) == null, "Occupied right half prevents placement");
        h.setBlock(pos.east(), Blocks.AIR);
        place(h, player, new ItemStack(HSItems.REPORT_BOARD.get()), wall);
        h.assertBlockPresent(HSBlocks.NOTICE_BOARD.get(), pos.east());
        var board = (NoticeBoardBlockEntity) h.getBlockEntity(pos);
        h.assertTrue(board.report().isEmpty() && board.reportBoard(), "A blank report board hangs with nothing on it");
        board.look();
        h.assertTrue(board.bath().isEmpty(), "A report board follows no bath");
        var emptyDrops = Block.getDrops(board.getBlockState(), h.getLevel(), board.getBlockPos(), board);
        h.assertTrue(emptyDrops.size() == 1 && ItemStack.isSameItemSameComponents(emptyDrops.getFirst(), new ItemStack(HSItems.REPORT_BOARD.get())),
            "A blank board comes back blank");

        var right = h.absolutePos(pos.east());
        var hitRight = new BlockHitResult(Vec3.atCenterOf(right), Direction.SOUTH, right, false);
        var other = AnalysisSheetItem.of(new SpringWaterReading(300, BathGameTests.chloride(h, 25)));
        player.setItemInHand(InteractionHand.MAIN_HAND, other);
        h.getBlockState(pos.east()).useItemOn(other, h.getLevel(), player, InteractionHand.MAIN_HAND, hitRight);
        h.assertTrue(board.report().orElseThrow().kelvin() == 300, "Either half takes a sheet");
        player.setItemInHand(InteractionHand.MAIN_HAND, sheet);
        h.getBlockState(pos.east()).useItemOn(sheet, h.getLevel(), player, InteractionHand.MAIN_HAND, hitRight);
        h.assertTrue(board.report().orElseThrow().equals(reading) && sheet.getCount() == 1,
            "The next sheet replaces the first and stays in the hand");
        bath.pour(BathGameTests.water(1000, 283.15), IFluidHandler.FluidAction.EXECUTE);
        h.assertTrue(bath.water().kelvin() != reading.kelvin(), "Bath temperature has changed");
        board.look();
        board.post(BathGameTests.chloride(h, 25));
        board.takeDown();
        h.assertTrue(board.report().orElseThrow().equals(reading) && board.posted().isEmpty() && board.bath().isEmpty(),
            "Report stays independent of bath updates and analysis sheets");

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
        h.assertTrue(drops.size() == 1 && sameBoard(drops.getFirst(), printed),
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
        h.assertTrue(opened == InteractionResult.PASS, "Normal empty-hand click passes");
        h.getLevel().destroyBlock(right, true);
        h.assertBlockPresent(Blocks.AIR, pos);
        var dropsInWorld = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
            new net.minecraft.world.phys.AABB(h.absolutePos(pos)).inflate(1),
            item -> item.getItem().getItem() instanceof net.createhotsprings.item.NoticeBoardItem);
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
    public static void onlyTheAnalyzerWritesSheetsAndOnlyOfSpringWater(GameTestHelper h) {
        BathGameTests.buildBath(h);
        var bath = BathGameTests.spout(h);
        bath.refreshShape();
        bath.pour(BathGameTests.water(4500, 313.15), IFluidHandler.FluidAction.EXECUTE);
        var player = reader(h, GameType.CREATIVE);
        read(h, player);
        h.assertTrue(sheets(player) == 0, "Plain water writes no sheet");
        bath.pour(BathGameTests.hotSpringWater(BathGameTests.chloride(h, 60), 4500, 333.15), IFluidHandler.FluidAction.EXECUTE);
        var reading = SpringWaterReading.find(h.getLevel(), player).orElseThrow();
        ready(player);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(HSItems.THERMOMETER.get()));
        HSItems.THERMOMETER.get().use(h.getLevel(), player, InteractionHand.MAIN_HAND);
        h.assertTrue(sheets(player) == 0, "Thermometer writes no sheet");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(HSItems.SPRING_ANALYZER.get()));
        var hitPos = h.absolutePos(new BlockPos(3, 2, 2));
        var hit = new BlockHitResult(Vec3.atCenterOf(hitPos), Direction.UP, hitPos, false);
        var event = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, hitPos, hit);
        ready(player);
        SpringMeterItem.inspect(event);
        h.assertTrue(event.isCanceled(), "Block clicks invoke the analyzer");
        h.assertTrue(sheets(player) == 1 && player.getInventory().contains(AnalysisSheetItem.of(reading)), "Creative receives a sheet");
        var bottled = new ItemStack(HSItems.ANALYSIS_SHEET.get());
        bottled.set(HSComponents.SPRING.get(), reading.spring());
        h.assertTrue(AnalysisSheetItem.reading(bottled).orElseThrow().kelvin() == reading.spring().sourceKelvin(),
            "A crafted sheet shows the source temperature");
        h.assertTrue(AnalysisSheetItem.reading(new ItemStack(HSItems.ANALYSIS_SHEET.get())).isEmpty(), "A blank sheet shows nothing");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void reportBoardsHaveTheirSizeFromTheItem(GameTestHelper h) {
        var player = reader(h, GameType.SURVIVAL);
        var reading = new SpringWaterReading(343.15, BathGameTests.chloride(h, 70));
        var wall = new BlockPos(7, 2, 2);
        for (int x = 7; x < 12; x++) {
            for (int y = 2; y < 6; y++) {
                h.setBlock(new BlockPos(x, y, 2), Blocks.STONE);
            }
        }
        var absolute = h.absolutePos(wall);
        var hit = new BlockHitResult(Vec3.atCenterOf(absolute), Direction.SOUTH, absolute, false);
        var sizes = java.util.Map.of(HSItems.REPORT_BOARD.get(), NoticeBoardBlock.Part.LEFT, HSItems.LARGE_REPORT_BOARD.get(), NoticeBoardBlock.Part.BIG_0,
            HSItems.PORTRAIT_REPORT_BOARD.get(), NoticeBoardBlock.Part.PORTRAIT_0, HSItems.LARGE_PORTRAIT_REPORT_BOARD.get(), NoticeBoardBlock.Part.TALL_0);
        sizes.forEach((item, part) -> {
            var blank = new ItemStack(item);
            var hung = HSBlocks.NOTICE_BOARD.get().getStateForPlacement(new BlockPlaceContext(player, InteractionHand.OFF_HAND, blank, hit));
            h.assertTrue(hung != null && hung.getValue(NoticeBoardBlock.PART) == part, "A blank report board hangs at its size: " + item);
            var printed = blank.copy();
            printed.set(HSComponents.SPRING.get(), reading.spring());
            printed.set(HSComponents.TEMPERATURE_K.get(), reading.kelvin());
            var state = HSBlocks.NOTICE_BOARD.get().getStateForPlacement(new BlockPlaceContext(player, InteractionHand.OFF_HAND, printed, hit));
            h.assertTrue(state != null && state.getValue(NoticeBoardBlock.PART) == part, "The item alone gives the size: " + item);
            h.assertTrue(NoticeBoardBlock.itemFor(part) == item, "The part returns to the same item: " + item);
        });
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void largeReportsPrintPlaceAndRecover(GameTestHelper h) {
        BathGameTests.buildBath(h);
        var bath = BathGameTests.spout(h);
        bath.refreshShape();
        bath.pour(BathGameTests.hotSpringWater(BathGameTests.chloride(h, 70), 4500, 343.15), IFluidHandler.FluidAction.EXECUTE);
        var player = reader(h, GameType.SURVIVAL);
        var reading = SpringWaterReading.find(h.getLevel(), player).orElseThrow();
        var printed = reportStack(reading);
        printed.set(HSComponents.LARGE_REPORT.get(), true);
        var wall = new BlockPos(7, 2, 2);
        var pos = wall.south();
        for (int row = 0; row < 2; row++) {
            for (int column = 0; column < 4; column++) {
                h.setBlock(wall.east(column).above(row), Blocks.STONE);
            }
        }
        var farWall = wall.east(3).above();
        var far = farWall.south();
        var hitWall = new BlockHitResult(Vec3.atCenterOf(h.absolutePos(wall)), Direction.SOUTH, h.absolutePos(wall), false);
        var context = new BlockPlaceContext(player, InteractionHand.OFF_HAND, printed.copy(), hitWall);
        h.setBlock(far, Blocks.GLASS);
        h.assertTrue(HSBlocks.NOTICE_BOARD.get().getStateForPlacement(context) == null, "Occupied upper corner blocks placement");
        h.setBlock(far, Blocks.AIR);
        h.setBlock(farWall, Blocks.AIR);
        h.assertTrue(HSBlocks.NOTICE_BOARD.get().getStateForPlacement(context) == null, "Every segment requires support");
        h.setBlock(farWall, Blocks.STONE);
        place(h, player, new ItemStack(HSItems.LARGE_REPORT_BOARD.get()), wall);
        var sheet = AnalysisSheetItem.of(reading);
        var corner = h.absolutePos(far);
        player.setItemInHand(InteractionHand.MAIN_HAND, sheet);
        h.getBlockState(far).useItemOn(sheet, h.getLevel(), player, InteractionHand.MAIN_HAND,
            new BlockHitResult(Vec3.atCenterOf(corner), Direction.SOUTH, corner, false));
        for (int row = 0; row < 2; row++) {
            for (int column = 0; column < 4; column++) {
                var segment = pos.east(column).above(row);
                var state = h.getBlockState(segment);
                h.assertTrue(state.is(HSBlocks.NOTICE_BOARD.get())
                    && state.getValue(NoticeBoardBlock.PART).getSerializedName().equals("big_" + (row * 4 + column)),
                    "Large report has correct part at " + segment);
                h.assertTrue(NoticeBoardBlock.anchor(state, h.absolutePos(segment)).equals(h.absolutePos(pos)),
                    "Every part resolves to the lower-left anchor");
                if (row != 0 || column != 0) {
                    h.assertTrue(Block.getDrops(state, h.getLevel(), h.absolutePos(segment), h.getBlockEntity(segment)).isEmpty(),
                        "Only the large anchor has loot");
                }
            }
        }
        var board = (NoticeBoardBlockEntity) h.getBlockEntity(pos);
        h.assertTrue(board.report().orElseThrow().equals(reading), "Large anchor stores the snapshot");
        h.assertTrue(player.getOffhandItem().isEmpty(), "Large placement consumes one board");
        h.assertTrue(board.ink() == DyeColor.BLACK, "Black lettering by default");
        var hitFar = new BlockHitResult(Vec3.atCenterOf(h.absolutePos(far)), Direction.SOUTH, h.absolutePos(far), false);
        var material = new ItemStack(Blocks.BIRCH_PLANKS);
        player.setItemInHand(InteractionHand.MAIN_HAND, material);
        h.getBlockState(far).useItemOn(material, h.getLevel(), player, InteractionHand.MAIN_HAND, hitFar);
        h.assertTrue(board.background().is(Blocks.BIRCH_PLANKS) && material.getCount() == 1, "Upper corner copies the pattern");
        for (var color : DyeColor.values()) {
            var dye = new ItemStack(net.minecraft.world.item.DyeItem.byColor(color));
            player.setItemInHand(InteractionHand.MAIN_HAND, dye);
            h.getBlockState(far).useItemOn(dye, h.getLevel(), player, InteractionHand.MAIN_HAND, hitFar);
            h.assertTrue(board.ink() == color && board.background().is(Blocks.BIRCH_PLANKS), "Dye changes text alone: " + color);
        }
        var white = new ItemStack(net.minecraft.world.item.Items.WHITE_DYE, 2);
        player.setItemInHand(InteractionHand.MAIN_HAND, white);
        h.getBlockState(far).useItemOn(white, h.getLevel(), player, InteractionHand.MAIN_HAND, hitFar);
        h.getBlockState(far).useItemOn(white, h.getLevel(), player, InteractionHand.MAIN_HAND, hitFar);
        h.assertTrue(board.ink() == DyeColor.WHITE && white.getCount() == 1, "Only changing the color consumes dye");
        printed.set(HSComponents.REPORT_INK.get(), DyeColor.WHITE);
        printed.set(HSComponents.BACKGROUND.get(), "minecraft:birch_planks");
        var drops = Block.getDrops(board.getBlockState(), h.getLevel(), board.getBlockPos(), board);
        h.assertTrue(drops.size() == 1 && sameBoard(drops.getFirst(), printed), "Anchor loot preserves large size and pattern");
        var restored = new NoticeBoardBlockEntity(board.getBlockPos(), board.getBlockState());
        var registries = h.getLevel().registryAccess();
        restored.loadWithComponents(board.saveWithoutMetadata(registries), registries);
        h.assertTrue(restored.ink() == DyeColor.WHITE && restored.report().orElseThrow().equals(reading) && restored.background().is(Blocks.BIRCH_PLANKS),
            "Large report NBT retains its reading and pattern");
        h.getLevel().destroyBlock(h.absolutePos(far), true);
        assertLargeAbsent(h, pos);
        assertRecovered(h, pos, printed);

        place(h, player, printed.copy(), wall);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.setShiftKeyDown(true);
        h.getBlockState(far).useWithoutItem(h.getLevel(), player, hitFar);
        player.setShiftKeyDown(false);
        var replaced = (NoticeBoardBlockEntity) h.getBlockEntity(pos);
        h.assertTrue(replaced.ink() == DyeColor.WHITE && replaced.background().isAir(), "Color survives recovery and pattern reset");
        var black = new ItemStack(net.minecraft.world.item.Items.BLACK_DYE);
        player.setItemInHand(InteractionHand.MAIN_HAND, black);
        h.getBlockState(far).useItemOn(black, h.getLevel(), player, InteractionHand.MAIN_HAND, hitFar);
        h.assertTrue(replaced.ink() == DyeColor.BLACK && black.isEmpty(), "Black dye restores default lettering");
        printed.remove(HSComponents.REPORT_INK.get());
        printed.remove(HSComponents.BACKGROUND.get());
        h.setBlock(farWall, Blocks.AIR);
        assertLargeAbsent(h, pos);
        assertRecovered(h, pos, printed);

        h.setBlock(farWall, Blocks.STONE);
        place(h, player, printed.copy(), wall);
        var creative = reader(h, GameType.CREATIVE);
        var state = h.getBlockState(far);
        state.getBlock().playerWillDestroy(h.getLevel(), h.absolutePos(far), state, creative);
        h.getLevel().destroyBlock(h.absolutePos(far), false);
        assertLargeAbsent(h, pos);
        h.assertTrue(reportDrops(h, pos).isEmpty(), "Breaking a non-anchor in creative drops nothing");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void portraitReportsSwitchPlaceAndRecover(GameTestHelper h) {
        var part = NoticeBoardBlock.Part.PORTRAIT_0;
        h.assertTrue(part.isPortrait() && !part.isLarge() && part.width() == 2 && part.height() == 3, "Small portrait is 2 by 3");
        checkPortrait(h, part);
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void largePortraitReportsSwitchPlaceAndRecover(GameTestHelper h) {
        var part = NoticeBoardBlock.Part.TALL_0;
        h.assertTrue(part.isPortrait() && part.isLarge() && part.width() == 3 && part.height() == 4, "Large portrait is 3 by 4");
        checkPortrait(h, part);
        h.succeed();
    }

    private static void checkPortrait(GameTestHelper h, NoticeBoardBlock.Part part) {
        var player = reader(h, GameType.SURVIVAL);
        var blank = new ItemStack(HSItems.NOTICE_BOARD.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, blank);
        HSItems.NOTICE_BOARD.get().use(h.getLevel(), player, InteractionHand.MAIN_HAND);
        h.assertTrue(!blank.has(HSComponents.PORTRAIT_REPORT.get()), "Blank boards do not switch orientation");

        var reading = new SpringWaterReading(343.15, BathGameTests.chloride(h, 70));
        var printed = reportStack(reading);
        if (part.isLarge()) {
            printed.set(HSComponents.LARGE_REPORT.get(), true);
        }
        printed.set(HSComponents.REPORT_INK.get(), DyeColor.WHITE);
        printed.set(HSComponents.BACKGROUND.get(), "minecraft:birch_planks");
        var landscape = printed.copy();
        printed.set(HSComponents.PORTRAIT_REPORT.get(), true);
        player.setItemInHand(InteractionHand.MAIN_HAND, printed);
        HSItems.NOTICE_BOARD.get().use(h.getLevel(), player, InteractionHand.MAIN_HAND);
        h.assertTrue(printed.getOrDefault(HSComponents.PORTRAIT_REPORT.get(), false), "Using a printed report in the air no longer switches orientation");
        h.assertTrue(!sameBoard(printed, landscape), "The orientation comes from the item");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);

        var wall = new BlockPos(7, 2, 2);
        var pos = wall.south();
        for (int row = 0; row < part.height(); row++) {
            for (int column = 0; column < part.width(); column++) {
                h.setBlock(wall.east(column).above(row), Blocks.STONE);
                h.setBlock(pos.east(column).above(row), Blocks.AIR);
            }
        }
        var farWall = wall.east(part.width() - 1).above(part.height() - 1);
        var far = farWall.south();
        var hitWall = new BlockHitResult(Vec3.atCenterOf(h.absolutePos(wall)), Direction.SOUTH, h.absolutePos(wall), false);
        var context = new BlockPlaceContext(player, InteractionHand.OFF_HAND, printed.copy(), hitWall);
        h.setBlock(far, Blocks.GLASS);
        h.assertTrue(HSBlocks.NOTICE_BOARD.get().getStateForPlacement(context) == null, "Portrait requires room at the top corner");
        h.setBlock(far, Blocks.AIR);
        h.setBlock(farWall, Blocks.AIR);
        h.assertTrue(HSBlocks.NOTICE_BOARD.get().getStateForPlacement(context) == null, "Portrait requires support at the top corner");
        h.setBlock(farWall, Blocks.STONE);

        place(h, player, printed.copy(), wall);
        h.assertTrue(player.getOffhandItem().isEmpty(), "Portrait placement consumes one item");
        for (int row = 0; row < part.height(); row++) {
            for (int column = 0; column < part.width(); column++) {
                var segment = pos.east(column).above(row);
                var state = h.getBlockState(segment);
                h.assertTrue(state.is(HSBlocks.NOTICE_BOARD.get()) && state.getValue(NoticeBoardBlock.PART) == part.at(column, row),
                    "Portrait segment has the correct part");
                h.assertTrue(NoticeBoardBlock.anchor(state, h.absolutePos(segment)).equals(h.absolutePos(pos)),
                    "Portrait segment resolves to the anchor");
                if (row != 0 || column != 0) {
                    h.assertTrue(Block.getDrops(state, h.getLevel(), h.absolutePos(segment), h.getBlockEntity(segment)).isEmpty(),
                        "Only the portrait anchor has loot");
                }
            }
        }
        var board = (NoticeBoardBlockEntity) h.getBlockEntity(pos);
        h.assertTrue(board.report().orElseThrow().equals(reading) && board.ink() == DyeColor.WHITE && board.background().is(Blocks.BIRCH_PLANKS),
            "Portrait placement retains the reading, ink and background");
        var hitFar = new BlockHitResult(Vec3.atCenterOf(h.absolutePos(far)), Direction.SOUTH, h.absolutePos(far), false);
        var dye = new ItemStack(net.minecraft.world.item.Items.RED_DYE);
        player.setItemInHand(InteractionHand.MAIN_HAND, dye);
        h.getBlockState(far).useItemOn(dye, h.getLevel(), player, InteractionHand.MAIN_HAND, hitFar);
        h.assertTrue(board.ink() == DyeColor.RED && dye.isEmpty(), "Portrait upper corner dyes the anchor");
        var material = new ItemStack(Blocks.OAK_PLANKS);
        player.setItemInHand(InteractionHand.MAIN_HAND, material);
        h.getBlockState(far).useItemOn(material, h.getLevel(), player, InteractionHand.MAIN_HAND, hitFar);
        h.assertTrue(board.background().is(Blocks.OAK_PLANKS) && material.getCount() == 1, "Portrait upper corner copies the background");
        printed.set(HSComponents.REPORT_INK.get(), DyeColor.RED);
        printed.set(HSComponents.BACKGROUND.get(), "minecraft:oak_planks");
        var registries = h.getLevel().registryAccess();
        var restored = new NoticeBoardBlockEntity(board.getBlockPos(), board.getBlockState());
        restored.loadWithComponents(board.saveWithoutMetadata(registries), registries);
        var restoredDrops = Block.getDrops(restored.getBlockState(), h.getLevel(), restored.getBlockPos(), restored);
        h.assertTrue(restoredDrops.size() == 1 && sameBoard(restoredDrops.getFirst(), printed),
            "Saved portrait retains all report components");

        var creative = reader(h, GameType.CREATIVE);
        for (int row = 0; row < part.height(); row++) {
            for (int column = 0; column < part.width(); column++) {
                var segment = h.absolutePos(pos.east(column).above(row));
                h.getLevel().destroyBlock(segment, true);
                assertPortraitAbsent(h, pos, part);
                assertPortraitRecovered(h, pos, part, printed);
                place(h, player, printed.copy(), wall);
                var state = h.getLevel().getBlockState(segment);
                state.getBlock().playerWillDestroy(h.getLevel(), segment, state, creative);
                h.getLevel().destroyBlock(segment, false);
                assertPortraitAbsent(h, pos, part);
                h.assertTrue(portraitDrops(h, pos, part).isEmpty(), "Creative destruction drops no reports");
                place(h, player, printed.copy(), wall);
            }
        }
        h.setBlock(farWall, Blocks.AIR);
        assertPortraitAbsent(h, pos, part);
        assertPortraitRecovered(h, pos, part, printed);
    }

    private static void assertPortraitAbsent(GameTestHelper h, BlockPos pos, NoticeBoardBlock.Part part) {
        for (int row = 0; row < part.height(); row++) {
            for (int column = 0; column < part.width(); column++) {
                h.assertBlockPresent(Blocks.AIR, pos.east(column).above(row));
            }
        }
    }

    private static java.util.List<net.minecraft.world.entity.item.ItemEntity> portraitDrops(GameTestHelper h, BlockPos pos, NoticeBoardBlock.Part part) {
        return h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
            new net.minecraft.world.phys.AABB(h.absolutePos(pos)).expandTowards(part.width() - 1, part.height() - 1, 0).inflate(1),
            item -> item.getItem().getItem() instanceof net.createhotsprings.item.NoticeBoardItem);
    }

    private static void assertPortraitRecovered(GameTestHelper h, BlockPos pos, NoticeBoardBlock.Part part, ItemStack expected) {
        var drops = portraitDrops(h, pos, part);
        h.assertTrue(drops.size() == 1 && drops.getFirst().getItem().getCount() == 1
            && sameBoard(drops.getFirst().getItem(), expected), "Exactly one matching portrait report is recovered");
        drops.getFirst().discard();
    }

    private static void assertLargeAbsent(GameTestHelper h, BlockPos pos) {
        for (int row = 0; row < 2; row++) {
            for (int column = 0; column < 4; column++) {
                h.assertBlockPresent(Blocks.AIR, pos.east(column).above(row));
            }
        }
    }

    private static java.util.List<net.minecraft.world.entity.item.ItemEntity> reportDrops(GameTestHelper h, BlockPos pos) {
        return h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
            new net.minecraft.world.phys.AABB(h.absolutePos(pos)).expandTowards(3, 1, 0).inflate(1),
            item -> item.getItem().getItem() instanceof net.createhotsprings.item.NoticeBoardItem);
    }

    private static void assertRecovered(GameTestHelper h, BlockPos pos, ItemStack expected) {
        var drops = reportDrops(h, pos);
        h.assertTrue(drops.size() == 1 && drops.getFirst().getItem().getCount() == 1
            && sameBoard(drops.getFirst().getItem(), expected), "Exactly one matching report is recovered");
        drops.getFirst().discard();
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

    /** How many analysis sheets the player carries. */
    private static int sheets(Player player) {
        return player.getInventory().countItem(HSItems.ANALYSIS_SHEET.get());
    }

    private static void ready(Player player) {
        for (int tick = 0; tick < 20; tick++) {
            player.getCooldowns().tick();
        }
    }

    /** The report board item that matches the size flags on a board stack. */
    private static ItemStack sized(ItemStack stack) {
        if (!stack.is(HSItems.NOTICE_BOARD.get()) || !stack.has(HSComponents.SPRING.get())) {
            return stack;
        }
        var part = stack.getOrDefault(HSComponents.PORTRAIT_REPORT.get(), false)
            ? (stack.getOrDefault(HSComponents.LARGE_REPORT.get(), false) ? NoticeBoardBlock.Part.TALL_0 : NoticeBoardBlock.Part.PORTRAIT_0)
            : (stack.getOrDefault(HSComponents.LARGE_REPORT.get(), false) ? NoticeBoardBlock.Part.BIG_0 : NoticeBoardBlock.Part.LEFT);
        var result = new ItemStack(NoticeBoardBlock.itemFor(part));
        result.applyComponents(stack.getComponents());
        return result;
    }

    private static boolean sameBoard(ItemStack a, ItemStack b) {
        return ItemStack.isSameItemSameComponents(sized(a), sized(b));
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
