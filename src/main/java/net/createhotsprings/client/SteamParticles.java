package net.createhotsprings.client;

import java.util.HashSet;
import java.util.Set;

import net.createhotsprings.network.PaneSketchPayload;
import net.createhotsprings.network.SteamPayload;
import net.minecraft.client.Minecraft;
import net.createhotsprings.flow.ChannelEffects;
import net.minecraft.world.level.ChunkPos;
import net.createhotsprings.spring.SteamSurface;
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
    private static final Set<Long> STEAMING = new HashSet<>();

    private SteamParticles() {
    }

    public static void receive(PaneSketchPayload stroke) {
        FogFinger.receive(stroke);
    }

    public static void receive(SteamPayload payload) {
        STEAMING.add(ChunkPos.asLong(payload.chunkX(), payload.chunkZ()));
    }

    public static void onChunkUnload(ChunkEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            STEAMING.remove(event.getChunk().getPos().toLong());
        }
    }

    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        STEAMING.clear();
    }

    public static void onTick(ClientTickEvent.Post event) {
        var minecraft = Minecraft.getInstance();
        var level = minecraft.level;
        var player = minecraft.player;
        if (level == null || player == null || minecraft.isPaused() || STEAMING.isEmpty()) {
            return;
        }
        var here = player.chunkPosition();
        var random = level.getRandom();
        for (long key : STEAMING) {
            var chunk = new ChunkPos(key);
            if (Math.abs(chunk.x - here.x) > RANGE || Math.abs(chunk.z - here.z) > RANGE) {
                continue;
            }
            for (int spot = 0; spot < SPOTS; spot++) {
                if (random.nextFloat() >= CHANCE) {
                    continue;
                }
                // The same spots every time, so the steam marks places rather than flickering around the chunk.
                long hash = key * 0x9E3779B97F4A7C15L + spot * 0xC2B2AE3D27D4EB4FL;
                hash ^= hash >>> 29;
                int x = chunk.getMinBlockX() + (int) Math.floorMod(hash, 16L);
                int z = chunk.getMinBlockZ() + (int) Math.floorMod(hash >>> 8, 16L);
                var surface = SteamSurface.find(level, x, z);
                if (surface.isEmpty()) {
                    continue;
                }
                var origin = surface.get();
                x = origin.getX();
                int y = origin.getY();
                z = origin.getZ();
                float climate = level.getBiome(origin).value().getBaseTemperature();
                int puffs = PUFFS + (int) Math.round(2 * (ChannelEffects.condensation(climate) - 1.8));
                for (int puff = 0; puff < puffs; puff++) {
                    level.addParticle(ChannelEffects.STEAM.get(), x + 0.5 + random.nextGaussian() * 0.25, y + 0.1 + puff * 0.18,
                        z + 0.5 + random.nextGaussian() * 0.25, random.nextGaussian() * 0.005, 0.04 + random.nextFloat() * 0.04, random.nextGaussian() * 0.005);
                }
            }
        }
    }
}
