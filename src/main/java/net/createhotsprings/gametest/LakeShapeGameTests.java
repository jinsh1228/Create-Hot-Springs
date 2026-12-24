package net.createhotsprings.gametest;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntBinaryOperator;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathShape;
import net.createhotsprings.bath.BathSpoutBlock;
import net.createhotsprings.config.HSConfig;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.river.HotRiverPlan;
import net.createhotsprings.river.ValleyWaters;
import net.createhotsprings.spring.SpringGenerator;
import net.createhotsprings.spring.SpringRegion;
import net.createhotsprings.worldgen.AlpinePool;
import net.createhotsprings.worldgen.LakeBasin;
import net.createhotsprings.worldgen.LakeOutline;
import net.createhotsprings.worldgen.PlannedBasins;
import net.createhotsprings.worldgen.ValleyLakes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The shapes of the hot lakes, and the lakes between mountains and in hell valleys in the noise of a real Overworld. */
@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LakeShapeGameTests {
    private static final int GRID = AlpinePool.GRID_CHUNKS * 16;

    /** Digs a lake chunk by chunk, there and back, and finds the bath its vent feeds. */
    private static BathShape dig(GameTestHelper h, AlpinePool.Site site, IntBinaryOperator ground) {
        var known = new HashMap<Long, Integer>();
        IntBinaryOperator top = (x, z) -> known.computeIfAbsent(ChunkPos.asLong(x, z), key -> ground.applyAsInt(x, z));
        var chunks = new ArrayList<ChunkPos>();
        var centre = new ChunkPos(site.centre());
        ChunkPos.rangeClosed(centre, 8).filter(site::intersects).forEach(chunks::add);
        Map<BlockPos, BlockState> first = new HashMap<>();
        for (var chunk : chunks) {
            AlpinePool.placeChunk(AlpinePoolGameTests.terrain(chunk, first, top), chunk, site);
        }
        Collections.reverse(chunks);
        Map<BlockPos, BlockState> second = new HashMap<>();
        for (var chunk : chunks) {
            AlpinePool.placeChunk(AlpinePoolGameTests.terrain(chunk, second, top), chunk, site);
        }
        h.assertTrue(first.equals(second), "Every chunk builds the same lake regardless of the order: " + site);
        var vents = first.entrySet().stream().filter(entry -> entry.getValue().is(HSBlocks.SPRING_VENT.get())).toList();
        h.assertTrue(vents.size() == 1 && vents.getFirst().getKey().equals(site.vent())
            && vents.getFirst().getValue().getValue(BathSpoutBlock.FACING) == Direction.EAST, "One vent, on the western shore: " + site);
        var shape = BathShape.find(AlpinePoolGameTests.terrain(null, first, top), site.vent(), Direction.EAST);
        h.assertTrue(shape.whole(), "The bed and the rim hold the water (" + shape.problem() + "): " + site);
        h.assertTrue(shape.mouths().size() == AlpinePool.mouths(site).size() && shape.mouths().size() >= 2, "Several more vents: " + shape.mouths() + ", " + site);
        var plan = PlannedBasins.lake(site);
        h.assertTrue(plan.columns().size() == shape.columns().size(), "The plan is the lake that was dug: " + plan.columns().size() + " of "
            + shape.columns().size() + ", " + site);
        for (var column : shape.columns()) {
            h.assertTrue(shape.depthAt(column) == site.depth(column.getX(), column.getZ()), "The bed lies as planned at " + column + ": " + site);
        }
        return shape;
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void lakesOfEveryShapeAreOneBath(GameTestHelper h) {
        var oval = new AlpinePool.Site(new BlockPos(-104, 145, -101), 36, 31, 1.2, SpringRegion.PEAKS);
        for (var form : LakeOutline.Form.values()) {
            for (int i = 0; i < 3; i++) {
                int salt = i;
                var shore = form.draw(oval.vent(), 34 - i, 28, RandomSource.create(77 + i));
                h.assertTrue(shore.equals(form.draw(oval.vent(), 34 - i, 28, RandomSource.create(77 + salt))), "The same seed draws the same shore");
                h.assertTrue(shore.maxX() - shore.minX() < AlpinePool.MAX_WIDTH && shore.maxZ() - shore.minZ() < AlpinePool.MAX_WIDTH, "A bath can be so wide");
                var site = oval.shaped(shore);
                h.assertTrue(site.vent().equals(oval.vent()) && site.water(site.centre().getX(), site.centre().getZ()),
                    "The spring stays where it was, and the middle lies in the water: " + form);
                var shape = dig(h, site, AlpinePoolGameTests::top);
                h.assertTrue(shape.columns().size() >= 1000 && shape.depth() >= 4 && shape.depth() <= AlpinePool.MAX_DEPTH,
                    form + " makes a lake: " + shape.columns().size() + " columns, " + shape.depth() + " deep");
                boolean island = false;
                for (int x = shore.minX(); x <= shore.maxX() && !island; x++) {
                    for (int z = shore.minZ(); z <= shore.maxZ() && !island; z++) {
                        island = shore.island(x, z) > 0;
                    }
                }
                h.assertTrue(form != LakeOutline.Form.ISLANDS || island, "An island stands in the lake");
            }
        }
        h.succeed();
    }

    /** Five valleys between mountains hold a lake that follows their ground, inside the cell it was looked for in. */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void lakesFillTheValleysBetweenMountains(GameTestHelper h) {
        var world = new HellValleyGameTests.World(h);
        for (int[] cell : new int[][] { { -5, 0 }, { -4, -1 }, { -4, 4 }, { 15, 7 }, { 16, 6 } }) {
            int minX = cell[0] * GRID;
            int minZ = cell[1] * GRID;
            var lake = ValleyLakes.find(HellValleyGameTests.SEED, world.valleys, () -> world.terrain, world.sea, minX, minZ, GRID);
            h.assertTrue(lake.isPresent(), "A lake lies in the valley of cell " + cell[0] + ", " + cell[1]);
            h.assertTrue(lake.equals(ValleyLakes.find(HellValleyGameTests.SEED, world.valleys, () -> world.terrain, world.sea, minX, minZ, GRID)),
                "Always the same one");
            var basin = lake.get();
            h.assertTrue(LakeBasin.inside(basin.outline(), minX, minZ, GRID, AlpinePool.APRON + 1), "It keeps to its cell: " + basin);
            int level = basin.centre().getY();
            int sides = 0;
            for (int turn = 0; turn < 8; turn++) {
                int highest = level;
                for (int far = 32; far <= 240; far += 16) {
                    highest = Math.max(highest, world.terrain.applyAsInt(basin.centre().getX() + (int) (far * Math.cos(turn * Math.PI / 4)),
                        basin.centre().getZ() + (int) (far * Math.sin(turn * Math.PI / 4))));
                }
                sides += highest >= level + 16 ? 1 : 0;
            }
            h.assertTrue(sides >= 4, "Mountains rise around it on " + sides + " of 8 sides: " + basin);
            var site = new AlpinePool.Site(basin.centre(), basin.vent(), basin.outline(), SpringRegion.FOOTHILLS, AlpinePool.Kind.VALLEY);
            var shape = dig(h, site, world.terrain);
            h.assertTrue(shape.columns().size() >= 700, "A lake rather than a pond: " + shape.columns().size());
            double celsius = SpringGenerator.lakeSource(HellValleyGameTests.SEED, Level.OVERWORLD, new ChunkPos(site.vent()), site.region(), HSConfig.settings())
                .data().sourceKelvin() - 273.15;
            h.assertTrue(celsius >= 43.9 && celsius <= 100, "Its water is hot: " + celsius);
        }
        h.succeed();
    }

    /** The rivers that fall into a hell valley run on into the lake on its floor. */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void someHellValleysHoldALakeThatRiversRunInto(GameTestHelper h) {
        var world = new HellValleyGameTests.World(h);
        int entering = 0;
        for (var at : List.of(new BlockPos(279, 0, -144), new BlockPos(-1152, 0, 3935))) {
            var middle = world.valleys.middle(at.getX(), at.getZ()).orElseThrow();
            var known = new HashMap<Long, Integer>();
            IntBinaryOperator terrain = (x, z) -> known.computeIfAbsent(ChunkPos.asLong(x, z), key -> world.carved(x, z));
            var lakes = ValleyWaters.waters(HellValleyGameTests.SEED, middle, world.sea, terrain, world);
            h.assertTrue(lakes.equals(ValleyWaters.waters(HellValleyGameTests.SEED, middle, world.sea, terrain, world)), "Always the same ones");
            var floor = lakes.stream().filter(lake -> lake.kind() == AlpinePool.Kind.HELL).toList();
            var high = lakes.stream().filter(lake -> lake.kind() == AlpinePool.Kind.ABOVE_HELL).toList();
            h.assertTrue(floor.size() == 1 && !high.isEmpty(), "A lake on the floor and at least one above: " + lakes);
            // The shore of every lake above may differ, but its spring is the one it always had.
            var before = ValleyWaters.lakes(HellValleyGameTests.SEED, middle, world.sea, terrain, world);
            h.assertTrue(high.stream().map(AlpinePool.Site::vent).toList().equals(before.stream().map(AlpinePool.Site::vent).toList()),
                "The springs above the valley stay where they were");
            var lake = floor.getFirst();
            for (int x = lake.outline().minX(); x <= lake.outline().maxX(); x += 2) {
                for (int z = lake.outline().minZ(); z <= lake.outline().maxZ(); z += 2) {
                    h.assertTrue(!lake.water(x, z) || world.depth(x, z) > 8, "The lake lies well inside the valley");
                }
            }
            dig(h, lake, world::height);
            var plan = HotRiverPlan.survey(HellValleyGameTests.SEED, middle.getX() - ValleyWaters.HALF, middle.getZ() - ValleyWaters.HALF, ValleyWaters.SIZE,
                terrain, world.sea, (x, z) -> 283.15, lakes, high.stream().map(above -> ValleyWaters.head(HellValleyGameTests.SEED, above)).toList(),
                world::closed, world::floor);
            h.assertTrue(plan.rivers().size() == high.size(), "A river still leaves every lake above");
            for (var river : plan.rivers()) {
                h.assertTrue(river.highestFall() >= 4, "It falls into the valley");
                var end = river.course().getLast();
                if (lake.distance(end.getX(), end.getZ()) < 4) {
                    entering++;
                    h.assertTrue(end.getY() == lake.centre().getY(), "It meets the lake at its level: " + end + ", " + lake);
                }
                for (var pos : river.course()) {
                    h.assertTrue(lake.vent().distManhattan(pos.atY(lake.vent().getY())) > 6, "It leaves the vent alone");
                }
            }
        }
        h.assertTrue(entering > 0, "A river runs into a lake of a hell valley");
        h.succeed();
    }
}
