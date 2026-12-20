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
