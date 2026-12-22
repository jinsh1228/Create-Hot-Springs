package net.createhotsprings.bath;

import java.util.ArrayDeque;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * Pools that are in sight but do not tick, as where the view reaches farther than the simulation. A new one would stand empty beside its river
 * until somebody came near, so it gets its first water from here.
 */
public final class FarVents {
    private static final int INTERVAL = 5;
    /** Pools looked at in one turn. A great lake takes the longest. */
    private static final int LOOKS = 2;
    /** Pools asked in one turn whether they still wait. */
    private static final int ASKED = 32;
    /** Ticks until a pool whose surroundings were not there yet is looked at again. */
    private static final int LOOK_AGAIN = 100;

    private static final Map<ServerLevel, ArrayDeque<Waiting>> WAITING = new WeakHashMap<>();

    private record Waiting(BlockPos pos, long from) { }

    private FarVents() { }

    static void await(ServerLevel level, BlockPos vent) {
        WAITING.computeIfAbsent(level, l -> new ArrayDeque<>()).addLast(new Waiting(vent.immutable(), 0));
    }

    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.getGameTime() % INTERVAL != 0) {
            return;
        }
        var queue = WAITING.get(level);
        if (queue == null) {
            return;
        }
        long now = level.getGameTime();
        int looks = 0;
        for (int asked = Math.min(ASKED, queue.size()); asked > 0 && looks < LOOKS; asked--) {
            var next = queue.removeFirst();
            // One whose chunk is gone comes back with it.
            if (!level.hasChunkAt(next.pos()) || !(level.getBlockEntity(next.pos()) instanceof BathSpoutBlockEntity vent) || !vent.awaitsWater()) {
                continue;
            }
            // Near ones fill by themselves, unless they are left behind before.
            if (now >= next.from() && !level.shouldTickBlocksAt(next.pos())) {
                looks++;
                vent.fillFromAfar(level);
                next = new Waiting(next.pos(), now + LOOK_AGAIN);
            }
            if (vent.awaitsWater()) {
                queue.addLast(next);
            }
        }
        if (queue.isEmpty()) {
            WAITING.remove(level);
        }
    }
}
