package net.createhotsprings.client;

import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.flow.ChannelEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;

import net.neoforged.neoforge.client.event.ClientTickEvent;


/** Local vapour density for the translucent mesh. Does not modify camera fog. */
final class PoolMist {
    private static float density, target;
    private static int remaining, submerged, waterColour;

    private PoolMist() { }

    static void sample(BathSpoutBlockEntity pool, double surface) {
        var mc = Minecraft.getInstance();
        if (pool.getLevel() != mc.level) {
            IndoorSteam.scene(pool);
            return;
        }
        var eye = mc.gameRenderer.getMainCamera().getPosition();
        double above = eye.y - surface;
        if (above < 0 && !pool.shape().uniform()
            && eye.y >= pool.shape().bottomY(Mth.floor(eye.x), Mth.floor(eye.z))) {
            submerge(net.createhotsprings.bath.BathWaterColor.of(pool.water()));
            return;
        }
        if (above < -.2 || above > 7 || Math.max(pool.water().kelvin(), pool.ventKelvin()) < 313 || mc.level == null) return;
        var shape = pool.shape();
        var pos = BlockPos.containing(eye.x, shape.columns().getFirst().getY(), eye.z);
        if (!shape.contains(pos.getX(), pos.getZ()) || surface <= shape.bottomY(pos) || pool.covered(pos)) return;
        float climate = mc.level.getBiome(pos).value().getBaseTemperature();
        boolean naturalSpring = pool.vent() && shape.columns().size() <= 256;
        double cloud = ChannelEffects.cloudDensity(pool.water().kelvin(), climate);
        if (pool.vent() && pool.ventKelvin() > pool.water().kelvin()) {
            double range = eye.distanceTo(pool.getBlockPos().relative(pool.facing()).getCenter());
            double proximity = naturalSpring ? Mth.clamp((4 - range) / 3, 0, 1) : Mth.clamp((9 - range) / 5, 0, 1);
            cloud = Math.max(cloud, ChannelEffects.cloudDensity(pool.ventKelvin(), climate) * proximity);
        }
        // A shallow veil near the water; passing above the wisps quickly clears the view.
        double depth = naturalSpring ? .14 * Mth.clamp((2.5 - above) / 2, 0, 1) : Mth.clamp((7 - above) / 5, 0, 1);
        double spread = Math.min(1, shape.columns().size() / 22.0);
        float amount = (float) (cloud * depth * spread);
        if (amount > 0 && (remaining <= 1 || amount >= target)) {
            remaining = 5;
            target = amount;
        }
    }

    /** The eye is under water of this colour. To be told again every few ticks. */
    static void submerge(int colour) {
        submerged = 5;
        waterColour = colour;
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

    static float opacity() {
        return submerged > 0 ? 0 : density;
    }

    static int underwater() {
        return submerged > 0 ? waterColour : 0;
    }
}
