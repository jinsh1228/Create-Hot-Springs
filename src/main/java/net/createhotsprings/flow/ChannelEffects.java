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

    private ChannelEffects() { }

    /** Cold air condenses more of the vapour into visible droplets. */
    public static double condensation(float biomeTemperature) {
        return 1.8 + 1.4 * Mth.clamp((.8 - biomeTemperature) / 1.2, 0, 1);
    }

    public static void mist(Level level, BlockPos pos, double y, double kelvin, double area, RandomSource random) {
        float climate = level.getBiome(pos).value().getBaseTemperature();
        double ambient = BathHygiene.ambientKelvin(climate);
        double warmth = Mth.clamp((kelvin - ambient - 5) / 55, 0, 1.6);
        double evaporation = Mth.clamp((kelvin - 282) / 65, 0, 1.4);
        double intensity = area * warmth * evaporation * condensation(climate);
        int count = Math.min(9, (int) (intensity + random.nextDouble()));
        for (int i = 0; i < count; i++) {
            double wind = level.getGameTime() * .013 + pos.getZ() * .04;
            double drift = .012 + .008 * Math.sin(wind * .7);
            level.addParticle(STEAM.get(), pos.getX() + .1 + random.nextDouble() * .8, y + .06,
                pos.getZ() + .1 + random.nextDouble() * .8,
                drift * Math.cos(wind) + random.nextGaussian() * .012,
                .012 + warmth * (.014 + random.nextDouble() * .027),
                drift * Math.sin(wind) + random.nextGaussian() * .012);
        }
    }

    public static void tick(ChannelEntity channel, Level level) {
        var pos = channel.getBlockPos();
        long now = level.getGameTime() + Math.floorMod(pos.hashCode(), 47);
        if (channel.kelvin() > 0 && now % 5 == 0) {
            mist(level, pos, pos.getY() + (channel.heater() ? 1 : .4 + (channel.inletOffset() + channel.outletOffset()) / 2), channel.kelvin(), .38, level.random);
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
                int spray = Math.min(10, 2 + channel.flow() / 6 + channel.fall(i));
                for (int n = 0; n < spray; n++) {
                    level.addParticle(ParticleTypes.SPLASH, hit.getX() + .5 + level.random.nextGaussian() * .22,
                        surface + .03 + level.random.nextDouble() * .25, hit.getZ() + .5 + level.random.nextGaussian() * .22, 0, .08, 0);
                }
                double sprayHeight = Math.min(.7, .1 + .08 * channel.fall(i));
                for (int n = 0; n < Math.min(3, spray / 3); n++) {
                    level.addParticle(ParticleTypes.BUBBLE_POP, hit.getX() + .5 + level.random.nextGaussian() * .24,
                        surface + level.random.nextDouble() * sprayHeight, hit.getZ() + .5 + level.random.nextGaussian() * .24,
                        level.random.nextGaussian() * .04, .065, level.random.nextGaussian() * .04);
                }
                mist(level, hit, surface, channel.kelvin(), 1.45, level.random);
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
