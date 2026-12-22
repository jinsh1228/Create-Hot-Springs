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
                    h.assertTrue(bath.yuzu().isEmpty(), "Draining clears fruit");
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
}
