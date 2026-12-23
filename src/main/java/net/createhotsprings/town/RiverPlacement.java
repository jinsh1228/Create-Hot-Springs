package net.createhotsprings.town;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.createhotsprings.river.HotRivers;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * Stands a town beside the hot rivers of lakes whose course has room for one: at most one in each square the rivers are planned in, and only in the
 * share {@code frequency} of the squares. It is a random spread to the game, so that the locate command and maps find these towns too.
 */
public final class RiverPlacement extends RandomSpreadStructurePlacement {
    static final MapCodec<RiverPlacement> CODEC = RecordCodecBuilder.mapCodec(i -> placementCodec(i).apply(i, RiverPlacement::new));

    /** Chunks between the middles of two towns, as many as other towns keep. */
    private static final int APART = 29;

    private RiverPlacement(Vec3i offset, FrequencyReductionMethod reduction, float frequency, int salt, Optional<ExclusionZone> exclusion) {
        super(offset, reduction, frequency, salt, exclusion, HotRivers.REGION_CHUNKS, 1, RandomSpreadType.LINEAR);
    }

    /**
     * The share is drawn for whole squares already. Of two towns close to each other only one is kept, and the chunk that stands for no town is
     * turned away here, so that the locate command passes over it.
     */
    @Override
    public boolean applyAdditionalChunkRestrictions(int x, int z, long seed) {
        var chunk = new ChunkPos(x, z);
        if (!getPotentialStructureChunk(seed, x, z).equals(chunk)) {
            return false;
        }
        int regionX = Math.floorDiv(x, HotRivers.REGION_CHUNKS);
        int regionZ = Math.floorDiv(z, HotRivers.REGION_CHUNKS);
        double roll = TownPlacement.roll(seed, salt(), regionX, regionZ);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (TownPlacement.roll(seed, salt(), regionX + dx, regionZ + dz) < roll
                    && town(seed, regionX + dx, regionZ + dz).filter(other -> other.getChessboardDistance(chunk) < APART).isPresent()) {
                    return false;
                }
            }
        }
        return true;
    }

    @Override
    public StructurePlacementType<?> type() {
        return TownPlacement.BY_RIVER.get();
    }

    @Override
    public ChunkPos getPotentialStructureChunk(long seed, int x, int z) {
        int regionX = Math.floorDiv(x, HotRivers.REGION_CHUNKS);
        int regionZ = Math.floorDiv(z, HotRivers.REGION_CHUNKS);
        // A chunk of the square before this one never asks for this square, so naming it means that there is no town here.
        return town(seed, regionX, regionZ).orElse(new ChunkPos(regionX * HotRivers.REGION_CHUNKS - 1, regionZ * HotRivers.REGION_CHUNKS));
    }

    /** The place for a town in a square that is drawn. The draw comes first, as it costs nothing next to working out the rivers. */
    private Optional<ChunkPos> town(long seed, int regionX, int regionZ) {
        var server = ServerLifecycleHooks.getCurrentServer();
        var level = server == null ? null : server.overworld();
        return level != null && level.getSeed() == seed && TownPlacement.roll(seed, salt(), regionX, regionZ) < frequency()
            ? HotRivers.town(level, regionX, regionZ) : Optional.empty();
    }
}
