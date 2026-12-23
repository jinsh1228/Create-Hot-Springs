package net.createhotsprings.gametest;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.IntBinaryOperator;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.river.HotRiverPlan;
import net.createhotsprings.river.TerrainSampler;
import net.createhotsprings.river.ValleyWaters;
import net.createhotsprings.worldgen.HellValley;
import net.createhotsprings.worldgen.HellValleyBiomes;
import net.createhotsprings.worldgen.MountainValleys;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Where hell valleys lie, how their squares fit together and the lakes above them, in the noise of a real Overworld. */
@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public final class HellValleyGameTests {
    static final long SEED = 12345L;

    /** The noise terrain of an Overworld and its valleys, without a level. */
    static final class World implements HellValley.Source, ValleyWaters.Ground {
        final int sea;
        final MountainValleys valleys;
        final IntBinaryOperator terrain;
        private final Map<Long, short[]> heights = new HashMap<>();
        private final Map<Long, Optional<HellValley>> tiles = new HashMap<>();

        World(GameTestHelper h) {
            var registries = h.getLevel().registryAccess();
            var settings = registries.registryOrThrow(Registries.NOISE_SETTINGS).getHolderOrThrow(NoiseGeneratorSettings.OVERWORLD).value();
            var state = RandomState.create(settings, registries.lookupOrThrow(Registries.NOISE), SEED);
            sea = settings.seaLevel();
            valleys = new MountainValleys(state.sampler().depth(), HellValleyBiomes.LOWEST);
            terrain = TerrainSampler.of(settings, state, LevelHeightAccessor.create(-64, 384)).orElseThrow();
        }

        @Override
        public boolean[] valley(int tileX, int tileZ) {
            boolean[] inside = new boolean[HellValley.POINTS * HellValley.POINTS];
            for (int at = 0; at < inside.length; at++) {
                inside[at] = valleys.contains(tileX * HellValley.TILE + at % HellValley.POINTS * HellValley.STEP,
                    tileZ * HellValley.TILE + at / HellValley.POINTS * HellValley.STEP);
            }
            return inside;
        }

        @Override
        public short[] heights(int tileX, int tileZ) {
            return heights.computeIfAbsent(ChunkPos.asLong(tileX, tileZ), key -> {
                short[] values = new short[HellValley.POINTS * HellValley.POINTS];
                for (int at = 0; at < values.length; at++) {
                    values[at] = (short) terrain.applyAsInt(tileX * HellValley.TILE + at % HellValley.POINTS * HellValley.STEP,
                        tileZ * HellValley.TILE + at / HellValley.POINTS * HellValley.STEP);
                }
                return values;
            });
        }

        Optional<HellValley> plan(int tileX, int tileZ) {
            return tiles.computeIfAbsent(ChunkPos.asLong(tileX, tileZ), key -> HellValley.of(SEED, tileX, tileZ, sea, this));
        }

        Optional<HellValley> at(int x, int z) {
            return plan(Math.floorDiv(x, HellValley.TILE), Math.floorDiv(z, HellValley.TILE));
        }

        @Override
        public double depth(int x, int z) {
            return at(x, z).map(valley -> valley.depthInside(x, z)).orElse(0.0);
        }

        @Override
        public double shore(int x, int z) {
            return at(x, z).map(valley -> valley.nearPond(x, z)).orElse(Double.POSITIVE_INFINITY);
        }

        @Override
        public int height(int x, int z) {
            int height = terrain.applyAsInt(x, z);
            return at(x, z).map(valley -> valley.floor(x, z, height)).orElse(height);
        }

        int carved(int x, int z) {
            int height = terrain.applyAsInt(x, z);
            return at(x, z).map(valley -> valley.height(x, z, height)).orElse(height);
        }

        BlockPos first() {
            return valleys.middle(-1792, -4032).orElseThrow();
        }
    }

    @GameTest(template = "empty")
    public static void hellValleysLieBetweenMountainsAndNeverSideBySide(GameTestHelper h) {
        var world = new World(h);
        var middles = new HashSet<BlockPos>();
        for (int x = -6144; x < 6144; x += MountainValleys.APART) {
            for (int z = -6144; z < 6144; z += MountainValleys.APART) {
                world.valleys.middle(x, z).ifPresent(middles::add);
            }
        }
        h.assertTrue(middles.size() >= 4 && middles.size() <= 40, "Valleys are a find, but there are some: " + middles.size());
        for (var middle : middles) {
            h.assertTrue(world.valleys.contains(middle.getX(), middle.getZ()), "The middle of a valley is part of it");
            for (var other : middles) {
                h.assertTrue(middle.equals(other) || middle.distSqr(other) >= (double) MountainValleys.APART * MountainValleys.APART,
                    "Two valleys are far apart: " + middle + " and " + other);
            }
            int floor = world.terrain.applyAsInt(middle.getX(), middle.getZ());
            int sides = 0;
            for (int turn = 0; turn < 8; turn++) {
                int highest = floor;
                for (int far = 32; far <= 320; far += 16) {
                    highest = Math.max(highest, world.terrain.applyAsInt(middle.getX() + (int) (far * Math.cos(turn * Math.PI / 4)),
                        middle.getZ() + (int) (far * Math.sin(turn * Math.PI / 4))));
                }
                sides += highest >= floor + 20 ? 1 : 0;
            }
            h.assertTrue(sides >= 5, "Mountains must rise around " + middle + " on " + sides + " of 8 sides");
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void theSquaresOfAHellValleyFitTogether(GameTestHelper h) {
        var world = new World(h);
        var again = new World(h);
        var middle = world.first();
        int tileX = Math.floorDiv(middle.getX(), HellValley.TILE);
        int tileZ = Math.floorDiv(middle.getZ(), HellValley.TILE);
        var west = world.plan(tileX - 1, tileZ).orElseThrow();
        var east = world.plan(tileX, tileZ).orElseThrow();
        int border = tileX * HellValley.TILE;
        for (int z = tileZ * HellValley.TILE; z < (tileZ + 1) * HellValley.TILE; z++) {
            BathGameTests.near(h, west.depthInside(border, z), east.depthInside(border, z), 1e-4, "Both squares see the same edge");
            for (int x = border - 2; x <= border + 2; x++) {
                h.assertTrue(Objects.equals(west.column(x, z, 100), east.column(x, z, 100)), "Both squares plan the same column at " + x + ", " + z);
                h.assertTrue(Objects.equals(again.at(x, z).orElseThrow().column(x, z, 100), world.at(x, z).orElseThrow().column(x, z, 100)),
                    "The same seed gives the same valley");
            }
        }
        var ponds = new HashSet<HellValley.Pond>();
        int geysers = 0;
        int fumaroles = 0;
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                var tile = world.plan(tileX + dx, tileZ + dz);
                if (tile.isEmpty()) {
                    continue;
                }
                ponds.addAll(tile.get().ponds());
                for (var mouth : tile.get().mouths()) {
                    if (Math.floorDiv(mouth.x(), HellValley.TILE) == tileX + dx && Math.floorDiv(mouth.z(), HellValley.TILE) == tileZ + dz) {
                        geysers += mouth.geyser() ? 1 : 0;
                        fumaroles += mouth.geyser() ? 0 : 1;
                    }
                }
            }
        }
        h.assertTrue(ponds.size() >= 12 && geysers >= 12 && fumaroles >= 60, "A large valley holds many openings: " + ponds.size() + " ponds, " + geysers
            + " geysers, " + fumaroles + " fumaroles");
        for (var pond : ponds) {
            h.assertTrue(!pond.water(pond.vent().getX(), pond.vent().getZ()) && pond.water(pond.vent().getX(), pond.vent().getZ() + 1),
                "The vent stands in the rim and faces the water: " + pond);
            for (var other : ponds) {
                h.assertTrue(pond.equals(other) || other.shore(pond.vent().getX(), pond.vent().getZ()) > 1.5, "Ponds keep apart: " + pond + ", " + other);
            }
        }
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void aLakeAboveTheEdgeFallsIntoEveryHellValley(GameTestHelper h) {
        var world = new World(h);
        var middle = world.first();
        var known = new HashMap<Long, Integer>();
        IntBinaryOperator terrain = (x, z) -> known.computeIfAbsent(ChunkPos.asLong(x, z), key -> world.carved(x, z));
        var lakes = ValleyWaters.lakes(SEED, middle, world.sea, terrain, world);
        h.assertTrue(!lakes.isEmpty(), "Every valley has a lake above it");
        h.assertTrue(lakes.equals(ValleyWaters.lakes(SEED, middle, world.sea, terrain, world)), "Always the same ones");
        var plan = HotRiverPlan.survey(SEED, middle.getX() - ValleyWaters.HALF, middle.getZ() - ValleyWaters.HALF, ValleyWaters.SIZE, terrain, world.sea,
            (x, z) -> 283.15, lakes, lakes.stream().map(lake -> ValleyWaters.head(SEED, lake)).toList(), world::closed,
            world::floor);
        h.assertTrue(plan.rivers().size() == lakes.size(), "A river leaves every lake");
        for (var river : plan.rivers()) {
            var lake = river.head().centre();
            var over = river.course().stream().filter(pos -> world.depth(pos.getX(), pos.getZ()) > 0).findFirst();
            h.assertTrue(over.isPresent(), "It reaches the valley");
            for (var pos : river.course()) {
                h.assertTrue(world.shore(pos.getX(), pos.getZ()) > 3, "It leaves the ponds alone at " + pos);
            }
            int edge = terrain.applyAsInt(over.get().getX(), over.get().getZ());
            h.assertTrue(lake.getY() >= edge + 5, "The lake at " + lake + " lies higher than the edge at " + edge);
            h.assertTrue(river.highestFall() >= 4 && river.course().getLast().getY() < edge, "It falls to the floor: " + river.highestFall());
        }
        for (var lake : lakes) {
            var shore = lake.outline();
            for (int x = shore.minX(); x <= shore.maxX(); x += 4) {
                for (int z = shore.minZ(); z <= shore.maxZ(); z += 4) {
                    h.assertTrue(!lake.water(x, z) || world.depth(x, z) <= 0, "The lake lies outside the valley");
                }
            }
        }
        h.succeed();
    }
}
