package net.createhotsprings.client;

import java.util.HashMap;
import java.util.Map;

import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.bath.CavernAir;
import net.createhotsprings.flow.ChannelEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.material.FogType;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** Vapour kept in by a cave: a haze through the whole cavern, lit by what light there is, and slow banks under its roof. */
final class CavernSteam {
    private static final int SURVEY_INTERVAL = 200;
    private static final Map<BlockPos, Cavern> CAVERNS = new HashMap<>();
    private static ClientLevel world;
    private static float haze;
    private static float light;
    private static int ticks;

    private static final class Cavern {
        net.createhotsprings.bath.BathShape shape;
        CavernAir air = CavernAir.NONE;
        long[] cells = new long[0];
        float density;
        float target;
        int surveyed = -SURVEY_INTERVAL;
        int stamp = -1;
        int minX;
        int minY;
        int minZ;
        int maxX;
        int maxY;
        int maxZ;
        int seen;
    }

    private CavernSteam() { }

    /** Called about once a second for each cave spring near the player. */
    static void sample(BathSpoutBlockEntity bath) {
        var cavern = CAVERNS.computeIfAbsent(bath.getBlockPos().immutable(), key -> new Cavern());
        cavern.seen = ticks;
        if (!bath.shape().whole() || bath.water().isEmpty()) {
            cavern.target = 0;
            return;
        }
        var level = bath.getLevel();
        var bounds = bath.shape().bounds();
        int minX = Mth.floor(bounds.minX) - CavernAir.REACH - 2;
        int maxX = Mth.ceil(bounds.maxX) + CavernAir.REACH + 2;
        int minZ = Mth.floor(bounds.minZ) - CavernAir.REACH - 2;
        int maxZ = Mth.ceil(bounds.maxZ) + CavernAir.REACH + 2;
        int minY = level.getMinBuildHeight();
        int maxY = level.getMaxBuildHeight() - 1;
        int currentStamp = ClientBlocks.areaStamp(minX, minY, minZ, maxX, maxY, maxZ);
        if (cavern.shape != bath.shape() || cavern.stamp != currentStamp && ticks - cavern.surveyed >= 20
                || cavern.stamp < 0) {
            boolean first = cavern.cells.length == 0 && cavern.shape == null;
            cavern.surveyed = ticks;
            cavern.shape = bath.shape();
            cavern.minX = minX;
            cavern.maxX = maxX;
            cavern.minY = minY;
            cavern.maxY = maxY;
            cavern.minZ = minZ;
            cavern.maxZ = maxZ;
            cavern.stamp = currentStamp;
            cavern.air = CavernAir.survey(level, bath.shape().columns());
            cavern.cells = cavern.air.cells().keySet().toLongArray();
            if (first) {
                // The vapour was there before anyone came to see it.
                cavern.density = cavern.air.saturation(bath.water().kelvin() - 273.15);
            }
        }
        cavern.target = cavern.air.saturation(bath.water().kelvin() - 273.15);
    }

    static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (world != mc.level) {
            CAVERNS.clear();
            world = mc.level;
            haze = 0;
        }
        if (world == null || mc.player == null || mc.isPaused()) {
            return;
        }
        ticks++;
        var camera = mc.gameRenderer.getMainCamera();
        var eye = camera.getBlockPosition();
        var random = world.random;
        float steamShare = SteamLook.particleShare(world);
        double maxDistSqr = 40 * 40 * SteamLook.rangeSquared(world);
        float target = 0;
        CAVERNS.values().removeIf(cavern -> ticks - cavern.seen > 60);
        for (var cavern : CAVERNS.values()) {
            cavern.density = Mth.approach(cavern.density, cavern.target, .0015f);
            target = Math.max(target, cavern.density * cavern.air.share(eye));
            if (steamShare <= 0f) {
                continue;
            }
            int tries = cavern.cells.length == 0 ? 0 : 1 + Math.min(5, cavern.cells.length / 900);
            for (int i = 0; i < tries; i++) {
                long cell = cavern.cells[random.nextInt(cavern.cells.length)];
                var pos = BlockPos.of(cell);
                // Warm air gathers under the roof.
                float height = (pos.getY() - eye.getY() + 12) / 24f;
                double distSqr = pos.distSqr(eye);
                if (random.nextFloat() > cavern.density * cavern.air.share(pos) * Mth.clamp(height, .25f, 1) * steamShare
                    || distSqr > maxDistSqr || distSqr < 9) {
                    continue;
                }
                // Great soft banks far off, small wisps near the eye.
                world.addParticle(distSqr > 12 * 12 && random.nextInt(3) == 0 ? ChannelEffects.PLUME.get() : ChannelEffects.STEAM.get(), pos.getX() + random.nextDouble(),
                    pos.getY() + random.nextDouble(), pos.getZ() + random.nextDouble(), random.nextGaussian() * .008, .003,
                    random.nextGaussian() * .008);
            }
        }
        target *= SteamLook.density();
        haze = Mth.approach(haze, target, Math.max(.004f, Math.abs(target - haze) * .06f));
        light = Mth.lerp(.1f, light, brightness(world, eye));
    }

    /** Light where vapour hangs, 0 to 1: lamps and lava, or the day as far as it reaches in. */
    static float brightness(ClientLevel level, BlockPos pos) {
        float day = .22f + .78f * Mth.clamp(Mth.cos(level.getTimeOfDay(1) * Mth.TWO_PI) * 2 + .4f, 0, 1);
        return Math.max(level.getBrightness(LightLayer.BLOCK, pos), level.getBrightness(LightLayer.SKY, pos) * day) / 15f;
    }

    static float opacity() {
        return haze;
    }

    /** Height of the roof over a spring, or a large number while it is unknown. */
    static float roof(BlockPos vent) {
        var cavern = CAVERNS.get(vent);
        return cavern == null || cavern.cells.length == 0 ? 8 : cavern.air.ceiling() + 1 - vent.getY();
    }

    static void fog(ViewportEvent.RenderFog event) {
        if (haze < .02f || event.getCamera().getFluidInCamera() != FogType.NONE) {
            return;
        }
        // The sight closes from the far side: a thin haze only veils the end of the cavern.
        float far = Mth.lerp(Mth.sqrt(haze), 96, 30);
        if (event.getFarPlaneDistance() > far) {
            event.setFarPlaneDistance(far);
            event.setNearPlaneDistance(Mth.lerp(haze, 10, -6));
            event.setCanceled(true);
        }
    }

    static void colour(ViewportEvent.ComputeFogColor event) {
        if (haze < .02f || event.getCamera().getFluidInCamera() != FogType.NONE) {
            return;
        }
        float mix = Mth.clamp(haze * 5, 0, 1);
        float shine = .055f + .62f * light;
        event.setRed(Mth.lerp(mix, event.getRed(), shine * .95f));
        event.setGreen(Mth.lerp(mix, event.getGreen(), shine));
        event.setBlue(Mth.lerp(mix, event.getBlue(), shine * 1.02f));
    }
}
