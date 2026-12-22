package net.createhotsprings.town;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import java.util.function.Supplier;
import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.river.HotRivers;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * Stands a town beside the hot river of every lake whose course has room for one: at most one in each square the rivers are planned in. It is a
 * random spread to the game, so that the locate command and maps find these towns too.
 */
public final class RiverPlacement extends RandomSpreadStructurePlacement {
    public static final DeferredRegister<StructurePlacementType<?>> TYPES =
        DeferredRegister.create(Registries.STRUCTURE_PLACEMENT, CreateHotSprings.MOD_ID);
    private static final MapCodec<RiverPlacement> CODEC = RecordCodecBuilder.mapCodec(i -> placementCodec(i).apply(i, RiverPlacement::new));
    private static final Supplier<StructurePlacementType<RiverPlacement>> TYPE = TYPES.register("hot_river", () -> () -> CODEC);

    private RiverPlacement(Vec3i offset, FrequencyReductionMethod reduction, float frequency, int salt, Optional<ExclusionZone> exclusion) {
        super(offset, reduction, frequency, salt, exclusion, HotRivers.REGION_CHUNKS, 1, RandomSpreadType.LINEAR);
    }

    @Override
    public StructurePlacementType<?> type() {
        return TYPE.get();
    }

    @Override
    public ChunkPos getPotentialStructureChunk(long seed, int x, int z) {
        int regionX = Math.floorDiv(x, HotRivers.REGION_CHUNKS);
        int regionZ = Math.floorDiv(z, HotRivers.REGION_CHUNKS);
        var server = ServerLifecycleHooks.getCurrentServer();
        var level = server == null ? null : server.overworld();
        var town = level == null || level.getSeed() != seed ? Optional.<ChunkPos>empty() : HotRivers.town(level, regionX, regionZ);
        // A chunk of the square before this one never asks for this square, so naming it means that there is no town here.
        return town.orElse(new ChunkPos(regionX * HotRivers.REGION_CHUNKS - 1, regionZ * HotRivers.REGION_CHUNKS));
    }
}
