package net.createhotsprings.town;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.flow.ChannelBlock;
import net.createhotsprings.flow.FlumeSupportBlock;
import net.createhotsprings.flow.FlumeWood;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSDecor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.neoforged.neoforge.registries.DeferredRegister;

/** What a planned town is built from, chunk by chunk: finished ground, buildings and troughs. */
public final class TownPieces {
    public static final DeferredRegister<StructurePieceType> TYPES = DeferredRegister.create(Registries.STRUCTURE_PIECE, CreateHotSprings.MOD_ID);
    private static final Supplier<StructurePieceType> GROUND = TYPES.register("town_ground", () -> (StructurePieceType.ContextlessType) Ground::new);
    private static final Supplier<StructurePieceType> FLUMES = TYPES.register("town_flumes", () -> (StructurePieceType.ContextlessType) Flumes::new);
    private static final Supplier<StructurePieceType> BUILDING = TYPES.register("town_building", () -> (StructurePieceType.StructureTemplateType) Building::new);

    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    /** Dressed stone only: ore veins, which come later, would replace raw stone. */
    /** The stones of the town. A class of its own, as the pieces are registered before the blocks exist. */
    private static final class Stones {
        static final Block PAVING = HSDecor.get("polished_mikage_stone");
        static final Block PAVING_STAIRS = HSDecor.get("polished_mikage_stone_stairs");
        static final Block ROUGH = HSDecor.get("mikage_stone");
        static final Block ROUGH_STAIRS = HSDecor.get("mikage_stone_stairs");
        static final Block COBBLES = HSDecor.get("river_stones");
        static final Block COBBLE_STAIRS = HSDecor.get("river_stone_stairs");
        static final Block[] STREET = {PAVING, Blocks.STONE_BRICKS, PAVING, ROUGH, Blocks.STONE_BRICKS, PAVING, Blocks.POLISHED_ANDESITE};
        static final Block[] ALLEY = {COBBLES, COBBLES, ROUGH, COBBLES, Blocks.MOSSY_COBBLESTONE, COBBLES};
        static final Block[] WALL = {COBBLES, COBBLES, Blocks.COBBLESTONE, COBBLES, Blocks.MOSSY_COBBLESTONE, COBBLES, Blocks.STONE_BRICKS};
    }

    private TownPieces() {
    }

    /** Hand every piece of a planned town over, ground first, so that buildings and troughs stand on it. */
    public static void assemble(TownPlanner town, List<TownPlanner.Spring> springs, StructureTemplateManager templates, Consumer<StructurePiece> out) {
        var grid = town.grid;
        int max = TownGrid.SIZE - 1;
        for (int x = grid.minX >> 4; x <= grid.minX + max >> 4; x++) {
            for (int z = grid.minZ >> 4; z <= grid.minZ + max >> 4; z++) {
                var ground = Ground.of(town, new ChunkPos(x, z));
                if (ground != null) {
                    out.accept(ground);
                }
            }
        }
        var placed = new ArrayList<>(town.lots());
        placed.addAll(town.towers());
        placed.addAll(town.props());
        int remaining = 40;
        int rooms = placed.stream().mapToInt(lot -> TownResidentSpawns.capacity(lot.building())).sum();
        for (var lot : placed) {
            var building = new Building(templates, lot, springs);
            int capacity = TownResidentSpawns.capacity(lot.building());
            if (capacity > 0) {
                // Allocate the town population once. Chunks can then be generated in any order.
                int guests = Math.min(capacity, Math.round((float) remaining * capacity / rooms));
                building.line.putInt("guests", guests);
                remaining -= guests;
                rooms -= capacity;
            }
            out.accept(building);
        }
        var chunks = new java.util.TreeMap<Long, List<TownPlanner.Trough>>();
        for (var trough : town.troughs()) {
            chunks.computeIfAbsent(ChunkPos.asLong(trough.pos()), key -> new ArrayList<>()).add(trough);
        }
        for (var troughs : chunks.values()) {
            out.accept(new Flumes(troughs));
        }
    }

    /** The stone of walls and quays. */
    static BlockState wall(int x, int y, int z) {
        return pick(Stones.WALL, x, y, z).defaultBlockState();
    }

    private static Block pick(Block[] mix, int x, int y, int z) {
        return mix[(int) Math.floorMod(Mth.getSeed(x, y, z) >> 8, (long) mix.length)];
    }

    /** Neighbours settle their joints with this block when the chunk is finished. */
    private static void join(WorldGenLevel level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state, 2);
        level.getChunk(pos).markPosForPostprocessing(pos);
    }

    private static boolean empty(BlockState state) {
        return state.canBeReplaced() || state.is(BlockTags.LEAVES);
    }

    /** The finished ground of one chunk. */
    static final class Ground extends StructurePiece {
        private static final int RAIL = 32;
        /** A street over the water of a hot river, which runs through under it. */
        private static final int BRIDGE = 64;

        private final int minX;
        private final int minZ;
        private final int squareX;
        private final int squareZ;
        private final byte[] kind;
        private final int[] low;
        private final int[] high;
        /** Steps: 1 to 4 for the side they climb to, 8 and 16 for an outer corner to the left or right, both for an inner corner to the left, 32 for a railing, 64 for a bridge. */
        private final byte[] detail;

        private Ground(BoundingBox box, int squareX, int squareZ, byte[] kind, int[] low, int[] high, byte[] detail) {
            super(GROUND.get(), 0, box);
            minX = box.minX();
            minZ = box.minZ();
            this.squareX = squareX;
            this.squareZ = squareZ;
            this.kind = kind;
            this.low = low;
            this.high = high;
            this.detail = detail;
        }

        Ground(CompoundTag tag) {
            super(GROUND.get(), tag);
            minX = tag.getInt("x");
            minZ = tag.getInt("z");
            squareX = tag.getInt("square_x");
            squareZ = tag.getInt("square_z");
            kind = tag.getByteArray("kind");
            low = tag.getIntArray("low");
            high = tag.getIntArray("high");
            detail = tag.getByteArray("detail");
        }

        @Override
        protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
            tag.putInt("x", minX);
            tag.putInt("z", minZ);
            tag.putInt("square_x", squareX);
            tag.putInt("square_z", squareZ);
            tag.putByteArray("kind", kind);
            tag.putIntArray("low", low);
            tag.putIntArray("high", high);
            tag.putByteArray("detail", detail);
        }

        static Ground of(TownPlanner town, ChunkPos chunk) {
            var grid = town.grid;
            byte[] kind = new byte[256];
            int[] low = new int[256];
            int[] high = new int[256];
            byte[] detail = new byte[256];
            int bottom = Integer.MAX_VALUE;
            int top = Integer.MIN_VALUE;
            for (int i = 0; i < 256; i++) {
                int x = chunk.getMinBlockX() + (i >> 4);
                int z = chunk.getMinBlockZ() + (i & 15);
                if (!grid.inside(x, z, 0)) {
                    continue;
                }
                int c = grid.at(x, z);
                kind[i] = grid.kind[c];
                low[i] = town.low(c);
                high[i] = town.high(c);
                if (grid.kind[c] == TownGrid.WILD) {
                    continue;
                }
                int level = grid.surface(c);
                bottom = Math.min(bottom, level - 8);
                top = Math.max(top, level + 8);
                if (grid.road(c)) {
                    detail[i] = steps(grid, c);
                }
                if (town.rail(c)) {
                    detail[i] |= RAIL;
                }
                if (grid.stream(c) && grid.fixed(c)) {
                    detail[i] |= BRIDGE;
                }
            }
            if (bottom > top) {
                return null;
            }
            return new Ground(new BoundingBox(chunk.getMinBlockX(), bottom, chunk.getMinBlockZ(), chunk.getMaxBlockX(), top, chunk.getMaxBlockZ()),
                town.square().getX(), town.square().getZ(), kind, low, high, detail);
        }

        /**
         * The step a column of a street makes to the ground one block lower beside it. Only a clean edge gets one: a column between two lower ones
         * stays whole. Along an edge that runs askew, outer and inner corners take turns, as stairs laid by hand would.
         */
        private static byte steps(TownGrid grid, int cell) {
            if (grid.edge(cell)) {
                return 0;
            }
            int falls = 0;
            for (int s = 0; s < 4; s++) {
                falls |= lower(grid, cell, s) ? 1 << s : 0;
            }
            if (TownRoads.between(falls)) {
                return 0;
            }
            for (int s = 0; s < 4; s++) {
                int climb = (s + 2) % 4;
                int right = (climb + 1) % 4;
                int left = (climb + 3) % 4;
                if ((falls >> s & 1) != 0) {
                    return (byte) (climb + 1 + ((falls >> right & 1) != 0 ? 8 : (falls >> left & 1) != 0 ? 16 : 0));
                }
                if (falls == 0) {
                    // Both neighbours go down towards the column across the corner.
                    int ahead = cell + TownGrid.STEPS[s];
                    int beside = cell + TownGrid.STEPS[right];
                    if (level(grid, cell, ahead) && level(grid, cell, beside) && !grid.edge(ahead) && !grid.edge(beside)
                        && lower(grid, ahead, right) && lower(grid, beside, s)) {
                        return (byte) (climb + 1 + 24);
                    }
                }
            }
            return 0;
        }

        private static boolean lower(TownGrid grid, int cell, int side) {
            int next = cell + TownGrid.STEPS[side];
            return grid.walked(cell, next) && grid.height[next] == grid.height[cell] - 1;
        }

        private static boolean level(TownGrid grid, int cell, int next) {
            return grid.road(next) && grid.height[next] == grid.height[cell];
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager manager, ChunkGenerator generator, RandomSource random, BoundingBox box,
                ChunkPos chunk, BlockPos pivot) {
            for (int i = 0; i < 256; i++) {
                int x = minX + (i >> 4);
                int z = minZ + (i & 15);
                if (kind[i] == TownGrid.WILD || x < box.minX() || x > box.maxX() || z < box.minZ() || z > box.maxZ()) {
                    continue;
                }
                int solid = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) - 1;
                int natural = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1;
                var pos = new BlockPos.MutableBlockPos();
                var skin = level.getBlockState(pos.set(x, solid, z));
                if (!skin.is(BlockTags.DIRT) && !skin.is(BlockTags.SAND) && !skin.is(BlockTags.TERRACOTTA) && !skin.is(Blocks.SNOW_BLOCK)) {
                    skin = Blocks.GRASS_BLOCK.defaultBlockState();
                }
                if (kind[i] == TownGrid.BLEND) {
                    blend(level, pos, x, z, low[i], high[i], solid, natural, skin);
                } else {
                    build(level, pos, x, z, i, solid, natural, skin);
                }
            }
        }

        private static void clear(WorldGenLevel level, BlockPos.MutableBlockPos pos, int x, int z, int from, int natural) {
            int to = Math.max(natural, level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z)) + 1;
            for (int y = from; y <= to; y++) {
                if (!level.getBlockState(pos.set(x, y, z)).isAir()) {
                    level.setBlock(pos, AIR, 2);
                }
            }
        }

        private static void blend(WorldGenLevel level, BlockPos.MutableBlockPos pos, int x, int z, int low, int high, int solid, int natural, BlockState skin) {
            if (solid > high) {
                clear(level, pos, x, z, high + 1, natural);
                level.setBlock(pos.set(x, high, z), skin, 2);
                if (skin.is(BlockTags.DIRT)) {
                    // A deep cut rises two blocks at a step. Stone holds each step, so the hillside does not stand as a bare wall of earth.
                    level.setBlock(pos.set(x, high - 1, z), solid - high >= 3 ? wall(x, high - 1, z) : Blocks.DIRT.defaultBlockState(), 2);
                }
            } else if (solid < low && (natural == solid || low > natural)) {
                clear(level, pos, x, z, low + 1, natural);
                for (int y = solid + 1; y <= low; y++) {
                    boolean earth = low - solid <= 2;
                    var state = earth ? y == low ? skin : Blocks.DIRT.defaultBlockState() : pick(Stones.WALL, x, y, z).defaultBlockState();
                    level.setBlock(pos.set(x, y, z), state, 2);
                }
                if (low - solid <= 2 && skin.is(BlockTags.DIRT)) {
                    level.setBlock(pos.set(x, solid, z), Blocks.DIRT.defaultBlockState(), 2);
                }
            } else {
                // The ground is left as it is, without the trees a neighbouring chunk has already grown over it.
                clear(level, pos, x, z, natural + 1, natural);
            }
        }

        private void build(WorldGenLevel level, BlockPos.MutableBlockPos pos, int x, int z, int i, int solid, int natural, BlockState skin) {
            int h = low[i];
            clear(level, pos, x, z, h + 1, natural);
            byte use = kind[i];
            boolean street = use >= TownGrid.SHOULDER && use <= TownGrid.MAIN;
            boolean river = (detail[i] & BRIDGE) != 0;
            boolean bridge = river || street && h - solid >= 5;
            if (bridge) {
                // A deck on beams, with a pier under its edges now and then.
                var deck = use == TownGrid.SHOULDER ? Blocks.STRIPPED_MANGROVE_LOG : Blocks.DARK_OAK_PLANKS;
                level.setBlock(pos.set(x, h, z), deck.defaultBlockState(), 2);
                level.setBlock(pos.set(x, h - 1, z), Blocks.DARK_OAK_PLANKS.defaultBlockState(), 2);
                if (!river && use == TownGrid.SHOULDER && Math.floorMod(x + 2 * z, 5) == 0) {
                    for (int y = h - 2; y > solid; y--) {
                        level.setBlock(pos.set(x, y, z), Blocks.STRIPPED_MANGROVE_LOG.defaultBlockState(), 2);
                    }
                }
            } else {
                for (int y = h - 1, gap = 0; y > solid || gap < 8 && y > level.getMinBuildHeight() && empty(level.getBlockState(pos.set(x, y, z))); y--) {
                    gap = y > solid ? 0 : gap + 1;
                    level.setBlock(pos.set(x, y, z), pick(Stones.WALL, x, y, z).defaultBlockState(), 2);
                }
                level.setBlock(pos.set(x, h, z), surface(use, x, h, z, skin), 2);
            }
            int climb = detail[i] & 7;
            if (climb > 0) {
                var stair = bridge ? Blocks.DARK_OAK_STAIRS : use == TownGrid.LANE ? Stones.COBBLE_STAIRS
                    : use == TownGrid.APPROACH ? Stones.PAVING_STAIRS : Stones.ROUGH_STAIRS;
                var shape = (detail[i] & 24) == 24 ? StairsShape.INNER_LEFT : (detail[i] & 8) != 0 ? StairsShape.OUTER_LEFT : (detail[i] & 16) != 0 ? StairsShape.OUTER_RIGHT : StairsShape.STRAIGHT;
                level.setBlock(pos.set(x, h, z), stair.defaultBlockState().setValue(StairBlock.FACING, TownGrid.SIDES[climb - 1])
                    .setValue(StairBlock.SHAPE, shape), 2);
            }
            if ((detail[i] & RAIL) != 0) {
                join(level, pos.set(x, h + 1, z), (bridge ? Blocks.MANGROVE_FENCE : Blocks.DARK_OAK_FENCE).defaultBlockState());
            }
        }

        private BlockState surface(byte use, int x, int y, int z, BlockState skin) {
            return switch (use) {
                case TownGrid.PLAZA -> {
                    // Rings of light and dark stone round the tree.
                    int ring = (int) Math.round(Math.hypot(x - squareX, z - squareZ));
                    yield (ring == 12 || ring == 6 ? Stones.COBBLES : ring == 9 ? Blocks.POLISHED_DIORITE : ring < 3 ? Blocks.MOSS_BLOCK
                        : pick(Stones.STREET, x, y, z)).defaultBlockState();
                }
                case TownGrid.MAIN -> pick(Stones.STREET, x, y, z).defaultBlockState();
                case TownGrid.LANE -> pick(Stones.ALLEY, x, y, z).defaultBlockState();
                case TownGrid.APPROACH -> Stones.PAVING.defaultBlockState();
                case TownGrid.SHOULDER -> Math.floorMod(Mth.getSeed(x, y, z) >> 8, 5L) < 3 ? Blocks.MOSS_BLOCK.defaultBlockState()
                    : pick(Stones.ALLEY, x, y, z).defaultBlockState();
                default -> skin.is(BlockTags.DIRT) ? Blocks.MOSS_BLOCK.defaultBlockState() : skin;
            };
        }

        /** Tell a hot river which columns the town has built on, and where it has to pass under a bridge. */
        void leave(TownRiver river) {
            for (int i = 0; i < 256; i++) {
                if (kind[i] > TownGrid.BLEND) {
                    int x = minX + (i >> 4);
                    int z = minZ + (i & 15);
                    if ((detail[i] & BRIDGE) != 0) {
                        river.cover(x, z, low[i] - 1);
                    } else {
                        river.keep(x, z);
                    }
                }
            }
        }

        /** Streets and plots stay open to the sky, and the slopes round them free of trees that would hide the houses. */
        void openAir(WorldGenLevel level, BoundingBox clip, java.util.function.BiConsumer<BlockPos, Integer> column) {
            for (int i = 0; i < 256; i++) {
                int x = minX + (i >> 4);
                int z = minZ + (i & 15);
                if (kind[i] == TownGrid.WILD || x < clip.minX() || x > clip.maxX() || z < clip.minZ() || z > clip.maxZ()) {
                    continue;
                }
                int from = kind[i] == TownGrid.BLEND ? level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) : low[i] + 1;
                column.accept(new BlockPos(x, from, z), 40);
            }
        }
    }

    /** One template, with the springs of its baths. A spring tower also gets legs down to the ground. */
    static final class Building extends TemplateStructurePiece {
        private final CompoundTag line;

        private Building(StructureTemplateManager templates, TownPlanner.Lot lot, List<TownPlanner.Spring> springs) {
            this(templates, lot, line(lot, springs));
        }

        private Building(StructureTemplateManager templates, TownPlanner.Lot lot, CompoundTag line) {
            super(BUILDING.get(), 0, templates, lot.building().template(), lot.building().template().toString(), settings(lot.rotation(), line), lot.origin());
            this.line = line;
        }

        Building(StructureTemplateManager templates, CompoundTag tag) {
            super(BUILDING.get(), tag, templates, name -> settings(Rotation.valueOf(tag.getString("rotation")), tag.getCompound("line")));
            line = tag.getCompound("line");
        }

        private static CompoundTag line(TownPlanner.Lot lot, List<TownPlanner.Spring> springs) {
            var tag = new CompoundTag();
            long[] chunks = new long[3];
            for (int i = 0; i < 3; i++) {
                chunks[i] = springs.get(lot.springs()[i] % springs.size()).chunk();
            }
            tag.putLongArray("springs", chunks);
            tag.putIntArray("numbers", java.util.Arrays.stream(lot.springs()).map(n -> n % springs.size()).toArray());
            tag.putInt("heated", lot.heated());
            tag.putDouble("outlet", lot.outlet());
            return tag;
        }

        private static StructurePlaceSettings settings(Rotation rotation, CompoundTag line) {
            return new StructurePlaceSettings().setRotation(rotation).addProcessor(new TownLine(
                java.util.Arrays.stream(line.getLongArray("springs")).boxed().toList(),
                java.util.Arrays.stream(line.getIntArray("numbers")).boxed().toList(), line.getInt("heated"),
                line.getDouble("outlet")));
        }

        @Override
        protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
            super.addAdditionalSaveData(context, tag);
            tag.putString("rotation", placeSettings.getRotation().name());
            tag.put("line", line);
        }

        @Override
        protected void handleDataMarker(String name, BlockPos pos, ServerLevelAccessor level, RandomSource random, BoundingBox box) {
        }

        TownBuilding building() {
            var path = net.minecraft.resources.ResourceLocation.parse(templateName).getPath();
            return TownBuilding.valueOf(path.substring(path.indexOf('/') + 1).toUpperCase(Locale.ROOT));
        }

        long[] exitRoute(BlockPos bed) {
            for (var info : template.filterBlocks(BlockPos.ZERO, new StructurePlaceSettings(), HSDecor.get("futon"))) {
                var p = info.pos();
                if (info.nbt() != null && cell(p.getX(), p.getY(), p.getZ()).equals(bed)) {
                    var points = info.nbt().getList("town_exit", net.minecraft.nbt.Tag.TAG_INT);
                    long[] route = new long[points.size() / 3];
                    for (int i = 0; i < route.length; i++) {
                        route[i] = cell(points.getInt(i * 3), points.getInt(i * 3 + 1), points.getInt(i * 3 + 2)).asLong();
                    }
                    return route;
                }
            }
            return new long[0];
        }

        private BlockPos cell(int x, int y, int z) {
            return templatePosition.offset(new BlockPos(x, y, z).rotate(placeSettings.getRotation()));
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager manager, ChunkGenerator generator, RandomSource random, BoundingBox box,
                ChunkPos chunk, BlockPos pivot) {
            // Settings of its own for every chunk, so that chunks made at the same time cannot disturb each other's bounds.
            template.placeInWorld(level, templatePosition, pivot, settings(placeSettings.getRotation(), line).setBoundingBox(box), random, 2);
            // Vanilla notes a block entity to be made for every kind of bed, but a futon has none.
            var made = level.getChunk(chunk.x, chunk.z);
            for (var futon : template.filterBlocks(templatePosition, settings(placeSettings.getRotation(), line).setBoundingBox(box), HSDecor.get("futon"))) {
                made.removeBlockEntity(futon.pos());
            }
            TownResidentSpawns.place(template, level, templatePosition, placeSettings.getRotation(), box, chunk, line.getInt("guests"));
            if (building() != TownBuilding.SPRING_TOWER) {
                return;
            }
            for (int x : new int[]{1, 7}) {
                for (int z : new int[]{1, 7}) {
                    leg(level, box, cell(x, 0, z), Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState());
                }
            }
            // The rising pipe below the vent, and a ladder to the hatch.
            leg(level, box, cell(4, 0, 7), Blocks.WAXED_EXPOSED_COPPER.defaultBlockState());
            leg(level, box, cell(2, 0, 7), Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState());
            var ladder = Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, placeSettings.getRotation().rotate(Direction.SOUTH));
            leg(level, box, cell(2, 0, 8), ladder);
        }

        private static void leg(WorldGenLevel level, BoundingBox box, BlockPos from, BlockState state) {
            if (from.getX() < box.minX() || from.getX() > box.maxX() || from.getZ() < box.minZ() || from.getZ() > box.maxZ()) {
                return;
            }
            var pos = from.mutable();
            for (int i = 0; i < 48 && empty(level.getBlockState(pos)); i++) {
                level.setBlock(pos, state, 2);
                pos.move(Direction.DOWN);
            }
        }
    }

    /** The troughs of one chunk with their trestles. */
    static final class Flumes extends StructurePiece {
        private final List<TownPlanner.Trough> troughs;

        private Flumes(List<TownPlanner.Trough> troughs) {
            super(FLUMES.get(), 0, BoundingBox.encapsulatingPositions(troughs.stream().map(TownPlanner.Trough::pos).toList()).orElseThrow());
            this.troughs = troughs;
        }

        Flumes(CompoundTag tag) {
            super(FLUMES.get(), tag);
            troughs = new ArrayList<>();
            for (var entry : tag.getList("troughs", Tag.TAG_COMPOUND)) {
                troughs.add(read((CompoundTag) entry));
            }
        }

        static TownPlanner.Trough read(CompoundTag t) {
            return new TownPlanner.Trough(BlockPos.of(t.getLong("pos")), Direction.from2DDataValue(t.getByte("facing")),
                Direction.from2DDataValue(t.getByte("from")), t.getBoolean("slope"), t.getByte("ports"), t.getByte("outputs"),
                t.getBoolean("covered"), t.getBoolean("post"), t.getBoolean("beam"), t.getInt("line"),
                t.getByte("fall"), t.getFloat("rate"), t.getByte("cuts"));
        }

        static CompoundTag write(TownPlanner.Trough trough) {
            var t = new CompoundTag();
            t.putLong("pos", trough.pos().asLong());
            t.putByte("facing", (byte) trough.facing().get2DDataValue());
            t.putByte("from", (byte) trough.from().get2DDataValue());
            t.putBoolean("slope", trough.slope());
            t.putByte("ports", (byte) trough.ports());
            t.putByte("outputs", (byte) trough.outputs());
            t.putBoolean("covered", trough.covered());
            t.putBoolean("post", trough.post());
            t.putBoolean("beam", trough.beam());
            t.putInt("line", trough.line());
            t.putByte("fall", (byte) trough.fall());
            t.putFloat("rate", trough.rate());
            t.putByte("cuts", (byte) trough.cuts());
            return t;
        }

        @Override
        protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
            var list = new ListTag();
            for (var trough : troughs) {
                list.add(write(trough));
            }
            tag.put("troughs", list);
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager manager, ChunkGenerator generator, RandomSource random, BoundingBox box,
                ChunkPos chunk, BlockPos pivot) {
            for (var trough : troughs) {
                if (box.isInside(trough.pos())) {
                    place(level, trough);
                }
            }
        }

        private static void place(WorldGenLevel level, TownPlanner.Trough trough) {
            var pos = trough.pos();
            join(level, pos, laid(trough));
            fill(level, trough);
            for (int i = 1; i <= trough.fall() + 1; i++) {
                if (!level.getBlockState(pos.above(i)).isAir()) {
                    level.setBlock(pos.above(i), AIR, 2);
                }
            }
            if (trough.beam() && !trough.post()) {
                level.setBlock(pos.below(), beam(trough), 2);
            } else if (trough.post()) {
                int height = 0;
                while (height < 40 && empty(level.getBlockState(pos.below(height + 1)))) {
                    height++;
                }
                for (int i = 1; i <= height; i++) {
                    level.setBlock(pos.below(i), post(trough, i, height), 2);
                }
            }
        }

        /**
         * Lay again what of a trough was cut away after the town was built. Only for a world that stands, with the chunks round the trough
         * loaded. A trough that is whole keeps its water.
         *
         * @return whether anything had to be done
         */
        static boolean mend(ServerLevel level, TownPlanner.Trough trough) {
            var pos = trough.pos();
            boolean mended = false;
            var planned = laid(trough);
            var now = level.getBlockState(pos);
            if (!now.is(planned.getBlock()) || now.getValue(ChannelBlock.FACING) != trough.facing()) {
                level.setBlock(pos, planned, 2 | 16);
                fill(level, trough);
                mended = true;
            }
            for (int i = 1; i <= trough.fall() + 1; i++) {
                var above = level.getBlockState(pos.above(i));
                // Snow and plants may lie there; walls and water may not.
                if (!above.canBeReplaced() || !above.getFluidState().isEmpty()) {
                    mended |= level.setBlock(pos.above(i), AIR, 2);
                }
            }
            if (trough.beam() && !trough.post()) {
                mended |= level.setBlock(pos.below(), beam(trough), 2);
            } else if (trough.post()) {
                int height = 0;
                while (height < 40) {
                    var below = level.getBlockState(pos.below(height + 1));
                    if (!empty(below) && !below.is(HSBlocks.FLUME_SUPPORT.get())) {
                        break;
                    }
                    height++;
                }
                for (int i = 1; i <= height; i++) {
                    if (!level.getBlockState(pos.below(i)).is(HSBlocks.FLUME_SUPPORT.get())) {
                        level.setBlock(pos.below(i), post(trough, i, height), 2 | 16);
                        mended = true;
                    }
                }
                // Each piece takes its part from its neighbours, now that they are all there.
                for (int i = 1; mended && i <= height; i++) {
                    level.setBlock(pos.below(i), post(trough, i, height), 2 | 16);
                }
            }
            return mended;
        }

        /** Join a trough and its neighbours, once all that were cut away stand again. */
        static void settle(ServerLevel level, TownPlanner.Trough trough) {
            var pos = trough.pos();
            var state = level.getBlockState(pos);
            if (state.getBlock() instanceof ChannelBlock) {
                var joined = Block.updateFromNeighbourShapes(state, level, pos);
                level.setBlock(pos, joined, 2);
                joined.updateNeighbourShapes(level, pos, 2);
            }
        }

        private static BlockState laid(TownPlanner.Trough trough) {
            var block = trough.slope() ? HSBlocks.SLOPED_FLUMES.get(FlumeWood.SPRUCE).get() : HSBlocks.FLUMES.get(FlumeWood.SPRUCE).get();
            return ChannelBlock.laid(block.defaultBlockState(), trough.facing(), trough.from(), trough.outputs());
        }

        private static void fill(net.minecraft.world.level.LevelAccessor level, TownPlanner.Trough trough) {
            var tag = new CompoundTag();
            tag.putInt("ManualPorts", trough.ports());
            tag.putInt("DisconnectedPorts", trough.cuts());
            tag.putBoolean("Covered", trough.covered());
            tag.putFloat("TownRate", trough.rate());
            var entity = level.getBlockEntity(trough.pos());
            if (entity != null) {
                entity.loadWithComponents(tag, level.registryAccess());
            }
        }

        private static BlockState beam(TownPlanner.Trough trough) {
            return Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, trough.facing().getAxis());
        }

        /** The piece of a trestle i blocks under its trough, of so many. */
        private static BlockState post(TownPlanner.Trough trough, int i, int height) {
            var part = height == 1 ? FlumeSupportBlock.Part.SINGLE : i == 1 ? FlumeSupportBlock.Part.TOP
                : i == height ? FlumeSupportBlock.Part.BASE : FlumeSupportBlock.Part.MIDDLE;
            return HSBlocks.FLUME_SUPPORT.get().defaultBlockState().setValue(FlumeSupportBlock.PART, part)
                .setValue(FlumeSupportBlock.AXIS, trough.facing().getAxis());
        }

        /** The troughs that stand in a box, to be looked at again once nothing more is generated there. */
        List<TownPlanner.Trough> within(BoundingBox clip) {
            return troughs.stream().filter(trough -> clip.isInside(trough.pos())).toList();
        }

        /** Tell a hot river where it has to pass under a trough. A post keeps its ground. */
        void leave(TownRiver river) {
            for (var trough : troughs) {
                if (trough.post()) {
                    river.keep(trough.pos().getX(), trough.pos().getZ());
                } else {
                    river.cover(trough.pos().getX(), trough.pos().getZ(), trough.pos().getY() - (trough.beam() ? 1 : 0));
                }
            }
        }

        void openAir(BoundingBox clip, java.util.function.BiConsumer<BlockPos, Integer> column) {
            for (var trough : troughs) {
                if (clip.isInside(trough.pos())) {
                    column.accept(trough.pos().above(), Math.max(3, trough.fall() + 2));
                }
            }
        }
    }
}
