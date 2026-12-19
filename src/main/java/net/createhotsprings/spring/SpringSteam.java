package net.createhotsprings.spring;

import net.createhotsprings.network.SteamPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.event.level.ChunkWatchEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Steam at the surface over hot springs (DESIGN.md 4). Only the client draws it; the server says which chunks steam as it sends them, so the
 * client never learns more about a spring than that.
 */
public final class SpringSteam {
    private SpringSteam() {
    }

    public static boolean steams(ServerLevel level, ChunkPos chunk) {
        return SpringSurvey.strength(SpringSources.get(level).source(chunk)) == SpringSurvey.Strength.STRONG;
    }

    public static void onChunkSent(ChunkWatchEvent.Sent event) {
        if (steams(event.getLevel(), event.getPos())) {
            PacketDistributor.sendToPlayer(event.getPlayer(), new SteamPayload(event.getPos().x, event.getPos().z));
        }
    }
}
