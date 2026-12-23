package net.createhotsprings.town;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import java.util.function.Supplier;
import net.createhotsprings.CreateHotSprings;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.RandomSupport;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * A random spread that keeps a site only where its number is the lowest of all within {@code apart} squares of the spread, so that towns are rare
 * and never stand side by side. Leaving the sites where they are, instead of spreading them wider, keeps new towns from running into those an
 * older world already has.
 */
public final class TownPlacement extends RandomSpreadStructurePlacement {
    public static final DeferredRegister<StructurePlacementType<?>> TYPES =
        DeferredRegister.create(Registries.STRUCTURE_PLACEMENT, CreateHotSprings.MOD_ID);
    private static final MapCodec<TownPlacement> CODEC = RecordCodecBuilder.<TownPlacement>mapCodec(i -> placementCodec(i).and(i.group(
        Codec.intRange(1, 4096).fieldOf("spacing").forGetter(TownPlacement::spacing),
        Codec.intRange(0, 4095).fieldOf("separation").forGetter(TownPlacement::separation),
        Codec.intRange(0, 8).fieldOf("apart").forGetter(placement -> placement.apart))).apply(i, TownPlacement::new))
        .validate(placement -> placement.spacing() > placement.separation() ? DataResult.success(placement)
            : DataResult.error(() -> "Spacing has to be larger than separation"));
    private static final Supplier<StructurePlacementType<TownPlacement>> TYPE = TYPES.register("town", () -> () -> CODEC);
    static final Supplier<StructurePlacementType<RiverPlacement>> BY_RIVER =
        TYPES.register("hot_river", () -> () -> RiverPlacement.CODEC);
    /** Any number would do. With this one the towns that the documentation leads to are among those kept. */
    private static final long DRAW = 155517;

    private final int apart;

    private TownPlacement(Vec3i offset, FrequencyReductionMethod reduction, float frequency, int salt, Optional<ExclusionZone> exclusion,
        int spacing, int separation, int apart) {
        super(offset, reduction, frequency, salt, exclusion, spacing, separation, RandomSpreadType.LINEAR);
        this.apart = apart;
    }

    /**
     * A number from 0 to 1 for a site. The game's own draw for {@code frequency} takes the salt and the coordinates in the wrong order, which
     * keeps or drops whole rows of sites from north to south; here every site is drawn by itself.
     */
    static double roll(long seed, int salt, int x, int z) {
        long roll = RandomSupport.mixStafford13(RandomSupport.mixStafford13(seed + DRAW + salt) ^ ChunkPos.asLong(x, z));
        return (roll >>> 40) * 0x1p-24;
    }

    @Override
    public boolean applyAdditionalChunkRestrictions(int x, int z, long seed) {
        double roll = roll(seed, salt(), x, z);
        if (roll >= frequency()) {
            return false;
        }
        for (int dx = -apart; dx <= apart; dx++) {
            for (int dz = -apart; dz <= apart; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                var other = getPotentialStructureChunk(seed, x + dx * spacing(), z + dz * spacing());
                if (roll(seed, salt(), other.x, other.z) <= roll) {
                    return false;
                }
            }
        }
        return true;
    }

    @Override
    public StructurePlacementType<?> type() {
        return TYPE.get();
    }
}
