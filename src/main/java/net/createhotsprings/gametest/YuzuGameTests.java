package net.createhotsprings.gametest;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.block.YuzuLeavesBlock;
import net.createhotsprings.registry.HSItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class YuzuGameTests {
    @GameTest(template = "empty", batch = "yuzu")
    public static void recoverAfterDrain(GameTestHelper h) {
        BathGameTests.buildBath(h);
        h.runAfterDelay(3, () -> {
            var bath = BathGameTests.spout(h);
            var p = Vec3.atCenterOf(h.absolutePos(new BlockPos(3, 2, 2)));
            var player = h.makeMockPlayer(GameType.SURVIVAL);
            player.setPos(p.x, p.y, p.z);
            bath.pour(BathGameTests.water(9000, 313.15), IFluidHandler.FluidAction.EXECUTE);
            bath.floatYuzu(p);
            bath.floatYuzu(p);
            bath.water().remove(9000);
            h.runAfterDelay(4, () -> {
                var saved = bath.saveWithoutMetadata(h.getLevel().registryAccess());
                bath.loadWithComponents(saved, h.getLevel().registryAccess());
                h.assertTrue(bath.yuzu().size() == 2, "Dry fruit survives reload");
                var pick = new net.createhotsprings.network.YuzuPickup(bath.getBlockPos(), 1,
                    net.createhotsprings.network.YuzuPickup.key(p), p.x, p.z);
                h.assertTrue(pick.collect(player) && !pick.collect(player), "One fruit per click, no duplicate");
                h.assertTrue(player.getInventory().countItem(HSItems.YUZU.get()) == 1, "Returned to player");
                bath.pour(BathGameTests.water(9000, 313.15), IFluidHandler.FluidAction.EXECUTE);
                h.assertTrue(bath.yuzu().size() == 1 && bath.labels().contains(BathSpoutBlockEntity.Label.YUZU), "Refloat");
                h.succeed();
            });
        });
    }

    @GameTest(template = "empty", batch = "yuzu")
    public static void harvest(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var pos = new BlockPos(2, 2, 2);
        var leaves = BuiltInRegistries.BLOCK.get(CreateHotSprings.id("yuzu_leaves"));
        h.setBlock(pos, leaves.defaultBlockState().setValue(YuzuLeavesBlock.RIPE, true));
        var at = h.absolutePos(pos);
        var hit = new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false);
        for (int i = 0; i < 2; i++) h.getBlockState(pos).useWithoutItem(h.getLevel(), player, hit);
        h.assertTrue(player.getInventory().countItem(HSItems.YUZU.get()) == 1, "Only harvest ripe leaves once");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "yuzu", timeoutTicks = 160)
    public static void fragrance(GameTestHelper h) {
        if (CreateHotSprings.hasCreate() || net.createhotsprings.compat.ColdSweat.isLoaded()) {
            // The optional mods require a real network connection for server players.
            h.succeed();
            return;
        }
        BathGameTests.buildBath(h);
        h.runAfterDelay(3, () -> {
            var bath = BathGameTests.spout(h);
            var p = Vec3.atCenterOf(h.absolutePos(new BlockPos(3, 2, 2)));
            var player = h.makeMockServerPlayerInLevel();
            player.setGameMode(GameType.SURVIVAL);
            player.teleportTo(p.x, p.y - .5, p.z);
            bath.pour(BathGameTests.hotSpringWater(BathGameTests.chloride(h, 68), 9000, 313.15),
                IFluidHandler.FluidAction.EXECUTE);
            h.assertTrue(bath.floatYuzu(p), "Chloride spring accepts a fruit");
            h.runAfterDelay(110, () -> {
                var effect = player.getEffect(net.createhotsprings.registry.HSMobEffects.FRAGRANCE);
                h.getLevel().getServer().getPlayerList().remove(player);
                h.assertTrue(effect != null && effect.getDuration() > 11970, "One yuzu gives ten minutes of fragrance");
                bath.water().remove(9000);
                h.runAfterDelay(3, () -> {
                    h.assertTrue(bath.yuzu().size() == 1, "Draining leaves fruit on the floor");
                    h.succeed();
                });
            });
        });
    }

    @GameTest(template = "empty", batch = "yuzu")
    public static void floatFruit(GameTestHelper h) {
        BathGameTests.buildBath(h);
        h.runAfterDelay(3, () -> {
            var bath = BathGameTests.spout(h);
            var p = Vec3.atCenterOf(h.absolutePos(new BlockPos(3, 2, 2)));
            var player = h.makeMockPlayer(GameType.SURVIVAL);
            player.setPos(p.x, p.y, p.z);
            player.setXRot(90);
            var stack = new ItemStack(HSItems.YUZU.get(), 3);
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            for (double t : new double[]{300, 319, 313.15}) {
                bath.water().remove(9000);
                bath.pour(BathGameTests.water(9000, t), IFluidHandler.FluidAction.EXECUTE);
                stack.use(h.getLevel(), player, InteractionHand.MAIN_HAND);
                player.stopUsingItem();
                int count = t == 313.15 ? 1 : 0;
                h.assertTrue(bath.yuzu().size() == count && stack.getCount() == 3 - count, "One per click at comfort only: " + t);
            }
            h.assertTrue(bath.labels().contains(BathSpoutBlockEntity.Label.YUZU), "One makes a yuzu bath");
            for (int i = 0; i < 128; i++) h.assertTrue(bath.floatYuzu(p), "No per-cell limit");
            var saved = bath.saveWithoutMetadata(h.getLevel().registryAccess());
            bath.loadWithComponents(saved, h.getLevel().registryAccess());
            h.assertTrue(bath.yuzu().size() == 129, "Save and reload");
            h.succeed();
        });
    }

    @GameTest(template = "empty", batch = "yuzu")
    public static void rimOverflowCarriesOutsideFruitFirst(GameTestHelper h) {
        BathGameTests.buildBath(h);
        h.runAfterDelay(3, () -> {
            var bath = BathGameTests.spout(h);
            var center = Vec3.atCenterOf(h.absolutePos(new BlockPos(3, 2, 2)));
            var near = Vec3.atCenterOf(h.absolutePos(new BlockPos(4, 2, 2)));
            bath.pour(BathGameTests.water(9000, 313.15), IFluidHandler.FluidAction.EXECUTE);
            h.assertTrue(bath.floatYuzu(center) && bath.floatYuzu(near), "Float center first, then outer fruit");
            bath.pour(BathGameTests.water(500, 313.15), IFluidHandler.FluidAction.EXECUTE);
            h.assertTrue(bath.yuzu().size() == 2, "A partial spill accumulates without removing all fruit");
            h.runAfterDelay(20, () -> {
                h.assertTrue(bath.yuzu().size() == 2, "The visual spill timer alone never carries fruit");
                bath.pour(BathGameTests.water(500, 313.15), IFluidHandler.FluidAction.EXECUTE);
                h.assertTrue(bath.ledger().spilled() == 1000 && bath.yuzu().size() == 1, "Two real spills carry one fruit");
                h.assertTrue(bath.yuzu().getFirst().x == center.x && bath.yuzu().getFirst().z == center.z,
                    "The outside fruit leaves before the center fruit");
                var saved = bath.saveWithoutMetadata(h.getLevel().registryAccess());
                bath.loadWithComponents(saved, h.getLevel().registryAccess());
                h.assertTrue(bath.yuzu().size() == 1, "Washed fruit does not return after saving");
                bath.pour(BathGameTests.water(1000, 313.15), IFluidHandler.FluidAction.EXECUTE);
                h.assertTrue(bath.yuzu().isEmpty() && !bath.labels().contains(BathSpoutBlockEntity.Label.YUZU),
                    "A single real spill carries the last fruit and ends the yuzu bath");
                h.succeed();
            });
        });
    }

    @GameTest(template = "empty", batch = "yuzu")
    public static void drainAndFillingDoNotWashFruit(GameTestHelper h) {
        BathGameTests.buildBath(h);
        h.setBlock(BathGameTests.DRAIN, net.createhotsprings.registry.HSBlocks.BATH_DRAIN.get());
        h.setBlock(BathGameTests.DRAIN.below(), net.minecraft.world.level.block.Blocks.STONE);
        h.runAfterDelay(4, () -> {
            var bath = BathGameTests.spout(h);
            var drain = (net.createhotsprings.bath.BathDrainBlockEntity) h.getBlockEntity(BathGameTests.DRAIN);
            drain.setMode(net.createhotsprings.bath.DrainMode.OVERFLOW);
            var near = Vec3.atCenterOf(h.absolutePos(new BlockPos(4, 2, 2)));
            bath.pour(BathGameTests.water(7000, 313.15), IFluidHandler.FluidAction.EXECUTE);
            h.assertTrue(bath.floatYuzu(near), "Float fruit before the bath is full");
            bath.pour(BathGameTests.water(2000, 313.15), IFluidHandler.FluidAction.EXECUTE);
            bath.pour(BathGameTests.water(1000, 313.15), IFluidHandler.FluidAction.SIMULATE);
            h.assertTrue(bath.yuzu().size() == 1 && bath.ledger().spilled() == 0, "Filling and simulation do not wash fruit");
            bath.pour(BathGameTests.water(1000, 313.15), IFluidHandler.FluidAction.EXECUTE);
            h.assertTrue(bath.ledger().toDrains() == 1000 && bath.ledger().spilled() == 0 && bath.yuzu().size() == 1,
                "Water carried by a drain does not carry fruit over the rim");
            bath.pour(BathGameTests.water(1000, 313.15), IFluidHandler.FluidAction.EXECUTE);
            h.assertTrue(bath.ledger().spilled() == 1000 && bath.yuzu().isEmpty(), "Once the drain is full the actual surplus washes fruit");
            h.succeed();
        });
    }

    @GameTest(template = "empty", batch = "yuzu")
    public static void highRimCannotWashFruit(GameTestHelper h) {
        BathGameTests.buildBath(h);
        h.runAfterDelay(3, () -> {
            var bath = BathGameTests.spout(h);
            var near = Vec3.atCenterOf(h.absolutePos(new BlockPos(4, 2, 2)));
            bath.pour(BathGameTests.water(9000, 313.15), IFluidHandler.FluidAction.EXECUTE);
            h.assertTrue(bath.floatYuzu(near), "Float fruit beside the rim");
            for (int x = 1; x <= 5; x++) {
                for (int z = 0; z <= 4; z++) {
                    if (x == 1 || x == 5 || z == 0 || z == 4) {
                        h.setBlock(new BlockPos(x, 3, z), net.minecraft.world.level.block.Blocks.STONE_BRICKS);
                    }
                }
            }
            bath.pour(BathGameTests.water(1000, 313.15), IFluidHandler.FluidAction.EXECUTE);
            h.assertTrue(bath.yuzu().size() == 1, "A high wall bars the fruit even if surplus is recorded");
            h.setBlock(new BlockPos(5, 3, 2), net.minecraft.world.level.block.Blocks.AIR);
            bath.pour(BathGameTests.water(1000, 313.15), IFluidHandler.FluidAction.EXECUTE);
            h.assertTrue(bath.yuzu().isEmpty(), "Fruit can travel over a newly opened rim cell");
            h.succeed();
        });
    }
}
