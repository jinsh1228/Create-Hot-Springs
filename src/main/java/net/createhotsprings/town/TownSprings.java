package net.createhotsprings.town;

import java.util.HashSet;
import java.util.Set;
import net.createhotsprings.spring.SpringClassification;
import net.createhotsprings.spring.SpringSources;
import net.createhotsprings.spring.SpringType;
import net.minecraft.world.level.ChunkPos;

/** Select the same intakes for both wings, independent of template rotation and chunk load order. */
public final class TownSprings {
    private TownSprings() {
    }

    public static ChunkPos select(SpringSources sources, ChunkPos center, int index) {
        if (index < 1 || index > 2) {
            return center;
        }
        Set<Set<SpringType>> used = new HashSet<>();
        sources.source(center).ifPresent(s -> used.add(SpringClassification.of(s.data()).types()));
        // SpringSources uses noise heights, never loads the surrounding terrain.
        for (int radius = 1; radius <= 5; radius++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) {
                        continue;
                    }
                    var pos = new ChunkPos(center.x + dx, center.z + dz);
                    var spring = sources.source(pos);
                    if (spring.isPresent() && spring.get().data().sourceKelvin() >= 298.15f
                            && used.add(SpringClassification.of(spring.get().data()).types()) && --index == 0) {
                        return pos;
                    }
                }
            }
        }
        return center;
    }
}
