package net.createhotsprings.gametest;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.EnumMap;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.function.IntBinaryOperator;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathHygiene;
import net.createhotsprings.bath.BathShape;
import net.createhotsprings.bath.BathWater;
import net.createhotsprings.bath.CloudyMineral;
import net.createhotsprings.bath.MineralMix;
import net.createhotsprings.block.YunohanaBlock;
import net.createhotsprings.block.YunohanaClusterBlock;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.spring.SpringRegion;
import net.createhotsprings.worldgen.AlpinePool;
import net.createhotsprings.worldgen.PlannedBasins;
import net.createhotsprings.worldgen.SideVents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.ChunkPos;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.bath.SmallVentBlock;
import net.createhotsprings.bath.BathSpoutBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.server.level.TicketType;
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
            "Exactly one vent feeds it");
        var mouths = AlpinePool.mouths(site);
        h.assertTrue(mouths.size() >= 3 && first.values().stream().filter(state -> state.is(HSBlocks.SMALL_SPRING_VENT.get())).count() == mouths.size(),
            "The spring comes up in several more places: " + mouths);
        h.assertTrue(mouths.stream().map(mouth -> new ChunkPos(mouth.pos())).distinct().count() > 1, "In more than one chunk: " + mouths);
        h.assertTrue(mouths.stream().anyMatch(mouth -> mouth.facing() == Direction.UP) && mouths.stream().anyMatch(mouth -> mouth.facing() != Direction.UP),
            "On the bed and in the shore: " + mouths);
        for (var mouth : mouths) {
            h.assertTrue(first.get(mouth.pos()).getValue(SmallVentBlock.FACING) == mouth.facing(), "The vent opens into the water: " + mouth);
            h.assertTrue(mouth.pos().distSqr(site.vent()) >= SideVents.APART * SideVents.APART && mouths.stream().allMatch(other -> other == mouth
                || other.pos().distSqr(mouth.pos()) >= SideVents.APART * SideVents.APART), "The vents lie apart: " + mouth);
        }
        for (int y = site.vent().getY() - 1; y > -60; y--) {
            // Beside the basin itself the shaft is lined with mineral deposits rather than water; below that it is continuous.
            var written = first.get(site.vent().atY(y));
            h.assertTrue(written.is(HSBlocks.SPRING_COLUMN.get()) || y > site.vent().getY() - 12 && (written.is(Blocks.CALCITE) || written.is(Blocks.TUFF)),
                "Continuous alpine shaft at " + y);
        }
        h.assertTrue(!first.containsKey(site.vent().atY(-60)), "Bedrock stays intact");
        var shape = BathShape.find(terrain(null, first), site.vent(), Direction.EAST);
        h.assertTrue(shape.whole() && shape.depth() >= 6 && shape.depth() <= 8, "The entire connected basin has a continuous sealed floor and rim");
        h.assertTrue(java.util.Set.copyOf(shape.mouths()).equals(mouths.stream().map(SideVents.Mouth::pos).collect(java.util.stream.Collectors.toSet())),
            "The bath knows every vent of the lake: " + shape.mouths());
        h.assertTrue(shape.columns().size() >= 2500 && shape.bounds().getXsize() >= 65 && shape.bounds().getZsize() >= 55,
            "A broad alpine pool across many chunks");
        h.assertTrue(shape.columns().stream().map(ChunkPos::new).distinct().count() > 12, "Water spans more than twelve chunks");
        h.assertTrue(shape.contains(site.centre().getX(), site.centre().getZ()), "Bathers can stand at the centre");
        var plan = PlannedBasins.lake(site);
        var planned = new HashMap<BlockPos, Integer>();
        for (int i = 0; i < plan.depths().length; i++) {
            planned.put(plan.columns().get(i), plan.depths()[i]);
        }
        h.assertTrue(planned.size() == shape.columns().size() && shape.columns().stream().allMatch(column -> planned.getOrDefault(column, 0) == shape.depthAt(column)),
            "The plan by which an older lake is mended is the lake that was dug: " + planned.size() + " of " + shape.columns().size());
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

    /** Yunohana lies round a lake by its water, off the rim that holds it, in the same places whichever chunk comes first. */
    @GameTest(template = "empty")
    public static void aLakeIsRingedByTheYunohanaOfItsWater(GameTestHelper h) {
        var site = new AlpinePool.Site(new BlockPos(-121, 145, -107), 36, 31, 1.2, SpringRegion.PEAKS);
        var mix = new MineralMix(new EnumMap<>(Map.of(CloudyMineral.IRON, 2.0, CloudyMineral.SILICA, 1.0)));
        var chunks = new ArrayList<ChunkPos>();
        var centre = new ChunkPos(site.centre());
        for (int x = centre.x - 4; x <= centre.x + 4; x++) {
            for (int z = centre.z - 4; z <= centre.z + 4; z++) {
                if (site.intersects(new ChunkPos(x, z))) {
                    chunks.add(new ChunkPos(x, z));
                }
            }
        }
        Map<BlockPos, BlockState> first = new HashMap<>();
        Map<BlockPos, BlockState> second = new HashMap<>();
        for (var lake : List.of(first, second)) {
            for (var chunk : chunks) {
                AlpinePool.placeChunk(terrain(chunk, lake), chunk, site);
            }
        }
        int placed = 0;
        for (var chunk : chunks) {
            placed += AlpinePool.deposits(surface(chunk, first), chunk, site, mix);
        }
        Collections.reverse(chunks);
        for (var chunk : chunks) {
            AlpinePool.deposits(surface(chunk, second), chunk, site, mix);
        }
        h.assertTrue(first.equals(second), "The order of the chunks does not matter");
        int iron = 0;
        int silica = 0;
        int clusters = 0;
        for (var entry : first.entrySet()) {
            var pos = entry.getKey();
            if (entry.getValue().getBlock() instanceof YunohanaBlock crust) {
                h.assertTrue(site.distance(pos.getX(), pos.getZ()) > 0, "None in the water: " + pos);
                iron += crust.mineral() == CloudyMineral.IRON ? 1 : 0;
                silica += crust.mineral() == CloudyMineral.SILICA ? 1 : 0;
            } else if (entry.getValue().getBlock() instanceof YunohanaClusterBlock) {
                clusters++;
                h.assertTrue(first.get(pos.below()).getBlock() instanceof YunohanaBlock, "A cluster stands on its crust: " + pos);
            }
        }
        h.assertTrue(iron + silica == placed && placed > 60 && iron > silica && silica > 0 && clusters > placed / 3,
            "Both kinds lie there by their shares: " + iron + " " + silica + " " + clusters);
        h.assertTrue(BathShape.find(terrain(null, first), site.vent(), Direction.EAST).whole(), "and the lake still holds its water");
        h.succeed();
    }

    /** Where the view reaches farther than the simulation, a pool nobody has come near still shows its water. */
    @GameTest(template = "empty", batch = "far_vent", timeoutTicks = 200)
    public static void aPoolFillsWhereNothingTicks(GameTestHelper h) {
        var level = h.getLevel();
        var middle = new ChunkPos(new ChunkPos(h.absolutePos(BlockPos.ZERO)).x + 40, 40);
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                var chunk = new ChunkPos(middle.x + x, middle.z + z);
                // A ticket of this reach holds the whole chunk, but lets nothing in it tick.
                level.getChunkSource().addRegionTicket(TicketType.FORCED, chunk, 0, chunk);
                level.getChunk(chunk.x, chunk.z);
            }
        }
        var corner = new BlockPos(middle.getMinBlockX() + 4, 120, middle.getMinBlockZ() + 4);
        for (var pos : BlockPos.betweenClosed(corner.offset(0, -1, 0), corner.offset(4, 0, 4))) {
            boolean inside = pos.getY() == corner.getY() && Math.abs(pos.getX() - corner.getX() - 2) < 2 && Math.abs(pos.getZ() - corner.getZ() - 2) < 2;
            level.setBlock(pos, (inside ? Blocks.AIR : Blocks.CALCITE).defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        var vent = corner.offset(0, 0, 2);
        level.setBlock(vent, HSBlocks.SPRING_VENT.get().defaultBlockState().setValue(BathSpoutBlock.FACING, Direction.EAST), Block.UPDATE_CLIENTS);
        h.runAfterDelay(120, () -> {
            h.assertTrue(!level.shouldTickBlocksAt(vent), "Nothing ticks there");
            var pool = (BathSpoutBlockEntity) level.getBlockEntity(vent);
            h.assertTrue(pool.shape().whole() && pool.shape().columns().size() == 9, "The pool is found");
            h.assertTrue(pool.water().amount() == pool.capacity(), "The pool is full");
            for (int x = -1; x <= 1; x++) {
                for (int z = -1; z <= 1; z++) {
                    var chunk = new ChunkPos(middle.x + x, middle.z + z);
                    level.getChunkSource().removeRegionTicket(TicketType.FORCED, chunk, 0, chunk);
                }
            }
            h.succeed();
        });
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

    static int top(int x, int z) {
        return 145 + Math.floorDiv(x + 120, 8) - Math.floorDiv(z + 107, 12);
    }

    /** Rejects cross-chunk access during construction; a null chunk allows a final read-only survey of all completed chunks. */
    private static LevelAccessor terrain(ChunkPos chunk, Map<BlockPos, BlockState> writes) {
        return terrain(chunk, writes, AlpinePoolGameTests::top);
    }

    /** The same with its heights taken from what has been written. */
    private static LevelAccessor surface(ChunkPos chunk, Map<BlockPos, BlockState> writes) {
        var level = terrain(chunk, writes);
        return (LevelAccessor) Proxy.newProxyInstance(LevelAccessor.class.getClassLoader(), new Class<?>[] {LevelAccessor.class}, (proxy, method, args) -> {
            if (!method.getName().equals("getHeight")) {
                return method.invoke(level, args);
            }
            var pos = new BlockPos.MutableBlockPos((int) args[1], 200, (int) args[2]);
            while (level.getBlockState(pos).isAir()) {
                pos.move(Direction.DOWN);
            }
            return pos.getY() + 1;
        });
    }

    /** The same on ground of any shape. */
    static LevelAccessor terrain(ChunkPos chunk, Map<BlockPos, BlockState> writes, IntBinaryOperator ground) {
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
                        return ground.applyAsInt(x, z) + 1;
                    }
                    case "getBlockEntity":
                        return null;
                    case "getBlockState": {
                        var pos = (BlockPos) args[0];
                        requireChunk(chunk, pos);
                        var block = pos.getY() <= -60 ? Blocks.BEDROCK : pos.getY() <= ground.applyAsInt(pos.getX(), pos.getZ()) ? Blocks.STONE : Blocks.AIR;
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
