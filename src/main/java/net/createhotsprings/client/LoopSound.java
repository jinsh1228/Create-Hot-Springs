package net.createhotsprings.client;

import net.createhotsprings.flow.FallAcoustics;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

/**
 * A loop of water that follows its source in place and loudness. The game's own falloff over a distance is off, as it ends in a wall of silence
 * a few blocks away: how loud the loop is at the player's ear is worked out every tick by {@link FallAcoustics#carry}.
 */
final class LoopSound extends AbstractTickableSoundInstance {
    static final boolean PHYSICS = ModList.get().isLoaded("sound_physics_remastered");
    /** Ticks in which a loop that has been begun anew takes over from the old one. */
    private static final int CROSS = 10;

    private Vec3 goal;
    private float gain;
    private float reference;
    private float range;
    private float tone;
    private final float variation;
    /** The loudness, without the fading of one loop into another. */
    private float heard;
    private int rising;
    private int leaving = -1;
    private int age;
    /** Where the player was as the loop began. */
    private Vec3 begun;

    LoopSound(SoundEvent event, Vec3 at, float variation) {
        super(event, SoundSource.BLOCKS, RandomSource.create());
        this.variation = variation;
        goal = at;
        x = at.x;
        y = at.y;
        z = at.z;
        looping = true;
        attenuation = Attenuation.NONE;
        volume = 0;
        rising = CROSS;
        begun = ear();
    }

    /**
     * @param gain      how loud it is close by
     * @param reference how close one has to be for that
     * @param range     how far it is heard at all
     */
    void aim(Vec3 at, float gain, float reference, float range, float pitch) {
        boolean first = age == 0;
        goal = at;
        this.gain = gain;
        this.reference = reference;
        this.range = range;
        tone = pitch * variation;
        if (first) {
            this.pitch = tone;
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
        var ear = ear();
        double far = Math.max(8, .25 * ear.distanceTo(goal));
        return ear.distanceToSqr(begun) > far * far;
    }

    /** A new loop that takes over from this one without a step. */
    LoopSound renew(SoundEvent event) {
        var next = new LoopSound(event, goal, variation);
        next.aim(goal, gain, reference, range, tone / variation);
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

    private static Vec3 ear() {
        return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
    }

    @Override
    public boolean canStartSilent() {
        return true;
    }

    @Override
    public void tick() {
        if (leaving >= 0) {
            // Two loops of the same water are unrelated noise: at equal power their sum stays as loud.
            volume = heard * Mth.sin(Mth.HALF_PI * leaving / CROSS);
            if (leaving-- == 0) {
                stop();
            }
            return;
        }
        age++;
        float target = gain <= 0 ? 0 : gain * FallAcoustics.carry(ear().distanceTo(goal), reference, range);
        heard += .16f * (target - heard);
        pitch += .10f * (tone - pitch);
        if (PHYSICS) {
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
        if (target == 0 && heard < .002f) {
            stop();
        }
    }
}
