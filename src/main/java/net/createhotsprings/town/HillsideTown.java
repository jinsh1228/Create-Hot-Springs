package net.createhotsprings.town;

import com.mojang.serialization.MapCodec;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathHygiene;
import net.createhotsprings.config.HSConfig;
import net.createhotsprings.registry.HSAttachments;
import net.createhotsprings.spring.SpringGenerator;
import net.createhotsprings.spring.SpringRegion;
import net.createhotsprings.spring.SpringSource;
import net.createhotsprings.spring.SpringSources;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import net.neoforged.neoforge.event.level.ChunkEvent;

/** Fit five terraces to an inland slope without accessing neighboring chunks. */
public final class HillsideTown extends Structure {
    static final MapCodec<HillsideTown> CODEC = simpleCodec(HillsideTown::new);

    private HillsideTown(StructureSettings settings) {
        super(settings);
    }

    @Override
    public StructureType<?> type() {
        return OnsenTown.hillsideType();
    }

    public static BlockPos tileOrigin(BlockPos center, int tx, int tz, Rotation rotation) {
        return center.offset(new BlockPos(tx * 32 - 64, (2 - tz) * 12 - 24, tz * 32 - 80).rotate(rotation));
    }

    private static HillBorder border(GenerationContext c, BlockPos origin, Rotation rotation, int tx, int tz) {
        if (tx > 0 && tx < 3 && tz > 0 && tz < 4) {
            return null;
        }
        var tops = new ArrayList<Integer>(1024);
        var heights = new java.util.HashMap<BlockPos, Integer>();
        for (int x = 0; x < 32; x++) {
            for (int z = 0; z < 32; z++) {
                int u = tx * 32 + x, v = tz * 32 + z;
                if (v >= 148 && Math.abs(u - 64) <= 4) {
                    var outside = origin.offset(new BlockPos(64 - tx * 32, 0, 32).rotate(rotation));
                    int rise = heights.computeIfAbsent(outside, p -> height(c, p) - origin.getY() - 1) - 23;
                    tops.add(HillBorder.approach(rise, v - 148));
                    continue;
                }
                int edge = Math.min(u, 127 - u);
                int end = Math.min(v, 159 - v);
                int width = v < 80 ? 4 : 3;
                if (edge >= 6 && (end >= width || Math.abs(u - 64) <= 9)) {
                    tops.add(-1);
                    continue;
                }
                int sx = edge < 6 ? (u < 64 ? -1 : 32) : x / 4 * 4;
                int sz = end < width ? (v < 80 ? -1 : 32) : z / 4 * 4;
                var sample = origin.offset(new BlockPos(sx, 0, sz).rotate(rotation));
                int ground = heights.computeIfAbsent(sample, p -> height(c, p) - origin.getY() - 1);
                double weight = Math.min(edge / 6.0, end / (double) width);
                tops.add(Math.clamp(Math.round(ground + (23 - ground) * weight), 1, 48));
            }
        }
        return new HillBorder(tops);
    }

    private static int height(GenerationContext c, BlockPos pos) {
        return c.chunkGenerator().getBaseHeight(pos.getX(), pos.getZ(), Heightmap.Types.WORLD_SURFACE_WG,
            c.heightAccessor(), c.randomState());
    }

    private static Optional<SpringSource> hotSpring(GenerationContext c, ChunkPos pos) {
        var mid = pos.getMiddleBlockPosition(0);
        int y = height(c, mid) - 1;
        var biome = c.biomeSource().getNoiseBiome(QuartPos.fromBlock(mid.getX()), QuartPos.fromBlock(y),
            QuartPos.fromBlock(mid.getZ()), c.randomState().sampler());
        var region = SpringRegion.of(biome).atElevation(y - c.chunkGenerator().getSeaLevel(), SpringSources.tectonic(c.registryAccess()));
        return SpringGenerator.generate(c.seed(), Level.OVERWORLD, pos, region,
            SpringGenerator.geothermal(c.seed(), pos), HSConfig.settings()).filter(s -> s.data().sourceKelvin() >= 298.15f);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext c) {
        var chunk = c.chunkPos();
        int sea = c.chunkGenerator().getSeaLevel();
        var mid = chunk.getMiddleBlockPosition(0);
        int h = height(c, mid);
        if (h < sea + 14 || h + 52 >= c.heightAccessor().getMaxBuildHeight()) {
            return Optional.empty();
        }
        int best = 0;
        Rotation orientation = Rotation.NONE;
        for (var rotation : Rotation.values()) {
            int top = height(c, mid.offset(new BlockPos(0, 0, -68).rotate(rotation)));
            int base = height(c, mid.offset(new BlockPos(0, 0, 68).rotate(rotation)));
            if (base > sea && top >= sea + 43 && top - base > best && top - base <= 68) {
                best = top - base;
                orientation = rotation;
            }
        }
        if (best < 32) {
            return Optional.empty();
        }
        final Rotation uphill = orientation;
        // Intersect the allowable heights for every terrace, retaining solid rock below
        // and enough clear space above roofs. Reject cliffs crossing the stair axis.
        int lower = Math.max(sea + 25, h - 14);
        int upper = Math.min(c.heightAccessor().getMaxBuildHeight() - 64, h + 14);
        int entrance = height(c, mid.offset(new BlockPos(0, 0, 80).rotate(uphill))) + 24;
        lower = Math.max(lower, entrance - 12);
        upper = Math.min(upper, entrance + 12);
        int sum = 0;
        int count = 0;
        for (int tz = 0; tz < 5; tz++) {
            int rise = (2 - tz) * 12;
            for (int x = -64; x <= 64; x += 16) {
                for (int dz : new int[]{0, 16, 31}) {
                    var sample = mid.offset(new BlockPos(Math.min(x, 63), 0, tz * 32 - 80 + dz).rotate(uphill));
                    int ground = height(c, sample);
                    int datum = ground - rise;
                    lower = Math.max(lower, datum - 22);
                    upper = Math.min(upper, datum + 19);
                    if (ground <= sea || lower > upper) {
                        return Optional.empty();
                    }
                    sum += datum;
                    count++;
                }
            }
        }
        var springs = new ArrayList<SpringSource>();
        for (int r = 0; r <= 5 && springs.size() < 3; r++) {
            for (int dx = -r; dx <= r && springs.size() < 3; dx++) {
                for (int dz = -r; dz <= r && springs.size() < 3; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) == r) {
                        hotSpring(c, new ChunkPos(chunk.x + dx, chunk.z + dz)).ifPresent(springs::add);
                    }
                }
            }
        }
        if (springs.isEmpty()) {
            return Optional.empty();
        }
        var center = mid.atY(Math.clamp(Math.round((float) sum / count), lower, upper));
        var biome = c.biomeSource().getNoiseBiome(QuartPos.fromBlock(center.getX()), QuartPos.fromBlock(h - 1),
            QuartPos.fromBlock(center.getZ()), c.randomState().sampler());
        var lines = new ArrayList<Long>();
        double ambient = BathHygiene.ambientKelvin(biome.value().getBaseTemperature());
        for (int i = 0; i < 3; i++) {
            var water = springs.get(i < springs.size() ? i : 0).data();
            lines.add(water.chunk().toLong());
            lines.add(TownPlan.equipment(water.sourceKelvin(), ambient));
        }
        return Optional.of(new GenerationStub(center, builder -> {
            var plan = new TownPlan(lines);
            var manager = c.structureTemplateManager();
            // Vanilla clips each pool element to the chunk being decorated. All coordinates
            // use the same pivot and uphill, so neighboring tiles meet without overlap.
            for (int tx = 0; tx < 4; tx++) {
                for (int tz = 0; tz < 5; tz++) {
                    var origin = tileOrigin(center, tx, tz, uphill);
                    var border = border(c, origin, uphill, tx, tz);
                    var processors = Holder.direct(new StructureProcessorList(
                        border == null ? List.of(plan) : List.of(plan, border)));
                    var element = StructurePoolElement.single(CreateHotSprings.MOD_ID + ":hillside_town/" + tx + "_" + tz, processors)
                        .apply(StructureTemplatePool.Projection.RIGID);
                    builder.addPiece(new PoolElementStructurePiece(manager, element, origin, 24, uphill,
                        element.getBoundingBox(manager, origin, uphill), LiquidSettings.IGNORE_WATERLOGGING));
                }
            }
        }));
    }

    // A neighboring chunk can still grow a tree or place a forest boulder across
    // the border after this piece is finished. Record only the original air.
    @Override
    public void afterPlace(WorldGenLevel level, StructureManager manager, ChunkGenerator generator,
            RandomSource random, BoundingBox clip, ChunkPos pos, PiecesContainer pieces) {
        var chunk = level.getChunk(pos.x, pos.z);
        var air = chunk.getData(HSAttachments.TOWN_AIR);
        // The entrance meets natural terrain in the same chunk as the final
        // stair. Keep a short opening through low branches beyond the paving.
        var first = (PoolElementStructurePiece) pieces.pieces().getFirst();
        var rotation = first.getRotation();
        var foot = first.getPosition().offset(new BlockPos(64, -24, 80).rotate(rotation));
        for (int x = -2; x <= 2; x++) {
            for (int z = 80; z <= 83; z++) {
                var outside = foot.offset(new BlockPos(x, 0, z).rotate(rotation));
                if (!clip.isInside(outside)) {
                    continue;
                }
                for (int y = -12; y <= 39; y++) {
                    var p = outside.above(y);
                    if (chunk.getBlockState(p).is(Blocks.MOSSY_COBBLESTONE)) {
                        continue;
                    }
                    air.set(((p.getY() - level.getMinBuildHeight()) << 8) | ((p.getZ() & 15) << 4) | (p.getX() & 15));
                }
            }
        }
        for (var piece : pieces.pieces()) {
            var box = piece.getBoundingBox();
            if (!box.intersects(clip)) {
                continue;
            }
            for (var p : BlockPos.betweenClosed(Math.max(box.minX(), clip.minX()), box.minY(),
                    Math.max(box.minZ(), clip.minZ()), Math.min(box.maxX(), clip.maxX()), box.maxY(),
                    Math.min(box.maxZ(), clip.maxZ()))) {
                if (chunk.getBlockState(p).isAir()) {
                    air.set(((p.getY() - level.getMinBuildHeight()) << 8) | ((p.getZ() & 15) << 4) | (p.getX() & 15));
                }
            }
        }
    }

    public static void finishTerrain(ChunkEvent.Load event) {
        if (!event.isNewChunk() || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        var chunk = event.getChunk();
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
            for (int i = air.nextSetBit(0); i >= 0; i = air.nextSetBit(i + 1)) {
                p.set(pos.getMinBlockX() + (i & 15), level.getMinBuildHeight() + (i >> 8),
                    pos.getMinBlockZ() + ((i >> 4) & 15));
                var state = chunk.getBlockState(p);
                if (state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS) || state.is(Blocks.MOSSY_COBBLESTONE)) {
                    level.setBlock(p, Blocks.AIR.defaultBlockState(), 2 | 16);
                }
            }
        }));
    }
}
