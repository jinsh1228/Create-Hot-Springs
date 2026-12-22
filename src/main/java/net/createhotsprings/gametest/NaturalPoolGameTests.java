package net.createhotsprings.gametest;

import java.util.Map;
import java.util.Optional;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathShape;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.registry.HSAttachments;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.spring.Constituent;
import net.createhotsprings.spring.SpringArchetype;
import net.createhotsprings.spring.SpringData;
import net.createhotsprings.spring.SpringRegion;
import net.createhotsprings.spring.SpringSource;
import net.createhotsprings.spring.SpringSources;
import net.createhotsprings.worldgen.ArtesianWell;
import net.createhotsprings.worldgen.SpringPool;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Natural pools over hot springs that well up at the surface, and their spring vents. */
@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class NaturalPoolGameTests {
    @GameTest(template = "empty")
    public static void terrainRegions(GameTestHelper h) {
        var low = SpringRegion.LOWLAND;
        var access = h.getLevel().registryAccess();
        var biomes = access.registryOrThrow(net.minecraft.core.registries.Registries.BIOME);
        if (net.neoforged.fml.ModList.get().isLoaded("tectonic")) {
            h.assertTrue(SpringSources.tectonic(access), "Detect the Tectonic terrain pack");
        }
        for (var entry : Map.of("volcanic_crater", SpringRegion.PEAKS, "granite_cliffs", SpringRegion.STONY_PEAKS,
            "alpine_highlands", SpringRegion.FOOTHILLS, "cave/thermal_caves", SpringRegion.NONE,
            "skylands_summer", SpringRegion.NONE, "unknown", low).entrySet()) {
            var id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("terralith", entry.getKey());
            h.assertTrue(SpringRegion.terrainRegion(id, low) == entry.getValue(), id.toString());
            if (net.neoforged.fml.ModList.get().isLoaded("terralith") && !id.getPath().equals("unknown")) {
                var key = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BIOME, id);
                h.assertTrue(SpringRegion.of(biomes.getHolderOrThrow(key)) == entry.getValue(), "Loaded biome " + id);
            }
        }
        h.assertTrue(low.atElevation(96, true) == SpringRegion.FOOTHILLS && low.atElevation(95, true) == low
            && low.atElevation(170, false) == low && SpringRegion.NONE.atElevation(200, true) == SpringRegion.NONE,
            "Elevation only changes eligible Tectonic highlands");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void artesianWellsAreRareAndTheSameEveryTime(GameTestHelper h) {
        int wells = 0;
        for (int x = 0; x < 100; x++) {
            for (int z = 0; z < 100; z++) {
                var chunk = new ChunkPos(x, z);
                boolean once = net.createhotsprings.spring.SpringGenerator.artesianWell(12345L, chunk);
                h.assertTrue(once == net.createhotsprings.spring.SpringGenerator.artesianWell(12345L, chunk), "Same world, same well");
                wells += once ? 1 : 0;
            }
        }
        double share = wells / 10000.0;
        h.assertTrue(Math.abs(share - net.createhotsprings.spring.SpringGenerator.ARTESIAN_WELL_SHARE) < .03, "Share of artesian springs with a well: " + share);
        h.succeed();
    }

    /** The well stands on its own, over no vent and in no pool, and its water runs all round it. */
    @GameTest(template = "empty", batch = "artesian_well", timeoutTicks = 200)
    public static void anArtesianWellStandsAloneInRunningWater(GameTestHelper h) {
        var level = h.getLevel();
        var chunk = new ChunkPos(h.absolutePos(CENTRE));
        int ground = h.absolutePos(CENTRE).getY() + 14;
        // Tests that ran here before may have left a river on record, blocks overhead or machines in the way of the shaft.
        level.getChunk(chunk.x, chunk.z).removeData(HSAttachments.STREAM);
        for (var pos : BlockPos.betweenClosed(chunk.getMinBlockX(), h.absolutePos(BlockPos.ZERO).getY(), chunk.getMinBlockZ(), chunk.getMaxBlockX(), ground + 12, chunk.getMaxBlockZ())) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        }
        for (var pos : BlockPos.betweenClosed(chunk.getMinBlockX(), ground - 3, chunk.getMinBlockZ(), chunk.getMaxBlockX(), ground, chunk.getMaxBlockZ())) {
            level.setBlock(pos, (pos.getY() == ground ? Blocks.GRASS_BLOCK : Blocks.DIRT).defaultBlockState(), 2);
        }
        var spring = placeSpring(h, CENTRE, 62, 6);
        var site = ArtesianWell.place(level, chunk, spring, RandomSource.create(5)).orElseThrow();
        var record = level.getChunk(chunk.x, chunk.z).getData(HSAttachments.STREAM);
        h.runAfterDelay(60, () -> {
            var head = site.head();
            h.assertTrue(level.getBlockState(head).is(HSBlocks.ARTESIAN_WELL.get()) && !level.getFluidState(head).isEmpty(), "Water stands in the head");
            for (var side : Direction.Plane.HORIZONTAL) {
                var beside = head.relative(side);
                h.assertTrue(level.getBlockState(beside).is(HSBlocks.HOT_STREAM.get()) && level.getBlockState(beside.below()).is(HSBlocks.HOT_STREAM.get())
                    && level.getBlockState(beside.below(2)).is(HSBlocks.HOT_STREAM.get()), "It falls into the basin to the " + side);
            }
            int wet = 0;
            for (var pos : BlockPos.betweenClosed(chunk.getMinBlockX(), ground - 3, chunk.getMinBlockZ(), chunk.getMaxBlockX(), ground + 5, chunk.getMaxBlockZ())) {
                h.assertTrue(!level.getBlockState(pos).is(HSBlocks.SPRING_VENT.get()), "There is no spring vent under a well");
                if (level.getBlockState(pos).is(HSBlocks.HOT_STREAM.get())) {
                    wet++;
                    var column = record.column(pos.getX(), pos.getZ());
                    h.assertTrue(column.isPresent() && pos.getY() <= column.get().top(), "All water is on record: " + pos);
                    for (var side : Direction.Plane.HORIZONTAL) {
                        var bank = pos.relative(side);
                        h.assertTrue(pos.getY() > ground || !new ChunkPos(bank).equals(chunk) || !level.getBlockState(bank).isAir(), "The banks hold at " + bank);
                    }
                }
            }
            h.assertTrue(wet > 28, "A basin with a rill: " + wet);
            BathGameTests.near(h, record.reaches().getFirst().kelvin(), spring.data().sourceKelvin(), .01, "As hot as the spring");
            level.setBlockAndUpdate(head, Blocks.AIR.defaultBlockState());
            h.assertTrue(level.getBlockState(head).is(HSBlocks.HOT_STREAM.get()), "The water does not stop without the head");
            level.setBlockAndUpdate(head, HSBlocks.ARTESIAN_WELL.get().defaultBlockState());
            level.getChunk(chunk.x, chunk.z).removeData(HSAttachments.STREAM);
            for (var pos : BlockPos.betweenClosed(chunk.getMinBlockX(), ground - 4, chunk.getMinBlockZ(), chunk.getMaxBlockX(), ground + 6, chunk.getMaxBlockZ())) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            }
            h.succeed();
        });
    }

    /** The middle of the pool, at the height of the water. */
    private static final BlockPos CENTRE = new BlockPos(3, 2, 2);

    static SpringSource placeSpring(GameTestHelper h, BlockPos vent, double celsius, int yield) {
        var chunk = new ChunkPos(h.absolutePos(vent));
        var data = new SpringData(h.getLevel().dimension(), chunk.x, chunk.z, (float) (celsius + 273.15), 2.4f,
            Map.of(Constituent.HYDROGEN, 3f, Constituent.SULFATE, 900f, Constituent.CALCIUM, 120f, Constituent.METASILICIC_ACID, 150f));
        var source = new SpringSource(data, yield, false, SpringRegion.PEAKS, SpringArchetype.ACIDIC, true);
        SpringSources.get(h.getLevel()).place(chunk, Optional.of(source));
        return source;
    }

    @GameTest(template = "empty", batch = "natural_pool", timeoutTicks = 200)
    public static void aNaturalPoolIsAWholeBathThatItsVentFillsAndKeepsFlowing(GameTestHelper h) {
        checkPoolTemperature(h, 70);
    }

    @GameTest(template = "empty", batch = "natural_pool_cool", timeoutTicks = 200)
    public static void anotherLocationKeepsItsOwnSourceTemperature(GameTestHelper h) {
        checkPoolTemperature(h, 35);
    }

    private static void checkPoolTemperature(GameTestHelper h, double celsius) {
        var level = h.getLevel();
        var site = new SpringPool.Site(h.absolutePos(CENTRE), Direction.WEST);
        SpringPool.build(level, site, SpringRegion.PEAKS, RandomSource.create(7));
        var ventPos = CENTRE.relative(Direction.WEST, 2);
        h.assertBlockPresent(HSBlocks.SPRING_VENT.get(), ventPos);
        var spring = placeSpring(h, ventPos, celsius, 6);
        h.runAfterDelay(25, () -> {
            var vent = (BathSpoutBlockEntity) h.getBlockEntity(ventPos);
            h.assertTrue(vent.vent() && vent.shape().whole(), "The pool is a whole bath: " + vent.shape());
            h.assertTrue(vent.shape().columns().size() == 9 && vent.shape().depth() == 1, "3×3, one deep: " + vent.shape());
            h.assertTrue(vent.water().amount() == vent.capacity(), "The vent filled the pool: " + vent.water().amount());
            h.assertTrue(vent.water().mainSpring().isPresent() && vent.water().mainSpring().get().equals(spring.data()),
                "With its chunk's spring water");
            h.assertTrue(vent.deposit().ancient() && vent.deposit().stage() == 3 && vent.deposit().strength() == 1,
                "Ages of spring water have left the heaviest scale on the rim from the start");
            h.assertTrue(vent.stainedEdges().size() == 16, "All round the pool, corners too: " + vent.stainedEdges().size());
            double source = spring.data().sourceKelvin();
            BathGameTests.near(h, vent.water().kelvin(), source, 0, "Initially filled at this chunk's source temperature");
            var player = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
            var centre = net.minecraft.world.phys.Vec3.atCenterOf(h.absolutePos(CENTRE));
            player.moveTo(centre.x, centre.y + 1, centre.z, 0, 90);
            var measurement = net.createhotsprings.item.SpringWaterReading.find(level, player);
            h.assertTrue(measurement.isPresent(), "A thermometer can target virtual natural-pool water");
            BathGameTests.near(h, measurement.get().kelvin(), source, 0.01, "Natural-pool reading");
            long poured = vent.ledger().poured();
            // Snow falling into warm water melts rather than breaking the pool.
            h.setBlock(CENTRE, Blocks.SNOW);
            h.runAfterDelay(100, () -> {
                h.assertBlockPresent(Blocks.AIR, CENTRE);
                h.assertTrue(vent.shape().whole(), "Still whole after the snow: " + vent.shape());
                var ledger = vent.ledger();
                // 6 × 0.5 mB/t over 100 ticks is 300 mB, poured in steps of a second.
                long trickle = ledger.poured() - poured;
                h.assertTrue(trickle == 300, "The vent trickles on: " + trickle + " mB");
                h.assertTrue(ledger.spilled() > 0 && vent.water().amount() == vent.capacity(), "And as much runs over the rim: " + ledger);
                h.assertTrue(vent.labels().contains(BathSpoutBlockEntity.Label.SOURCE_FLOWING), "源泉かけ流し: " + vent.labels());
                BathGameTests.near(h, vent.water().kelvin(), source, 0, "Still at the same source temperature after flowing");
                double sulfate = vent.water().amount(Constituent.SULFATE);
                int original = vent.water().amount();
                int added = 1000;
                h.assertTrue(vent.pour(BathGameTests.water(added, 280.15), IFluidHandler.FluidAction.EXECUTE) == added, "Accepts cold water");
                BathGameTests.near(h, vent.water().kelvin(), source, 0, "Cold inflow cannot change the source temperature");
                BathGameTests.near(h, vent.water().amount(Constituent.SULFATE), sulfate * original / (original + added), 1e-6,
                    "Cold water still dilutes the constituents");
                vent.age(24000);
                BathGameTests.near(h, vent.water().kelvin(), source, 0, "A full day of aging cannot change the source temperature");
                h.assertTrue(vent.unlimitedVent(), "A nine-cell pool also has an unlimited supply");
                var beforeDraw = vent.ledger();
                var simulated = vent.drain(8000, IFluidHandler.FluidAction.SIMULATE);
                h.assertTrue(simulated.getAmount() == 8000 && vent.ledger().equals(beforeDraw)
                    && vent.water().amount() == vent.capacity(), "Simulating a draw changes nothing");
                for (int i = 0; i < 4; i++) {
                    var stack = vent.drain(8000, IFluidHandler.FluidAction.EXECUTE);
                    h.assertTrue(stack.getAmount() == 8000 && vent.water().amount() == vent.capacity(), "Immediate replenishment of a small pool");
                }
                h.assertTrue(vent.ledger().drained() - beforeDraw.drained() == 32000
                    && vent.ledger().poured() - beforeDraw.poured() == 32000, "All replenishment and draws are recorded");
                BathGameTests.assertBalanced(h, vent);
                h.succeed();
            });
        });
    }

    @GameTest(template = "empty", batch = "sandy_natural_pool", timeoutTicks = 100)
    public static void existingNaturalVentFillsWithSettledSand(GameTestHelper h) {
        var level = h.getLevel();
        SpringPool.build(level, new SpringPool.Site(h.absolutePos(CENTRE), Direction.WEST),
            SpringRegion.PEAKS, RandomSource.create(7));
        var ventPos = CENTRE.relative(Direction.WEST, 2);
        var shore = CENTRE.relative(Direction.EAST, 2);
        var floor = CENTRE.below();
        h.setBlock(shore.below(), Blocks.STONE);
        h.setBlock(shore, Blocks.SAND);
        // The template's stone floor is the layer we are replacing with red sand.
        h.setBlock(floor.below(), Blocks.STONE);
        h.setBlock(floor, Blocks.RED_SAND);
        var spring = placeSpring(h, ventPos, 70, 6);
        h.runAfterDelay(25, () -> {
            var vent = (BathSpoutBlockEntity) h.getBlockEntity(ventPos);
            h.assertBlockPresent(Blocks.SAND, shore);
            h.assertBlockPresent(Blocks.RED_SAND, floor);
            h.assertTrue(vent.shape().whole() && vent.capacity() == 9000, "Settled sand can seal a natural pool: " + vent.shape());
            h.assertTrue(vent.water().amount() == vent.capacity(), "The natural vent filled the pool: " + vent.water().amount());
            h.assertTrue(vent.water().mainSpring().filter(spring.data()::equals).isPresent(), "The pool contains its own spring water");
            h.assertTrue(!BathShape.wall(Blocks.SAND.defaultBlockState()), "Sand is still excluded from artificial bath walls");
            var absoluteFloor = h.absolutePos(floor);
            level.setBlock(absoluteFloor.below(), Blocks.AIR.defaultBlockState(), net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
            vent.refreshShape();
            h.assertTrue(vent.shape().problem() == BathShape.Problem.FLOOR && vent.shape().at().equals(absoluteFloor),
                "A sand floor without support cannot seal a bath: " + vent.shape());
            h.succeed();
        });
    }

    @GameTest(template = "empty", batch = "natural_pool_vent")
    public static void theVentIsASpoutOfItsBath(GameTestHelper h) {
        var vent = HSBlocks.SPRING_VENT.get().defaultBlockState();
        h.assertTrue(BathShape.spout(vent) && BathShape.wall(vent), "A vent is a spout and a wall of its bath");
        // Every region's rim and floor are bath walls, so every pool is whole.
        for (var region : SpringRegion.values()) {
            var materials = SpringPool.Materials.of(region);
            h.assertTrue(BathShape.wall(materials.floor().defaultBlockState()), region.id() + " floor " + materials.floor());
            for (var rim : materials.rim()) {
                h.assertTrue(BathShape.wall(rim.defaultBlockState()), region.id() + " rim " + rim);
            }
        }
        // The world generator's look-up is the level's spring.
        var sources = SpringSources.get(h.getLevel());
        for (int x = 0; x < 6; x++) {
            var chunk = new ChunkPos(7000 + x, 7000);
            sources.clearCache();
            h.assertTrue(SpringSources.generated(h.getLevel(), chunk).equals(sources.source(chunk)), "The same spring at " + chunk);
        }
        h.succeed();
    }

    @GameTest(template = "spring_basin", batch = "large_supply")
    public static void largeVentReplenishesDraws(GameTestHelper h) {
        for (int x = 0; x < 12; x++) {
            for (int z = 0; z < 11; z++) {
                h.setBlock(new BlockPos(x, 1, z), Blocks.CALCITE);
                if (x == 0 || x == 11 || z == 0 || z == 10) {
                    h.setBlock(new BlockPos(x, 2, z), Blocks.CALCITE);
                }
            }
        }
        var pos = new BlockPos(0, 2, 4);
        placeSpring(h, pos, 73, 1);
        h.setBlock(pos, HSBlocks.SPRING_VENT.get().defaultBlockState()
            .setValue(net.createhotsprings.bath.BathSpoutBlock.FACING, Direction.EAST));
        h.runAfterDelay(25, () -> {
            var vent = (BathSpoutBlockEntity) h.getBlockEntity(pos);
            h.assertTrue(vent.unlimitedVent() && vent.capacity() == 90000, "A 90-cell basin is large: " + vent.shape());
            for (int i = 0; i < 4; i++) {
                var stack = vent.drain(80000, IFluidHandler.FluidAction.EXECUTE);
                h.assertTrue(stack.getAmount() == 80000 && vent.water().amount() == 90000, "Immediate replenishment");
            }
            BathGameTests.assertBalanced(h, vent);
            h.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void snowMeltsGraduallyNearHotWater(GameTestHelper h) {
        var cell = new BlockPos(4, 1, 2);
        h.setBlock(cell.east(2).below(), Blocks.STONE);
        h.setBlock(cell.east(3).below(), Blocks.STONE);
        h.setBlock(cell.east(2), Blocks.SNOW_BLOCK);
        h.setBlock(cell.east(3), Blocks.SNOW);
        var pos = h.absolutePos(cell);
        net.createhotsprings.bath.SnowMelt.around(h.getLevel(), pos, 309);
        h.assertBlockPresent(Blocks.SNOW_BLOCK, cell.east(2));
        net.createhotsprings.bath.SnowMelt.around(h.getLevel(), pos, 335);
        h.assertBlockPresent(Blocks.SNOW, cell.east(2));
        h.assertBlockPresent(Blocks.SNOW, cell.east(3));
        for (int i = 0; i < 7; i++) {
            net.createhotsprings.bath.SnowMelt.around(h.getLevel(), pos, 350);
        }
        h.assertBlockPresent(Blocks.AIR, cell.east(2));
        h.assertBlockPresent(Blocks.AIR, cell.east(3));
        h.succeed();
    }
}
