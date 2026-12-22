package net.createhotsprings.worldgen;

import com.mojang.logging.LogUtils;

import net.createhotsprings.config.HSConfig;
import net.createhotsprings.spring.SpringGenerator;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import org.slf4j.Logger;

/** Puts hot springs into the caves of a few chunks (see {@link CaveSpring}), once everything else in the chunk stands. */
public final class CaveSpringFeature extends Feature<NoneFeatureConfiguration> {
    private static final Logger LOG = LogUtils.getLogger();

    public CaveSpringFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        var level = context.level();
        if (level.getLevel().dimension() != Level.OVERWORLD) {
            return false;
        }
        var chunk = level instanceof WorldGenRegion region ? region.getCenter() : new ChunkPos(context.origin());
        long seed = level.getLevel().getSeed();
        var settings = HSConfig.settings();
        // The sea first, then the largest: a chunk gets one spring at most.
        for (var kind : new CaveSpring.Kind[] {CaveSpring.Kind.SEA, CaveSpring.Kind.LAKE, CaveSpring.Kind.POOL}) {
            if (!SpringGenerator.caveCandidate(seed, chunk, kind.region, kind.spacing, settings)) {
                continue;
            }
            var random = RandomSource.create(seed ^ chunk.toLong() * 0x2545F4914F6CDD1DL ^ kind.ordinal());
            var made = CaveSpring.place(level, chunk, kind, random);
            if (made.isPresent()) {
                LOG.debug("Cave spring {}", made.get());
                return true;
            }
        }
        return false;
    }
}
