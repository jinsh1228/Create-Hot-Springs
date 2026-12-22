package net.createhotsprings.worldgen;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import net.createhotsprings.bath.BasinPlan;
import net.createhotsprings.bath.BathShape;
import net.createhotsprings.bath.BathSpoutBlock;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.bath.SpringVentBlock;
import net.createhotsprings.block.YunohanaClusterBlock;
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
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.SeaPickleBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DripstoneThickness;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.common.Tags;

/**
 * Hot springs in caves. The carved terrain of the 3 by 3 chunks a feature may touch is measured, and the best level floor (or, in a sea cave,
 * the best sheltered stretch of sea) becomes a basin: a flood from one cell at one height, bounded by the cave's own walls and by a ragged
 * outline, with low mineral dams (rimstone) where the floor falls away. The basin is lined on every side, so it is a whole bath as
 * {@link BathShape} finds one. Nothing here knows about any terrain mod: a cave is whatever has a floor, room to stand and a roof.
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
    private static final int NONE = 0;
    private static final int YES = 1;
    private static final int NO = 2;

    /** What is looked for: how far a basin may reach, how big it must be, and how high the roof over its middle. */
    public enum Kind {
        /** A lake in a great cavern. */
        LAKE(SpringRegion.CAVE, 3, 19, 110, 9, 5, 3),
        /** A wild pool in any cave. */
        POOL(SpringRegion.CAVE, 2, 4, 7, 4, 2, 2),
        /** A pool in the sheltered back of a sea cave, level with the sea. */
        SEA(SpringRegion.SEA_CAVE, 0, 10, 24, 4, 3, 2);

        final SpringRegion region;
        /** No two candidate chunks of a kind lie within this many chunks. */
        public final int spacing;
        final int radius;
        public final int minArea;
        final int headroom;
        final int maxDepth;
        /** How far below the water the floor may lie before the place counts as a drop. */
        final int drop;

        Kind(SpringRegion region, int spacing, int radius, int minArea, int headroom, int maxDepth, int drop) {
            this.region = region;
            this.spacing = spacing;
            this.radius = radius;
            this.minArea = minArea;
            this.headroom = headroom;
            this.maxDepth = maxDepth;
            this.drop = drop;
        }
    }

    /** What was made, for tests and logs. */
    public record Made(Kind kind, SpringRegion region, BlockPos vent, int columns) { }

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
        if (!(kind == Kind.SEA ? searchSea() : searchCave())) {
            return Optional.empty();
        }
        var region = kind.region;
        if (kind == Kind.SEA && !coastal()) {
            // A flooded cave on a river or an inland lake is fed by the springs of caves.
            region = SpringRegion.CAVE;
        }
        if (crowded() || structures()) {
            return Optional.empty();
        }
        int[] shore = distanceFromShore();
        var vent = vent(shore);
        if (vent == null) {
            return Optional.empty();
        }
        build(shore, region);
        level.setBlock(vent.pos, HSBlocks.SPRING_VENT.get().defaultBlockState().setValue(BathSpoutBlock.FACING, vent.facing)
            .setValue(SpringVentBlock.ORIGIN, region == SpringRegion.SEA_CAVE ? SpringVentBlock.Origin.SEA_CAVE : SpringVentBlock.Origin.CAVE),
            Block.UPDATE_CLIENTS);
        if (level.getBlockEntity(vent.pos) instanceof BathSpoutBlockEntity spout) {
            spout.plan(plan(shore));
        }
        SpringColumn.fill(level, vent.pos, vent.bottom);
        var source = SpringGenerator.caveSource(level.getLevel().getSeed(), level.getLevel().dimension(), new ChunkPos(vent.pos), region,
            HSConfig.settings());
        decorate(vent.pos, YunohanaDeposits.sulfurSpring(source.data()));
        return Optional.of(new Made(kind, region, vent.pos, area));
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

    /** The most sheltered water in the chunk, taking no more than its share so that the sea still reaches the spring. */
    private boolean searchSea() {
        int y = seaLevel - 1;
        boolean[] sheltered = new boolean[SPAN * SPAN];
        int found = 0;
        for (int i = 0; i < sheltered.length; i++) {
            sheltered[i] = state(i, y).getFluidState().is(FluidTags.WATER) && y + CLEARANCE + 1 < surface[i] && clear(state(i, y + 1));
            found += sheltered[i] ? 1 : 0;
        }
        if (found < kind.minArea * 2) {
            return false;
        }
        // How far each sheltered cell lies from open water.
        int[] depth = new int[SPAN * SPAN];
        java.util.Arrays.fill(depth, -1);
        int[] queue = new int[SPAN * SPAN];
        int tail = 0;
        for (int i = 0; i < sheltered.length; i++) {
            if (!sheltered[i] && y + 1 >= surface[i]) {
                depth[i] = 0;
                queue[tail++] = i;
            }
        }
        for (int head = 0; head < tail; head++) {
            int cell = queue[head];
            for (var side : Direction.Plane.HORIZONTAL) {
                int next = beside(cell, side);
                if (next >= 0 && depth[next] < 0 && sheltered[next]) {
                    depth[next] = depth[cell] + 1;
                    queue[tail++] = next;
                }
            }
        }
        int start = -1;
        int most = 0;
        for (int x = 16; x < 32; x++) {
            for (int z = 16; z < 32; z++) {
                int i = z * SPAN + x;
                // A stretch the open sea does not reach on the surface is a grotto flooded from below, as sheltered as can be.
                int inside = depth[i] < 0 && sheltered[i] ? SPAN + Math.min(roof(i, y), 12) : depth[i];
                if (inside >= 5 && inside > most && roof(i, y) >= kind.headroom) {
                    most = inside;
                    start = i;
                }
            }
        }
        if (start < 0) {
            return false;
        }
        for (radius = kind.radius; radius >= 4; radius -= 2) {
            if (!flood(start, y)) {
                return false;
            }
            // The mouth stays sea, and so does a good part of the cave.
            for (int i = 0; i < water.length; i++) {
                if (water[i] && depth[i] >= 0 && depth[i] < 3) {
                    water[i] = false;
                }
            }
            if (!keepConnected(start)) {
                return false;
            }
            int taken = 0;
            for (int i = 0; i < water.length; i++) {
                taken += water[i] && sheltered[i] ? 1 : 0;
            }
            if (taken <= found * .6) {
                return true;
            }
        }
        return false;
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

    private boolean coastal() {
        // Biomes are looked up a few blocks off, so stay clear of the edge: chunks beyond it may not be read.
        for (int x = 8; x < SPAN; x += 8) {
            for (int z = 8; z < SPAN; z += 8) {
                var biome = level.getBiome(new BlockPos(minX + x, waterline, minZ + z));
                if (biome.is(net.minecraft.tags.BiomeTags.IS_OCEAN) || biome.is(net.minecraft.tags.BiomeTags.IS_BEACH)
                    || biome.is(Tags.Biomes.IS_OCEAN) || biome.is(Tags.Biomes.IS_BEACH) || biome.is(Tags.Biomes.IS_STONY_SHORES)) {
                    return true;
                }
            }
        }
        return false;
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
                for (var entry : region.getChunk(x, z, ChunkStatus.STRUCTURE_REFERENCES).getAllReferences().entrySet()) {
                    for (long key : entry.getValue()) {
                        var from = new ChunkPos(key);
                        if (from.getChessboardDistance(chunk) > STARTS_REACH) {
                            return true; // a structure starting too far off to be read lies somewhere in this chunk
                        }
                        var start = region.getChunk(from.x, from.z, ChunkStatus.STRUCTURE_STARTS).getStartForStructure(entry.getKey());
                        if (start != null && start.isValid() && start.getBoundingBox().intersects(box)
                            && start.getPieces().stream().anyMatch(piece -> piece.getBoundingBox().intersects(box))) {
                            return true;
                        }
                    }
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

    private void build(int[] distance, SpringRegion region) {
        var materials = SpringPool.Materials.of(region);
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

    private void decorate(BlockPos vent, boolean sulfur) {
        ceiling();
        ground(vent, sulfur);
        walls(sulfur);
        if (kind == Kind.SEA) {
            seabed();
            shine();
        }
        int vents = kind == Kind.LAKE ? 2 + random.nextInt(3) : random.nextInt(kind == Kind.POOL ? 3 : 2) > 0 ? 1 : 0;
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

    /** Pointed dripstone from {@code first}, growing the way {@code tip} points, as far as there is air. */
    private void hang(BlockPos first, int length, Direction tip) {
        for (int i = 0; i < length; i++) {
            if (!level.getBlockState(first.relative(tip, i)).isAir()) {
                length = i;
            }
        }
        for (int i = 0; i < length; i++) {
            var thickness = i == length - 1 ? DripstoneThickness.TIP : i == length - 2 ? DripstoneThickness.FRUSTUM
                : i == 0 ? DripstoneThickness.BASE : DripstoneThickness.MIDDLE;
            level.setBlock(first.relative(tip, i), Blocks.POINTED_DRIPSTONE.defaultBlockState()
                .setValue(PointedDripstoneBlock.TIP_DIRECTION, tip).setValue(PointedDripstoneBlock.THICKNESS, thickness), Block.UPDATE_CLIENTS);
        }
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

    private void ground(BlockPos vent, boolean sulfur) {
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
                set(floor, sulfur && random.nextInt(5) < 2 ? HSBlocks.YUNOHANA_BLOCK.get() : random.nextBoolean() ? Blocks.CALCITE : Blocks.DRIPSTONE_BLOCK);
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
        if (level.getBlockState(pos).isAir() && level.getBlockState(pos.relative(face.getOpposite())).isCollisionShapeFullBlock(level, pos)) {
            level.setBlock(pos, HSBlocks.SULFUR_CRYSTAL.get().defaultBlockState().setValue(YunohanaClusterBlock.AGE, random.nextInt(4))
                .setValue(YunohanaClusterBlock.FACING, face), Block.UPDATE_CLIENTS);
        }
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
                    lichen(pos, side);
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
                    lichen(pos, side);
                }
                break;
            }
        }
    }

    private void lichen(BlockPos pos, Direction side) {
        level.setBlock(pos, Blocks.GLOW_LICHEN.defaultBlockState().setValue(MultifaceBlock.getFaceProperty(side), true), Block.UPDATE_CLIENTS);
    }

    /**
     * The glow of a blue grotto: daylight that comes in under the rock and out through the water. Real light cannot take that way here, so
     * unseen light sources stand in the sea of the cave and, dimmer, over the pool.
     */
    private void shine() {
        for (int i = 0; i < water.length; i++) {
            int x = i % SPAN;
            int z = i / SPAN;
            if (!inner(x, z, 1) || Math.floorMod(minX + x, 3) != 0 || Math.floorMod(minZ + z, 3) != 0 || waterline + 1 >= surface[i]) {
                continue;
            }
            var light = Blocks.LIGHT.defaultBlockState();
            if (water[i]) {
                if (state(i, waterline + 1).isAir()) {
                    level.setBlock(at(i, waterline + 1), light.setValue(LightBlock.LEVEL, 11), Block.UPDATE_CLIENTS);
                }
            } else if (near(i, 9) >= 0 && state(i, waterline).is(Blocks.WATER) && state(i, waterline - 1).is(Blocks.WATER)
                && state(i, waterline).getFluidState().isSource() && state(i, waterline - 1).getFluidState().isSource()) {
                level.setBlock(at(i, waterline - 1), light.setValue(LightBlock.LEVEL, 15).setValue(LightBlock.WATERLOGGED, true), Block.UPDATE_CLIENTS);
            }
        }
    }

    /** Sea pickles on the bed of the sea left in the cave, which light the water from below. */
    private void seabed() {
        for (int i = 0; i < water.length; i++) {
            if (water[i] || !inner(i % SPAN, i / SPAN, 1) || waterline + CLEARANCE >= surface[i] || near(i, 9) < 0 || random.nextInt(5) != 0
                || !state(i, waterline).is(Blocks.WATER)) {
                continue;
            }
            for (int y = waterline; y > waterline - 14; y--) {
                var pos = at(i, y);
                var below = level.getBlockState(pos.below());
                if (below.is(Blocks.WATER)) {
                    continue;
                }
                if (level.getBlockState(pos).is(Blocks.WATER) && Block.isFaceFull(below.getCollisionShape(level, pos.below(), CollisionContext.empty()), Direction.UP)) {
                    level.setBlock(pos, Blocks.SEA_PICKLE.defaultBlockState().setValue(SeaPickleBlock.PICKLES, 2 + random.nextInt(3))
                        .setValue(SeaPickleBlock.WATERLOGGED, true), Block.UPDATE_CLIENTS);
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
