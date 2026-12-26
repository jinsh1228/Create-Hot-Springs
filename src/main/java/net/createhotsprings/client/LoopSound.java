package net.createhotsprings.client;

import java.util.IdentityHashMap;
import java.util.Map;

import net.createhotsprings.flow.FallAcoustics;
import net.createhotsprings.flow.WaterSurface;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * A loop of water that follows its source in place and loudness. The game's own falloff over a distance is off, as it ends in a wall of silence
 * a few blocks away: how loud the loop is at the player's ear is worked out every tick by {@link FallAcoustics#carry}.
 */
final class LoopSound extends AbstractTickableSoundInstance {
    static final boolean PHYSICS = ModList.get().isLoaded("sound_physics_remastered");
    /** Ticks in which a loop that has been begun anew takes over from the old one. */
    private static final int CROSS = 10;

    private Vec3 goal;
    private WaterSurface surface;
    private float gain;
    private float reference;
    private float range;
    private float tone;
    private final Speed speed;
    /** The loudness, without the fading of one loop into another. */
    private float heard;
    private int rising;
    private int leaving = -1;
    private int age;
    /** Where the player was as the loop began. */
    private Vec3 begun;

    // Use one speed per recording so separate playheads never sweep past each other.
    private static final Map<SoundEvent, Speed> speeds = new IdentityHashMap<>();

    private static final class Speed {
        float current;
        float weighted;
        float power;

        void advance() {
            if (power > 0) {
                current += .10f * (weighted / power - current);
                weighted = 0;
                power = 0;
            } else {
                current = 0;
            }
        }

        float sample(float tone, float volume) {
            float weight = volume * volume;
            weighted += tone * weight;
            power += weight;
            if (current == 0) {
                current = tone;
            }
            return current;
        }
    }

    static void advance(ClientTickEvent.Post event) {
        if (!Minecraft.getInstance().isPaused()) {
            for (var speed : speeds.values()) {
                speed.advance();
            }
        }
    }

    LoopSound(SoundEvent event, Vec3 at) {
        super(event, SoundSource.BLOCKS, RandomSource.create());
        speed = speeds.computeIfAbsent(event, key -> new Speed());
        goal = at;
        x = at.x;
        y = at.y;
        z = at.z;
        looping = true;
        attenuation = Attenuation.NONE;
        volume = 0;
        rising = CROSS;
        begun = SpringAudio.ear();
    }

    WaterSurface surface() {
        return surface;
    }

    /**
     * @param gain      how loud it is close by
     * @param reference how close one has to be for that
     * @param range     how far it is heard at all
     */
    void aim(Vec3 at, float gain, float reference, float range, float pitch, WaterSurface surface) {
        boolean first = age == 0;
        goal = at;
        this.gain = gain;
        this.surface = surface;
        this.reference = reference;
        this.range = range;
        tone = pitch;
        if (first) {
            this.pitch = speed.sample(tone, 0);
        }
    }

    void silence() {
        gain = 0;
    }

    /**
     * Sound Physics Remastered looks at what stands between a sound and the player as the sound begins, and by default never again. A loop heard
     * from behind a hill would stay muffled after the player has walked round it, so it is begun anew once the player has moved far enough.
     */
    boolean stale() {
        if (!PHYSICS || leaving >= 0 || age < 40 || heard <= 0) {
            return false;
        }
        var ear = SpringAudio.ear();
        double far = Math.max(8, .25 * ear.distanceTo(goal));
        return ear.distanceToSqr(begun) > far * far;
    }

    /** A new loop that takes over from this one without a step. */
    LoopSound renew(SoundEvent event) {
        var next = new LoopSound(event, goal);
        next.aim(goal, gain, reference, range, tone, surface);
        next.heard = heard;
        next.rising = 0;
        leaving = CROSS;
        return next;
    }

    /** Fades out and stops. */
    void retire() {
        if (leaving < 0) {
            leaving = CROSS;
        }
    }

    @Override
    public boolean canStartSilent() {
        return true;
    }

    @Override
    public void tick() {
        if (leaving >= 0) {
            volume = heard * Mth.sin(Mth.HALF_PI * leaving / CROSS);
            pitch = speed.sample(tone, volume);
            if (leaving-- == 0) {
                stop();
            }
            return;
        }
        age++;
        float target = gain <= 0 ? 0 : gain * FallAcoustics.carry(SpringAudio.ear().distanceTo(goal), reference, range);
        heard += .16f * (target - heard);
        if (PHYSICS || SpringAudio.enabled()) {
            x = goal.x;
            y = goal.y;
            z = goal.z;
        } else {
            x += .24 * (goal.x - x);
            y += .24 * (goal.y - y);
            z += .24 * (goal.z - z);
        }
        if (rising < CROSS) {
            rising++;
        }
        volume = heard * Mth.sin(Mth.HALF_PI * rising / CROSS);
        pitch = speed.sample(tone, volume);
        if (target == 0 && heard < .002f) {
            stop();
        }
    }
}
