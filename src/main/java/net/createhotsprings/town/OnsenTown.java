package net.createhotsprings.town;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathHygiene;
import net.createhotsprings.config.HSConfig;
import net.createhotsprings.registry.HSAttachments;
import net.createhotsprings.river.HotRivers;
import net.createhotsprings.spring.SpringClassification;
import net.createhotsprings.spring.SpringGenerator;
import net.createhotsprings.spring.SpringRegion;
import net.createhotsprings.spring.SpringSource;
import net.createhotsprings.spring.SpringSources;
import net.createhotsprings.worldgen.AlpinePool;
import net.createhotsprings.worldgen.HellValley;
import net.createhotsprings.worldgen.HellValleys;
import net.createhotsprings.worldgen.MountainValleys;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * A hot spring town over a cluster of hot springs. The structure only decides where a town may stand and finds its springs; {@link TownPlanner}
 * lays it out on the ground there. The gentle town and the hillside town differ in how much the ground has to rise.
 */
public final class OnsenTown extends Structure {
    public static final DeferredRegister<StructureType<?>> TYPES =
        DeferredRegister.create(Registries.STRUCTURE_TYPE, CreateHotSprings.MOD_ID);
    private static final MapCodec<OnsenTown> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(settingsCodec(i),
        Codec.intRange(0, 256).fieldOf("least_relief").forGetter(town -> town.leastRelief),
        Codec.intRange(0, 256).fieldOf("most_relief").forGetter(town -> town.mostRelief),
        Codec.intRange(1, 121).fieldOf("least_springs").forGetter(town -> town.leastSprings),
        Codec.BOOL.optionalFieldOf("by_river", false).forGetter(town -> town.byRiver)).apply(i, OnsenTown::new));
    private static final Supplier<StructureType<OnsenTown>> TYPE = TYPES.register("onsen_town", () -> () -> CODEC);

    /** Water of at least this heat is a hot spring by law, and worth a town. */
    private static final double HOT = 298.15;
    /** Chunks around the centre in which the town looks for its springs. */
    private static final int SPRING_RANGE = 5;

    /** Difference between the highest and the lowest ground the town spreads over. */
    private final int leastRelief;
    private final int mostRelief;
    private final int leastSprings;
    /** Whether the town stands by the river of a hot spring lake, whose water it draws as well. */
    private final boolean byRiver;

    private OnsenTown(StructureSettings settings, int leastRelief, int mostRelief, int leastSprings, boolean byRiver) {
        super(settings);
        this.leastRelief = leastRelief;
        this.mostRelief = mostRelief;
        this.leastSprings = leastSprings;
        this.byRiver = byRiver;
    }

    @Override
    public StructureType<?> type() {
        return TYPE.get();
    }

    /** The level a town is planned for, or nothing where the generator belongs to none, as in the tests. */
    private static Optional<ServerLevel> level(GenerationContext c) {
        var server = ServerLifecycleHooks.getCurrentServer();
        return Optional.ofNullable(server == null ? null : server.overworld())
            .filter(level -> level.getChunkSource().getGenerator() == c.chunkGenerator() && level.getSeed() == c.seed());
    }

    /** The spring of the lake whose river the town stands by. */
    private static Optional<SpringSource> lakeSpring(ServerLevel level, ChunkPos chunk) {
        return HotRivers.plan(level, chunk).rivers().stream().filter(river -> river.head().lake().isPresent())
            .min(java.util.Comparator.comparingDouble(river -> river.course().stream()
                .mapToDouble(point -> point.distSqr(new BlockPos(chunk.getMiddleBlockX(), point.getY(), chunk.getMiddleBlockZ()))).min().orElse(0)))
            .flatMap(river -> AlpinePool.source(level, river.head().lake().orElseThrow()));
    }

    /** Two towns must not run into each other. A place by a river goes first, whether or not its town is among those kept. */
    private static boolean nearRiverTown(ServerLevel level, ChunkPos chunk) {
        int apart = 2 * (TownGrid.RADIUS / 16) + 1;
        int region = HotRivers.REGION_CHUNKS;
        for (int x = Math.floorDiv(chunk.x - apart, region); x <= Math.floorDiv(chunk.x + apart, region); x++) {
            for (int z = Math.floorDiv(chunk.z - apart, region); z <= Math.floorDiv(chunk.z + apart, region); z++) {
                if (HotRivers.town(level, x, z).filter(town -> town.getChessboardDistance(chunk) <= apart).isPresent()) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Whether the ground of a town would reach into a hell valley, which is carved after the town was planned. */
    private static boolean inHellValley(ServerLevel level, int x, int z) {
        int reach = TownGrid.RADIUS;
        if (HellValleys.middle(level, x, z, MountainValleys.REACHES + 2 * reach).isEmpty()) {
            return false;
        }
        for (int dx = -reach; dx <= reach; dx += HellValley.TILE / 2) {
            for (int dz = -reach; dz <= reach; dz += HellValley.TILE / 2) {
                if (HellValleys.at(level, x + dx, z + dz).isPresent()) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Mirrors SpringSources without touching loaded chunks or saved data. */
    private static Optional<SpringSource> hotSpring(GenerationContext c, TownTerrain ground, ChunkPos pos) {
        int x = pos.getMiddleBlockX();
        int z = pos.getMiddleBlockZ();
        int y = ground.wet(x, z) ? Math.max(ground.ground(x, z), ground.waterLine()) : ground.ground(x, z);
        var biome = c.biomeSource().getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(y), QuartPos.fromBlock(z), c.randomState().sampler());
        var region = SpringRegion.of(biome).atElevation(y - c.chunkGenerator().getSeaLevel(), SpringSources.tectonic(c.registryAccess()));
        return SpringGenerator.generate(c.seed(), Level.OVERWORLD, pos, region, SpringGenerator.geothermal(c.seed(), pos), HSConfig.settings())
            .filter(s -> s.data().sourceKelvin() >= HOT);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext c) {
        var chunk = c.chunkPos();
        // Heights are asked for at the middle of a chunk, so that the springs come out as they do in the game.
        int x = chunk.getMiddleBlockX();
        int z = chunk.getMiddleBlockZ();
        var level = level(c);
        var ground = new TownTerrain.Noise(c, x, z, Math.max(TownGrid.RADIUS, SPRING_RANGE * 16),
            level.isEmpty() ? TownStream.none() : (minX, minZ, size) -> TownStream.of(level.get(), minX, minZ, size));
        if (ground.wet(x, z) || !byRiver && hotSpring(c, ground, chunk).isEmpty()) {
            return Optional.empty();
        }
        if (level.isPresent() && inHellValley(level.get(), x, z)) {
            return Optional.empty();
        }
        // A coarse look first: most places fail here without costing more than a few heights.
        int low = Integer.MAX_VALUE;
        int high = Integer.MIN_VALUE;
        int wet = 0;
        for (int dx = -96; dx <= 96; dx += 32) {
            for (int dz = -96; dz <= 96; dz += 32) {
                int h = ground.ground(x + dx, z + dz);
                if (ground.wet(x + dx, z + dz)) {
                    h = ground.waterLine();
                    wet++;
                }
                low = Math.min(low, h);
                high = Math.max(high, h);
                if (wet > 12 || high - low > mostRelief) {
                    return Optional.empty();
                }
            }
        }
        if (high - low < leastRelief || high + 60 > c.heightAccessor().getMaxBuildHeight() || low - 20 < c.heightAccessor().getMinBuildHeight()) {
            return Optional.empty();
        }
        var springs = new ArrayList<SpringSource>();
        int count = 0;
        if (byRiver) {
            var lake = level.flatMap(overworld -> lakeSpring(overworld, chunk));
            if (lake.isEmpty()) {
                return Optional.empty();
            }
            springs.add(lake.get());
            count++;
        } else if (level.isPresent() && nearRiverTown(level.get(), chunk)) {
            return Optional.empty();
        }
        for (int r = 0; r <= SPRING_RANGE; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) {
                        continue;
                    }
                    var candidate = hotSpring(c, ground, new ChunkPos(chunk.x + dx, chunk.z + dz));
                    if (candidate.isEmpty()) {
                        continue;
                    }
                    count++;
                    var types = SpringClassification.of(candidate.get().data()).types();
                    if (springs.size() < 3 && springs.stream().noneMatch(s -> SpringClassification.of(s.data()).types().equals(types))) {
                        springs.add(candidate.get());
                    }
                }
            }
        }
        if (count < leastSprings) {
            return Optional.empty();
        }
        int y = ground.ground(x, z);
        return Optional.of(new GenerationStub(new BlockPos(x, y, z), builder -> {
            java.util.function.ToDoubleFunction<BlockPos> ambient = at -> BathHygiene.ambientKelvin(c.biomeSource().getNoiseBiome(
                QuartPos.fromBlock(at.getX()), QuartPos.fromBlock(at.getY()), QuartPos.fromBlock(at.getZ()), c.randomState().sampler()).value()
                .getBaseTemperature());
            var lines = springs.stream().map(s -> new TownPlanner.Spring(s.data().chunk().toLong(), s.data().sourceKelvin())).toList();
            var town = TownPlanner.plan(ground, x, z, lines, ambient, c.random());
            if (town != null) {
                TownPieces.assemble(town, lines, c.structureTemplateManager(), builder::addPiece);
            }
        }));
    }

    // Trees grow after the town is built, and a neighbouring chunk can still send branches or a forest boulder over its edge.
    // Record the open air above streets and plots, to be cleared of those once the chunk is finished.
    @Override
    public void afterPlace(WorldGenLevel level, StructureManager manager, ChunkGenerator generator,
            RandomSource random, BoundingBox clip, ChunkPos pos, PiecesContainer pieces) {
        var chunk = level.getChunk(pos.x, pos.z);
        var air = chunk.getData(HSAttachments.TOWN_AIR);
        for (var piece : pieces.pieces()) {
            if (!piece.getBoundingBox().intersects(clip.minX(), clip.minZ(), clip.maxX(), clip.maxZ())) {
                continue;
            }
            java.util.function.BiConsumer<BlockPos, Integer> column = (from, height) -> {
                for (int i = 0; i < height; i++) {
                    var p = from.above(i);
                    if (chunk.getBlockState(p).isAir()) {
                        air.set(((p.getY() - level.getMinBuildHeight()) << 8) | ((p.getZ() & 15) << 4) | (p.getX() & 15));
                    }
                }
            };
            if (piece instanceof TownPieces.Ground ground) {
                ground.openAir(level, clip, column);
            } else if (piece instanceof TownPieces.Flumes flumes) {
                flumes.openAir(clip, column);
                // Structures placed after the town, of this game or of other mods, may cut through them.
                TownRepair.record(chunk, flumes.within(clip));
            }
        }
    }

    private static boolean cap(BlockState state) {
        return state.is(Blocks.RED_MUSHROOM_BLOCK) || state.is(Blocks.BROWN_MUSHROOM_BLOCK);
    }

    public static void finishTerrain(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        var chunk = event.getChunk();
        TownRepair.loaded(level, chunk);
        if (!event.isNewChunk()) {
            return;
        }
        TownTrees.arrived(level, chunk.getPos());
        if (!chunk.hasData(HSAttachments.TOWN_AIR)) {
            return;
        }
        var air = chunk.removeData(HSAttachments.TOWN_AIR);
        if (air == null) {
            return;
        }
        var pos = chunk.getPos();
        var server = level.getServer();
        // Never query neighbors during ChunkEvent.Load, or request missing chunks.
        server.tell(new TickTask(server.getTickCount(), () -> {
            if (level.getChunkSource().getChunkNow(pos.x, pos.z) != chunk) {
                return;
            }
            var p = new BlockPos.MutableBlockPos();
            var cut = new ArrayList<BlockPos>();
            for (int i = air.nextSetBit(0); i >= 0; i = air.nextSetBit(i + 1)) {
                p.set(pos.getMinBlockX() + (i & 15), level.getMinBuildHeight() + (i >> 8),
                    pos.getMinBlockZ() + ((i >> 4) & 15));
                var state = chunk.getBlockState(p);
                boolean stem = state.is(Blocks.MUSHROOM_STEM);
                if (stem || state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS) || state.is(Blocks.MOSSY_COBBLESTONE)
                        || state.is(Blocks.VINE) || state.is(Blocks.BAMBOO) || cap(state)) {
                    level.setBlock(p, Blocks.AIR.defaultBlockState(), 2 | 16);
                    cut.add(p.immutable());
                }
                if (stem || state.is(BlockTags.LOGS)) {
                    // Trees turn the grass below them to dirt.
                    var below = p.below();
                    if (level.getBlockState(below).is(Blocks.DIRT)) {
                        level.setBlock(below, Blocks.GRASS_BLOCK.defaultBlockState(), 2 | 16);
                    }
                }
            }
            TownTrees.tidy(level, pos, cut);
        }));
    }
}
