package net.createhotsprings.worldgen;

import net.createhotsprings.bath.MineralMix;
import net.createhotsprings.river.HotRivers;
import net.createhotsprings.spring.SpringClassification;
import net.createhotsprings.spring.SpringGenerator;
import net.createhotsprings.spring.SpringRegion;
import net.createhotsprings.spring.SpringSources;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/**
 * Digs a natural pool over a chunk's hot spring when the seed has it well up at the surface (DESIGN.md 3.4). It runs once per chunk, after the
 * trees, and looks the spring up afresh rather than through the level's saved data, which the world generator's threads must not touch.
 */
public class SpringPoolFeature extends Feature<NoneFeatureConfiguration> {
    private final boolean alpineStage;

    public SpringPoolFeature(boolean alpineStage) {
        super(NoneFeatureConfiguration.CODEC);
        this.alpineStage = alpineStage;
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        var level = context.level();
        var chunk = new ChunkPos(context.origin());
        var alpine = AlpinePool.covering(level.getLevel(), chunk);
        // Excavate before vegetation so trees cannot grow across the future shoreline.
        if (alpineStage) {
            boolean valley = HellValleys.generate(level, chunk);
            boolean lake = alpine.isPresent() && AlpinePool.placeChunk(level, chunk, alpine.get());
            // The outlet of a lake is cut through its finished shore.
            return HotRivers.generate(level, chunk) || lake || valley;
        }
        HotRivers.thaw(level, chunk, HotRivers.plan(level.getLevel(), chunk));
        if (HotRivers.rises(level.getLevel(), chunk)) {
            alpine.ifPresent(lake -> AlpinePool.deposits(level, chunk, lake));
            return false;
        }
        if (alpine.isPresent()) {
            AlpinePool.deposits(level, chunk, alpine.get());
            return false;
        }
        // Structures have already registered their references, even when their pieces have not been placed yet.
        var access = level.getChunk(chunk.x, chunk.z);
        if (access.getAllReferences().values().stream().anyMatch(refs -> !refs.isEmpty())
            || access.getAllStarts().values().stream().anyMatch(start -> start.isValid())) {
            return false;
        }
        var source = SpringSources.generated(level.getLevel(), chunk);
        // The ponds of a hell valley are part of its plan.
        if (source.isEmpty() || source.get().region() == SpringRegion.HELL_VALLEY) {
            return false;
        }
        long seed = level.getLevel().getSeed();
        boolean placed;
        if (!source.get().exposed()) {
            boolean cold = SpringClassification.Temperature.of(source.get().data().sourceKelvin()) == SpringClassification.Temperature.COLD;
            // A rare artesian spring is thrown up out of a pool of its own, where no other natural pool wells up.
            placed = source.get().artesian() && !cold && SpringGenerator.spoutingPool(seed, chunk)
                && SpoutingPool.place(level, chunk, source.get().region(), context.random()).isPresent();
        } else if (MountainPool.mountain(source.get().region())) {
            placed = MountainPool.largeCandidate(chunk, seed) && MountainPool.placeLarge(level, chunk, source.get().region(), seed)
                || MountainPool.place(level, chunk, source.get().region(), context.random());
        } else {
            placed = SpringPool.place(level, chunk, source.get().region(), context.random());
        }
        if (placed) {
            YunohanaDeposits.scatter(level, chunk, context.random(), MineralMix.of(source.get().data()));
        }
        return placed;
    }
}
