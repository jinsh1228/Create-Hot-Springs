package net.createhotsprings.river;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiFunction;
import java.util.stream.Stream;

import net.createhotsprings.bath.BathHygiene;
import net.createhotsprings.config.HSConfig;
import net.createhotsprings.spring.SpringArchetype;
import net.createhotsprings.spring.SpringData;
import net.createhotsprings.spring.SpringGenerator;
import net.createhotsprings.spring.SpringRegion;
import net.createhotsprings.spring.SpringSource;
import net.createhotsprings.registry.HSFluids;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.spring.WaterTemperature;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * Hot ground under rivers and lakes (川湯) and in sea caves (海食洞): patches of a river bed and its banks, or of the floor of a cave the sea
 * stands in, where hot water rises if the gravel is dug away. Like the chunk springs, everything about a patch follows from the world seed;
 * nothing is saved, and no chunk is loaded to work it out. The patches are a layer of their own and leave every chunk's spring as it was.
 */
public final class RiverSprings {
    /** The world is divided into cells this many chunks across, each with at most one patch, which lies wholly inside its cell. */
    public static final int CELL_CHUNKS = 8;
    private static final int CELL = CELL_CHUNKS * 16;
    public static final int MIN_RADIUS = 10;
    public static final int MAX_RADIUS = 20;
    /** Places in a cell tried for a river or lake. */
    private static final int TRIES = 16;
    /** Water no deeper than this at the middle of a patch, so that it can be dammed by hand. */
    private static final int MAX_WATER_DEPTH = 5;
    /** Share of the columns with rising water where it has broken through the river bed by itself. */
    public static final double OPEN_SHARE = 0.15;
    private static final long CELL_SALT = 0x4B41_5741_5955L;
    private static final long CAVE_SALT = 0x4B41_4953_484FL;

    public static final double DEFAULT_CHANCE = 0.35;
    public static final double DEFAULT_MIN_CELSIUS = 45;
    public static final double DEFAULT_MAX_CELSIUS = 90;

    /** How often and how hot, as the server settings give it. */
    public record Settings(double chance, double minCelsius, double maxCelsius) {
        public static final Settings DEFAULT = new Settings(DEFAULT_CHANCE, DEFAULT_MIN_CELSIUS, DEFAULT_MAX_CELSIUS);
    }

    /**
     * One patch of hot ground: where it is, how far it reaches and the spring that feeds all of it.
     *
     * @param caveSea the height of the sea that stands in the cave it lies in, or {@link #UNDER_THE_SKY}
     */
    public record Field(int x, int z, int radius, long salt, SpringData spring, int caveSea) {
        public static final int UNDER_THE_SKY = Integer.MIN_VALUE;

        public Field(int x, int z, int radius, long salt, SpringData spring) {
            this(x, z, radius, salt, spring, UNDER_THE_SKY);
        }

        /** Whether it lies in a sea cave, below the land that the height maps know. */
        public boolean cave() {
            return caveSea != UNDER_THE_SKY;
        }

        /** From 1 at the middle of the hottest spots to 0 outside. Hot and cool spots alternate every few blocks. */
        public double heat(int atX, int atZ) {
            double distance = Math.hypot(atX - x, atZ - z) / radius;
            if (distance >= 1) {
                return 0;
            }
            return (1 - distance * distance) * (0.25 + 0.75 * spots(atX / 4.0, atZ / 4.0));
        }

        /** Whether hot water rises where the ground of this column is dug away. */
        public boolean seeps(int atX, int atZ) {
            return unit(hash(salt ^ 0x5EE9L, atX, atZ)) < 1.15 * heat(atX, atZ);
        }

        /** Whether it has already broken through the river bed there without anyone digging. */
        public boolean open(int atX, int atZ) {
            return seeps(atX, atZ) && unit(hash(salt ^ 0x09E4L, atX, atZ)) < OPEN_SHARE;
        }

        /** Whether the ground is bare gravel, in bars and patches over the hotter spots with ragged edges. */
        public boolean bare(int atX, int atZ) {
            return heat(atX, atZ) + 0.12 * unit(hash(salt ^ 0x6A7EL, atX, atZ)) > 0.4;
        }

        /** Smooth noise from 0 to 1. */
        private double spots(double u, double v) {
            int left = Mth.floor(u);
            int top = Mth.floor(v);
            double fu = Mth.smoothstep(u - left);
            double fv = Mth.smoothstep(v - top);
            return Mth.lerp2(fu, fv, corner(left, top), corner(left + 1, top), corner(left, top + 1), corner(left + 1, top + 1));
        }

        private double corner(int u, int v) {
            return unit(hash(salt, u, v));
        }
    }

    private record Key(int x, int z, Settings settings) { }

    private static final Map<ServerLevel, Map<Key, Optional<Field>>> CACHE = new WeakHashMap<>();
    private static final Map<ServerLevel, Map<Key, Optional<Field>>> CAVES = new WeakHashMap<>();
    /** Patches put in by tests, scenes and documentation shots, whose flat worlds have no rivers. */
    private static final Map<ServerLevel, List<Field>> PLACED = new WeakHashMap<>();

    private RiverSprings() { }

    /** The patch of hot ground a column lies in. */
    public static Optional<Field> at(ServerLevel level, BlockPos pos) {
        return at(level, pos.getX(), pos.getZ());
    }

    public static Optional<Field> at(ServerLevel level, int x, int z) {
        for (var placed : placed(level)) {
            if (placed.heat(x, z) > 0) {
                return Optional.of(placed);
            }
        }
        int cellX = Math.floorDiv(x, CELL);
        int cellZ = Math.floorDiv(z, CELL);
        return cell(level, cellX, cellZ).filter(field -> field.heat(x, z) > 0)
            .or(() -> cave(level, cellX, cellZ).filter(field -> field.heat(x, z) > 0));
    }

    /** The patch with its middle nearest to a column, among this cell and those around it. */
    public static Optional<Field> nearest(ServerLevel level, int x, int z) {
        Field best = null;
        double nearest = Double.MAX_VALUE;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (var found : cells(level, Math.floorDiv(x, CELL) + dx, Math.floorDiv(z, CELL) + dz)) {
                    double distance = Math.hypot(found.x() - x, found.z() - z);
                    if (distance < nearest) {
                        nearest = distance;
                        best = found;
                    }
                }
            }
        }
        for (var placed : placed(level)) {
            double distance = Math.hypot(placed.x() - x, placed.z() - z);
            if (distance < nearest) {
                nearest = distance;
                best = placed;
            }
        }
        return Optional.ofNullable(best);
    }

    /** The patches of a chunk's cell, which are the only ones that can reach the chunk. */
    public static List<Field> covering(ServerLevel level, ChunkPos chunk) {
        return cells(level, Math.floorDiv(chunk.x, CELL_CHUNKS), Math.floorDiv(chunk.z, CELL_CHUNKS));
    }

    private static List<Field> cells(ServerLevel level, int cellX, int cellZ) {
        return Stream.concat(cell(level, cellX, cellZ).stream(), cave(level, cellX, cellZ).stream()).toList();
    }

    /** The patch by a river or a lake in a cell. */
    public static Optional<Field> cell(ServerLevel level, int cellX, int cellZ) {
        return kept(CACHE, level, new Key(cellX, cellZ, HSConfig.riverSettings()), RiverSprings::survey);
    }

    /** The patch in a sea cave in a cell. It never meets the one by a river. */
    public static Optional<Field> cave(ServerLevel level, int cellX, int cellZ) {
        return kept(CAVES, level, new Key(cellX, cellZ, HSConfig.seaCaveSettings()), RiverSprings::surveyCave);
    }

    private static Optional<Field> kept(Map<ServerLevel, Map<Key, Optional<Field>>> cache, ServerLevel level, Key wanted,
        BiFunction<ServerLevel, Key, Optional<Field>> survey) {
        if (!level.dimension().equals(Level.OVERWORLD)) {
            return Optional.empty();
        }
        Map<Key, Optional<Field>> fields;
        synchronized (cache) {
            fields = cache.computeIfAbsent(level, ignored -> new ConcurrentHashMap<>());
        }
        if (fields.size() >= 1024) {
            fields.clear();
        }
        return fields.computeIfAbsent(wanted, key -> survey.apply(level, key));
    }

    private static List<Field> placed(ServerLevel level) {
        synchronized (PLACED) {
            return PLACED.getOrDefault(level, List.of());
        }
    }

    /** Adds a patch by hand until the server stops. */
    public static void place(ServerLevel level, Field field) {
        synchronized (PLACED) {
            PLACED.computeIfAbsent(level, ignored -> new CopyOnWriteArrayList<>()).add(field);
        }
    }

    public static void remove(ServerLevel level, Field field) {
        synchronized (PLACED) {
            if (PLACED.containsKey(level)) {
                PLACED.get(level).remove(field);
            }
        }
    }

    private static double geothermal(long seed, Key cell) {
        return SpringGenerator.geothermal(seed, new ChunkPos(cell.x() * CELL_CHUNKS + CELL_CHUNKS / 2, cell.z() * CELL_CHUNKS + CELL_CHUNKS / 2));
    }

    private static Optional<Field> survey(ServerLevel level, Key cell) {
        var settings = cell.settings();
        long seed = level.getSeed();
        var random = new XoroshiroRandomSource(hash(seed ^ CELL_SALT, cell.x(), cell.z()));
        double geothermal = geothermal(seed, cell);
        if (random.nextDouble() >= settings.chance() * SpringGenerator.geothermalFactor(geothermal)) {
            return Optional.empty();
        }
        for (int attempt = 0; attempt < TRIES; attempt++) {
            int x = cell.x() * CELL + MAX_RADIUS + random.nextInt(CELL - 2 * MAX_RADIUS);
            int z = cell.z() * CELL + MAX_RADIUS + random.nextInt(CELL - 2 * MAX_RADIUS);
            if (!inlandWater(level, x, z)) {
                continue;
            }
            int radius = MIN_RADIUS + random.nextInt(MAX_RADIUS - MIN_RADIUS + 1);
            return Optional.of(new Field(x, z, radius, random.nextLong(),
                spring(new ChunkPos(x >> 4, z >> 4), banks(level, x, z), geothermal, settings, random)));
        }
        return Optional.empty();
    }

    private static Optional<Field> surveyCave(ServerLevel level, Key cell) {
        var settings = cell.settings();
        long seed = level.getSeed();
        var random = new XoroshiroRandomSource(hash(seed ^ CAVE_SALT, cell.x(), cell.z()));
        double geothermal = geothermal(seed, cell);
        if (random.nextDouble() >= settings.chance() * SpringGenerator.geothermalFactor(geothermal)) {
            return Optional.empty();
        }
        var site = SeaCaves.find(level, cell.x() * CELL + MAX_RADIUS, cell.z() * CELL + MAX_RADIUS, CELL - 2 * MAX_RADIUS, MAX_WATER_DEPTH);
        if (site.isEmpty()) {
            return Optional.empty();
        }
        int x = site.get().x();
        int z = site.get().z();
        int radius = MIN_RADIUS + random.nextInt(MAX_RADIUS - MIN_RADIUS + 1);
        if (cell(level, cell.x(), cell.z()).filter(river -> Math.hypot(river.x() - x, river.z() - z) < river.radius() + radius).isPresent()) {
            return Optional.empty();
        }
        return Optional.of(new Field(x, z, radius, random.nextLong(),
            spring(new ChunkPos(x >> 4, z >> 4), site.get().region(), geothermal, settings, random),
            level.getChunkSource().getGenerator().getSeaLevel()));
    }

    /** What rises through the hot gravel at {@code pos}. */
    public static SpringData spring(ServerLevel level, BlockPos pos) {
        return at(level, pos).map(Field::spring).orElseGet(() -> stray(level, pos));
    }

    public static FluidStack springWater(SpringData spring, int amount) {
        var fluid = spring.ph() < SpringSource.ACIDIC_PH ? HSFluids.ACIDIC_HOT_SPRING_WATER : HSFluids.HOT_SPRING_WATER;
        var stack = new FluidStack(fluid.source().get(), amount);
        stack.set(HSComponents.SPRING.get(), spring);
        return WaterTemperature.with(stack, spring.sourceKelvin());
    }

    /** The spring of a hot gravel block that stands outside every patch, as one placed in creative mode does. */
    private static SpringData stray(ServerLevel level, BlockPos pos) {
        var chunk = new ChunkPos(pos);
        return spring(chunk, SpringRegion.LOWLAND, 0.5, Settings.DEFAULT, new XoroshiroRandomSource(hash(level.getSeed() ^ CELL_SALT, chunk.x, chunk.z)));
    }

    /** The minerals follow the land around the river; the temperature follows the geothermal strength, as for the springs under chunks. */
    private static SpringData spring(ChunkPos chunk, SpringRegion banks, double geothermal, Settings settings, XoroshiroRandomSource random) {
        double celsius = Mth.lerp(Math.pow(random.nextDouble(), Math.pow(2, 1 - 2 * geothermal)), settings.minCelsius(), settings.maxCelsius());
        var archetype = SpringArchetype.SIMPLE;
        int total = banks.weights().values().stream().mapToInt(Integer::intValue).sum();
        int pick = random.nextInt(Math.max(1, total));
        for (var candidate : SpringArchetype.values()) {
            int weight = banks.weights().getOrDefault(candidate, 0);
            if (pick < weight) {
                archetype = candidate;
                break;
            }
            pick -= weight;
        }
        var composition = archetype.compose(random);
        return new SpringData(Level.OVERWORLD, chunk.x, chunk.z, (float) (celsius + 273.15), (float) composition.ph(), composition.constituents());
    }

    /** A river, or a lake or marsh inland, shallow enough to work in. Only noise is sampled, so no chunk is loaded or generated. */
    private static boolean inlandWater(ServerLevel level, int x, int z) {
        var source = level.getChunkSource();
        var generator = source.getGenerator();
        int sea = generator.getSeaLevel();
        var biome = biome(level, x, sea, z);
        if (biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_BEACH) || SpringRegion.of(biome).surfaceWaterSprings()) {
            return false;
        }
        int bed = generator.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, source.randomState());
        return bed < sea && sea - bed <= MAX_WATER_DEPTH;
    }

    /** The first land with springs of its own that is met going outward from the water. */
    private static SpringRegion banks(ServerLevel level, int x, int z) {
        int sea = level.getChunkSource().getGenerator().getSeaLevel();
        for (int distance = 16; distance <= 64; distance += 16) {
            for (int side = 0; side < 8; side++) {
                double angle = side * Math.PI / 4;
                var region = SpringRegion.of(biome(level, x + (int) Math.round(distance * Math.cos(angle)), sea,
                    z + (int) Math.round(distance * Math.sin(angle))));
                if (region != SpringRegion.NONE) {
                    return region;
                }
            }
        }
        return SpringRegion.LOWLAND;
    }

    private static Holder<Biome> biome(ServerLevel level, int x, int y, int z) {
        return level.getUncachedNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(y), QuartPos.fromBlock(z));
    }

    /** River water follows the climate, but neither freezes nor gets as warm as the air: 14 °C in the plains, 2 °C in the snow. */
    public static double riverKelvin(Level level, BlockPos pos) {
        return riverKelvin(level.getBiome(pos).value());
    }

    static double riverKelvin(Biome biome) {
        double air = BathHygiene.ambientKelvin(biome.getBaseTemperature()) - 273.15;
        return 273.15 + Math.clamp(5 + 0.6 * air, 2, 25);
    }

    public static FluidStack riverWater(Level level, BlockPos pos, int amount) {
        return WaterTemperature.with(new FluidStack(Fluids.WATER, amount), riverKelvin(level, pos));
    }

    private static long hash(long seed, int x, int z) {
        long value = seed + 0x9E3779B97F4A7C15L * x + 0xC2B2AE3D27D4EB4FL * z;
        value = (value ^ (value >>> 30)) * 0xBF58476D1CE4E5B9L;
        value = (value ^ (value >>> 27)) * 0x94D049BB133111EBL;
        return value ^ (value >>> 31);
    }

    private static double unit(long hash) {
        return (hash >>> 11) * 0x1.0p-53;
    }
}
