package net.createhotsprings.gametest;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathHygiene;
import net.createhotsprings.bath.BathShape;
import net.createhotsprings.bath.BathWater;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.spring.SpringRegion;
import net.createhotsprings.worldgen.AlpinePool;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class AlpinePoolGameTests {
    @GameTest(template = "empty")
    public static void alpineBasinIsOneBathRegardlessOfChunkOrder(GameTestHelper h) {
        var site = new AlpinePool.Site(new BlockPos(-121, 145, -107), 36, 31, 1.2, SpringRegion.PEAKS);
        var chunks = new ArrayList<ChunkPos>();
        var centre = new ChunkPos(site.centre());
        for (int x = centre.x - 4; x <= centre.x + 4; x++) {
            for (int z = centre.z - 4; z <= centre.z + 4; z++) {
                var chunk = new ChunkPos(x, z);
                if (site.intersects(chunk)) {
                    chunks.add(chunk);
                }
            }
        }
        Map<BlockPos, BlockState> first = new HashMap<>();
        for (var chunk : chunks) {
            AlpinePool.placeChunk(terrain(chunk, first), chunk, site);
        }
        Collections.reverse(chunks);
        Map<BlockPos, BlockState> second = new HashMap<>();
        for (var chunk : chunks) {
            AlpinePool.placeChunk(terrain(chunk, second), chunk, site);
        }
        h.assertTrue(first.equals(second), "Every chunk builds the same shore regardless of generation order");
        h.assertTrue(first.get(site.vent()).is(HSBlocks.SPRING_VENT.get()), "The source vent is at the west shore");
        h.assertTrue(first.values().stream().filter(state -> state.is(HSBlocks.SPRING_VENT.get())).count() == 1,
            "Exactly one vent");
        for (int y = site.vent().getY() - 1; y > -60; y--) {
            // Beside the basin itself the shaft is lined with mineral deposits rather than water; below that it is continuous.
            var written = first.get(site.vent().atY(y));
            h.assertTrue(written.is(HSBlocks.SPRING_COLUMN.get()) || y > site.vent().getY() - 12 && (written.is(Blocks.CALCITE) || written.is(Blocks.TUFF)),
                "Continuous alpine shaft at " + y);
        }
        h.assertTrue(!first.containsKey(site.vent().atY(-60)), "Bedrock stays intact");
        var shape = BathShape.find(terrain(null, first), site.vent(), Direction.EAST);
        h.assertTrue(shape.whole() && shape.depth() >= 6 && shape.depth() <= 8, "The entire connected basin has a continuous sealed floor and rim");
        h.assertTrue(shape.columns().size() >= 2500 && shape.bounds().getXsize() >= 65 && shape.bounds().getZsize() >= 55,
            "A broad alpine pool across many chunks");
        h.assertTrue(shape.columns().stream().map(ChunkPos::new).distinct().count() > 12, "Water spans more than twelve chunks");
        h.assertTrue(shape.contains(site.centre().getX(), site.centre().getZ()), "Bathers can stand at the centre");
        var planted = new java.util.HashMap<>(first);
        planted.put(site.centre(), Blocks.SHORT_GRASS.defaultBlockState());
        planted.put(site.centre().below(), Blocks.VINE.defaultBlockState());
        planted.put(site.centre().below(2), Blocks.GLOW_LICHEN.defaultBlockState());
        var garden = BathShape.find(terrain(null, planted), site.vent(), Direction.EAST);
        h.assertTrue(garden.whole() && garden.capacity() == shape.capacity(), "Submerged plants preserve lake volume");
        for (int i = 1; i <= AlpinePool.MAX_DEPTH; i++) {
            planted.put(site.centre().below(i), Blocks.AIR.defaultBlockState());
        }
        h.assertTrue(!BathShape.find(terrain(null, planted), site.vent(), Direction.EAST).whole(), "A real hole drains the lake");
        var shore = site.vent().east();
        h.assertTrue(shape.depthAt(shore) == 1 && shape.depthAt(site.centre()) >= 6, "The bed descends from the shore to the centre");
        int cells = shape.columns().stream().mapToInt(column -> site.depth(column.getX(), column.getZ())).sum();
        h.assertTrue(shape.capacity() == cells * BathShape.MILLIBUCKETS_PER_CELL, "Capacity sums all terraces");
        h.assertTrue(shape.columns().stream().allMatch(column -> shape.depthAt(column) == site.depth(column.getX(), column.getZ())),
            "Surveyed depth agrees with the generated bed");
        double full = site.centre().getY() + 1;
        h.assertTrue(shape.surface(shape.capacity()) == full, "Full lake retains its original water height");
        int belowShore = shape.amountAtSurface(full - 1);
        h.assertTrue(belowShore == shape.capacity() - shape.columns().size() * BathShape.MILLIBUCKETS_PER_CELL,
            "The top layer covers the original footprint");
        h.assertTrue(Math.abs(shape.surface(belowShore) - (full - 1)) < 0.00001,
            "Water height and volume agree at terrace boundaries");
        int half = shape.capacity() / 2;
        double surface = shape.surface(half);
        h.assertTrue(Math.abs(shape.amountAtSurface(surface) - half) <= 1, "Partial water volume is conserved");
        h.assertTrue(!shape.containsWater(shore.getX(), full - 1, shore.getZ(), full - 1),
            "An exposed shore is dry");
        h.assertTrue(shape.containsWater(site.centre().getX(), shape.bottomY(site.centre()), site.centre().getZ(), surface),
            "The deep centre is wet even when the shore is dry");
        var roundTrip = BathShape.load(shape.save());
        h.assertTrue(roundTrip.equals(shape), "The large bath shape survives serialization");
        var legacy = shape.save();
        legacy.remove("column_depths");
        legacy.putInt("depth", 1);
        h.assertTrue(BathShape.load(legacy).capacity() == shape.columns().size() * BathShape.MILLIBUCKETS_PER_CELL,
            "Legacy uniform-depth bath data remains readable");
        first.put(site.vent(), HSBlocks.BATH_SPOUT.get().defaultBlockState());
        h.assertTrue(BathShape.find(terrain(null, first), site.vent(), Direction.EAST).problem() == BathShape.Problem.TOO_LARGE,
            "Constructed baths retain their original size limit");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void alpineLakeStaysAtItsSourceTemperature(GameTestHelper h) {
        var air = new BathHygiene.Surroundings(273.15, 1, false, 3500, 0);
        int volume = 10000000;
        var incoming = BathWater.Incoming.of(BathGameTests.water(volume, 310.15)).orElseThrow();
        var lake = new BathWater();
        var ordinary = new BathWater();
        lake.add(incoming, volume, volume);
        ordinary.add(incoming, volume, volume);
        double source = 333.15;
        BathHygiene.step(lake, air, 24000, source);
        BathHygiene.step(ordinary, air, 24000);
        BathGameTests.near(h, lake.kelvin(), source, 0, "Even the large lake remains at the source temperature");
        h.assertTrue(ordinary.kelvin() < 310.15, "An ordinary bath still cools toward the air");
        h.assertTrue(lake.amount() == volume && ordinary.amount() == volume, "Temperatures do not change water volume");
        h.succeed();
    }

    private static int top(int x, int z) {
        return 145 + Math.floorDiv(x + 120, 8) - Math.floorDiv(z + 107, 12);
    }

    /** Rejects cross-chunk access during construction; a null chunk allows a final read-only survey of all completed chunks. */
    private static LevelAccessor terrain(ChunkPos chunk, Map<BlockPos, BlockState> writes) {
        return (LevelAccessor) Proxy.newProxyInstance(LevelAccessor.class.getClassLoader(), new Class<?>[] {LevelAccessor.class},
            (proxy, method, args) -> {
                switch (method.getName()) {
                    case "getMinBuildHeight":
                        return -64;
                    case "getMaxBuildHeight":
                        return 320;
                    case "getHeight": {
                        int x = (int) args[1];
                        int z = (int) args[2];
                        requireChunk(chunk, new BlockPos(x, 0, z));
                        return top(x, z) + 1;
                    }
                    case "getBlockState": {
                        var pos = (BlockPos) args[0];
                        requireChunk(chunk, pos);
                        var block = pos.getY() <= -60 ? Blocks.BEDROCK : pos.getY() <= top(pos.getX(), pos.getZ()) ? Blocks.STONE : Blocks.AIR;
                        return writes.getOrDefault(pos, block.defaultBlockState());
                    }
                    case "setBlock": {
                        var pos = (BlockPos) args[0];
                        requireChunk(chunk, pos);
                        writes.put(pos.immutable(), (BlockState) args[1]);
                        return true;
                    }
                    default:
                        throw new UnsupportedOperationException(method.getName());
                }
            });
    }

    @GameTest(template = "empty", batch = "spring_drag")
    public static void resistanceStopsAtWaterline(GameTestHelper h) {
        var p = new BlockPos(3, 2, 2);
        var at = h.absolutePos(p);
        var shape = new BathShape(BathShape.Problem.WHOLE, at.west(), java.util.List.of(at), 1, java.util.List.of());
        var cow = h.spawn(net.minecraft.world.entity.EntityType.COW, p);
        cow.setPos(at.getX() + .5, at.getY(), at.getZ() + .5);
        cow.setDeltaMovement(1, 0, 0);
        net.createhotsprings.bath.SpringDrag.apply(h.getLevel(), shape, 1000);
        h.assertTrue(cow.getDeltaMovement().x < .7, "Resistance inside the lake");
        cow.setPos(at.getX() + .5, at.getY() + 1, at.getZ() + .5);
        cow.setDeltaMovement(1, 0, 0);
        net.createhotsprings.bath.SpringDrag.apply(h.getLevel(), shape, 1000);
        h.assertTrue(cow.getDeltaMovement().x == 1, "No drag above the water");
        h.succeed();
    }

    private static void requireChunk(ChunkPos chunk, BlockPos pos) {
        if (chunk != null && !new ChunkPos(pos).equals(chunk)) {
            throw new AssertionError("Access outside construction chunk: " + pos);
        }
    }
}
