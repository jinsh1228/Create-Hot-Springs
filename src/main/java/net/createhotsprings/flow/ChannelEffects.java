package net.createhotsprings.flow;

import java.util.function.Supplier;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathHygiene;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ChannelEffects {
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, CreateHotSprings.MOD_ID);
    private static final Supplier<SoundEvent> RUN = SOUNDS.register("running_water", SoundEvent::createVariableRangeEvent);
    private static final Supplier<SoundEvent> FALL = SOUNDS.register("falling_water", SoundEvent::createVariableRangeEvent);

    public static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(Registries.PARTICLE_TYPE, CreateHotSprings.MOD_ID);
    public static final Supplier<SimpleParticleType> STEAM = PARTICLES.register("steam", () -> new SimpleParticleType(false) { });

    public static final Supplier<SimpleParticleType> SPRAY = PARTICLES.register("spray", () -> new SimpleParticleType(false) { });
    public static final Supplier<SimpleParticleType> PLUME = PARTICLES.register("plume", () -> new SimpleParticleType(false) { });

    public static java.util.function.ObjDoubleConsumer<net.createhotsprings.bath.BathSpoutBlockEntity> localMist = (pool, surface) -> { };
    private ChannelEffects() { }

    /** Cold air condenses more of the vapour into visible droplets. */
    public static double condensation(float biomeTemperature) {
        return 1.8 + 1.4 * Mth.clamp((.8 - biomeTemperature) / 1.2, 0, 1);
    }

    /** A boiling spring in freezing air can sustain a cloud well above the surface. */
    public static double cloudDensity(double kelvin, float climate) {
        double hot = Mth.clamp((kelvin - 309.15) / 16, 0, 1);
        double cold = Mth.clamp((.85 - climate) / .95, 0, 1);
        return hot * (.055 + .945 * cold);
    }

    public static int sprayCount(int flow, int drop) {
        return flow <= 0 || drop <= 0 ? 0 : Math.min(38, 7 + (int) (Math.sqrt(drop) * (3 + Math.sqrt(flow))));
    }

    public static void mist(Level level, BlockPos pos, double y, double kelvin, double area, RandomSource random) {
        float climate = level.getBiome(pos).value().getBaseTemperature();
        double ambient = BathHygiene.ambientKelvin(climate);
        double warmth = Mth.clamp((kelvin - ambient - 5) / 55, 0, 1.6);
        double evaporation = Mth.clamp((kelvin - 282) / 65, 0, 1.4);
        double intensity = area * warmth * evaporation * condensation(climate);
        double density = cloudDensity(kelvin, climate);
        double time = level.getGameTime();
        double wind = time * .004 + pos.getZ() * .025;
        double billow = Math.sin(time * .046 + pos.getX() * .53 + pos.getZ() * .42);
        // Neighbouring columns rise and subside together as gusts pass over the pool.
        double strength = intensity * (1 + density * (1.5 + .7 * billow));
        int count = Math.min(10, (int) (strength + random.nextDouble()));
        for (int i = 0; i < count; i++) {
            boolean cloud = random.nextDouble() < density && area >= .45;
            boolean rising = cloud && random.nextDouble() < .4 + .29 * billow;
            double drift = cloud ? .038 + .015 * billow : .017;
            double lift = rising ? .10 + random.nextDouble() * .105
                : cloud ? .012 + random.nextDouble() * .025 : .012 + warmth * (.014 + random.nextDouble() * .027);
            level.addParticle(cloud ? PLUME.get() : STEAM.get(), pos.getX() + .1 + random.nextDouble() * .8, y + .06,
                pos.getZ() + .1 + random.nextDouble() * .8,
                drift * Math.cos(wind) + random.nextGaussian() * .017, lift,
                drift * Math.sin(wind) + random.nextGaussian() * .017);
        }
    }

    public static void tick(ChannelEntity channel, Level level) {
        var pos = channel.getBlockPos();
        long now = level.getGameTime() + Math.floorMod(pos.hashCode(), 47);
        if (channel.kelvin() > 0 && now % 5 == 0) {
            mist(level, pos, pos.getY() + (channel.heater() ? 1 : .4 + (channel.inletOffset() + channel.outletOffset()) / 2), channel.kelvin(), .38, level.random);
        }
        int spill = channel.spillRate();
        if (spill > 0 && now % 2 == 0) {
            var front = channel.facing();
            var side = front.getClockWise();
            var rng = level.random;
            for (int i = 0; i < 5 + Math.min(13, spill / 2); i++) {
                double sign = rng.nextBoolean() ? 1 : -1;
                double along = .13 + rng.nextDouble() * .32;
                double out = sign * (.045 + rng.nextDouble() * .12);
                double x = pos.getX() + .5 + front.getStepX() * along + side.getStepX() * sign * .38;
                double z = pos.getZ() + .5 + front.getStepZ() * along + side.getStepZ() * sign * .38;
                level.addParticle(SPRAY.get(), x, pos.getY() + .59 + channel.outletOffset(), z,
                    side.getStepX() * out, .07 + rng.nextDouble() * .19, side.getStepZ() * out);
            }
            if (now % 12 == 0) {
                level.playLocalSound(pos.getX() + .5, pos.getY() + .6, pos.getZ() + .5,
                    net.minecraft.sounds.SoundEvents.WATER_AMBIENT, SoundSource.BLOCKS, .35f, 1.18f, false);
            }
        }
        if (channel.flow() == 0) {
            return;
        }
        int height = 0;
        int loudest = 0;
        int outlets = 0;
        for (int i = 0; i < 3; i++) {
            if (!FlumePorts.open(channel.getBlockState(), 1 << i)) continue;
            if (channel.fall(i) >= 0) {
                outlets++;
            }
            if (channel.fall(i) > 0 && now % 2 == 0) {
                var dir = i == 0 ? channel.facing() : i == 1 ? channel.facing().getCounterClockWise() : channel.facing().getClockWise();
                var hit = pos.relative(dir).below(channel.fall(i));
                double surface = hit.getY() + .32;
                if (level.getBlockEntity(hit) instanceof net.createhotsprings.bath.BathSpoutBlockEntity bath && bath.shape().whole()) {
                    surface = bath.shape().surface(bath.water().amount());
                }
                var rng = level.random;
                int spray = sprayCount(channel.flow(), channel.fall(i));
                double energy = Math.min(1, Math.sqrt(channel.fall(i) / 7.0));
                for (int n = 0; n < spray; n++) {
                    double angle = rng.nextDouble() * Math.PI * 2;
                    double dx = Math.cos(angle), dz = Math.sin(angle);
                    double radius = .05 + rng.nextDouble() * .23;
                    double speed = (.06 + .16 * rng.nextDouble()) * (.55 + .55 * energy);
                    double lift = .055 + (.16 + .26 * energy) * Math.pow(rng.nextDouble(), 1.6);
                    level.addParticle(SPRAY.get(), hit.getX() + .5 + dx * radius, surface + .04,
                        hit.getZ() + .5 + dz * radius, dx * speed, lift, dz * speed);
                    if (n % 3 == 0) {
                        level.addParticle(ParticleTypes.BUBBLE_POP, hit.getX() + .5 + dx * radius * 1.6,
                            surface + .065 + rng.nextDouble() * .12, hit.getZ() + .5 + dz * radius * 1.6,
                            .04 * dx, .04, .04 * dz);
                    }
                }
                // Atomised water drifts away even when the falling water is cold.
                for (int n = 0; n < spray / 13; n++) {
                    level.addParticle(STEAM.get(), hit.getX() + .5, surface + .1, hit.getZ() + .5,
                        rng.nextGaussian() * .06, .015 + .023 * rng.nextDouble(), rng.nextGaussian() * .06);
                }
                mist(level, hit, surface, channel.kelvin(), .23, level.random);
            }
            if (channel.fall(i) > height) {
                height = channel.fall(i);
                loudest = i;
            }
        }
        var side = switch (loudest) {
            case 1 -> channel.facing().getCounterClockWise();
            case 2 -> channel.facing().getClockWise();
            default -> channel.facing();
        };
        var impact = height > 0 ? pos.relative(side).below(height) : pos;
        float rate = channel.flow() / (float) ChannelEntity.INTERVAL;
        float speed = (float) Math.sqrt(rate / Math.max(1, outlets) + 2 * height);
        // Stagger adjacent reaches and limit the number of simultaneous voices in a yubatake.
        if (now % 42 == 0 && (height > 0 || channel.gate() || level.random.nextInt(3) == 0)) {
            float volume = Mth.clamp(.055f + .09f * (float) Math.sqrt(rate) + .025f * speed, .05f, .85f);
            float pitch = Mth.clamp(.78f + speed * .085f - .009f * rate, .73f, 1.45f);
            level.playLocalSound(impact.getX() + .5, impact.getY() + .3, impact.getZ() + .5,
                height > 0 ? FALL.get() : RUN.get(), SoundSource.BLOCKS, volume, pitch, false);
        }
    }
}
