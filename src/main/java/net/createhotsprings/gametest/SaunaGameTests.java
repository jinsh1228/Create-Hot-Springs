package net.createhotsprings.gametest;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSMobEffects;
import net.createhotsprings.sauna.Sauna;
import net.createhotsprings.sauna.SaunaRoom;
import net.createhotsprings.sauna.SaunaStoveBlock;
import net.createhotsprings.sauna.SaunaStoveBlockEntity;
import net.createhotsprings.sauna.SaunaThermometerBlock;
import net.createhotsprings.sauna.SeatEntity;
import net.createhotsprings.sauna.Totonou;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class SaunaGameTests {
    private static final BlockPos STOVE = new BlockPos(3, 1, 2);
    private static final BlockPos THERMOMETER = new BlockPos(2, 2, 2);

    /** A closed 3x2x3 room of stone bricks on a stone floor, with a stove and a thermometer on its west wall. */
    private static SaunaStoveBlockEntity room(GameTestHelper h, boolean roof) {
        for (int x = 1; x <= 5; x++) {
            for (int y = 0; y <= 3; y++) {
                for (int z = 0; z <= 4; z++) {
                    boolean wall = y == 0 || x == 1 || x == 5 || z == 0 || z == 4 || y == 3 && roof;
                    h.setBlock(new BlockPos(x, y, z), wall ? Blocks.STONE_BRICKS : Blocks.AIR);
                }
            }
        }
        h.setBlock(STOVE, HSBlocks.SAUNA_STOVE.get().defaultBlockState());
        h.setBlock(THERMOMETER, HSBlocks.SAUNA_THERMOMETER.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.EAST));
        return (SaunaStoveBlockEntity) h.getBlockEntity(STOVE);
    }

    private static void run(GameTestHelper h, SaunaStoveBlockEntity stove, int ticks) {
        for (int i = 0; i < ticks; i++) {
            stove.serverTick(h.getLevel());
        }
    }

    @GameTest(template = "empty", batch = "sauna")
    public static void closedRoomGetsHotAndTheThermometerShowsIt(GameTestHelper h) {
        var stove = room(h, true);
        run(h, stove, 100);
        h.assertTrue(stove.room().thermometers().size() == 1 && stove.room().stoves().size() == 1, "The room finds its stove and thermometer");
        h.assertTrue(stove.celsius() <= 21, "An unlit stove leaves the room at ambient");
        stove.addFuel(SaunaStoveBlockEntity.MAX_FUEL);
        run(h, stove, 3000);
        h.assertTrue(stove.celsius() >= Sauna.MIN_CELSIUS, "A lit stove heats a closed room above 60 °C, got " + stove.celsius());
        h.assertTrue(h.getBlockState(STOVE).getValue(SaunaStoveBlock.LIT), "The burning stove shows its fire");
        h.assertTrue(h.getBlockState(THERMOMETER).getValue(SaunaThermometerBlock.LEVEL) >= 5, "The thermometer rises with the room");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "sauna")
    public static void openRoomStaysMild(GameTestHelper h) {
        var stove = room(h, false);
        stove.addFuel(SaunaStoveBlockEntity.MAX_FUEL);
        run(h, stove, 3000);
        h.assertTrue(stove.room().leaky(), "A room without a ceiling is open");
        h.assertTrue(stove.celsius() <= SaunaStoveBlockEntity.OPEN_CELSIUS + 1, "An open room cannot get hot, got " + stove.celsius());
        h.succeed();
    }

    @GameTest(template = "empty", batch = "sauna")
    public static void loylyNeedsHotStonesAndRaisesHumidity(GameTestHelper h) {
        var stove = room(h, true);
        h.assertTrue(!stove.loyly(SaunaStoveBlockEntity.BOTTLE_HUMIDITY, h.getLevel()), "Cold stones make no steam");
        stove.addFuel(SaunaStoveBlockEntity.MAX_FUEL);
        run(h, stove, 2500);
        h.assertTrue(stove.loyly(SaunaStoveBlockEntity.BOTTLE_HUMIDITY, h.getLevel()), "Hot stones make steam");
        h.assertTrue(stove.humidity() > .25f, "Steam raises the humidity");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "sauna")
    public static void bathersTakeInHeatAndTooMuchOverheatsThem(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        long now = h.getLevel().getGameTime();
        Sauna.heat(player, 40, 0, 200, now);
        h.assertTrue(player.getData(net.createhotsprings.registry.HSAttachments.SAUNA).heat == 0, "Below 60 °C is no sauna");
        Sauna.heat(player, 80, 0, 200, now);
        double dry = player.getData(net.createhotsprings.registry.HSAttachments.SAUNA).heat;
        Sauna.heat(player, 80, 1, 200, now);
        double steamy = player.getData(net.createhotsprings.registry.HSAttachments.SAUNA).heat - dry;
        h.assertTrue(dry == 200 && steamy > dry, "Humid air heats faster than dry");
        for (int i = 0; i < 60; i++) {
            Sauna.heat(player, 100, 1, 200, now);
        }
        h.assertTrue(player.hasEffect(HSMobEffects.OVERHEATED), "Too much heat overheats");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "sauna")
    public static void coldPlungeThenRestOnTheChairGivesTotonou(GameTestHelper h) {
        var sauna = net.createhotsprings.registry.HSAttachments.SAUNA;
        long now = h.getLevel().getGameTime();
        var cold = net.createhotsprings.bath.Bathing.Conditions.NONE;
        var warm = new net.createhotsprings.bath.Bathing.Conditions(310.15, false, java.util.Set.of(), java.util.Map.of(), false, false,
            net.createhotsprings.bath.BathHygiene.Quality.FRESH, 0, false);
        h.assertTrue(cold.kelvin() <= Totonou.COLD_KELVIN, "Plain water counts as cold");

        var noSauna = h.makeMockPlayer(GameType.SURVIVAL);
        Totonou.plunge(noSauna, cold, 400, now, false);
        h.assertTrue(noSauna.getData(sauna).cooledAt < 0, "A cold bath without a sauna is no plunge");

        var player = h.makeMockPlayer(GameType.SURVIVAL);
        Sauna.heat(player, 80, 1, 1000, now);
        Totonou.plunge(player, warm, 400, now, false);
        Totonou.plunge(player, cold, 400, now, true);
        h.assertTrue(player.getData(sauna).cooledAt < 0, "A warm bath or a foot bath does not cool");
        Totonou.plunge(player, cold, 400, now, false);
        h.assertTrue(player.getData(sauna).cooledAt == now, "Cold water after a sauna is a cold plunge");

        h.assertTrue(!Totonou.resting(player), "Standing is not resting");
        var chair = new BlockPos(7, 1, 2);
        h.setBlock(chair, HSBlocks.REST_CHAIR.get().defaultBlockState());
        h.assertTrue(SeatEntity.sit(h.getLevel(), h.absolutePos(chair), player), "The chair takes a sitter");
        h.assertTrue(player.getVehicle() instanceof SeatEntity, "The sitter is on the seat");
        h.assertTrue(!SeatEntity.sit(h.getLevel(), h.absolutePos(chair), h.makeMockPlayer(GameType.SURVIVAL)), "Only one sits on a chair");
        h.succeed();
    }
}
