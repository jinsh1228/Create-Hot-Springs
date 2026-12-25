package net.createhotsprings.worldgen;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import net.createhotsprings.bath.BasinPlan;
import net.createhotsprings.bath.BathShape;
import net.createhotsprings.bath.BathSpoutBlock;
import net.createhotsprings.bath.MineralMix;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.bath.SpringVentBlock;
import net.createhotsprings.config.HSConfig;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.spring.SpringGenerator;
import net.createhotsprings.spring.SpringRegion;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.neoforge.common.Tags;

/**
 * Hot springs in caves. The carved terrain of the 3 by 3 chunks a feature may touch is measured, and the best level floor becomes a basin: a
 * flood from one cell at one height, bounded by the cave's own walls and by a ragged outline, with low mineral dams (rimstone) where the floor
 * falls away. The basin is lined on every side, so it is a whole bath as {@link BathShape} finds one. Nothing here knows about any terrain mod:
 * a cave is whatever has a floor, room to stand and a roof. Flooded caves have none: basins dotted about in standing water would
 * look like anything but nature's work. Those that open onto the sea or a river may have the hot ground of
 * {@link net.createhotsprings.river.RiverSprings} instead.
 */
public final class CaveSpring {
    /** Blocks across the area read and written: the chunk and the chunks round it. */
    private static final int SPAN = 48;
    /** Cells at the edge of the area left alone, for the lining and the deposits. */
    private static final int MARGIN = 3;
    private static final int HIGHEST_ROOF = 48;
    /** Blocks of clear air wanted over every water cell. */
    private static final int CLEARANCE = 3;
    /** Blocks between the water and the vent of another basin at about the same height. */
    private static final int NEIGHBOUR = 26;
    /** The least water under a roof that makes a flooded cave, and how far over or under its surface a basin would stand in it. */
    private static final int FLOODED = 24;
    private static final int NEAR = 12;
    private static final int NONE = 0;
    private static final int YES = 1;
    private static final int NO = 2;

    /** What is looked for: how far a basin may reach, how big it must be, and how high the roof over its middle. */
    public enum Kind {
        /** A lake in a great cavern. */
        LAKE(3, 19, 110, 9, 5, 3),
        /** A wild pool in any cave. */
        POOL(2, 4, 7, 4, 2, 2);

        /** No two candidate chunks of a kind lie within this many chunks. */
        public final int spacing;
        final int radius;
        public final int minArea;
        final int headroom;
        final int maxDepth;
        /** How far below the water the floor may lie before the place counts as a drop. */
        final int drop;

        Kind(int spacing, int radius, int minArea, int headroom, int maxDepth, int drop) {
            this.spacing = spacing;
            this.radius = radius;
            this.minArea = minArea;
            this.headroom = headroom;
            this.maxDepth = maxDepth;
            this.drop = drop;
        }
    }

    /** What was made, for tests and logs. */
    public record Made(Kind kind, BlockPos vent, int columns) { }

    private final WorldGenLevel level;
    private final ChunkPos chunk;
    private final Kind kind;
    private final int seaLevel;
    private final RandomSource random;
    private final int minX;
    private final int minZ;
    private final double phase;
    private final int[] surface = new int[SPAN * SPAN];

    /** Chunks from the one being decorated within which structure starts may be read. */
    private static final int STARTS_REACH = 8;

    // The basin being weighed.
    private boolean[] water;
    private int waterline;
    private int area;
    private int radius;

    private CaveSpring(WorldGenLevel level, ChunkPos chunk, Kind kind, int seaLevel, RandomSource random) {
        this.seaLevel = seaLevel;
        this.level = level;
        this.chunk = chunk;
        this.kind = kind;
        this.random = random;
        minX = chunk.getMinBlockX() - 16;
        minZ = chunk.getMinBlockZ() - 16;
        phase = random.nextDouble() * Math.PI * 2;
        radius = kind.radius;
    }

    /** Looks for a cave of the kind over {@code chunk} and builds the spring in it. The candidate roll is the caller's. */
    public static Optional<Made> place(WorldGenLevel level, ChunkPos chunk, Kind kind, RandomSource random) {
        return place(level, chunk, kind, level.getLevel().getChunkSource().getGenerator().getSeaLevel(), random);
    }

    /** As above with the height of the sea given: its highest water lies one block below. */
    public static Optional<Made> place(WorldGenLevel level, ChunkPos chunk, Kind kind, int seaLevel, RandomSource random) {
        return new CaveSpring(level, chunk, kind, seaLevel, random).place();
    }

    private Optional<Made> place() {
        for (int i = 0; i < surface.length; i++) {
            surface[i] = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, minX + i % SPAN, minZ + i / SPAN);
        }
        if (!searchCave() || crowded() || structures() || flooded()) {
            return Optional.empty();
        }
        int[] shore = distanceFromShore();
        var vent = vent(shore);
        if (vent == null) {
            return Optional.empty();
        }
        build(shore);
        level.setBlock(vent.pos, HSBlocks.SPRING_VENT.get().defaultBlockState().setValue(BathSpoutBlock.FACING, vent.facing)
            .setValue(SpringVentBlock.ORIGIN, SpringVentBlock.Origin.CAVE), Block.UPDATE_CLIENTS);
        if (level.getBlockEntity(vent.pos) instanceof BathSpoutBlockEntity spout) {
            spout.plan(plan(shore));
        }
        SpringColumn.fill(level, vent.pos, vent.bottom);
        var source = SpringGenerator.caveSource(level.getLevel().getSeed(), level.getLevel().dimension(), new ChunkPos(vent.pos),
            SpringRegion.CAVE, HSConfig.settings());
        decorate(vent.pos, YunohanaDeposits.sulfurSpring(source.data()), MineralMix.of(source.data()));
        if (kind == Kind.LAKE) {
            mouths(shore, vent.pos).forEach(mouth -> SideVents.set(level, mouth));
        }
        return Optional.of(new Made(kind, vent.pos, area));
    }

    // ---- Reading the terrain ----

    private BlockPos at(int index, int y) {
        return new BlockPos(minX + index % SPAN, y, minZ + index / SPAN);
    }

    private BlockState state(int index, int y) {
        return level.getBlockState(at(index, y));
    }

    private static boolean inner(int x, int z, int margin) {
        return x >= margin && x < SPAN - margin && z >= margin && z < SPAN - margin;
    }

    /** Air and what hangs or grows in caves without filling a cell. */
    private static boolean clear(BlockState state) {
        return state.isAir() || state.getFluidState().isEmpty() && !state.hasBlockEntity()
            && (state.is(Blocks.POINTED_DRIPSTONE) || state.is(Blocks.GLOW_LICHEN) || state.is(Blocks.VINE) || state.is(BlockTags.CAVE_VINES)
            || state.is(Blocks.HANGING_ROOTS) || state.is(Blocks.SNOW) || state.is(Blocks.MOSS_CARPET) || state.is(BlockTags.FLOWERS)
            || state.is(Blocks.SHORT_GRASS) || state.is(Blocks.FERN) || state.is(Blocks.SPORE_BLOSSOM)
            || state.is(Blocks.BROWN_MUSHROOM) || state.is(Blocks.RED_MUSHROOM));
    }

    /** Rock and soil of the cave itself. Nothing built, nothing of another spring and nothing worth keeping. */
    private static boolean natural(BlockState state) {
        return SpringPool.ground(state) || state.is(Tags.Blocks.ORES) || state.is(Blocks.DRIPSTONE_BLOCK) || state.is(Blocks.MOSS_BLOCK)
            || state.is(Blocks.MAGMA_BLOCK) || state.is(Blocks.BLUE_ICE) || state.is(Blocks.SANDSTONE) || state.is(BlockTags.ICE);
    }

    /** Whether water could stand over this column at {@code y}. */
    private boolean eligible(int index, int y) {
        if (y + CLEARANCE + 1 >= surface[index]) {
            return false; // no roof
        }
        for (int up = 1; up <= CLEARANCE; up++) {
            if (!clear(state(index, y + up))) {
                return false;
            }
        }
        for (int down = 0; down <= kind.drop; down++) {
            var state = state(index, y - down);
            var fluid = state.getFluidState();
            if (fluid.is(FluidTags.WATER)) {
                return !state.hasBlockEntity();
            }
            if (!fluid.isEmpty()) {
                return false;
            }
            if (!clear(state)) {
                return natural(state);
            }
        }
        return false;
    }

    private int roof(int index, int y) {
        for (int up = 1; up <= HIGHEST_ROOF; up++) {
            if (!clear(state(index, y + up))) {
                return natural(state(index, y + up)) ? up - 1 : 0;
            }
        }
        return 0;
    }

    // ---- Choosing a basin ----

    private boolean searchCave() {
        int step = kind == Kind.LAKE ? 3 : 2;
        boolean[] best = null;
        int bestLine = 0;
        int bestArea = 0;
        // Water heights already flooded, with the cells they took: a start inside one would only find it again.
        var tried = new java.util.HashMap<Integer, boolean[]>();
        for (int x = 17; x < 32; x += step) {
            for (int z = 17; z < 32; z += step) {
                int index = z * SPAN + x;
                int top = Math.min(surface[index] - kind.headroom, level.getMaxBuildHeight() - HIGHEST_ROOF - 2);
                boolean open = false;
                for (int y = top; y > level.getMinBuildHeight() + 9; y--) {
                    var state = state(index, y);
                    boolean clear = clear(state);
                    boolean floor = open && !clear;
                    open = clear;
                    if (!floor || !natural(state) && !state.is(Blocks.WATER) || roof(index, y) < kind.headroom) {
                        continue;
                    }
                    // Dug into the floor, or standing over a hollow in it.
                    for (int rise = 0; rise < (kind == Kind.LAKE ? 3 : 2); rise++) {
                        var before = tried.get(y + rise);
                        if (before != null && before[index] || !flood(index, y + rise)) {
                            continue;
                        }
                        if (before == null) {
                            tried.put(y + rise, water.clone());
                        } else {
                            for (int i = 0; i < before.length; i++) {
                                before[i] |= water[i];
                            }
                        }
                        if (area > bestArea && dams() <= .4) {
                            best = water;
                            bestLine = waterline;
                            bestArea = area;
                        }
                    }
                }
            }
        }
        water = best;
        waterline = bestLine;
        area = bestArea;
        return best != null;
    }

    /** Whether water stands in the cave about as high as the basin would lie: that of the sea, or of a flooded cave at any depth. */
    private boolean flooded() {
        int top = waterline + NEAR;
        int bottom = waterline - NEAR;
        int seaTop = seaLevel - 1;
        int atSea = 0;
        int wet = 0;
        int dry = 0;
        for (int i = 0; i < surface.length; i++) {
            boolean clear = false;
            for (int y = Math.min(top, surface[i] - CLEARANCE - 2) + 1; y >= bottom; y--) {
                var state = state(i, y);
                if (clear && state.is(Blocks.WATER)) {
                    wet++;
                    if (y == seaTop && ++atSea >= FLOODED) {
                        return true;
                    }
                } else if (clear && !clear(state)) {
                    dry++;
                }
                clear = clear(state);
            }
        }
        // A pond in a dry cave does not make it a flooded one.
        return wet >= FLOODED && wet * 4 >= dry;
    }

    private static int beside(int index, Direction side) {
        int x = index % SPAN + side.getStepX();
        int z = index / SPAN + side.getStepZ();
        return inner(x, z, 0) ? z * SPAN + x : -1;
    }

    private boolean outline(int start, int index) {
        int dx = index % SPAN - start % SPAN;
        int dz = index / SPAN - start / SPAN;
        double angle = Math.atan2(dz, dx);
        double edge = 1 + .13 * Math.sin(3 * angle + phase) + .08 * Math.sin(5 * angle - 2 * phase) + .04 * Math.sin(9 * angle);
        return Math.hypot(dx, dz) <= radius * .87 * edge;
    }

    /** Spreads water at height {@code y} from {@code start}. False when it stays too small. */
    private boolean flood(int start, int y) {
        byte[] known = new byte[SPAN * SPAN];
        water = new boolean[SPAN * SPAN];
        waterline = y;
        if (!eligible(start, y)) {
            return false;
        }
        int[] queue = new int[SPAN * SPAN];
        int tail = 1;
        queue[0] = start;
        water[start] = true;
        for (int head = 0; head < tail; head++) {
            for (var side : Direction.Plane.HORIZONTAL) {
                int next = beside(queue[head], side);
                if (next < 0 || water[next] || known[next] == NO || !inner(next % SPAN, next / SPAN, MARGIN) || !outline(start, next)) {
                    continue;
                }
                if (known[next] == NONE) {
                    known[next] = (byte) (eligible(next, y) ? YES : NO);
                }
                if (known[next] == YES) {
                    water[next] = true;
                    queue[tail++] = next;
                }
            }
        }
        return keepConnected(start);
    }

    /** Drops one-cell inlets, then everything the start no longer reaches. False when too little is left. */
    private boolean keepConnected(int start) {
        for (int pass = 0; pass < 3; pass++) {
            var trimmed = water.clone();
            for (int i = 0; i < water.length; i++) {
                if (water[i] && (!wet(i, Direction.EAST) && !wet(i, Direction.WEST) || !wet(i, Direction.NORTH) && !wet(i, Direction.SOUTH))) {
                    trimmed[i] = false;
                }
            }
            water = trimmed;
        }
        area = 0;
        if (!water[start]) {
            return false;
        }
        var reached = new boolean[SPAN * SPAN];
        int[] queue = new int[SPAN * SPAN];
        int tail = 1;
        queue[0] = start;
        reached[start] = true;
        for (int head = 0; head < tail; head++) {
            for (var side : Direction.Plane.HORIZONTAL) {
                int next = beside(queue[head], side);
                if (next >= 0 && water[next] && !reached[next]) {
                    reached[next] = true;
                    queue[tail++] = next;
                }
            }
        }
        water = reached;
        area = tail;
        return area >= kind.minArea;
    }

    private boolean wet(int index, Direction side) {
        int next = beside(index, side);
        return next >= 0 && water[next];
    }

    private boolean shore(int index) {
        for (var side : Direction.Plane.HORIZONTAL) {
            if (wet(index, side)) {
                return !water[index];
            }
        }
        return false;
    }

    /** Share of the shore that would have to be built up out of the open cave. */
    private double dams() {
        int built = 0;
        int all = 0;
        for (int i = 0; i < water.length; i++) {
            if (shore(i)) {
                all++;
                built += clear(state(i, waterline)) || !state(i, waterline).getFluidState().isEmpty() ? 1 : 0;
            }
        }
        return all == 0 ? 1 : built / (double) all;
    }

    /** Whether another vent stands close enough for the basins to meet. */
    private boolean crowded() {
        for (int x = chunk.x - 4; x <= chunk.x + 4; x++) {
            for (int z = chunk.z - 4; z <= chunk.z + 4; z++) {
                if (!level.hasChunk(x, z)) {
                    continue;
                }
                var access = level.getChunk(x, z, ChunkStatus.EMPTY, false);
                if (access == null) {
                    continue;
                }
                for (var pos : access.getBlockEntitiesPos()) {
                    // A vent stands on the rim of its basin, so one farther off may still have its water next to this one.
                    if (Math.abs(pos.getY() - waterline) <= 16 && access.getBlockState(pos).is(HSBlocks.SPRING_VENT.get())
                        && (chunk.getChessboardDistance(new ChunkPos(pos)) <= 2 || reaches(pos))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private boolean reaches(BlockPos vent) {
        for (int i = 0; i < water.length; i++) {
            if (water[i] && Math.hypot(minX + i % SPAN - vent.getX(), minZ + i / SPAN - vent.getZ()) <= NEIGHBOUR) {
                return true;
            }
        }
        return false;
    }

    /** Whether a structure has a piece in the basin. Neighbouring chunks may not have built theirs yet. */
    private boolean structures() {
        if (!(level instanceof WorldGenRegion region)) {
            return false;
        }
        int x0 = SPAN;
        int z0 = SPAN;
        int x1 = 0;
        int z1 = 0;
        for (int i = 0; i < water.length; i++) {
            if (water[i]) {
                x0 = Math.min(x0, i % SPAN);
                x1 = Math.max(x1, i % SPAN);
                z0 = Math.min(z0, i / SPAN);
                z1 = Math.max(z1, i / SPAN);
            }
        }
        var box = new BoundingBox(minX + x0 - 2, waterline - 8, minZ + z0 - 2, minX + x1 + 2, waterline + 8, minZ + z1 + 2);
        for (int x = chunk.x - 1; x <= chunk.x + 1; x++) {
            for (int z = chunk.z - 1; z <= chunk.z + 1; z++) {
                if (built(region, x, z, box)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Whether a structure known to the chunk at {@code x}, {@code z}, which the region reaches, has a piece in the box. */
    public static boolean built(WorldGenRegion region, int x, int z, BoundingBox box) {
        for (var entry : region.getChunk(x, z, ChunkStatus.STRUCTURE_REFERENCES).getAllReferences().entrySet()) {
            for (long key : entry.getValue()) {
                var from = new ChunkPos(key);
                if (from.getChessboardDistance(region.getCenter()) > STARTS_REACH) {
                    return true; // a structure starting too far off to be read lies somewhere in this chunk
                }
                var start = region.getChunk(from.x, from.z, ChunkStatus.STRUCTURE_STARTS).getStartForStructure(entry.getKey());
                if (start != null && start.isValid() && start.getBoundingBox().intersects(box)
                    && start.getPieces().stream().anyMatch(piece -> piece.getBoundingBox().intersects(box))) {
                    return true;
                }
            }
        }
        return false;
    }

    // ---- Building ----

    /** Steps from each water cell to the shore, 1 beside it. */
    private int[] distanceFromShore() {
        int[] distance = new int[SPAN * SPAN];
        int[] queue = new int[SPAN * SPAN];
        int tail = 0;
        for (int i = 0; i < water.length; i++) {
            if (shore(i)) {
                queue[tail++] = i;
            }
        }
        for (int head = 0; head < tail; head++) {
            for (var side : Direction.Plane.HORIZONTAL) {
                int next = beside(queue[head], side);
                if (next >= 0 && water[next] && distance[next] == 0) {
                    distance[next] = distance[queue[head]] + 1;
                    queue[tail++] = next;
                }
            }
        }
        return distance;
    }

    private int depth(int shore) {
        return Math.min(kind.maxDepth, 1 + (shore - 1) / 2);
    }

    private BasinPlan plan(int[] shore) {
        var columns = new ArrayList<BlockPos>();
        for (int i = 0; i < water.length; i++) {
            if (water[i]) {
                columns.add(at(i, waterline));
            }
        }
        return new BasinPlan(columns, java.util.stream.IntStream.range(0, water.length).filter(i -> water[i]).map(i -> depth(shore[i])).toArray());
    }

    /** Where the spring of a lake comes up besides its vent. */
    private List<SideVents.Mouth> mouths(int[] distance, BlockPos vent) {
        var banks = new ArrayList<SideVents.Mouth>();
        var bed = new ArrayList<SideVents.Mouth>();
        for (int i = 0; i < water.length; i++) {
            if (water[i]) {
                int depth = depth(distance[i]);
                if (SideVents.bed(depth)) {
                    bed.add(new SideVents.Mouth(at(i, waterline - depth), Direction.UP));
                }
                continue;
            }
            if (!shore(i) || !lining(state(i, waterline)) && !natural(state(i, waterline))) {
                continue;
            }
            for (var side : Direction.Plane.HORIZONTAL) {
                if (wet(i, side)) {
                    banks.add(new SideVents.Mouth(at(i, waterline), side));
                    break;
                }
            }
        }
        return SideVents.spread(banks, bed, vent, SideVents.count(area), RandomSource.create(vent.asLong() ^ 0x51DE_7E47L));
    }

    private record Vent(BlockPos pos, Direction facing, int bottom) { }

    /** A cell of the shore for the vent, over ground that reaches bedrock. Cave wall is preferred to a dam. */
    private Vent vent(int[] distance) {
        var walls = new ArrayList<Vent>();
        var others = new ArrayList<Vent>();
        for (int i = 0; i < water.length; i++) {
            if (!shore(i)) {
                continue;
            }
            var state = state(i, waterline);
            if (state.hasBlockEntity() || state.is(Blocks.BEDROCK)) {
                return null;
            }
            var pos = at(i, waterline);
            var bottom = SpringColumn.bottom(level, pos);
            if (bottom.isEmpty()) {
                continue;
            }
            for (var side : Direction.Plane.HORIZONTAL) {
                if (wet(i, side)) {
                    (natural(state) && clear(level.getBlockState(pos.above())) ? walls : others).add(new Vent(pos, side, bottom.getAsInt()));
                    break;
                }
            }
        }
        var from = walls.isEmpty() ? others : walls;
        return from.isEmpty() ? null : from.get(random.nextInt(from.size()));
    }

    private void set(BlockPos pos, Block block) {
        level.setBlock(pos, block.defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    private static Block pick(RandomSource random, List<Block> blocks) {
        return blocks.get(random.nextInt(blocks.size()));
    }

    /**
     * Blocks that neither ore veins nor the generator's underground water springs replace, so that a neighbouring chunk decorated later leaves
     * the lining whole.
     */
    private static boolean lining(BlockState state) {
        return state.is(Blocks.DRIPSTONE_BLOCK) || state.is(Blocks.SMOOTH_BASALT) || BathShape.spout(state);
    }

    private Block liner() {
        return random.nextInt(7) == 0 ? Blocks.SMOOTH_BASALT : Blocks.DRIPSTONE_BLOCK;
    }

    private void build(int[] distance) {
        var materials = SpringPool.Materials.of(SpringRegion.CAVE);
        // Seal first: removing the sea before the walls stand would leave holes for it to run in.
        for (int i = 0; i < water.length; i++) {
            if (water[i]) {
                int floor = waterline - depth(distance[i]);
                var pos = at(i, floor);
                set(pos, liner());
                support(i, floor - 1);
            } else if (shore(i)) {
                int deepest = 1;
                for (var side : Direction.Plane.HORIZONTAL) {
                    if (wet(i, side)) {
                        deepest = Math.max(deepest, depth(distance[beside(i, side)]));
                    }
                }
                var top = state(i, waterline);
                boolean covered = !clear(state(i, waterline + 1));
                // Where rock stands over the shore only the lining shows; elsewhere the lip is sinter.
                if (!lining(top) || !covered) {
                    set(at(i, waterline), covered ? liner() : pick(random, materials.rim()));
                }
                for (int down = 1; down < deepest; down++) {
                    if (!lining(state(i, waterline - down))) {
                        set(at(i, waterline - down), liner());
                    }
                }
                support(i, waterline - deepest);
            }
        }
        for (int i = 0; i < water.length; i++) {
            if (!water[i]) {
                continue;
            }
            // Steps in the bed: the riser between a shallow column and a deeper one is the shallow one's support.
            int own = depth(distance[i]);
            for (var side : Direction.Plane.HORIZONTAL) {
                int next = beside(i, side);
                if (next >= 0 && water[next]) {
                    for (int down = own + 1; down < depth(distance[next]); down++) {
                        if (!lining(state(i, waterline - down))) {
                            set(at(i, waterline - down), liner());
                        }
                    }
                }
            }
        }
        for (int i = 0; i < water.length; i++) {
            if (!water[i]) {
                continue;
            }
            for (int down = 0; down < depth(distance[i]); down++) {
                set(at(i, waterline - down), Blocks.AIR);
            }
            for (int up = 1; up <= 2; up++) {
                if (!state(i, waterline + up).isAir()) {
                    set(at(i, waterline + up), Blocks.AIR);
                }
            }
        }
    }

    /** Fills down to the cave floor, or two blocks deep where that lies far below, so that no basin hangs in the air on one layer. */
    private void support(int index, int y) {
        int reach = 5;
        for (int down = 0; down <= 5; down++) {
            var state = state(index, y - down);
            if (!clear(state) && state.getFluidState().isEmpty() && !(state.getBlock() instanceof FallingBlock)) {
                reach = down;
                break;
            }
            if (down == 5) {
                reach = 2;
            }
        }
        for (int down = 0; down < reach && y - down > level.getMinBuildHeight() + 1; down++) {
            set(at(index, y - down), liner());
        }
    }

    // ---- What grows round a cave spring ----

    private void decorate(BlockPos vent, boolean sulfur, MineralMix mix) {
        ceiling();
        ground(vent, sulfur, mix);
        walls(sulfur);
        int vents = kind == Kind.LAKE ? 2 + random.nextInt(3) : random.nextInt(3) > 0 ? 1 : 0;
        for (int i = 0; i < vents; i++) {
            steamVent(vent);
        }
    }

    /** Distance to the nearest water cell within {@code reach}, 0 on the water, or -1. */
    private int near(int index, int reach) {
        int x = index % SPAN;
        int z = index / SPAN;
        int best = -1;
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                if (inner(x + dx, z + dz, 0) && water[(z + dz) * SPAN + x + dx]) {
                    int distance = Math.max(Math.abs(dx), Math.abs(dz));
                    if (best < 0 || distance < best) {
                        best = distance;
                    }
                }
            }
        }
        return best;
    }

    private void ceiling() {
        int big = kind == Kind.LAKE ? 2 + area / 110 : 0;
        for (int i = 0; i < water.length; i++) {
            if (!inner(i % SPAN, i / SPAN, MARGIN) || near(i, 3) < 0) {
                continue;
            }
            int roof = roof(i, waterline);
            if (roof < CLEARANCE + 1 || random.nextFloat() >= (kind == Kind.LAKE ? .11f : .2f)) {
                continue;
            }
            var rock = at(i, waterline + roof + 1);
            boolean seeps = random.nextInt(5) < 2;
            set(rock, seeps ? HSBlocks.DRIPPING_SINTER.get() : Blocks.DRIPSTONE_BLOCK);
            if (!seeps || random.nextInt(3) > 0) {
                hang(rock.below(), 1 + random.nextInt(Math.max(1, Math.min(5, roof - CLEARANCE))), Direction.DOWN);
            }
        }
        for (int n = 0; n < big * 6 && big > 0; n++) {
            int i = random.nextInt(water.length);
            if (inner(i % SPAN, i / SPAN, MARGIN + 3) && near(i, 4) >= 0 && column(i)) {
                big--;
            }
        }
    }

    /** A thick stalactite: a tapering cone of dripstone with a pointed tip. */
    private boolean column(int index) {
        int roof = roof(index, waterline);
        int length = 4 + random.nextInt(5);
        if (roof < length + 5) {
            return false;
        }
        int width = 1 + random.nextInt(2);
        for (int dx = -width; dx <= width; dx++) {
            for (int dz = -width; dz <= width; dz++) {
                double from = Math.hypot(dx, dz) / (width + .4);
                int reach = (int) Math.round(length * (1 - from) - random.nextDouble());
                int cell = index + dz * SPAN + dx;
                int own = roof(cell, waterline);
                if (reach <= 0 || own < length + 3 || Math.abs(own - roof) > 4) {
                    continue;
                }
                int top = waterline + Math.max(own, roof);
                for (int y = top; y > waterline + roof - reach; y--) {
                    if (clear(state(cell, y))) {
                        set(at(cell, y), Blocks.DRIPSTONE_BLOCK);
                    }
                }
                if (dx == 0 && dz == 0) {
                    set(at(cell, waterline + roof - reach + 1), HSBlocks.DRIPPING_SINTER.get());
                    hang(at(cell, waterline + roof - reach), 1 + random.nextInt(3), Direction.DOWN);
                }
            }
        }
        return true;
    }

    private void hang(BlockPos first, int length, Direction tip) {
        CaveGrowth.hang(level, first, length, tip);
    }

    /** The top of the cave floor near the waterline: the highest natural block with air on it, or null. */
    private BlockPos floor(int index) {
        for (int y = waterline + 4; y >= waterline - 3; y--) {
            var state = state(index, y);
            if (!clear(state)) {
                return y < waterline + 4 && natural(state) && level.getBlockState(at(index, y).above()).isAir() ? at(index, y) : null;
            }
        }
        return null;
    }

    private void ground(BlockPos vent, boolean sulfur, MineralMix mix) {
        for (int i = 0; i < water.length; i++) {
            if (water[i] || !inner(i % SPAN, i / SPAN, 1)) {
                continue;
            }
            int distance = near(i, 6);
            if (distance < 0) {
                continue;
            }
            var floor = floor(i);
            if (floor == null || floor.equals(vent)) {
                continue;
            }
            boolean lip = shore(i);
            float roll = random.nextFloat();
            float crust = .75f - .11f * distance;
            if (!lip && roll < crust) {
                // The lip keeps its own stone: yunohana is no bath wall.
                if (!mix.isEmpty() && random.nextInt(5) < 2) {
                    YunohanaDeposits.deposit(level, floor, random, mix);
                } else {
                    set(floor, random.nextBoolean() ? Blocks.CALCITE : Blocks.DRIPSTONE_BLOCK);
                }
            }
            float growth = random.nextFloat();
            if (sulfur && growth < (lip ? .05f : .16f)) {
                crystal(floor.above(), Direction.UP);
            } else if (growth > (lip ? .97f : .9f)) {
                hang(floor.above(), 1 + random.nextInt(kind == Kind.LAKE ? 4 : 2), Direction.UP);
            }
        }
    }

    private void crystal(BlockPos pos, Direction face) {
        CaveGrowth.crystal(level, random, pos, face);
    }

    /** Crystals and glow lichen on the walls and the roof: the lichen is the light a cave spring is first seen by. */
    private void walls(boolean sulfur) {
        for (int i = 0; i < water.length; i++) {
            if (!inner(i % SPAN, i / SPAN, 1) || near(i, 5) < 0) {
                continue;
            }
            // Nothing grows into the head room of bathers.
            for (int y = waterline + (water[i] ? CLEARANCE + 1 : 2); y <= waterline + 16; y++) {
                var pos = at(i, y);
                // Without crystals to light the cave there is more lichen.
                if (random.nextInt(sulfur ? 12 : 4) != 0 || !level.getBlockState(pos).isAir()) {
                    continue;
                }
                var side = Direction.getRandom(random);
                if (side == Direction.DOWN || !natural(level.getBlockState(pos.relative(side)))) {
                    continue;
                }
                // Volcanic gas leaves some crystals in the great caverns, whatever the water holds.
                if (sulfur ? random.nextInt(4) == 0 : kind == Kind.LAKE && random.nextInt(5) == 0) {
                    crystal(pos, side.getOpposite());
                } else {
                    CaveGrowth.lichen(level, pos, side);
                }
            }
        }
        for (int n = 0; n < 60 + area * 2; n++) {
            int i = random.nextInt(water.length);
            if (!inner(i % SPAN, i / SPAN, 1) || near(i, 4) < 0) {
                continue;
            }
            var pos = at(i, waterline + 1 + random.nextInt(9));
            if (water[i] && pos.getY() <= waterline + CLEARANCE || !level.getBlockState(pos).isAir()) {
                continue;
            }
            for (var side : Direction.values()) {
                if (side == Direction.DOWN || !natural(level.getBlockState(pos.relative(side)))) {
                    continue;
                }
                if (sulfur ? random.nextInt(3) == 0 : kind == Kind.LAKE && random.nextInt(5) == 0) {
                    crystal(pos, side.getOpposite());
                } else {
                    CaveGrowth.lichen(level, pos, side);
                }
                break;
            }
        }
    }

    private void steamVent(BlockPos vent) {
        for (int attempt = 0; attempt < 60; attempt++) {
            int i = random.nextInt(water.length);
            if (water[i] || shore(i) || !inner(i % SPAN, i / SPAN, 2) || near(i, 9) < 2) {
                continue;
            }
            var floor = floor(i);
            if (floor == null || floor.distManhattan(vent) < 4) {
                continue;
            }
            boolean room = true;
            for (int up = 1; up <= 5 && room; up++) {
                room = clear(level.getBlockState(floor.above(up)));
            }
            if (!room) {
                continue;
            }
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    int beside = i + dz * SPAN + dx;
                    var ground = floor(beside);
                    if (dx == 0 && dz == 0 || ground == null || water[beside] || shore(beside) || Math.abs(ground.getY() - floor.getY()) > 1) {
                        continue;
                    }
                    set(ground, random.nextBoolean() ? Blocks.TUFF : Blocks.SMOOTH_BASALT);
                    // Volcanic gas leaves sulfur at its mouth whatever the water of the spring holds.
                    if (random.nextInt(3) > 0) {
                        crystal(ground.above(), Direction.UP);
                    }
                }
            }
            for (int up = 1; up <= 5; up++) {
                if (!level.getBlockState(floor.above(up)).isAir()) {
                    set(floor.above(up), Blocks.AIR);
                }
            }
            var block = HSBlocks.STEAM_VENT.get();
            set(floor, block);
            // ProtoChunks do not run onPlace during feature generation.
            level.scheduleTick(floor, block, 1 + random.nextInt(20));
            return;
        }
    }
}
