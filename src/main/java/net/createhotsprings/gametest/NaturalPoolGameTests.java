package net.createhotsprings.gametest;

import java.util.Map;
import java.util.Optional;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathShape;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.bath.SmallVentBlock;
import net.createhotsprings.bath.UpwardVentBlock;
import net.createhotsprings.bath.VentRock;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.spring.Constituent;
import net.createhotsprings.spring.SpringArchetype;
import net.createhotsprings.spring.SpringData;
import net.createhotsprings.spring.SpringGenerator;
import net.createhotsprings.spring.SpringRegion;
import net.createhotsprings.spring.SpringSource;
import net.createhotsprings.spring.SpringSources;
import net.createhotsprings.worldgen.SpoutingPool;
import net.createhotsprings.worldgen.SpringPool;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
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
    public static void spoutingPoolsAreRareAndTheSameEveryTime(GameTestHelper h) {
        int pools = 0;
        for (int x = 0; x < 100; x++) {
            for (int z = 0; z < 100; z++) {
                var chunk = new ChunkPos(x, z);
                boolean once = SpringGenerator.spoutingPool(12345L, chunk);
                h.assertTrue(once == SpringGenerator.spoutingPool(12345L, chunk), "Same world, same pool");
                pools += once ? 1 : 0;
            }
        }
        double share = pools / 10000.0;
        h.assertTrue(Math.abs(share - SpringGenerator.SPOUTING_POOL_SHARE) < .03, "Share of artesian springs that spout: " + share);
        h.succeed();
    }

    /** The pool the world generator digs over a spring under pressure is a whole bath that its upward vent fills. */
    @GameTest(template = "empty", batch = "spouting_pool", timeoutTicks = 200)
    public static void anUpwardVentFillsThePoolItSpoutsIn(GameTestHelper h) {
        var level = h.getLevel();
        var chunk = new ChunkPos(h.absolutePos(CENTRE));
        int ground = h.absolutePos(CENTRE).getY() + 14;
        // Tests that ran here before may have left tall roofs overhead or machines in the way of the shaft.
        int baseY = h.absolutePos(BlockPos.ZERO).getY();
        for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++) {
            for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++) {
                int top = Math.max(ground + 12, level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x, z));
                for (int y = baseY; y <= top; y++) {
                    level.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
        for (var pos : BlockPos.betweenClosed(chunk.getMinBlockX(), ground - 4, chunk.getMinBlockZ(), chunk.getMaxBlockX(), ground, chunk.getMaxBlockZ())) {
            level.setBlock(pos, (pos.getY() == ground ? Blocks.GRASS_BLOCK : Blocks.DIRT).defaultBlockState(), 2);
        }
        var spring = placeSpring(h, CENTRE, 62, 6);
        var site = SpoutingPool.place(level, chunk, SpringRegion.PEAKS, RandomSource.create(5)).orElseThrow();
        h.runAfterDelay(60, () -> {
            var state = level.getBlockState(site.vent());
            h.assertTrue(state.is(HSBlocks.UPWARD_SPRING_VENT.get()) && VentRock.mouth(state) == Direction.UP, "The vent opens upward: " + state);
            var vent = (BathSpoutBlockEntity) level.getBlockEntity(site.vent());
            var shape = vent.shape();
            h.assertTrue(vent.vent() && shape.whole(), "The pool is a whole bath: " + shape);
            h.assertTrue(shape.depthAt(site.centre()) == 1 && shape.depth() == 2 && shape.columns().size() >= 16, "One block of water over the mound: " + shape);
            for (var side : Direction.Plane.HORIZONTAL) {
                h.assertTrue(shape.depthAt(site.centre().relative(side)) == 2, "Deeper water round the mound, to the " + side);
            }
            h.assertTrue(shape.columns().stream().allMatch(column -> new ChunkPos(column).equals(chunk)), "The pool stays in its chunk");
            h.assertTrue(vent.water().amount() == vent.capacity() && vent.water().mainSpring().filter(spring.data()::equals).isPresent(),
                "Full of the water of its spring: " + vent.water().amount());
            BathGameTests.near(h, vent.water().kelvin(), spring.data().sourceKelvin(), 0, "As hot as the spring");
            for (int up = 0; up <= Math.ceil(UpwardVentBlock.HEIGHT); up++) {
                h.assertTrue(level.getBlockState(site.centre().above(up)).isAir(), "Nothing stands in the way of the water it throws up");
            }
            h.assertTrue(vent.renderBounds().maxY >= site.centre().getY() + 1 + UpwardVentBlock.HEIGHT, "The fountain is drawn as long as it can be seen");
            h.assertTrue(level.getBlockState(site.vent().below()).is(HSBlocks.SPRING_COLUMN.get()), "The shaft of the spring comes up under it");
            for (var pos : BlockPos.betweenClosed(chunk.getMinBlockX(), ground - 5, chunk.getMinBlockZ(), chunk.getMaxBlockX(), ground + 6, chunk.getMaxBlockZ())) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            }
            h.succeed();
        });
    }

    /** More vents may open into a pool, in its wall and in its bed, and it stays one bath. Those that face elsewhere do not count. */
    @GameTest(template = "empty", batch = "small_vents", timeoutTicks = 100)
    public static void smallVentsBelongToThePoolTheyOpenInto(GameTestHelper h) {
        var level = h.getLevel();
        SpringPool.build(level, new SpringPool.Site(h.absolutePos(CENTRE), Direction.WEST), SpringRegion.PEAKS, RandomSource.create(7));
        var ventPos = CENTRE.relative(Direction.WEST, 2);
        var small = HSBlocks.SMALL_SPRING_VENT.get().defaultBlockState();
        var wall = CENTRE.offset(2, 0, 0);
        var bed = CENTRE.below();
        var away = CENTRE.offset(0, 0, 2);
        h.setBlock(wall, small.setValue(SmallVentBlock.FACING, Direction.WEST));
        h.setBlock(bed, small.setValue(SmallVentBlock.FACING, Direction.UP));
        h.setBlock(away, small.setValue(SmallVentBlock.FACING, Direction.SOUTH));
        placeSpring(h, ventPos, 62, 6);
        h.runAfterDelay(25, () -> {
            var vent = (BathSpoutBlockEntity) h.getBlockEntity(ventPos);
            var shape = vent.shape();
            h.assertTrue(shape.whole() && shape.columns().size() == 9, "Still one whole pool: " + shape);
            h.assertTrue(java.util.Set.copyOf(shape.mouths()).equals(java.util.Set.of(h.absolutePos(wall), h.absolutePos(bed))) && shape.mouths().size() == 2,
                "Each vent that opens into the pool counts once: " + shape.mouths());
            h.assertTrue(BathShape.load(shape.save()).equals(shape), "And is saved with it");
            h.assertTrue(vent.water().amount() == vent.capacity(), "The pool is full");
            h.setBlock(bed, Blocks.CALCITE);
            vent.refreshShape();
            h.assertTrue(vent.shape().whole() && vent.shape().mouths().equals(java.util.List.of(h.absolutePos(wall))), "A vent that is gone is forgotten");
            h.succeed();
        });
    }

    /** Worlds saved before 0.6.182 hold the stone heads of artesian wells: they read as the stone the heads stood on. */
    @GameTest(template = "empty")
    public static void theHeadsOfOldArtesianWellsTurnToStone(GameTestHelper h) {
        var saved = new CompoundTag();
        saved.putString("Name", CreateHotSprings.id("artesian_well").toString());
        var block = BlockState.CODEC.parse(NbtOps.INSTANCE, saved).result();
        h.assertTrue(block.isPresent() && block.get().is(Blocks.MOSSY_COBBLESTONE), "The block of an old world reads as " + block);
        var held = new CompoundTag();
        held.putString("id", CreateHotSprings.id("artesian_well").toString());
        held.putInt("count", 3);
        var stack = ItemStack.parseOptional(h.getLevel().registryAccess(), held);
        h.assertTrue(stack.is(Items.MOSSY_COBBLESTONE) && stack.getCount() == 3, "The item of an old world reads as " + stack);
        h.succeed();
    }

    /** A vent is drawn as the rock it opened in. */
    @GameTest(template = "empty")
    public static void aVentLooksLikeTheRockRoundIt(GameTestHelper h) {
        var level = h.getLevel();
        var pos = new BlockPos(3, 2, 2);
        for (var at : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
            h.setBlock(at, Blocks.AIR);
        }
        var vent = h.absolutePos(pos);
        h.setBlock(pos, HSBlocks.SMALL_SPRING_VENT.get().defaultBlockState().setValue(SmallVentBlock.FACING, Direction.EAST));
        h.assertTrue(VentRock.pick(level, vent, Direction.EAST) == null, "Alone it keeps its sinter");
        h.setBlock(pos.east(), Blocks.GRANITE);
        h.assertTrue(VentRock.pick(level, vent, Direction.EAST) == null, "What lies before its mouth does not count");
        h.setBlock(pos.north(), Blocks.OAK_LOG);
        h.setBlock(pos.south(), Blocks.GLASS);
        h.setBlock(pos.below(), HSBlocks.SPRING_COLUMN.get());
        h.assertTrue(VentRock.pick(level, vent, Direction.EAST) == null, "Nor do trunks, glass and its own shaft");
        h.setBlock(pos.west(), Blocks.DIRT);
        h.assertTrue(VentRock.pick(level, vent, Direction.EAST).is(Blocks.DIRT), "The ground behind it");
        h.setBlock(pos.north(), Blocks.BLACKSTONE);
        h.setBlock(pos.north().below(), Blocks.BLACKSTONE);
        h.assertTrue(VentRock.pick(level, vent, Direction.EAST).is(Blocks.BLACKSTONE), "Rather the shore on both sides of it");
        h.succeed();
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

    /** Clients far from a pool that only goes on flowing are told of it seldom, yet see it run over all the while, and hear at once when it changes. */
    @GameTest(template = "empty", batch = "quiet_pool", timeoutTicks = 300)
    public static void aPoolThatOnlyFlowsOnTellsDistantClientsSeldom(GameTestHelper h) {
        var level = h.getLevel();
        SpringPool.build(level, new SpringPool.Site(h.absolutePos(CENTRE), Direction.WEST), SpringRegion.PEAKS, RandomSource.create(7));
        var ventPos = CENTRE.relative(Direction.WEST, 2);
        placeSpring(h, ventPos, 60, 6);
        h.runAfterDelay(60, () -> {
            var vent = (BathSpoutBlockEntity) h.getBlockEntity(ventPos);
            h.assertTrue(vent.ledger().spilled() > 0, "The pool runs over");
            long now = level.getGameTime();
            vent.sync();
            h.assertTrue(vent.quiet(level, now) && vent.quiet(level, now + BathSpoutBlockEntity.QUIET - 1), "Nothing to tell of");
            h.assertTrue(!vent.quiet(level, now + BathSpoutBlockEntity.QUIET), "but for the figures, after a while");
            var tag = vent.getUpdateTag(level.registryAccess());
            h.assertTrue(tag.getLong("spill_until") >= now + BathSpoutBlockEntity.QUIET, "Clients see it run over until they hear again");
            h.assertTrue(vent.saveWithoutMetadata(level.registryAccess()).getLong("spill_until") < now + BathSpoutBlockEntity.QUIET, "The world keeps the true time");
            vent.pour(BathGameTests.water(3000, 280.15), IFluidHandler.FluidAction.EXECUTE);
            h.assertTrue(!vent.quiet(level, now), "Water that runs over at another rate shows");
        });
        // The vent pours once a second. What clients are told must not stop in between, whenever they are told it.
        for (int tick = 100; tick < 145; tick++) {
            h.runAtTickTime(tick, () -> {
                var vent = (BathSpoutBlockEntity) h.getBlockEntity(ventPos);
                var tag = vent.getUpdateTag(level.registryAccess());
                h.assertTrue(tag.getInt("spill_rate") > 0 && tag.getLong("spill_until") >= level.getGameTime() + BathSpoutBlockEntity.QUIET,
                    "It runs over between two pours as well");
            });
        }
        // Once told of the steady rate again, there is nothing more to tell for a while.
        h.runAtTickTime(150, () -> ((BathSpoutBlockEntity) h.getBlockEntity(ventPos)).sync());
        for (int tick = 151; tick < 190; tick++) {
            h.runAtTickTime(tick, () -> h.assertTrue(((BathSpoutBlockEntity) h.getBlockEntity(ventPos)).quiet(level, level.getGameTime()), "Quiet between pours"));
        }
        h.runAtTickTime(192, h::succeed);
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
