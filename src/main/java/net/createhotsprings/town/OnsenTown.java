package net.createhotsprings.town;

import com.mojang.serialization.MapCodec;
import java.util.Optional;
import java.util.ArrayList;
import java.util.List;
import net.createhotsprings.bath.BathHygiene;
import net.createhotsprings.spring.SpringSource;
import net.createhotsprings.spring.SpringClassification;
import net.minecraft.core.Holder;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import java.util.function.Supplier;
import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.config.HSConfig;
import net.createhotsprings.spring.SpringGenerator;
import net.createhotsprings.spring.SpringRegion;
import net.createhotsprings.spring.SpringSources;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class OnsenTown extends Structure {
    public static final DeferredRegister<StructureType<?>> TYPES =
        DeferredRegister.create(Registries.STRUCTURE_TYPE, CreateHotSprings.MOD_ID);
    private static final MapCodec<OnsenTown> CODEC = simpleCodec(OnsenTown::new);
    private static final Supplier<StructureType<OnsenTown>> TYPE = TYPES.register("onsen_town", () -> () -> CODEC);

    private OnsenTown(StructureSettings settings) {
        super(settings);
    }

    @Override
    public StructureType<?> type() {
        return TYPE.get();
    }

    private static int height(GenerationContext c, int x, int z) {
        return c.chunkGenerator().getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, c.heightAccessor(), c.randomState());
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext c) {
        var chunk = c.chunkPos();
        int x = chunk.getMiddleBlockX(), z = chunk.getMiddleBlockZ();
        int y = height(c, x, z);
        int sea = c.chunkGenerator().getSeaLevel();
        if (y <= sea || y + 11 >= c.heightAccessor().getMaxBuildHeight() || y - 4 < c.heightAccessor().getMinBuildHeight()) {
            return Optional.empty();
        }
        // Mirror SpringSources.region without touching loaded chunks or saved data.
        var biome = c.biomeSource().getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(y - 1),
            QuartPos.fromBlock(z), c.randomState().sampler());
        var region = SpringRegion.of(biome).atElevation(y - 1 - sea, SpringSources.tectonic(c.registryAccess()));
        var source = SpringGenerator.generate(c.seed(), Level.OVERWORLD, chunk, region,
            SpringGenerator.geothermal(c.seed(), chunk), HSConfig.settings());
        if (source.isEmpty() || source.get().data().sourceKelvin() < 298.15f) {
            return Optional.empty();
        }
        for (int dx = -28; dx <= 28; dx += 14) {
            for (int dz = -28; dz <= 28; dz += 14) {
                int h = height(c, x + dx, z + dz);
                if (h <= sea || h < y - 3 || h > y + 5) {
                    return Optional.empty();
                }
            }
        }
        var springs = new ArrayList<SpringSource>();
        springs.add(source.get());
        int count = 1;
        for (int r = 1; r <= 5; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) {
                        continue;
                    }
                    var nearby = new ChunkPos(chunk.x + dx, chunk.z + dz);
                    int bx = nearby.getMiddleBlockX(), bz = nearby.getMiddleBlockZ();
                    int by = height(c, bx, bz) - 1;
                    var b = c.biomeSource().getNoiseBiome(QuartPos.fromBlock(bx), QuartPos.fromBlock(by),
                        QuartPos.fromBlock(bz), c.randomState().sampler());
                    var area = SpringRegion.of(b).atElevation(by - sea, SpringSources.tectonic(c.registryAccess()));
                    var candidate = SpringGenerator.generate(c.seed(), Level.OVERWORLD, nearby, area,
                        SpringGenerator.geothermal(c.seed(), nearby), HSConfig.settings());
                    if (candidate.isPresent() && candidate.get().data().sourceKelvin() >= 298.15f) {
                        count++;
                        var types = SpringClassification.of(candidate.get().data()).types();
                        if (springs.size() < 3 && springs.stream().noneMatch(s -> SpringClassification.of(s.data()).types().equals(types))) {
                            springs.add(candidate.get());
                        }
                    }
                }
            }
        }
        if (count < 5) {
            return Optional.empty();
        }
        BlockPos center = new BlockPos(x, y, z);
        Rotation rotation = null;
        int first = c.random().nextInt(4);
        for (int turn = 0; turn < 4; turn++) {
            var candidate = Rotation.values()[(first + turn) % 4];
            boolean clear = true;
            for (int distance = 32; distance <= 48; distance += 4) {
                var point = center.offset(new BlockPos(0, 0, -distance).rotate(candidate));
                int h = height(c, point.getX(), point.getZ());
                if (h < y - 3 || h > y + 6) {
                    clear = false;
                    break;
                }
            }
            if (clear) {
                rotation = candidate;
                break;
            }
        }
        if (rotation == null) {
            return Optional.empty();
        }
        var orientation = rotation;
        var lines = new ArrayList<Long>();
        double ambient = BathHygiene.ambientKelvin(biome.value().getBaseTemperature());
        for (int i = 0; i < 3; i++) {
            var water = springs.get(i < springs.size() ? i : 0).data();
            lines.add(water.chunk().toLong());
            lines.add(TownPlan.equipment(water.sourceKelvin(), ambient));
        }
        return Optional.of(new GenerationStub(center, builder -> {
            var origin = center.offset(new BlockPos(-28, -4, -48).rotate(orientation));
            var processors = Holder.direct(new StructureProcessorList(List.of(new TownPlan(lines))));
            var element = StructurePoolElement.single("create_hot_springs:onsen_town", processors)
                .apply(StructureTemplatePool.Projection.RIGID);
            var manager = c.structureTemplateManager();
            builder.addPiece(new PoolElementStructurePiece(manager, element, origin, 4, orientation,
                element.getBoundingBox(manager, origin, orientation), LiquidSettings.IGNORE_WATERLOGGING));
        }));
    }
}
