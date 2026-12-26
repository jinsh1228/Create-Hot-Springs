package net.createhotsprings.town;

import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.createhotsprings.registry.HSAttachments;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.slf4j.Logger;

/**
 * Lays the troughs of a town again where something generated after it, such as a structure of another mod, cut through them. A chunk is looked
 * at once every chunk round it is there: by then nothing more is generated into it. Never asks for a chunk that is not loaded.
 */
public final class TownRepair {
    private static final Logger LOG = LogUtils.getLogger();
    /** Chunks that wait for a neighbour. Only used on the server thread. */
    private static final Map<ServerLevel, Set<Long>> WAITING = new WeakHashMap<>();

    private TownRepair() { }

    /** Keep with a chunk what the town laid there. */
    static void record(ChunkAccess chunk, List<TownPlanner.Trough> troughs) {
        if (troughs.isEmpty()) {
            return;
        }
        var all = new ArrayList<>(chunk.getData(HSAttachments.TOWN_TROUGHS));
        troughs.forEach(trough -> all.add(TownPieces.Flumes.write(trough)));
        chunk.setData(HSAttachments.TOWN_TROUGHS, all);
    }

    /** A chunk is loaded: it, or one beside it, may now have all of its neighbours. */
    static void loaded(ServerLevel level, ChunkAccess chunk) {
        var pos = chunk.getPos();
        if (chunk.hasData(HSAttachments.TOWN_TROUGHS)) {
            WAITING.computeIfAbsent(level, key -> new HashSet<>()).add(pos.toLong());
        }
        var waiting = WAITING.get(level);
        if (waiting == null || waiting.isEmpty()) {
            return;
        }
        var server = level.getServer();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                var near = new ChunkPos(pos.x + dx, pos.z + dz);
                if (waiting.contains(near.toLong())) {
                    // Nothing is changed or looked up during the event.
                    server.tell(new TickTask(server.getTickCount(), () -> look(level, near)));
                }
            }
        }
    }

    private static void look(ServerLevel level, ChunkPos pos) {
        var waiting = WAITING.get(level);
        if (waiting == null || !waiting.contains(pos.toLong())) {
            return;
        }
        var chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
        if (chunk == null) {
            // What it keeps brings it back when it is loaded again.
            waiting.remove(pos.toLong());
            return;
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (level.getChunkSource().getChunkNow(pos.x + dx, pos.z + dz) == null) {
                    return;
                }
            }
        }
        waiting.remove(pos.toLong());
        var kept = chunk.removeData(HSAttachments.TOWN_TROUGHS);
        if (kept == null) {
            return;
        }
        chunk.setUnsaved(true);
        int mended = mend(level, kept.stream().map(TownPieces.Flumes::read).toList());
        if (mended > 0) {
            var structures = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
            LOG.info("Laid {} town troughs again in chunk {}; structures there: {}", mended, pos,
                chunk.getAllReferences().keySet().stream().map(structures::getKey).toList());
        }
    }

    /** Lay again what was cut from these troughs. The chunks round them must be loaded. Returns how many needed it. */
    public static int mend(ServerLevel level, List<TownPlanner.Trough> troughs) {
        int mended = 0;
        for (var trough : troughs) {
            mended += TownPieces.Flumes.mend(level, trough) ? 1 : 0;
        }
        if (mended > 0) {
            troughs.forEach(trough -> TownPieces.Flumes.settle(level, trough));
        }
        return mended;
    }
}
