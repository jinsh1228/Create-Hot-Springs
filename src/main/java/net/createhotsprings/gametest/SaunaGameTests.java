package net.createhotsprings.gametest;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.registry.HSAttachments;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.registry.HSMobEffects;
import net.createhotsprings.sauna.Sauna;
import net.createhotsprings.sauna.SaunaGauge;
import net.createhotsprings.sauna.SaunaLadleItem;
import net.createhotsprings.sauna.SaunaRoom;
import net.createhotsprings.sauna.SaunaStoveBlock;
import net.createhotsprings.sauna.SaunaStoveBlockEntity;
import net.createhotsprings.sauna.SaunaThermometerBlock;
import net.createhotsprings.sauna.SeatEntity;
import net.createhotsprings.sauna.Totonou;
import net.createhotsprings.town.TownBuilding;
import net.createhotsprings.town.TownLine;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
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

    private static void heat(Player player, double celsius, double humidity, int ticks, long now) {
        Sauna.heat(player, celsius, humidity, false, ticks, now, BlockPos.ZERO);
    }

    @GameTest(template = "empty", batch = "sauna")
    public static void closedRoomGetsHotAndTheThermometerShowsIt(GameTestHelper h) {
        var stove = room(h, true);
        run(h, stove, 100);
        h.assertTrue(stove.celsius() == SaunaStoveBlockEntity.AMBIENT && stove.room() == SaunaRoom.NONE, "A stove without fuel rests and traces nothing");
        stove.addFuel(SaunaStoveBlockEntity.MAX_FUEL);
        h.assertTrue(h.getBlockState(STOVE).getValue(SaunaStoveBlock.LIT), "The fire shows at once");
        run(h, stove, 100);
        h.assertTrue(stove.room().thermometers().size() == 1 && stove.room().stoves().size() == 1, "The room finds its stove and thermometer");
        run(h, stove, 2900);
        h.assertTrue(stove.celsius() >= 90, "A lit stove heats a small closed room, got " + stove.celsius());
        h.assertTrue(h.getBlockState(STOVE).getValue(SaunaStoveBlock.HEAT) == 2, "The stones glow at " + stove.stones());
        h.assertTrue(h.getBlockState(THERMOMETER).getValue(SaunaThermometerBlock.LEVEL) >= 7, "The thermometer rises with the room");
        h.assertTrue(stove.fuel() == SaunaStoveBlockEntity.MAX_FUEL - 3000, "A tick of burning costs a tick of fuel, left " + stove.fuel());
        h.succeed();
    }

    @GameTest(template = "empty", batch = "sauna")
    public static void openRoomStaysMild(GameTestHelper h) {
        var stove = room(h, false);
        stove.addFuel(SaunaStoveBlockEntity.MAX_FUEL);
        run(h, stove, 3000);
        h.assertTrue(stove.room().leaky(), "A room without a ceiling is open");
        h.assertTrue(stove.celsius() <= SaunaStoveBlockEntity.AMBIENT + SaunaStoveBlockEntity.OPEN_WARMTH, "An open room cannot get hot, got " + stove.celsius());
        h.succeed();
    }

    /** The stones hold the heat: the sauna goes on for a while without a fire, and then the stove comes to rest. */
    @GameTest(template = "empty", batch = "sauna")
    public static void hotStonesOutlastTheFire(GameTestHelper h) {
        var stove = room(h, true);
        stove.addFuel(3000);
        run(h, stove, 3000);
        h.assertTrue(stove.fuel() == 0, "The fuel is burnt");
        run(h, stove, 1200);
        h.assertTrue(!h.getBlockState(STOVE).getValue(SaunaStoveBlock.LIT) && stove.celsius() >= 80, "A minute later the room is still hot, got " + stove.celsius());
        run(h, stove, 40000);
        h.assertTrue(stove.stones() == SaunaStoveBlockEntity.AMBIENT && stove.celsius() == SaunaStoveBlockEntity.AMBIENT && stove.humidity() == 0,
            "In the end everything is cold");
        h.assertTrue(h.getBlockState(STOVE).getValue(SaunaStoveBlock.HEAT) == 0 && h.getBlockState(THERMOMETER).getValue(SaunaThermometerBlock.LEVEL) == 0,
            "and looks it");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "sauna")
    public static void loylyNeedsHotStonesAndCoolsThem(GameTestHelper h) {
        var stove = room(h, true);
        h.assertTrue(!stove.loyly(1, h.getLevel()), "Cold stones make no steam");
        stove.addFuel(SaunaStoveBlockEntity.MAX_FUEL);
        run(h, stove, 3000);
        double before = stove.stones();
        h.assertTrue(stove.loyly(SaunaStoveBlockEntity.BOTTLE_LADLES, h.getLevel()), "Hot stones make steam");
        double thick = stove.humidity();
        h.assertTrue(thick > .25 && stove.stones() < before, "Steam raises the humidity and cools the stones");
        run(h, stove, 600);
        h.assertTrue(stove.humidity() < thick, "It thins out again");
        while (stove.loyly(SaunaStoveBlockEntity.BUCKET_LADLES, h.getLevel())) {
            h.assertTrue(stove.humidity() <= 1, "No air holds more than it can");
        }
        h.assertTrue(stove.stones() < SaunaStoveBlockEntity.STEAM_STONES, "Too much water puts the stones out");
        h.succeed();
    }

    /** Two stoves heat one air: a bather is warmed once, and each stove adds its warmth and its steam. */
    @GameTest(template = "empty", batch = "sauna")
    public static void stovesOfOneRoomShareItsAir(GameTestHelper h) {
        var first = room(h, true);
        var second = new BlockPos(2, 1, 1);
        h.setBlock(second, HSBlocks.SAUNA_STOVE.get().defaultBlockState());
        var other = (SaunaStoveBlockEntity) h.getBlockEntity(second);
        first.addFuel(SaunaStoveBlockEntity.MAX_FUEL);
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        player.moveTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(4, 1, 3))));
        h.getLevel().addFreshEntity(player);
        for (int i = 0; i < 2000; i++) {
            first.serverTick(h.getLevel());
            other.serverTick(h.getLevel());
        }
        h.assertTrue(first.celsius() == other.celsius() && first.celsius() > 80, "Both know the same air: " + first.celsius() + ", " + other.celsius());
        h.assertTrue(other.stones() == SaunaStoveBlockEntity.AMBIENT, "The second has no fire");
        var state = player.getData(HSAttachments.SAUNA);
        state.reset();
        other.addFuel(SaunaStoveBlockEntity.MAX_FUEL);
        for (int i = 0; i < 200; i++) {
            first.serverTick(h.getLevel());
            other.serverTick(h.getLevel());
        }
        double most = Sauna.gain(104, 0, false, false, 200);
        h.assertTrue(state.heat > 0 && state.heat <= most, "One air heats a bather once, got " + state.heat + " of " + most);
        h.assertTrue(first.loyly(2, h.getLevel()), "Steam from the first stove");
        h.assertTrue(first.humidity() > .25, "is in the room");
        for (int i = 0; i < 40; i++) {
            first.serverTick(h.getLevel());
            other.serverTick(h.getLevel());
        }
        h.assertTrue(first.humidity() == other.humidity() && other.humidity() > .2, "and known to the second");
        h.setBlock(STOVE, Blocks.AIR);
        run(h, other, 400);
        h.assertTrue(other.celsius() > 80 && other.room().stoves().size() == 1, "When the first is taken away the second goes on alone");
        player.discard();
        h.succeed();
    }

    /** Wood holds the heat, stone lets more of it out, glass most. */
    @GameTest(template = "empty", batch = "sauna")
    public static void wallsDecideHowHotARoomGets(GameTestHelper h) {
        room(h, true);
        var level = h.getLevel();
        var start = h.absolutePos(STOVE.above());
        double stone = SaunaRoom.survey(level, start).loss();
        for (int x = 1; x <= 5; x++) {
            for (int y = 0; y <= 3; y++) {
                for (int z = 0; z <= 4; z++) {
                    if (h.getBlockState(new BlockPos(x, y, z)).is(Blocks.STONE_BRICKS)) {
                        h.setBlock(new BlockPos(x, y, z), Blocks.SPRUCE_PLANKS);
                    }
                }
            }
        }
        double wood = SaunaRoom.survey(level, start).loss();
        for (int x = 2; x <= 4; x++) {
            h.setBlock(new BlockPos(x, 2, 0), Blocks.GLASS);
        }
        double window = SaunaRoom.survey(level, start).loss();
        h.assertTrue(wood < window && window < stone, "Wood " + wood + ", with a window " + window + ", stone " + stone);
        h.succeed();
    }

    @GameTest(template = "empty", batch = "sauna")
    public static void theBenchSeatsABatherInTheHeat(GameTestHelper h) {
        var stove = room(h, true);
        var bench = new BlockPos(4, 1, 3);
        h.setBlock(bench, HSBlocks.SAUNA_BENCH.get().defaultBlockState());
        stove.addFuel(SaunaStoveBlockEntity.MAX_FUEL);
        run(h, stove, 2000);
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        player.moveTo(Vec3.atBottomCenterOf(h.absolutePos(bench)).add(0, .5, 0));
        h.getLevel().addFreshEntity(player);
        h.assertTrue(stove.room().holds(player), "Who stands on the bench is in the room");
        h.useBlock(bench, player);
        h.assertTrue(player.getVehicle() instanceof SeatEntity seat && !seat.onRestChair(), "The bench takes a sitter");
        player.getVehicle().positionRider(player);
        h.assertTrue(stove.room().holds(player), "Who sits on it is in the room");
        run(h, stove, 100);
        double gained = player.getData(HSAttachments.SAUNA).heat;
        double most = Sauna.gain(stove.celsiusAt(.5), 0, true, false, 100);
        h.assertTrue(gained > .9 * most && gained <= most, "and gets the heat at the height of the seat: " + gained + " of " + most);
        h.assertTrue(stove.celsiusAt(1.5) > stove.celsiusAt(.5) && stove.celsiusAt(.5) > stove.celsiusAt(0), "It is hotter higher up");
        double low = stove.celsiusAt(0);
        h.assertTrue(!stove.fan(), "Dry air is not worth fanning");
        stove.loyly(4, h.getLevel());
        h.assertTrue(stove.fan() && stove.fanned() && stove.celsiusAt(0) > low, "A towel brings the heat down");
        run(h, stove, SaunaStoveBlockEntity.FAN_STEPS * Sauna.INTERVAL + 20);
        h.assertTrue(!stove.fanned(), "for a while");
        player.stopRiding();
        player.discard();
        h.succeed();
    }

    @GameTest(template = "empty", batch = "sauna")
    public static void hoppersFeedTheStoveAndTheLadlePours(GameTestHelper h) {
        var stove = room(h, true);
        var coal = new ItemStack(Items.COAL, 3);
        var items = h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, h.absolutePos(STOVE), Direction.UP);
        h.assertTrue(items.insertItem(0, coal, true).getCount() == 2 && stove.fuel() == 0, "A dry run takes nothing");
        h.assertTrue(items.insertItem(0, coal, false).getCount() == 2 && stove.fuel() == 1600, "One coal goes in");
        h.assertTrue(items.insertItem(0, coal, false).getCount() == 3, "The next waits until there is room for it");
        h.assertTrue(items.insertItem(0, new ItemStack(Items.LAVA_BUCKET), false).is(Items.LAVA_BUCKET), "A bucket is no fuel for the stove");
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var ladle = new ItemStack(HSItems.SAUNA_LADLE.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, ladle);
        var cauldron = new BlockPos(7, 1, 2);
        h.setBlock(cauldron, Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3));
        h.useBlock(cauldron, player);
        h.assertTrue(SaunaLadleItem.ladles(ladle) == SaunaLadleItem.CAPACITY && h.getBlockState(cauldron).getValue(LayeredCauldronBlock.LEVEL) == 2,
            "The ladle takes a level of the cauldron");
        h.useBlock(STOVE, player);
        h.assertTrue(SaunaLadleItem.ladles(ladle) == SaunaLadleItem.CAPACITY, "No water is wasted on cold stones");
        stove.addFuel(SaunaStoveBlockEntity.MAX_FUEL);
        run(h, stove, 2000);
        for (int i = 0; i < SaunaLadleItem.CAPACITY + 1; i++) {
            h.useBlock(STOVE, player);
        }
        h.assertTrue(SaunaLadleItem.ladles(ladle) == 0 && stove.humidity() > .5, "Four pours fill the room with steam: " + stove.humidity());
        h.succeed();
    }

    @GameTest(template = "empty", batch = "sauna")
    public static void bathersTakeInHeatAndTooMuchOverheatsThem(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        long now = h.getLevel().getGameTime();
        var state = player.getData(HSAttachments.SAUNA);
        heat(player, 40, 0, 200, now);
        h.assertTrue(state.heat == 0, "Below 60 °C is no sauna");
        heat(player, 80, 0, 200, now);
        double dry = state.heat;
        heat(player, 80, 1, 200, now);
        h.assertTrue(dry == 200 && state.heat - dry > dry, "Humid air heats faster than dry");
        h.assertTrue(Sauna.gain(100, 0, false, false, 20) > Sauna.gain(80, 0, false, false, 20) && Sauna.gain(80, 0, true, false, 20) > 20
            && Sauna.gain(80, 0, false, true, 20) > 20, "Hotter air, a seat and a hot wind give more");
        heat(player, 80, 0, 20, now + 300);
        h.assertTrue(Math.abs(state.heat - (dry * 3.5 - 300 + 20)) < 1e-6, "Time outside takes some of it back, left " + state.heat);
        now += 300;
        for (int i = 0; i < 60; i++) {
            heat(player, 100, 1, 200, now);
        }
        h.assertTrue(player.hasEffect(HSMobEffects.OVERHEATED), "Too much heat overheats");
        h.succeed();
    }

    /** A thorough sauna and icy water make the calm longer, and three rounds in a row make it deeper. */
    @GameTest(template = "empty", batch = "sauna")
    public static void setsDeepenTheCalm(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var state = player.getData(HSAttachments.SAUNA);
        long now = h.getLevel().getGameTime();
        var icy = new net.createhotsprings.bath.Bathing.Conditions(281.15, false, java.util.Set.of(), java.util.Map.of(), false, false,
            net.createhotsprings.bath.BathHygiene.Quality.FRESH, 0, false);
        for (int set = 1; set <= 4; set++) {
            now += 3000;
            heat(player, 80, 0, set == 1 ? 1200 : 4800, now);
            h.assertTrue(SaunaGauge.of(state, now).phase() == SaunaGauge.Phase.SAUNA && SaunaGauge.of(state, now).set() == Math.min(3, set), "Set " + set);
            h.assertTrue(SaunaGauge.of(state, now + 100).phase() == SaunaGauge.Phase.COLD, "The gauge sends the bather to the cold bath");
            Totonou.plunge(player, set == 3 ? icy : net.createhotsprings.bath.Bathing.Conditions.NONE, 200, now + 100, false);
            h.assertTrue(SaunaGauge.of(state, now + 100).phase() == SaunaGauge.Phase.REST, "and then to the chair");
            var saved = Sauna.State.CODEC.encodeStart(NbtOps.INSTANCE, state).getOrThrow();
            var loaded = Sauna.State.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow();
            h.assertTrue(loaded.heat == state.heat && loaded.cooledAt == state.cooledAt && loaded.sets == state.sets && loaded.icy == (set == 3), "The round is saved");
            int ticks = Totonou.effectTicks(state);
            h.assertTrue(ticks == Totonou.EFFECT_TICKS + (set == 1 ? 0 : Totonou.WARM_TICKS) + (set == 3 ? Totonou.ICY_TICKS : 0), "Set " + set + " lasts " + ticks);
            player.removeEffect(HSMobEffects.TOTONOU);
            Totonou.finish(player, state, now + 500);
            h.assertTrue(player.getEffect(HSMobEffects.TOTONOU).getAmplifier() == Math.min(3, set) - 1, "The calm of set " + set);
        }
        now += 500 + Totonou.SET_WINDOW + 1;
        heat(player, 80, 0, 7200, now);
        h.assertTrue(SaunaGauge.of(state, now).set() == 1 && Totonou.effectTicks(state) == Totonou.EFFECT_TICKS, "After a long pause it starts anew, and overheating gives nothing on top");
        h.succeed();
    }

    /** Every sauna of the towns gets hot with the stoves it has, and its benches face into the room. */
    @GameTest(template = "empty", batch = "sauna")
    public static void townSaunasGetHot(GameTestHelper h) {
        var level = h.getLevel();
        int found = 0;
        for (var building : TownBuilding.values()) {
            var template = level.getStructureManager().get(building.template()).orElseThrow();
            var settings = new StructurePlaceSettings();
            if (template.filterBlocks(BlockPos.ZERO, settings, HSBlocks.SAUNA_STOVE.get()).isEmpty()) {
                continue;
            }
            var origin = h.absolutePos(BlockPos.ZERO).atY(180);
            template.placeInWorld(level, origin, origin, settings.addProcessor(new TownLine(java.util.List.of(0L, 0L, 0L), java.util.List.of(0, 0, 0), 7)), level.random, 2);
            for (var info : template.filterBlocks(origin, new StructurePlaceSettings(), HSBlocks.SAUNA_STOVE.get())) {
                var room = SaunaRoom.survey(level, info.pos().above());
                double reached = SaunaStoveBlockEntity.target(room, room.stoves().size());
                h.assertTrue(!room.leaky() && reached >= 75, building + ": the sauna reaches " + reached + " °C, open " + room.leaky());
                h.assertTrue(room.thermometers().size() == 1, building + " has a thermometer in its sauna");
                h.assertTrue(template.filterBlocks(origin, new StructurePlaceSettings(), HSBlocks.SHOWER.get()).stream()
                    .anyMatch(shower -> shower.pos().distManhattan(info.pos()) <= 9), building + ": no shower by its sauna");
                found++;
            }
            int benches = 0;
            for (var info : template.filterBlocks(origin, new StructurePlaceSettings(), HSBlocks.SAUNA_BENCH.get())) {
                var front = info.pos().relative(info.state().getValue(HorizontalDirectionalBlock.FACING));
                h.assertTrue(level.getBlockState(front).isAir() || level.getBlockState(front).is(HSBlocks.SAUNA_BENCH.get()), building + ": a bench faces the wall");
                benches++;
            }
            h.assertTrue(benches > 0, building + " has benches");
            for (var cell : BlockPos.betweenClosed(origin, origin.offset(building.size).offset(-1, -1, -1))) {
                level.removeBlockEntity(cell);
                level.setBlock(cell, Blocks.AIR.defaultBlockState(), 2 | 16);
            }
        }
        h.assertTrue(found >= 8, "The towns have saunas, found " + found + " stoves");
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
        heat(player, 80, 1, 1000, now);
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

    @GameTest(template = "empty", batch = "sauna")
    public static void theGamesOwnWaterIsAColdBath(GameTestHelper h) {
        var sauna = net.createhotsprings.registry.HSAttachments.SAUNA;
        long now = h.getLevel().getGameTime();
        var pool = new BlockPos(2, 1, 2);
        h.setBlock(pool, Blocks.WATER);
        h.setBlock(pool.above(), Blocks.WATER);

        var player = h.makeMockPlayer(GameType.SURVIVAL);
        heat(player, 80, 1, 1000, now);
        var dry = h.absoluteVec(Vec3.atBottomCenterOf(pool.east(3)));
        player.setPos(dry.x, dry.y, dry.z);
        player.baseTick();
        Totonou.wade(player, Totonou.PLUNGE_TICKS, now);
        h.assertTrue(player.getData(sauna).coolTicks == 0, "Out of the water nothing cools");

        var wet = h.absoluteVec(Vec3.atBottomCenterOf(pool));
        player.setPos(wet.x, wet.y, wet.z);
        player.baseTick();
        var warm = new net.createhotsprings.bath.Bathing.Conditions(310.15, false, java.util.Set.of(), java.util.Map.of(), false, false,
            net.createhotsprings.bath.BathHygiene.Quality.FRESH, 0, false);
        net.createhotsprings.bath.Bathing.soak(player, warm, 10, now);
        Totonou.wade(player, Totonou.PLUNGE_TICKS, now);
        h.assertTrue(player.getData(sauna).coolTicks == 0, "A warm bath of the mod is not taken for plain water");

        Totonou.wade(player, Totonou.PLUNGE_TICKS, now + 100);
        h.assertTrue(player.getData(sauna).cooledAt == now + 100, "Standing in a pool of water is a cold plunge");
        h.succeed();
    }
}
