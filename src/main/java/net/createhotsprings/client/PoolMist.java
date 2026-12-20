package net.createhotsprings.client;

import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.flow.ChannelEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.material.FogType;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** Local extinction inside the vapour layer. Never replace underwater or shorter vanilla fog. */
final class PoolMist {
    private static float density, target;
    private static int remaining, submerged, waterColour;

    private PoolMist() { }

    static void sample(BathSpoutBlockEntity pool, double surface) {
        var mc = Minecraft.getInstance();
        var eye = mc.gameRenderer.getMainCamera().getPosition();
        // Ordinary particles disappear beyond 32 blocks. Retain a sparse layer of steam across the far shore.
        var columns = pool.shape().columns();
        if (columns.size() > 256 && mc.level != null && eye.distanceToSqr(pool.getBlockPos().getCenter()) < 144 * 144) {
            var level = mc.level;
            int budget = switch (mc.options.particles().get()) {
                case ALL -> 26;
                case DECREASED -> 11;
                default -> 0;
            };
            for (int i = 0; i < budget; i++) {
                // Keep a few rising columns together among lower wind-blown sheets.
                boolean jet = i % 3 == 0;
                var cell = jet ? columns.get(i == 0 ? 0 : i * columns.size() / budget)
                    : columns.get(level.random.nextInt(columns.size()));
                double dist = eye.distanceToSqr(cell.getCenter());
                if (dist < 32 * 32 || dist > 108 * 108 || surface <= pool.shape().bottomY(cell) || pool.covered(cell)) continue;
                float climate = level.getBiome(cell).value().getBaseTemperature();
                double temperature = i == 0 ? Math.max(pool.ventKelvin(), pool.water().kelvin()) : pool.water().kelvin();
                double contrast = temperature - net.createhotsprings.bath.BathHygiene.ambientKelvin(climate);
                double density = Mth.clamp((contrast - 9) / 62, 0, 1) * Mth.clamp((temperature - 286) / 22, 0, 1);
                if (level.random.nextDouble() >= density) continue;
                double wind = level.getGameTime() * .004 + cell.getZ() * .025;
                double speed = .06 + .03 * Math.sin(.023 * level.getGameTime() + cell.getX() * .08);
                double lift = jet ? .12 + .18 * level.random.nextDouble() : .023 + .042 * level.random.nextDouble();
                level.addParticle(ChannelEffects.PLUME.get(), true, cell.getX() + .5, surface + .1, cell.getZ() + .5,
                    speed * Math.cos(wind) + level.random.nextGaussian() * .023, lift,
                    speed * Math.sin(wind) + level.random.nextGaussian() * .023);
            }
        }
        double above = eye.y - surface;
        if (above < 0 && !pool.shape().columnDepths().isEmpty()
            && eye.y >= pool.shape().bottomY(Mth.floor(eye.x), Mth.floor(eye.z))) {
            submerged = 5;
            waterColour = net.createhotsprings.bath.BathWaterColor.of(pool.water());
            return;
        }
        if (above < -.2 || above > 7 || Math.max(pool.water().kelvin(), pool.ventKelvin()) < 313 || mc.level == null) return;
        var shape = pool.shape();
        var pos = BlockPos.containing(eye.x, shape.columns().getFirst().getY(), eye.z);
        if (surface <= shape.bottomY(pos) || pool.covered(pos)) return;
        float climate = mc.level.getBiome(pos).value().getBaseTemperature();
        double cloud = ChannelEffects.cloudDensity(pool.water().kelvin(), climate);
        if (pool.vent() && pool.ventKelvin() > pool.water().kelvin()) {
            double range = eye.distanceTo(pool.getBlockPos().relative(pool.facing()).getCenter());
            cloud = Math.max(cloud, ChannelEffects.cloudDensity(pool.ventKelvin(), climate) * Mth.clamp((9 - range) / 5, 0, 1));
        }
        double depth = Mth.clamp((7 - above) / 5, 0, 1);
        double spread = Math.min(1, shape.columns().size() / 22.0);
        float amount = (float) (cloud * depth * spread);
        if (amount > 0 && (remaining <= 1 || amount >= target)) {
            remaining = 5;
            target = amount;
        }
    }

    static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (mc.level == null) {
            target = density = 0;
            remaining = submerged = 0;
        } else if (!mc.isPaused()) {
            if (submerged > 0) submerged--;
            if (remaining > 0) remaining--;
            else target = 0;
            density += (target - density) * .16f;
        }
    }

    static void distance(ViewportEvent.RenderFog event) {
        if (submerged == 0 && density < .03f || event.getType() != FogType.NONE) return;
        float far = Math.min(event.getFarPlaneDistance(), submerged > 0 ? 14f : 2.8f / (density * density));
        if (far >= event.getFarPlaneDistance()) return;
        event.setNearPlaneDistance(Math.min(event.getNearPlaneDistance(), .04f * far));
        event.setFarPlaneDistance(far);
        event.setCanceled(true);
    }

    static void colour(ViewportEvent.ComputeFogColor event) {
        if (submerged > 0 && event.getCamera().getFluidInCamera() == FogType.NONE) {
            event.setRed((waterColour >> 16 & 255) / 870f);
            event.setGreen((waterColour >> 8 & 255) / 510f);
            event.setBlue((waterColour & 255) / 420f);
            return;
        }
        if (density < .03f || event.getCamera().getFluidInCamera() != FogType.NONE) return;
        float brightness = .36f + .6f * Mth.clamp(Mth.cos(Minecraft.getInstance().level.getTimeOfDay(1) * Mth.TWO_PI) * 2, 0, 1);
        event.setRed(Mth.lerp(density, event.getRed(), brightness * .96f));
        event.setGreen(Mth.lerp(density, event.getGreen(), brightness * .99f));
        event.setBlue(Mth.lerp(density, event.getBlue(), brightness));
    }
}
