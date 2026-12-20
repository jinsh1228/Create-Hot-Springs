package net.createhotsprings.flow;

import java.util.function.Supplier;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathHygiene;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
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

    private ChannelEffects() { }

    public static void mist(Level level, BlockPos pos, double y, double kelvin, double area, RandomSource random) {
        double ambient = BathHygiene.ambientKelvin(level.getBiome(pos).value().getBaseTemperature());
        double warmth = Mth.clamp((kelvin - ambient - 5) / 55, 0, 1.6);
        double evaporation = Mth.clamp((kelvin - 282) / 65, 0, 1.4);
        double intensity = area * warmth * evaporation;
        int count = Math.min(6, (int) (intensity + random.nextDouble()));
        for (int i = 0; i < count; i++) {
            double drift = Math.sin(level.getGameTime() * .011 + pos.getZ() * .15) * .012;
            level.addParticle(ParticleTypes.CLOUD, pos.getX() + .15 + random.nextDouble() * .7, y + .05,
                pos.getZ() + .15 + random.nextDouble() * .7, drift, .012 + warmth * (.016 + random.nextDouble() * .02), drift * .45);
        }
    }

    public static void tick(ChannelEntity channel, Level level) {
        var pos = channel.getBlockPos();
        long now = level.getGameTime() + Math.floorMod(pos.hashCode(), 47);
        if (channel.kelvin() > 0 && now % 4 == 0) {
            mist(level, pos, pos.getY() + (channel.heater() ? 1 : .4 + (channel.inletOffset() + channel.outletOffset()) / 2), channel.kelvin(), .55, level.random);
        }
        if (channel.flow() == 0) {
            return;
        }
        int height = 0;
        int loudest = 0;
        int outlets = 0;
        for (int i = 0; i < 3; i++) {
            if (channel.fall(i) >= 0) {
                outlets++;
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
        if (height > 0 && now % 2 == 0) {
            for (int i = 0; i < Math.min(6, 1 + rate); i++) {
                level.addParticle(ParticleTypes.SPLASH, impact.getX() + .5 + level.random.nextGaussian() * .18,
                    impact.getY() + .35, impact.getZ() + .5 + level.random.nextGaussian() * .18, 0, .08, 0);
            }
            mist(level, impact, impact.getY() + .4, channel.kelvin(), .7, level.random);
        }
        // Stagger adjacent reaches and limit the number of simultaneous voices in a yubatake.
        if (now % 42 == 0 && (height > 0 || channel.gate() || level.random.nextInt(3) == 0)) {
            float volume = Mth.clamp(.055f + .09f * (float) Math.sqrt(rate) + .025f * speed, .05f, .85f);
            float pitch = Mth.clamp(.78f + speed * .085f - .009f * rate, .73f, 1.45f);
            level.playLocalSound(impact.getX() + .5, impact.getY() + .3, impact.getZ() + .5,
                height > 0 ? FALL.get() : RUN.get(), SoundSource.BLOCKS, volume, pitch, false);
        }
    }
}
