package net.createhotsprings.river;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.IntBinaryOperator;

import net.createhotsprings.spring.SpringGenerator;
import net.createhotsprings.spring.SpringRegion;
import net.createhotsprings.worldgen.AlpinePool;
import net.createhotsprings.worldgen.LakeBasin;
import net.createhotsprings.worldgen.LakeOutline;
import net.createhotsprings.worldgen.MountainValleys;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;

/**
 * The hot lakes above a hell valley. Every valley gets at least one: it lies on the mountains around, higher than the edge of the valley,
 * and its water comes over the edge in falls and runs on along the floor. A place is only taken once a river from it has been seen to do so.
 */
public final class ValleyWaters {
    /** Blocks from the middle of a valley to the side of the square its waters are planned in. No ordinary river or lake enters it. */
    public static final int HALF = 352;
    public static final int SIZE = 2 * HALF;
    /** What is asked of a lake in turn, until one is found: its least height over the edge of the valley, and how far it may be built up. */
    private static final int[][] WISHES = { { 16, 0 }, { 10, 0 }, { 5, 0 }, { 8, 8 }, { 5, 16 } };
    private static final int MOST_LAKES = 2;
    /** Least distance between two lakes above the same valley. */
    private static final int APART = 110;
    /** Room for the largest lake and its shore. */
    private static final int ROOM = 44;
    private static final int TRIES = 24;
    /** The share of the valleys that are searched for a lake on their floor, and the places tried in one. */
    private static final double FLOOR_SHARE = .45;
    private static final int FLOOR_TRIES = 8;
    private static final int[] TURNS = { -2, -1, 0, 1, 2 };

    /** The ground of a valley as its rivers need it. */
    public interface Ground {
        /** Blocks from the edge of the valley to a place inside it, 0 outside. */
        double depth(int x, int z);

        /** Blocks from the nearest pond of the valley. */
        double shore(int x, int z);

        /** The ground of a place once the valley is carved, with its ponds as they are. */
        int height(int x, int z);

        /** Rivers leave the ponds alone. */
        default boolean closed(int x, int z) {
            return shore(x, z) < 8;
        }

        /** Whether a place is far enough inside the valley for a river to end there. */
        default boolean floor(int x, int z) {
            return depth(x, z) > 22;
        }
    }

    private record Place(AlpinePool.Site site, double score) { }

    private final long seed;
    private final int minX;
    private final int minZ;
    private final int sea;
    private final IntBinaryOperator terrain;
    private final Ground inside;

    private ValleyWaters(long seed, BlockPos middle, int sea, IntBinaryOperator terrain, Ground inside) {
        this.seed = seed;
        minX = middle.getX() - HALF;
        minZ = middle.getZ() - HALF;
        this.sea = sea;
        this.terrain = terrain;
        this.inside = inside;
    }

    /** The lakes above the valley about {@code middle}. {@code terrain} is the ground with the valley carved out of it. */
    public static List<AlpinePool.Site> lakes(long seed, BlockPos middle, int sea, IntBinaryOperator terrain, Ground inside) {
        return new ValleyWaters(seed, middle, sea, terrain, inside).choose();
    }

    /**
     * All the lakes of a valley: those above it, each with a shape of its own as long as its water still falls into the valley, and in some
     * valleys one on the floor, into which the rivers run.
     */
    public static List<AlpinePool.Site> waters(long seed, BlockPos middle, int sea, IntBinaryOperator terrain, Ground inside) {
        var plan = new ValleyWaters(seed, middle, sea, terrain, inside);
        var lakes = new ArrayList<>(plan.choose());
        for (int i = 0; i < lakes.size(); i++) {
            var oval = lakes.get(i);
            var shaped = new ArrayList<>(lakes);
            shaped.set(i, plan.shape(oval));
            if (plan.outside(shaped.get(i)) && plan.flows(shaped, 5)) {
                lakes = shaped;
            }
        }
        var high = List.copyOf(lakes);
        plan.floor(middle, high).ifPresent(lakes::add);
        return lakes;
    }

    /** The same lake with another shore. */
    private AlpinePool.Site shape(AlpinePool.Site site) {
        var oval = (LakeOutline.Oval) site.outline();
        var random = RandomSource.create(seed ^ site.vent().asLong() ^ 0x5BE0_CD19_137E_2179L);
        return site.shaped(LakeOutline.Form.any(random, oval.radiusX()).draw(site.vent(), oval.radiusX(), oval.radiusZ(), random));
    }

    /** Whether the whole of a lake above the valley, with its shore, keeps outside it and inside the square. */
    private boolean outside(AlpinePool.Site site) {
        var shore = site.outline();
        for (int x = shore.minX() - 4; x <= shore.maxX() + 4; x += 2) {
            for (int z = shore.minZ() - 4; z <= shore.maxZ() + 4; z += 2) {
                if (shore.distance(x, z) < 4 && inside.depth(x, z) > 0) {
                    return false;
                }
            }
        }
        return LakeBasin.inside(shore, minX, minZ, SIZE, AlpinePool.APRON + 2);
    }

    /** The lake on the floor of the valley, if it has one: where the floor lies lowest, as long as the falls from above still reach the valley. */
    private Optional<AlpinePool.Site> floor(BlockPos middle, List<AlpinePool.Site> high) {
        var random = RandomSource.create(seed ^ middle.asLong() ^ 0x1F83_D9AB_FB41_BD6BL);
        if (random.nextDouble() >= FLOOR_SHARE) {
            return Optional.empty();
        }
        var found = new ArrayList<BlockPos>();
        for (int x = middle.getX() - MountainValleys.REACHES; x <= middle.getX() + MountainValleys.REACHES; x += 16) {
            for (int z = middle.getZ() - MountainValleys.REACHES; z <= middle.getZ() + MountainValleys.REACHES; z += 16) {
                if (inside.depth(x, z) >= 34) {
                    found.add(new BlockPos(x, inside.height(x, z), z));
                }
            }
        }
        found.sort(Comparator.comparingInt((BlockPos place) -> place.getY()).thenComparingLong(place -> place.asLong()));
        var tried = new ArrayList<BlockPos>();
        for (var place : found) {
            if (tried.size() >= FLOOR_TRIES) {
                break;
            }
            if (tried.stream().anyMatch(other -> other.distManhattan(place.atY(other.getY())) < 48)) {
                continue;
            }
            tried.add(place);
            var lake = LakeBasin.find(inside::height, (x, z) -> inside.depth(x, z) - 14, LakeBasin.FLOOR, place.getX(), place.getZ(), random)
                .map(basin -> new AlpinePool.Site(basin.centre(), basin.vent(), basin.outline(), SpringRegion.HELL_VALLEY, AlpinePool.Kind.HELL));
            if (lake.isEmpty() || lake.get().centre().getY() < sea + 2 || high.stream().anyMatch(other -> near(other.outline(), lake.get().outline()))) {
                continue;
            }
            var all = new ArrayList<>(high);
            all.add(lake.get());
            var rivers = courses(all, high);
            if (rivers.size() == high.size() && rivers.stream().allMatch(river -> falls(river, 5))) {
                return lake;
            }
        }
        return Optional.empty();
    }

    /** Whether two lakes could touch the same chunk. */
    private static boolean near(LakeOutline a, LakeOutline b) {
        int apart = 2 * AlpinePool.APRON + 20;
        return a.minX() - apart < b.maxX() && b.minX() - apart < a.maxX() && a.minZ() - apart < b.maxZ() && b.minZ() - apart < a.maxZ();
    }

    /** The head of the river that leaves a lake above a valley. */
    public static HotRiverPlan.Head head(long seed, AlpinePool.Site lake) {
        var water = SpringGenerator.valleySource(seed, Level.OVERWORLD, new ChunkPos(lake.vent())).data();
        return new HotRiverPlan.Head(lake.centre(), Optional.of(lake), water, water.sourceKelvin(), HotRiverPlan.LAKE_FLOW, lake.region(), true);
    }

    private List<AlpinePool.Site> choose() {
        var edge = edge();
        if (edge.isEmpty()) {
            return List.of();
        }
        var chosen = new ArrayList<AlpinePool.Site>();
        for (int[] wish : WISHES) {
            var places = places(edge, wish[0], wish[1]);
            int tries = 0;
            for (var place : places) {
                if (chosen.size() >= MOST_LAKES || tries >= TRIES) {
                    break;
                }
                var site = place.site();
                if (chosen.stream().anyMatch(other -> other.centre().distSqr(site.centre().atY(other.centre().getY())) < APART * APART)) {
                    continue;
                }
                tries++;
                var all = new ArrayList<>(chosen);
                all.add(site);
                if (flows(all, wish[0])) {
                    chosen.add(site);
                }
            }
            if (!chosen.isEmpty()) {
                break;
            }
        }
        return chosen;
    }

    /** Whether the river of every lake comes down over the edge and ends on the floor. */
    private boolean flows(List<AlpinePool.Site> lakes, int rise) {
        var courses = courses(lakes, lakes);
        return courses.size() == lakes.size() && courses.stream().allMatch(river -> falls(river, rise));
    }

    private List<HotRiverPlan.River> courses(List<AlpinePool.Site> lakes, List<AlpinePool.Site> high) {
        return HotRiverPlan.courses(seed, minX, minZ, SIZE, terrain, sea, lakes, high.stream().map(lake -> head(seed, lake)).toList(), inside::closed,
            inside::floor);
    }

    private boolean falls(HotRiverPlan.River river, int rise) {
        int lake = river.head().centre().getY();
        int highest = 0;
        boolean entered = false;
        for (int i = 1; i < river.course().size(); i++) {
            var point = river.course().get(i);
            if (!entered && inside.depth(point.getX(), point.getZ()) > 0) {
                entered = true;
                if (lake - terrain.applyAsInt(point.getX(), point.getZ()) < rise) {
                    return false;
                }
            }
            highest = Math.max(highest, river.course().get(i - 1).getY() - point.getY());
        }
        return entered && highest >= 4;
    }

    /** Points along the edge of the valley, at the height of the ground. */
    private List<BlockPos> edge() {
        var points = new ArrayList<BlockPos>();
        for (int x = minX + 8; x < minX + SIZE - 8; x += 8) {
            for (int z = minZ + 8; z < minZ + SIZE - 8; z += 8) {
                if (inside.depth(x, z) > 0 && (inside.depth(x + 8, z) <= 0 || inside.depth(x - 8, z) <= 0 || inside.depth(x, z + 8) <= 0
                    || inside.depth(x, z - 8) <= 0)) {
                    points.add(new BlockPos(x, terrain.applyAsInt(x, z), z));
                }
            }
        }
        return points;
    }

    /** Everywhere a lake could lie, the best first: high above the edge, near it, and on ground that is not too steep. */
    private List<Place> places(List<BlockPos> edge, int rise, int raised) {
        int[] heights = edge.stream().mapToInt(BlockPos::getY).sorted().toArray();
        int rim = heights[heights.length / 2];
        var found = new ArrayList<Place>();
        for (int x = minX + ROOM; x <= minX + SIZE - ROOM; x += 8) {
            for (int z = minZ + ROOM; z <= minZ + SIZE - ROOM; z += 8) {
                if (terrain.applyAsInt(x, z) + raised < rim + rise - 6 || inside.depth(x, z) > 0) {
                    continue;
                }
                var random = new XoroshiroRandomSource(seed ^ ChunkPos.asLong(x, z) ^ 0x71C6_A9D3_502BL);
                int radiusX = 16 + random.nextInt(6);
                int radiusZ = 14 + random.nextInt(5);
                int[] ground = new int[25];
                boolean clear = true;
                for (int i = 0; i < 25 && clear; i++) {
                    int dx = TURNS[i % 5];
                    int dz = TURNS[i / 5];
                    clear = inside.depth(x + dx * (radiusX + 12) / 2, z + dz * (radiusZ + 12) / 2) <= 0;
                    ground[i] = terrain.applyAsInt(x + dx * radiusX / 2, z + dz * radiusZ / 2);
                }
                if (!clear) {
                    continue;
                }
                Arrays.sort(ground);
                // Dug into the mountain rather than built up on it.
                int level = ground[4] + raised;
                int relief = ground[24] - ground[0];
                int built = level - ground[0];
                if (relief > 46 || built > 12 + raised || level < rim + rise - 6 || level < sea + 8) {
                    continue;
                }
                double away = Double.POSITIVE_INFINITY;
                for (var point : edge) {
                    away = Math.min(away, Math.hypot(point.getX() - x, point.getZ() - z));
                }
                var site = new AlpinePool.Site(new BlockPos(x, level, z), radiusX, radiusZ, random.nextDouble() * Math.PI, SpringRegion.HELL_VALLEY,
                    AlpinePool.Kind.ABOVE_HELL);
                found.add(new Place(site, Math.min(level - rim, 70) - .55 * relief - 1.5 * built - .14 * Math.max(0, away - 50)));
            }
        }
        found.sort(Comparator.comparingDouble((Place place) -> -place.score()).thenComparingLong(place -> place.site().centre().asLong()));
        // Neighbouring places differ little, so one of them stands for the others.
        var apart = new ArrayList<Place>();
        for (var place : found) {
            if (apart.stream().noneMatch(other -> other.site().centre().distManhattan(place.site().centre().atY(other.site().centre().getY())) < 24)) {
                apart.add(place);
            }
        }
        return apart;
    }

    static {
        if (MountainValleys.REACHES + 2 * ROOM > HALF) {
            throw new IllegalStateException("A valley leaves no room for its lakes");
        }
    }
}
