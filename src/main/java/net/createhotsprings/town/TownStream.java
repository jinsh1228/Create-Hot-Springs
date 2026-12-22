package net.createhotsprings.town;

import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import net.createhotsprings.river.HotRiverPlan;
import net.createhotsprings.river.HotRivers;
import net.createhotsprings.worldgen.AlpinePool;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

/**
 * The hot rivers and lakes on the ground of a town. They are planned before the town, from the seed alone, so the town goes round them: no house
 * stands on them, streets and troughs cross over the water, and the river later digs its bed between what was built.
 */
public final class TownStream {
    /** What the water needs of a column. */
    static final byte DRY = 0;
    /** The rim that holds the water. */
    static final byte LIP = 1;
    static final byte WATER = 2;
    /** A lake, or the pool a river rises in: nothing may stand on it or lead over it. */
    static final byte LAKE = 3;

    /** The deposits round a lake reach this far beyond its shore. */
    private static final int SHORE = 13;

    /** The pool a river rises in, with its rim. */
    private static final int HEAD = 6;

    static final TownStream NONE = new TownStream();

    /** Highest block of the water or its rim, with the use of the column in the lowest two bits. */
    private final Long2IntOpenHashMap beds = new Long2IntOpenHashMap();
    /** The middle line of every river, downstream, as far as it lies in the town. */
    private final List<List<BlockPos>> courses = new ArrayList<>();

    private TownStream() {
        beds.defaultReturnValue(Integer.MIN_VALUE);
    }

    /** Ground without any hot river. */
    public static TownTerrain.Rivers none() {
        return (minX, minZ, size) -> NONE;
    }

    /** The rivers and lakes of a level in a square of ground, worked out without loading a chunk. */
    public static TownStream of(ServerLevel level, int minX, int minZ, int size) {
        var plans = new ArrayList<HotRiverPlan>();
        var lakes = new ArrayList<AlpinePool.Site>();
        int region = HotRivers.REGION_CHUNKS * 16;
        for (int x = Math.floorDiv(minX, region); x <= Math.floorDiv(minX + size, region); x++) {
            for (int z = Math.floorDiv(minZ, region); z <= Math.floorDiv(minZ + size, region); z++) {
                plans.add(HotRivers.region(level, x, z));
            }
        }
        int grid = AlpinePool.GRID_CHUNKS * 16;
        for (int x = Math.floorDiv(minX, grid); x <= Math.floorDiv(minX + size, grid); x++) {
            for (int z = Math.floorDiv(minZ, grid); z <= Math.floorDiv(minZ + size, grid); z++) {
                AlpinePool.site(level, x, z).ifPresent(lakes::add);
            }
        }
        // The square of a hell valley has waters of its own, and is wider than a town.
        for (int x : new int[]{minX, minX + size}) {
            for (int z : new int[]{minZ, minZ + size}) {
                HotRivers.valley(level, new ChunkPos(x >> 4, z >> 4)).filter(valley -> !plans.contains(valley.plan())).ifPresent(valley -> {
                    plans.add(valley.plan());
                    lakes.addAll(valley.lakes());
                });
            }
        }
        return of(plans, lakes, minX, minZ, size);
    }

    public static TownStream of(List<HotRiverPlan> plans, List<AlpinePool.Site> lakes, int minX, int minZ, int size) {
        var stream = new TownStream();
        for (var plan : plans) {
            for (int x = minX >> 4; x <= minX + size >> 4; x++) {
                for (int z = minZ >> 4; z <= minZ + size >> 4; z++) {
                    for (var column : plan.columns(new ChunkPos(x, z))) {
                        boolean bank = column.kind() == HotRiverPlan.Kind.BANK;
                        if (!bank) {
                            stream.beds.put(ChunkPos.asLong(column.x(), column.z()), column.top() << 2 | WATER);
                        } else if (column.lip()) {
                            stream.beds.put(ChunkPos.asLong(column.x(), column.z()), column.floor() << 2 | LIP);
                        }
                    }
                }
            }
            for (var river : plan.rivers()) {
                if (river.head().lake().isEmpty()) {
                    stream.head(river.head().centre(), minX, minZ, size);
                }
                var part = new ArrayList<BlockPos>();
                for (var point : river.course()) {
                    if (point.getX() >= minX + 16 && point.getZ() >= minZ + 16 && point.getX() < minX + size - 16 && point.getZ() < minZ + size - 16) {
                        part.add(point);
                    } else if (part.size() >= 24) {
                        break;
                    } else {
                        part.clear();
                    }
                }
                if (part.size() >= 24) {
                    stream.courses.add(List.copyOf(part));
                }
            }
        }
        for (var lake : lakes) {
            var middle = lake.centre();
            int reach = AlpinePool.MAX_WIDTH / 2 + SHORE;
            for (int x = Math.max(minX, middle.getX() - reach); x <= Math.min(minX + size, middle.getX() + reach); x++) {
                for (int z = Math.max(minZ, middle.getZ() - reach); z <= Math.min(minZ + size, middle.getZ() + reach); z++) {
                    if (lake.distance(x, z) < SHORE) {
                        stream.beds.put(ChunkPos.asLong(x, z), middle.getY() << 2 | LAKE);
                    }
                }
            }
        }
        return stream;
    }

    /** The pool a river rises in, with its vent and room round them, over which nothing may lead. */
    private void head(BlockPos middle, int minX, int minZ, int size) {
        for (int dx = -HEAD; dx <= HEAD; dx++) {
            for (int dz = -HEAD; dz <= HEAD; dz++) {
                int x = middle.getX() + dx;
                int z = middle.getZ() + dz;
                if (dx * dx + dz * dz <= HEAD * HEAD && x >= minX && z >= minZ && x <= minX + size && z <= minZ + size) {
                    beds.put(ChunkPos.asLong(x, z), middle.getY() << 2 | LAKE);
                }
            }
        }
    }

    boolean isEmpty() {
        return beds.isEmpty();
    }

    /** The longest river first. */
    List<List<BlockPos>> courses() {
        return courses.stream().sorted((a, b) -> b.size() - a.size()).toList();
    }

    /** Writes the uses and the heights of the water into the plan of a town. */
    void mark(TownGrid grid) {
        for (var entry : (Iterable<Long2IntMap.Entry>) beds.long2IntEntrySet()::fastIterator) {
            int x = ChunkPos.getX(entry.getLongKey());
            int z = ChunkPos.getZ(entry.getLongKey());
            if (grid.inside(x, z, 0)) {
                int cell = grid.at(x, z);
                grid.stream[cell] = (byte) (entry.getIntValue() & 3);
                grid.water[cell] = (short) (entry.getIntValue() >> 2);
            }
        }
    }

    /** The least height of a street over the water: one block of air under the beams. */
    static int clearance(int water) {
        return water + 2;
    }
}
