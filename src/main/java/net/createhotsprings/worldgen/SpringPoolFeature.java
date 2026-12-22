package net.createhotsprings.worldgen;

import net.createhotsprings.river.HotRivers;
import net.createhotsprings.spring.SpringGenerator;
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
            boolean lake = alpine.isPresent() && AlpinePool.placeChunk(level, chunk, alpine.get());
            // The outlet of a lake is cut through its finished shore.
            return HotRivers.generate(level, chunk) || lake;
        }
        HotRivers.thaw(level, chunk, HotRivers.plan(level.getLevel(), chunk));
        if (HotRivers.rises(level.getLevel(), chunk)) {
            return false;
        }
        if (alpine.isPresent()) {
            return false;
        }
        // Structures have already registered their references, even when their pieces have not been placed yet.
        var access = level.getChunk(chunk.x, chunk.z);
        if (access.getAllReferences().values().stream().anyMatch(refs -> !refs.isEmpty())
            || access.getAllStarts().values().stream().anyMatch(start -> start.isValid())) {
            return false;
        }
        var source = SpringSources.generated(level.getLevel(), chunk);
        if (source.isEmpty()) {
            return false;
        }
        long seed = level.getLevel().getSeed();
        // A rare artesian spring flows out of a stone well of its own, where no natural pool wells up.
        if (!source.get().exposed()) {
            if (!source.get().artesian() || !SpringGenerator.artesianWell(seed, chunk)) {
                return false;
            }
            boolean well = SpringPool.place(level, chunk, source.get().region(), context.random(), SpringPool.artesianWell());
            if (well && YunohanaDeposits.sulfurSpring(source.get().data())) {
                YunohanaDeposits.scatter(level, chunk, context.random());
            }
            return well;
        }
        boolean placed;
        if (MountainPool.mountain(source.get().region())) {
            placed = MountainPool.largeCandidate(chunk, seed) && MountainPool.placeLarge(level, chunk, source.get().region(), seed)
                || MountainPool.place(level, chunk, source.get().region(), context.random());
        } else {
            placed = SpringPool.place(level, chunk, source.get().region(), context.random());
        }
        if (placed && YunohanaDeposits.sulfurSpring(source.get().data())) {
            YunohanaDeposits.scatter(level, chunk, context.random());
        }
        return placed;
    }
}
