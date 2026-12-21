package net.createhotsprings.flow;

import java.util.function.Supplier;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathHygiene;
import net.minecraft.core.BlockPos;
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
    public static final Supplier<SimpleParticleType> VIBRA = PARTICLES.register("vibra_bubble", () -> new SimpleParticleType(false) { });
    public static final Supplier<SimpleParticleType> JET = PARTICLES.register("hydrothermal_jet", () -> new SimpleParticleType(false) { });

    public static java.util.function.ObjDoubleConsumer<net.createhotsprings.bath.BathSpoutBlockEntity> localMist = (pool, surface) -> { };
    public static java.util.function.ToDoubleFunction<BlockPos> distanceSquared = pos -> 0;
    private static final it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap voices =
        new it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap();
    private static long lastClean;
    private static java.lang.ref.WeakReference<Level> scene = new java.lang.ref.WeakReference<>(null);

    // Only one copy of a given recording per acoustic cell. Never retain unloaded levels.
    private static boolean voice(Level level, BlockPos pos, int track) {
        long tick = level.getGameTime();
        if (scene.get() != level || tick < lastClean) {
            voices.clear();
            scene = new java.lang.ref.WeakReference<>(level);
            lastClean = tick;
        }
        if (tick - lastClean >= 80) {
            voices.values().removeIf((long until) -> until <= tick);
            lastClean = tick;
        }
        long key = BlockPos.asLong(pos.getX() >> 3, (pos.getY() >> 3) * 4 + track, pos.getZ() >> 3);
        if (voices.get(key) > tick) {
            return false;
        }
        voices.put(key, tick + (track == 2 ? 24 : 40));
        return true;
    }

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
        mist(level, pos, y, kelvin, area, random, false);
    }

    public static void mist(Level level, BlockPos pos, double y, double kelvin, double area, RandomSource random, boolean naturalSpring) {
        if (kelvin <= 282 || distanceSquared.applyAsDouble(pos) > 34 * 34) {
            return;
        }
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
        if (naturalSpring) {
            // Long-lived vapour accumulates quickly, so limit both the cold-air boost and emission rate.
            strength = intensity * (.25 + density * (.10 + .05 * billow));
        }
        int count = Math.min(naturalSpring ? 2 : 10, (int) (strength + random.nextDouble()));
        for (int i = 0; i < count; i++) {
            boolean cloud = random.nextDouble() < density * (naturalSpring ? .055 : 1) && area >= .45;
            boolean rising = cloud && random.nextDouble() < .4 + .29 * billow;
            double drift = cloud ? .038 + .015 * billow : .017;
            double lift = rising ? .10 + random.nextDouble() * .105
                : cloud ? .012 + random.nextDouble() * .025 : .012 + warmth * (.014 + random.nextDouble() * .027);
            if (naturalSpring) {
                lift *= cloud ? .25 : .55;
                drift *= .65;
            }
            level.addParticle(cloud ? PLUME.get() : STEAM.get(), pos.getX() + .1 + random.nextDouble() * .8, y + .06,
                pos.getZ() + .1 + random.nextDouble() * .8,
                drift * Math.cos(wind) + random.nextGaussian() * .017, lift,
                drift * Math.sin(wind) + random.nextGaussian() * .017);
        }
    }

    /** The spray where a shower spout's stream lands, a little mist when it is warm, and the sound of the stream. */
    public static void nozzle(NozzleEntity nozzle, Level level) {
        if (nozzle.flow() <= 0 || nozzle.fall() < 0) {
            return;
        }
        var pos = nozzle.getBlockPos();
        double distance = distanceSquared.applyAsDouble(pos);
        if (distance > 34 * 34) {
            return;
        }
        long now = level.getGameTime() + Math.floorMod(pos.hashCode(), 47);
        double surface = nozzle.bottom();
        // The arc lands a little beyond the front face, as far as a flume's stream of the same height does.
        double reach = NozzleEntity.reach(nozzle.flow(), pos.getY() + nozzle.kind().waterY() - surface);
        var front = nozzle.facing();
        double cx = pos.getX() + .5 + front.getStepX() * (.5 + reach);
        double cz = pos.getZ() + .5 + front.getStepZ() * (.5 + reach);
        var rng = level.random;
        if (now % 2 == 0) {
            int spray = 2 + Math.min(4, nozzle.flow() / 12);
            for (int n = 0; n < spray; n++) {
                double angle = rng.nextDouble() * Math.PI * 2;
                double dx = Mth.cos((float) angle), dz = Mth.sin((float) angle);
                double radius = .02 + rng.nextDouble() * .1;
                double speed = .03 + .07 * rng.nextDouble();
                level.addParticle(SPRAY.get(), cx + dx * radius, surface + .04, cz + dz * radius,
                    dx * speed, .05 + .1 * rng.nextDouble(), dz * speed);
            }
        }
        if (now % 10 == 0 && nozzle.kelvin() > 0) {
            mist(level, BlockPos.containing(cx, surface, cz), surface, nozzle.kelvin(), .18, rng);
        }
        if (now % 40 == 0 && distance <= 256 && voice(level, pos, 1)) {
            level.playLocalSound(cx, surface, cz, net.minecraft.sounds.SoundEvents.WATER_AMBIENT,
                SoundSource.BLOCKS, .25f, 1.35f, false);
        }
    }

    public static void tick(ChannelEntity channel, Level level) {
        if (channel.flow() == 0 && channel.spillRate() == 0 && channel.amount() == 0) {
            return;
        }
        var pos = channel.getBlockPos();
        double distance = distanceSquared.applyAsDouble(pos);
        if (distance > 34 * 34 && channel.fall(0) <= 0 && channel.fall(1) <= 0 && channel.fall(2) <= 0) {
            return;
        }
        long now = level.getGameTime() + Math.floorMod(pos.hashCode(), 47);
        if (!channel.covered() && channel.kelvin() > 0 && now % 5 == 0) {
            mist(level, pos, pos.getY() + .4 + (channel.inletOffset() + channel.outletOffset()) / 2, channel.kelvin(), .38, level.random);
        }
        int spill = channel.spillRate();
        if (spill > 0 && distance <= 32 * 32 && now % 2 == 0) {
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
            if (now % 12 == 0 && distance <= 256 && voice(level, pos, 2)) {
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
                double range = distanceSquared.applyAsDouble(hit);
                if (range > 34 * 34) {
                    continue;
                }
                double surface = hit.getY() + .32;
                if (level.getBlockState(hit).isAir()) {
                    // An open drop splashes on the ground itself.
                    var shape = level.getBlockState(hit.below()).getCollisionShape(level, hit.below());
                    surface = hit.getY() - 1 + (shape.isEmpty() ? 1 : shape.max(net.minecraft.core.Direction.Axis.Y)) + .04;
                }
                if (level.getBlockEntity(hit) instanceof net.createhotsprings.bath.BathSpoutBlockEntity bath && bath.shape().whole()) {
                    surface = bath.shape().surface(bath.water().amount());
                }
                var rng = level.random;
                int spray = sprayCount(channel.flow(), channel.fall(i));
                double energy = Math.min(1, Math.sqrt(channel.fall(i) / 7.0));
                for (int n = 0; n < spray; n++) {
                    double angle = rng.nextDouble() * Math.PI * 2;
                    double dx = Mth.cos((float) angle), dz = Mth.sin((float) angle);
                    double radius = .05 + rng.nextDouble() * .23;
                    double speed = (.06 + .16 * rng.nextDouble()) * (.55 + .55 * energy);
                    double lift = .055 + (.16 + .26 * energy) * Math.pow(rng.nextDouble(), 1.6);
                    level.addParticle(SPRAY.get(), hit.getX() + .5 + dx * radius, surface + .04,
                        hit.getZ() + .5 + dz * radius, dx * speed, lift, dz * speed);
                }
                if (!channel.covered()) {
                    // Atomised water drifts away even when the falling water is cold.
                    for (int n = 0; n < spray / 13; n++) {
                        level.addParticle(STEAM.get(), hit.getX() + .5, surface + .1, hit.getZ() + .5,
                            rng.nextGaussian() * .06, .015 + .023 * rng.nextDouble(), rng.nextGaussian() * .06);
                    }
                    mist(level, hit, surface, channel.kelvin(), .23, level.random);
                }
            }
            if (channel.fall(i) > height) {
                height = channel.fall(i);
                loudest = i;
            }
        }
        if (now % 42 != 0) {
            return;
        }
        var side = switch (loudest) {
            case 1 -> channel.facing().getCounterClockWise();
            case 2 -> channel.facing().getClockWise();
            default -> channel.facing();
        };
        var impact = height > 0 ? pos.relative(side).below(height) : pos;
        if (distanceSquared.applyAsDouble(impact) > 256 || !voice(level, impact, height > 0 ? 1 : 0)) {
            return;
        }
        float rate = channel.flow() / (float) ChannelEntity.INTERVAL;
        float speed = (float) Math.sqrt(rate / Math.max(1, outlets) + 2 * height);
        float volume = Mth.clamp(.055f + .09f * (float) Math.sqrt(rate) + .025f * speed, .05f, .85f);
        float pitch = Mth.clamp(.78f + speed * .085f - .009f * rate, .73f, 1.45f);
        level.playLocalSound(impact.getX() + .5, impact.getY() + .3, impact.getZ() + .5,
            height > 0 ? FALL.get() : RUN.get(), SoundSource.BLOCKS, volume, pitch, false);
    }
}
