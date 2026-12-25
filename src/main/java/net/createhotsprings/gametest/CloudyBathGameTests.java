package net.createhotsprings.gametest;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathSpoutBlockEntity.Label;
import net.createhotsprings.bath.BathSpoutBlockEntity.Stirred;
import net.createhotsprings.bath.BathWater;
import net.createhotsprings.bath.BathWaterColor;
import net.createhotsprings.bath.CloudyMineral;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.registry.HSItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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

/** Yunohana cloud the bath they are stirred into; fresh water flowing through thins them out, and standing water keeps them. */
@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class CloudyBathGameTests {
    private static final int CAPACITY = 9000;
    private static final double WARM = 313.15;

    @GameTest(template = "empty", batch = "cloudy")
    public static void eachPieceMakesTheWaterMoreOpaque(GameTestHelper h) {
        BathGameTests.buildBath(h);
        var spring = BathGameTests.chloride(h, 68);
        h.runAfterDelay(4, () -> {
            var bath = BathGameTests.spout(h);
            h.assertTrue(bath.stirIn(CloudyMineral.LIME) == Stirred.NO_WATER, "An empty bath takes nothing");
            bath.pour(BathGameTests.water(CAPACITY, WARM), IFluidHandler.FluidAction.EXECUTE);
            h.assertTrue(bath.stirIn(CloudyMineral.LIME) == Stirred.OTHER_SPRING, "Lime does not suit plain water");
            bath.drain(CAPACITY, IFluidHandler.FluidAction.EXECUTE);
            bath.pour(BathGameTests.hotSpringWater(spring, CAPACITY, WARM), IFluidHandler.FluidAction.EXECUTE);
            for (var mineral : new CloudyMineral[] { CloudyMineral.IRON, CloudyMineral.ALUM, CloudyMineral.SILICA }) {
                h.assertTrue(bath.stirIn(mineral) == Stirred.OTHER_SPRING, mineral + " does not suit a chloride spring");
            }
            var analysis = bath.water().analysis().orElseThrow();
            int opacity = BathWaterColor.of(bath.water()) >>> 24;
            for (int i = 1; i <= 4; i++) {
                h.assertTrue(bath.stirIn(CloudyMineral.LIME) == Stirred.STIRRED, "Piece " + i + " goes in");
                BathGameTests.near(h, bath.water().cloud().strength(), i / 4.0, .001, "Four pieces cloud a 3×3 bath, after " + i);
                int now = BathWaterColor.of(bath.water()) >>> 24;
                h.assertTrue(now > opacity, "It gets more opaque with each: " + opacity + " to " + now);
                opacity = now;
            }
            h.assertTrue(opacity == 255 && (BathWaterColor.of(bath.water()) & 0xFFFFFF) == CloudyMineral.LIME.color(), "Four hide the floor, in their colour");
            h.assertTrue(bath.stirIn(CloudyMineral.LIME) == Stirred.FULL, "A fifth is refused");
            h.assertTrue(bath.water().analysis().orElseThrow().equals(analysis) && bath.water().amount() == CAPACITY, "Analysis and amount stay");
            h.assertTrue(bath.labels().contains(Label.BATH_ADDITIVE), "A bath additive is posted");
            BathGameTests.assertBalanced(h, bath);
            h.succeed();
        });
    }

    @GameTest(template = "empty", batch = "cloudy")
    public static void aFlowThinsTheCloudAndStandingWaterKeepsIt(GameTestHelper h) {
        BathGameTests.buildBath(h);
        var spring = BathGameTests.chloride(h, 68);
        h.runAfterDelay(4, () -> {
            var bath = BathGameTests.spout(h);
            bath.pour(BathGameTests.hotSpringWater(spring, CAPACITY, WARM), IFluidHandler.FluidAction.EXECUTE);
            int clear = BathWaterColor.of(bath.water());
            for (int i = 0; i < 4; i++) {
                bath.stirIn(CloudyMineral.LIME);
            }
            bath.age(6000);
            h.assertTrue(bath.water().cloud().strength() == 1, "Standing water stays cloudy");
            float before = 1;
            for (int i = 0; i < 9; i++) {
                bath.pour(BathGameTests.hotSpringWater(spring, 1000, WARM), IFluidHandler.FluidAction.EXECUTE);
                h.assertTrue(bath.water().cloud().strength() < before, "It thins with every bucket");
                before = bath.water().cloud().strength();
            }
            BathGameTests.near(h, before, Math.pow(.9, 9), .01, "after as much as the bath holds");
            for (int i = 0; i < 90; i++) {
                bath.pour(BathGameTests.hotSpringWater(spring, 1000, WARM), IFluidHandler.FluidAction.EXECUTE);
            }
            h.assertTrue(BathWaterColor.of(bath.water()) == clear, "In the end the water is as clear as its spring");
            h.succeed();
        });
    }

    @GameTest(template = "empty", batch = "cloudy")
    public static void theCloudGoesWithTheWater(GameTestHelper h) {
        BathGameTests.buildBath(h);
        h.runAfterDelay(4, () -> {
            var bath = BathGameTests.spout(h);
            bath.pour(BathGameTests.hotSpringWater(BathGameTests.chloride(h, 68), CAPACITY, WARM), IFluidHandler.FluidAction.EXECUTE);
            bath.stirIn(CloudyMineral.LIME);
            bath.stirIn(CloudyMineral.SULFUR);
            var cloud = bath.water().cloud();
            var restored = new BathWater();
            restored.load(bath.water().save());
            h.assertTrue(restored.cloud().equals(cloud) && restored.save().equals(bath.water().save()), "Saved and loaded alike");
            var drained = bath.drain(1000, IFluidHandler.FluidAction.EXECUTE);
            h.assertTrue(drained.get(HSComponents.TREATMENT.get()).cloud().equals(cloud), "Drained water carries it");
            h.assertTrue(BathWaterColor.of(drained) == BathWaterColor.of(bath.water()), "in the same colour");
            bath.pour(drained, IFluidHandler.FluidAction.EXECUTE);
            h.assertTrue(bath.water().cloud().equals(cloud), "and brings it back: " + bath.water().cloud() + " for " + cloud);
            bath.drain(CAPACITY, IFluidHandler.FluidAction.EXECUTE);
            h.assertTrue(bath.water().cloud().strength() == 0, "An empty bath holds none");
            h.succeed();
        });
    }

    @GameTest(template = "empty", batch = "cloudy")
    public static void aPlayerStirsItInAtTheWaterAndAtTheSpout(GameTestHelper h) {
        BathGameTests.buildBath(h);
        h.runAfterDelay(4, () -> {
            var bath = BathGameTests.spout(h);
            bath.pour(BathGameTests.hotSpringWater(BathGameTests.chloride(h, 68), CAPACITY, WARM), IFluidHandler.FluidAction.EXECUTE);
            var player = h.makeMockPlayer(GameType.SURVIVAL);
            var at = h.absolutePos(new BlockPos(3, 3, 2)).getBottomCenter();
            player.setPos(at.x, at.y, at.z);
            player.setXRot(90);
            var stack = new ItemStack(HSItems.LIME_YUNOHANA.get(), 3);
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            stack.use(h.getLevel(), player, InteractionHand.MAIN_HAND);
            h.assertTrue(stack.getCount() == 2 && bath.water().cloud().strength() == .25f, "One goes into the water looked at");
            var hit = new BlockHitResult(Vec3.atCenterOf(bath.getBlockPos()), Direction.UP, bath.getBlockPos(), false);
            h.getLevel().getBlockState(bath.getBlockPos()).useItemOn(stack, h.getLevel(), player, InteractionHand.MAIN_HAND, hit);
            h.assertTrue(stack.getCount() == 1 && bath.water().cloud().strength() == .5f, "and one at the spout");
            var iron = new ItemStack(HSItems.IRON_YUNOHANA.get());
            player.setItemInHand(InteractionHand.MAIN_HAND, iron);
            iron.use(h.getLevel(), player, InteractionHand.MAIN_HAND);
            h.assertTrue(iron.getCount() == 1 && bath.water().cloud().strength() == .5f, "One for another spring stays in the hand");
            for (var name : new String[] { "iron", "lime", "alum", "silica" }) {
                h.assertTrue(h.getLevel().getRecipeManager().byKey(CreateHotSprings.id(name + "_yunohana")).isPresent(), name + " has a recipe");
            }
            h.succeed();
        });
    }
}
