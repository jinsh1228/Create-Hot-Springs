package net.createhotsprings.client;

import net.createhotsprings.flow.ChannelEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.NoRenderParticle;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;

/**
 * The steam that bursts off the stones when water is thrown on them: a jet that shoots up at once, a column that dies down over a few seconds
 * and, under a roof, a bank that rolls out along the ceiling. The more water and the hotter the stones, the more of it.
 */
final class LoylyBurst extends NoRenderParticle {
    /** The ticks of the first jet, and the tick from which steam has reached the ceiling. */
    private static final int BURST = 16;
    private static final int RISEN = 6;
    /** How far above the stones a ceiling is looked for. */
    private static final int REACH = 8;

    private final float power;
    /** The height the steam rolls out at, or NaN where there is no roof over the stove. */
    private final double under;
    private float jet;
    private float column;
    private float bank;

    LoylyBurst(ClientLevel level, double x, double y, double z, int ladles, float heat) {
        super(level, x, y, z);
        int water = Mth.clamp(ladles, 1, 6);
        power = (.75f + .25f * water) * (.55f + .45f * Mth.clamp(heat, 0, 1));
        lifetime = 50 + 12 * water;
        double ceiling = Double.NaN;
        var cell = new BlockPos.MutableBlockPos();
        for (int up = 0; up < REACH; up++) {
            cell.set(Mth.floor(x), Mth.floor(y) + up, Mth.floor(z));
            if (!level.getBlockState(cell).getCollisionShape(level, cell).isEmpty()) {
                ceiling = Math.max(y + .2, cell.getY() - .4);
                break;
            }
        }
        under = ceiling;
    }

    @Override
    public void tick() {
        if (age >= lifetime) {
            remove();
            return;
        }
        float left = 1 - age / (float) lifetime;
        float share = switch (Minecraft.getInstance().options.particles().get()) {
            case ALL -> 1;
            case DECREASED -> .5f;
            case MINIMAL -> .2f;
        };
        if (age < BURST) {
            jet += 6 * power * share;
        }
        column += 3 * power * share * left;
        if (age >= RISEN && !Double.isNaN(under)) {
            bank += 2.5f * power * share * left;
        }
        for (; jet >= 1; jet--) {
            puff(x + spread(.5), y + .05, z + spread(.5), spread(.14), .1 + random.nextDouble() * .16, spread(.14));
        }
        for (; column >= 1; column--) {
            puff(x + spread(.6), y + .05, z + spread(.6), spread(.07), .05 + random.nextDouble() * .06, spread(.07));
        }
        for (; bank >= 1; bank--) {
            double way = random.nextDouble() * Math.PI * 2;
            double speed = .05 + random.nextDouble() * .11;
            // Level, so that the ceiling does not catch it and hold it still.
            puff(x + spread(.6), under - random.nextDouble() * .2, z + spread(.6), Math.cos(way) * speed, 0, Math.sin(way) * speed);
        }
        age++;
    }

    private double spread(double width) {
        return (random.nextDouble() - .5) * width;
    }

    private void puff(double px, double py, double pz, double dx, double dy, double dz) {
        // Made directly, as the particle setting has already thinned the count.
        if (Minecraft.getInstance().particleEngine.createParticle(ChannelEffects.STEAM.get(), px, py, pz, dx, dy, dz) instanceof SteamParticle steam) {
            steam.loyly();
        }
    }
}
