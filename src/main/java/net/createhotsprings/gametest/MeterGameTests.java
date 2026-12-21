package net.createhotsprings.gametest;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.item.SpringWaterReading;
import net.createhotsprings.flow.ChannelEntity;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSItems;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.createhotsprings.spring.Constituent;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class MeterGameTests {
    @GameTest(template = "empty")
    public static void metersReadMixedWaterWithoutConsumingIt(GameTestHelper h) {
        BathGameTests.buildBath(h);
        var bath = BathGameTests.spout(h);
        bath.refreshShape();
        var spring = BathGameTests.chloride(h, 70);
        bath.pour(BathGameTests.hotSpringWater(spring, 4500, 343.15), IFluidHandler.FluidAction.EXECUTE);
        bath.pour(BathGameTests.water(4500, 283.15), IFluidHandler.FluidAction.EXECUTE);
        var ledger = bath.ledger();
        var center = Vec3.atCenterOf(h.absolutePos(new BlockPos(3, 2, 2)));
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        player.moveTo(center.x, center.y + 1, center.z, 0, 90);
        var reading = SpringWaterReading.find(h.getLevel(), player);
        h.assertTrue(reading.isPresent(), "Virtual water is picked ahead of its floor");
        BathGameTests.near(h, reading.get().kelvin(), 313.15, 0.01, "Current mixed temperature");
        BathGameTests.near(h, reading.get().spring().amount(Constituent.CHLORIDE), 1800, 0.01, "Diluted chloride");
        BathGameTests.near(h, reading.get().spring().ph(), bath.water().ph(), 0.01, "Current pH");
        for (var item : new net.minecraft.world.item.Item[] {HSItems.THERMOMETER.get(), HSItems.SPRING_ANALYZER.get()}) {
            var held = new ItemStack(item);
            player.setItemInHand(InteractionHand.MAIN_HAND, held);
            item.use(h.getLevel(), player, InteractionHand.MAIN_HAND);
            h.assertTrue(held.getCount() == 1 && held.getDamageValue() == 0, "Tools are reusable");
        }
        h.assertTrue(bath.water().amount() == 9000 && bath.ledger().equals(ledger), "Measurements consume no water");
        h.setBlock(new BlockPos(3, 3, 2), Blocks.STONE);
        h.assertTrue(SpringWaterReading.find(h.getLevel(), player).isEmpty(), "A solid block blocks the measurement ray");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void metersRejectEmptyAndPlainBaths(GameTestHelper h) {
        BathGameTests.buildBath(h);
        var bath = BathGameTests.spout(h);
        bath.refreshShape();
        var center = Vec3.atCenterOf(h.absolutePos(new BlockPos(3, 2, 2)));
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        player.moveTo(center.x, center.y + 1, center.z, 0, 90);
        h.assertTrue(SpringWaterReading.find(h.getLevel(), player).isEmpty(), "An empty basin has no reading");
        bath.pour(BathGameTests.water(9000, 313.15), IFluidHandler.FluidAction.EXECUTE);
        h.assertTrue(SpringWaterReading.find(h.getLevel(), player).isEmpty(), "Plain water has no spring chemistry");
        h.succeed();
    }
    @GameTest(template = "empty")
    public static void metersReadUncoveredFlumes(GameTestHelper h) {
        var pos = new BlockPos(3, 2, 2);
        h.setBlock(pos, HSBlocks.FLUME.get());
        var channel = (ChannelEntity) h.getBlockEntity(pos);
        channel.fill(BathGameTests.hotSpringWater(BathGameTests.chloride(h, 60), 1000, 303.15), 0, false);
        var center = Vec3.atCenterOf(h.absolutePos(pos));
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        player.moveTo(center.x, center.y + 1, center.z, 0, 90);
        var reading = SpringWaterReading.find(h.getLevel(), player);
        h.assertTrue(reading.isPresent() && channel.amount() == 1000, "An uncovered flume can be read without draining");
        BathGameTests.near(h, reading.get().kelvin(), 303.15, 0.01, "Flume water temperature");
        channel.setCovered(true);
        h.assertTrue(SpringWaterReading.find(h.getLevel(), player).isEmpty(), "A flume lid blocks the reading");
        h.succeed();
    }
}
