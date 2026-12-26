package net.createhotsprings.gametest;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathShape;
import net.createhotsprings.decor.ChochinBlock;
import net.createhotsprings.decor.FaucetBlock;
import net.createhotsprings.decor.LockerBlock;
import net.createhotsprings.decor.LockerEntity;
import net.createhotsprings.decor.OnsenSignBlock;
import net.createhotsprings.decor.RyukyuTatamiBlock;
import net.createhotsprings.decor.SlidingDoorBlock;
import net.createhotsprings.decor.TatamiBlock;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSDecor;
import net.createhotsprings.sauna.SeatEntity;
import net.createhotsprings.sauna.Totonou;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class MaterialsGameTests {
    /** Puts the block on a face as a player looking along {@code yaw} does, aiming {@code across} the face from its west or north edge. */
    private static BlockState place(GameTestHelper h, String name, BlockPos against, Direction face, float yaw, double across) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setYRot(yaw);
        player.setPos(Vec3.atCenterOf(h.absolutePos(new BlockPos(14, 2, 0))));
        var stack = new ItemStack(HSDecor.get(name));
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var at = h.absolutePos(against);
        var hit = new BlockHitResult(new Vec3(at.getX() + across, at.getY() + (face == Direction.UP ? 1 : 0), at.getZ() + across), face, at, false);
        stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        return h.getBlockState(against.relative(face));
    }

    private static void use(GameTestHelper h, BlockPos pos) {
        var at = h.absolutePos(pos);
        h.getBlockState(pos).useWithoutItem(h.getLevel(), h.makeMockPlayer(GameType.SURVIVAL), new BlockHitResult(Vec3.atCenterOf(at), Direction.NORTH, at, false));
    }

    @GameTest(template = "empty")
    public static void everyMaterialCanBeMadeAndTakenBack(GameTestHelper h) {
        var server = h.getLevel().getServer();
        var recipes = server.getRecipeManager();
        h.assertTrue(HSDecor.all().size() == 78, "Seventy-eight materials");
        var tool = new ItemStack(Items.NETHERITE_PICKAXE);
        var pos = new BlockPos(7, 2, 2);
        for (var entry : HSDecor.all().entrySet()) {
            String name = entry.getKey();
            var id = CreateHotSprings.id(name);
            var block = entry.getValue().get();
            h.assertTrue(block.asItem() != Items.AIR, name + " has an item");
            var recipe = recipes.byKey(id).orElse(null);
            h.assertTrue(recipe != null, name + " has a recipe");
            h.assertTrue(recipe.value().getResultItem(h.getLevel().registryAccess()).is(block.asItem()), name + " recipe makes it");
            var table = server.reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, id.withPrefix("blocks/")));
            h.assertTrue(table != LootTable.EMPTY, name + " has a loot table");
            var state = block.defaultBlockState();
            if (state.hasProperty(BlockStateProperties.BED_PART)) {
                state = state.setValue(BlockStateProperties.BED_PART, BedPart.HEAD);
            }
            var drops = Block.getDrops(state, h.getLevel(), h.absolutePos(pos), null, null, tool);
            h.assertTrue(drops.size() == 1 && drops.getFirst().is(block.asItem()), name + " drops itself, got " + drops);
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void bathMaterialsHoldWater(GameTestHelper h) {
        for (var group : new HSDecor.Group[] {HSDecor.Group.TILES, HSDecor.Group.STONE}) {
            for (var name : HSDecor.of(group)) {
                boolean whole = !name.endsWith("_stairs") && !name.endsWith("_slab");
                h.assertTrue(BathShape.wall(HSDecor.get(name).defaultBlockState()) == whole, name + " as a bath wall");
            }
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void slidingDoorsLineUpAndPassEachOther(GameTestHelper h) {
        // Looking north, the left of the player is the west: the left half slides west and the right half east.
        var left = place(h, "shoji_door", new BlockPos(4, 1, 2), Direction.UP, 180, .2);
        var right = place(h, "shoji_door", new BlockPos(8, 1, 2), Direction.UP, 180, .8);
        h.assertTrue(left.getValue(SlidingDoorBlock.HINGE) == DoorHingeSide.LEFT, "Left half slides left");
        h.assertTrue(right.getValue(SlidingDoorBlock.HINGE) == DoorHingeSide.RIGHT, "Right half slides right");
        var next = place(h, "shoji_door", new BlockPos(5, 1, 2), Direction.UP, 180, .8);
        h.assertTrue(left.getValue(SlidingDoorBlock.REAR) != next.getValue(SlidingDoorBlock.REAR), "Neighbours open into different grooves");
        // The same row set from the other side still alternates in space.
        var back = place(h, "shoji_door", new BlockPos(6, 1, 2), Direction.UP, 0, .5);
        h.assertTrue(back.getShape(h.getLevel(), h.absolutePos(new BlockPos(6, 2, 2))).bounds()
            .equals(left.getShape(h.getLevel(), h.absolutePos(new BlockPos(4, 2, 2))).bounds()), "Shut leaves line up from either side");
        // Shut leaves stand in one plane whichever groove they open into and whichever side they were set from, as the windows do.
        var middle = next.getShape(h.getLevel(), h.absolutePos(new BlockPos(5, 2, 2))).bounds();
        h.assertTrue(middle.equals(left.getShape(h.getLevel(), h.absolutePos(new BlockPos(4, 2, 2))).bounds()), "Neighbours line up when shut");
        h.assertTrue(middle.minZ == 7 / 16.0 && middle.maxZ == 9 / 16.0, "A shut leaf stands in the middle of the block");
        for (var leaf : new BlockState[] {left, next}) {
            var open = leaf.setValue(SlidingDoorBlock.OPEN, true).getShape(h.getLevel(), h.absolutePos(new BlockPos(4, 2, 2))).bounds();
            h.assertTrue(open.maxZ <= middle.minZ || open.minZ >= middle.maxZ, "An open leaf passes beside a shut one");
        }

        var pos = new BlockPos(4, 2, 2);
        h.assertTrue(left.getCollisionShape(h.getLevel(), h.absolutePos(pos)).bounds().getXsize() == 1, "A shut door closes the way");
        use(h, pos);
        for (var half : new BlockPos[] {pos, pos.above()}) {
            var state = h.getBlockState(half);
            h.assertTrue(state.getValue(SlidingDoorBlock.OPEN), "Both halves open");
            h.assertTrue(state.getCollisionShape(h.getLevel(), h.absolutePos(half)).bounds().maxX <= .125, "Only the edge of an open leaf stands in the way");
        }
        h.assertTrue(h.getBlockState(pos.above()).getValue(SlidingDoorBlock.HALF) == DoubleBlockHalf.UPPER, "Two blocks high");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void tatamiHalvesCompleteAMat(GameTestHelper h) {
        var first = place(h, "tatami", new BlockPos(4, 1, 2), Direction.UP, 180, .5);
        h.assertTrue(first.getValue(TatamiBlock.FACING) == Direction.SOUTH, "The folded end is on the player's side");
        // Whichever way the player looks, a half on the open side turns to complete the mat.
        var second = place(h, "tatami", new BlockPos(4, 1, 1), Direction.UP, 90, .5);
        h.assertTrue(second.getValue(TatamiBlock.FACING) == Direction.NORTH, "The second half completes the mat");
        var apart = place(h, "tatami", new BlockPos(5, 1, 2), Direction.UP, 90, .5);
        h.assertTrue(apart.getValue(TatamiBlock.FACING) == Direction.EAST, "A half beside a mat goes its own way");
        var one = place(h, "ryukyu_tatami", new BlockPos(8, 1, 2), Direction.UP, 0, .5);
        var other = place(h, "ryukyu_tatami", new BlockPos(9, 1, 2), Direction.UP, 0, .5);
        h.assertTrue(one.getValue(RyukyuTatamiBlock.CROSSWISE) != other.getValue(RyukyuTatamiBlock.CROSSWISE), "Chequered floor");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void lanternsHangStandAndGoOnWalls(GameTestHelper h) {
        h.setBlock(new BlockPos(6, 4, 2), Blocks.STONE);
        h.assertTrue(place(h, "red_chochin", new BlockPos(6, 4, 2), Direction.DOWN, 0, .5).getValue(ChochinBlock.MOUNT) == ChochinBlock.Mount.CEILING, "Hung");
        h.assertTrue(place(h, "red_chochin", new BlockPos(3, 1, 2), Direction.UP, 0, .5).getValue(ChochinBlock.MOUNT) == ChochinBlock.Mount.FLOOR, "Standing");
        var wall = place(h, "red_chochin", new BlockPos(6, 4, 2), Direction.EAST, 0, .5);
        h.assertTrue(wall.getValue(ChochinBlock.MOUNT) == ChochinBlock.Mount.WALL
            && wall.getValue(HorizontalDirectionalBlock.FACING) == Direction.EAST, "On the wall, facing out");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void signGoesOutWithASignal(GameTestHelper h) {
        var pos = new BlockPos(5, 2, 2);
        h.setBlock(pos, HSDecor.get("onsen_sign"));
        h.assertTrue(h.getBlockState(pos).getLightEmission(h.getLevel(), h.absolutePos(pos)) == 10, "Lit from the start");
        h.setBlock(pos.east(), Blocks.REDSTONE_BLOCK);
        h.assertBlockProperty(pos, OnsenSignBlock.LIT, false);
        h.setBlock(pos.east(), Blocks.AIR);
        h.assertBlockProperty(pos, OnsenSignBlock.LIT, true);
        use(h, pos);
        h.assertBlockProperty(pos, OnsenSignBlock.LIT, false);
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 160)
    public static void faucetStopsByItself(GameTestHelper h) {
        var pos = new BlockPos(5, 2, 2);
        h.setBlock(pos, HSDecor.get("wash_faucet"));
        use(h, pos);
        h.assertBlockProperty(pos, FaucetBlock.OPEN, true);
        h.runAfterDelay(10, () -> {
            use(h, pos);
            h.assertBlockProperty(pos, FaucetBlock.OPEN, false);
        });
        h.runAfterDelay(20, () -> use(h, pos));
        h.runAfterDelay(FaucetBlock.RUN_TICKS + 10, () -> h.assertBlockProperty(pos, FaucetBlock.OPEN, true));
        h.runAfterDelay(FaucetBlock.RUN_TICKS + 25, () -> {
            h.assertBlockProperty(pos, FaucetBlock.OPEN, false);
            h.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void lockersKeepAndGiveBackTheirThings(GameTestHelper h) {
        int x = 3;
        for (var name : new String[] {"clothes_locker", "shoe_locker"}) {
            var pos = new BlockPos(x, 2, 2);
            x += 5;
            h.setBlock(pos, HSDecor.get(name));
            LockerEntity locker = h.getBlockEntity(pos);
            int size = ((LockerBlock) HSDecor.get(name)).rows() * 9;
            h.assertTrue(locker.getContainerSize() == size && size == (name.equals("clothes_locker") ? 27 : 18), name + " size");
            locker.setItem(size - 1, new ItemStack(Items.LEATHER_BOOTS));
            var saved = locker.saveWithoutMetadata(h.getLevel().registryAccess());
            var again = new LockerEntity(locker.getBlockPos(), locker.getBlockState());
            again.loadWithComponents(saved, h.getLevel().registryAccess());
            h.assertTrue(again.getItem(size - 1).is(Items.LEATHER_BOOTS), name + " keeps its things");
            h.setBlock(pos, h.getBlockState(pos).setValue(LockerBlock.OPEN, true));
            LockerEntity open = h.getBlockEntity(pos);
            h.assertTrue(open.getItem(size - 1).is(Items.LEATHER_BOOTS), "Opening the door loses nothing");
            h.setBlock(pos, Blocks.AIR);
            h.assertItemEntityCountIs(Items.LEATHER_BOOTS, pos, 2, 1);
            h.killAllEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class);
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void cushionsSeatButOnlyChairsRest(GameTestHelper h) {
        var pos = new BlockPos(5, 2, 2);
        h.setBlock(pos, HSDecor.get("crimson_zabuton"));
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        h.getBlockState(pos).useWithoutItem(h.getLevel(), player, new BlockHitResult(Vec3.atCenterOf(h.absolutePos(pos)), Direction.UP, h.absolutePos(pos), false));
        h.assertTrue(player.getVehicle() instanceof SeatEntity, "The cushion takes a sitter");
        player.getVehicle().tick();
        h.assertTrue(player.isPassenger() && !Totonou.resting(player), "A cushion seats, but does not count as resting after a cold bath");
        var chair = new BlockPos(8, 2, 2);
        h.setBlock(chair, HSBlocks.REST_CHAIR.get());
        var rester = h.makeMockPlayer(GameType.SURVIVAL);
        SeatEntity.sit(h.getLevel(), h.absolutePos(chair), rester);
        h.assertTrue(((SeatEntity) rester.getVehicle()).onRestChair(), "The rest chair still does");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void futonIsABedOfTwoParts(GameTestHelper h) {
        var foot = place(h, "futon", new BlockPos(5, 1, 1), Direction.UP, 0, .5);
        var head = h.getBlockState(new BlockPos(5, 2, 2));
        h.assertTrue(foot.is(HSDecor.get("futon")) && foot.getValue(BlockStateProperties.BED_PART) == BedPart.FOOT, "The foot lies by the player");
        h.assertTrue(head.is(HSDecor.get("futon")) && head.getValue(BlockStateProperties.BED_PART) == BedPart.HEAD, "The head lies beyond");
        h.assertTrue(head.isBed(h.getLevel(), h.absolutePos(new BlockPos(5, 2, 2)), h.makeMockPlayer(GameType.SURVIVAL)), "It counts as a bed");
        h.assertTrue(h.getLevel().getBlockEntity(h.absolutePos(new BlockPos(5, 2, 2))) == null, "It needs no block entity");
        // The quilt rises over a sleeper, so both halves have to know that someone is in it.
        var sleeper = h.spawnWithNoFreeWill(EntityType.VILLAGER, new BlockPos(5, 2, 2));
        sleeper.startSleeping(h.absolutePos(new BlockPos(5, 2, 2)));
        for (var half : new BlockPos[] {new BlockPos(5, 2, 1), new BlockPos(5, 2, 2)}) {
            h.assertTrue(h.getBlockState(half).getValue(BlockStateProperties.OCCUPIED), "Both halves are occupied");
        }
        sleeper.stopSleeping();
        for (var half : new BlockPos[] {new BlockPos(5, 2, 1), new BlockPos(5, 2, 2)}) {
            h.assertTrue(!h.getBlockState(half).getValue(BlockStateProperties.OCCUPIED), "Both halves are free again");
        }
        sleeper.discard();
        h.setBlock(new BlockPos(5, 2, 1), Blocks.AIR);
        h.assertBlockPresent(Blocks.AIR, new BlockPos(5, 2, 2));
        h.succeed();
    }
}
