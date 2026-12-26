package net.createhotsprings.client;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.createhotsprings.flow.ChannelEffects;
import net.createhotsprings.network.PaneSketchPayload;
import net.createhotsprings.network.SteamPayload;
import net.createhotsprings.spring.SteamSurface;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;

/** Draws wisps of steam from a few fixed spots on the surface of each steaming chunk near the player. */
public final class SteamParticles {
    /** Chunks from the player's within which steam is drawn. */
    private static final int RANGE = 4;
    /** Spots per chunk the steam rises from. */
    private static final int SPOTS = 3;
    /** Chance per spot per tick of a wisp. */
    private static final float CHANCE = 0.16f;
    /** Puffs in one wisp. */
    private static final int PUFFS = 4;

    private static final class CachedChunk {
        int stamp = -1;
        final int[] x = new int[SPOTS];
        final int[] y = new int[SPOTS];
        final int[] z = new int[SPOTS];
        final byte[] puffs = new byte[SPOTS];
    }

    private static final Long2ObjectOpenHashMap<CachedChunk> STEAMING = new Long2ObjectOpenHashMap<>();

    private SteamParticles() {
    }

    public static void receive(PaneSketchPayload stroke) {
        FogFinger.receive(stroke);
    }

    public static void receive(SteamPayload payload) {
        long key = ChunkPos.asLong(payload.chunkX(), payload.chunkZ());
        if (!STEAMING.containsKey(key)) {
            STEAMING.put(key, new CachedChunk());
        }
    }

    public static void onChunkUnload(ChunkEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            STEAMING.remove(event.getChunk().getPos().toLong());
        }
    }

    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        STEAMING.clear();
    }

    private static void refresh(ClientLevel level, long key, ChunkPos chunk, CachedChunk cached, int currentStamp) {
        cached.stamp = currentStamp;
        for (int spot = 0; spot < SPOTS; spot++) {
            long hash = key * 0x9E3779B97F4A7C15L + spot * 0xC2B2AE3D27D4EB4FL;
            hash ^= hash >>> 29;
            int sx = chunk.getMinBlockX() + (int) Math.floorMod(hash, 16L);
            int sz = chunk.getMinBlockZ() + (int) Math.floorMod(hash >>> 8, 16L);
            var surface = SteamSurface.find(level, sx, sz);
            if (surface.isEmpty()) {
                cached.puffs[spot] = 0;
                continue;
            }
            var origin = surface.get();
            cached.x[spot] = origin.getX();
            cached.y[spot] = origin.getY();
            cached.z[spot] = origin.getZ();
            float climate = ChannelEffects.climate(level, origin);
            int count = PUFFS + (int) Math.round(2 * (ChannelEffects.condensation(climate) - 1.8));
            cached.puffs[spot] = (byte) Math.max(0, count);
        }
    }

    public static void onTick(ClientTickEvent.Post event) {
        var minecraft = Minecraft.getInstance();
        var level = minecraft.level;
        var player = minecraft.player;
        if (level == null || player == null || minecraft.isPaused() || STEAMING.isEmpty()) {
            return;
        }
        float share = SteamLook.particleShare(level);
        if (share <= 0f) {
            return;
        }
        int chunkRange = Math.max(1, Math.round(RANGE * SteamLook.range()));
        double maxDist = 68.0 * SteamLook.range();
        double maxDistSqr = maxDist * maxDist;
        var eye = minecraft.gameRenderer.getMainCamera().getPosition();
        var here = player.chunkPosition();
        var random = level.getRandom();
        float chance = CHANCE * share;
        for (var entry : STEAMING.long2ObjectEntrySet()) {
            long key = entry.getLongKey();
            int cx = ChunkPos.getX(key);
            int cz = ChunkPos.getZ(key);
            if (Math.abs(cx - here.x) > chunkRange || Math.abs(cz - here.z) > chunkRange) {
                continue;
            }
            var cached = entry.getValue();
            int currentStamp = ClientBlocks.chunkStamp(key);
            if (cached.stamp != currentStamp) {
                refresh(level, key, new ChunkPos(cx, cz), cached, currentStamp);
            }
            for (int spot = 0; spot < SPOTS; spot++) {
                int puffs = cached.puffs[spot];
                if (puffs <= 0 || random.nextFloat() >= chance) {
                    continue;
                }
                int x = cached.x[spot];
                int y = cached.y[spot];
                int z = cached.z[spot];
                if (eye.distanceToSqr(x + 0.5, y + 0.5, z + 0.5) > maxDistSqr) {
                    continue;
                }
                for (int puff = 0; puff < puffs; puff++) {
                    level.addParticle(ChannelEffects.STEAM.get(), x + 0.5 + random.nextGaussian() * 0.25, y + 0.1 + puff * 0.18,
                        z + 0.5 + random.nextGaussian() * 0.25, random.nextGaussian() * 0.005, 0.04 + random.nextFloat() * 0.04,
                        random.nextGaussian() * 0.005);
                }
            }
        }
    }
}
