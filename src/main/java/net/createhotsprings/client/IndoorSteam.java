package net.createhotsprings.client;

import java.util.HashMap;
import java.util.Map;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.bath.SteamRoom;
import net.createhotsprings.flow.ChannelEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;

import net.neoforged.neoforge.client.event.ClientTickEvent;


final class IndoorSteam {
    private static final Map<BlockPos, Cloud> CLOUDS = new HashMap<>();
    private static ClientLevel world;
    private static float fog;
    private static int ticks;

    private static final class Cloud {
        SteamRoom room;
        java.util.Set<BlockPos> lookup;
        float density;
        boolean updated;
    }

    private static void sample(BathSpoutBlockEntity bath) {
        if (!bath.shape().whole() || bath.water().isEmpty() || bath.water().kelvin() <= 298.15) {
            return;
        }
        var columns = bath.shape().columns();
        if (columns.isEmpty()) {
            return;
        }
        for (int i = 0; i < Math.min(columns.size(), 256); i++) {
            var column = columns.get((i + columns.size() / 2) % columns.size());
            if (bath.covered(column) || !world.hasChunkAt(column)
                    || !world.getBlockState(column.above()).getCollisionShape(world, column.above()).isEmpty()) {
                continue;
            }
            var start = column.above();
            var room = SteamRoom.survey(world, start);
            if (room.cells().isEmpty()) {
                return;
            }
            var cloud = CLOUDS.computeIfAbsent(bath.getBlockPos(), key -> new Cloud());
            cloud.room = room;
            cloud.lookup = java.util.Set.copyOf(room.cells());
            cloud.updated = true;
            cloud.density = SteamRoom.advance(cloud.density, bath.water().kelvin() - 273.15, false);
            return;
        }
    }

    static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (world != mc.level) {
            CLOUDS.clear();
            world = mc.level;
            fog = 0;
            ticks = 0;
        }
        if (world == null || mc.player == null || mc.isPaused()) {
            return;
        }
        if (ticks++ % 20 == 0) {
            CLOUDS.values().forEach(cloud -> cloud.updated = false);
            var pos = mc.player.chunkPosition();
            for (int x = pos.x - 2; x <= pos.x + 2; x++) {
                for (int z = pos.z - 2; z <= pos.z + 2; z++) {
                    var chunk = world.getChunkSource().getChunkNow(x, z);
                    if (chunk == null) {
                        continue;
                    }
                    for (var entity : chunk.getBlockEntities().values()) {
                        if (entity instanceof BathSpoutBlockEntity bath && bath.underground()) {
                            CavernSteam.sample(bath);
                        } else if (entity instanceof BathSpoutBlockEntity bath) {
                            sample(bath);
                        }
                    }
                }
            }
            CLOUDS.values().removeIf(cloud -> {
                if (!world.hasChunkAt(cloud.room.cells().getFirst())) {
                    return true;
                }
                if (!cloud.updated) {
                    cloud.density = SteamRoom.advance(cloud.density, 0, true);
                }
                return cloud.density <= 0;
            });
        }
        var camera = mc.gameRenderer.getMainCamera();
        var eye = camera.getBlockPosition();
        var random = world.random;
        float target = 0;
        int budget = 4;
        for (var cloud : CLOUDS.values()) {
            var cells = cloud.room.cells();
            float bottom = cloud.room.ceiling() + .75f - cloud.density * 7;
            if (cloud.lookup.contains(eye)) {
                target = Math.max(target, cloud.density * Mth.clamp((float) camera.getPosition().y - bottom + 1, 0, 1));
            }
            int count = Math.min(budget, 1 + (int) (cloud.density * cells.size() / 38));
            budget -= count;
            for (int i = 0; i < count; i++) {
                var p = cells.get(random.nextInt(cells.size()));
                if (p.getY() + 1 < bottom || random.nextFloat() > cloud.density || !world.isEmptyBlock(p)) {
                    continue;
                }
                world.addParticle(ChannelEffects.STEAM.get(), p.getX() + random.nextDouble(), p.getY() + .45,
                    p.getZ() + random.nextDouble(), random.nextGaussian() * .01, .001, random.nextGaussian() * .01);
            }
        }
        fog = Mth.approach(fog, target, .025f);
    }

    static float opacity() {
        return fog;
    }
}
