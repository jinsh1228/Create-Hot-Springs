package net.createhotsprings.client;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;

/**
 * Stamps sections and chunks of the client level whenever a block in them changes or a chunk arrives or leaves, so that room surveys, surface scans
 * and fogged panes need not poll unchanged blocks.
 */
public final class ClientBlocks {
    private static final Long2IntOpenHashMap SECTIONS = new Long2IntOpenHashMap();
    private static final Long2IntOpenHashMap CHUNKS = new Long2IntOpenHashMap();
    private static ClientLevel tracked;
    private static int generation = 1;

    private ClientBlocks() {
    }

    private static boolean sync(ClientLevel world) {
        if (world == null || world != Minecraft.getInstance().level) {
            return false;
        }
        if (tracked != world) {
            tracked = world;
            SECTIONS.clear();
            CHUNKS.clear();
            generation++;
        }
        return true;
    }

    public static void changed(ClientLevel world, BlockPos pos) {
        if (!sync(world)) {
            return;
        }
        int now = ++generation;
        SECTIONS.put(SectionPos.asLong(pos), now);
        long chunk = ChunkPos.asLong(pos);
        CHUNKS.put(chunk, now);
        WaterfallSounds.changed(chunk);
    }

    static void chunk(ChunkEvent event) {
        if (!(event.getLevel() instanceof ClientLevel world) || !sync(world)) {
            return;
        }
        int now = ++generation;
        var pos = event.getChunk().getPos();
        CHUNKS.put(pos.toLong(), now);
        for (int y = world.getMinSection(); y < world.getMaxSection(); y++) {
            SECTIONS.put(SectionPos.asLong(pos.x, y, pos.z), now);
        }
    }

    static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        tracked = null;
        SECTIONS.clear();
        CHUNKS.clear();
        generation++;
    }

    static int generation() {
        sync(Minecraft.getInstance().level);
        return generation;
    }

    static int chunkStamp(long chunkKey) {
        sync(Minecraft.getInstance().level);
        return CHUNKS.get(chunkKey);
    }

    static int areaStamp(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        sync(Minecraft.getInstance().level);
        int latest = 0;
        int sx0 = SectionPos.blockToSectionCoord(minX);
        int sy0 = SectionPos.blockToSectionCoord(minY);
        int sz0 = SectionPos.blockToSectionCoord(minZ);
        int sx1 = SectionPos.blockToSectionCoord(maxX);
        int sy1 = SectionPos.blockToSectionCoord(maxY);
        int sz1 = SectionPos.blockToSectionCoord(maxZ);
        for (int sx = sx0; sx <= sx1; sx++) {
            for (int sz = sz0; sz <= sz1; sz++) {
                for (int sy = sy0; sy <= sy1; sy++) {
                    int stamp = SECTIONS.get(SectionPos.asLong(sx, sy, sz));
                    if (stamp > latest) {
                        latest = stamp;
                    }
                }
            }
        }
        return latest;
    }
}
