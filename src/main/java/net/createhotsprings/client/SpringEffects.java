package net.createhotsprings.client;

import static org.lwjgl.openal.EXTEfx.*;

import com.mojang.blaze3d.audio.Channel;
import com.mojang.logging.LogUtils;
import net.createhotsprings.client.SpringRoom.Response;
import net.createhotsprings.mixin.ChannelAccessor;
import org.lwjgl.openal.AL;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.AL11;
import org.lwjgl.openal.ALC10;
import org.lwjgl.openal.EXTSourceRadius;

/** Owned by the sound executor until SoundEngine has flushed it and released its channels. */
final class SpringEffects {
    private static final int FADE = 16;
    private final int[] slots = new int[2];
    private boolean ready;
    private int filter;
    private int reverb;
    private int active;
    private int fade;
    private Response room;
    private Response next;

    private void open(Response initial) {
        ready = true;
        if (AL.getCapabilities().ALC_EXT_EFX) {
            filter = alGenFilters();
            alFilteri(filter, AL_FILTER_TYPE, AL_FILTER_LOWPASS);
            if (AL10.alGetError() != AL10.AL_NO_ERROR) {
                if (filter != 0) {
                    alDeleteFilters(filter);
                }
                filter = 0;
            }
            long device = ALC10.alcGetContextsDevice(ALC10.alcGetCurrentContext());
            int sends = ALC10.alcGetInteger(device, ALC_MAX_AUXILIARY_SENDS);
            if (filter != 0 && sends > 0) {
                reverb = alGenEffects();
                alEffecti(reverb, AL_EFFECT_TYPE, AL_EFFECT_REVERB);
                if (AL10.alGetError() == AL10.AL_NO_ERROR) {
                    for (int i = 0; i < Math.min(sends, slots.length); i++) {
                        int slot = alGenAuxiliaryEffectSlots();
                        if (AL10.alGetError() != AL10.AL_NO_ERROR) {
                            break;
                        }
                        slots[i] = slot;
                        volume(i, 0);
                    }
                }
            }
        }
        room = initial;
        if (slots[0] != 0) {
            tune(0, initial);
            volume(0, initial.send());
        }
        LogUtils.getLogger().info("Hot spring acoustics: {}",
            filter == 0 ? "volume only" : slots[0] == 0 ? "low-pass only" : slots[1] == 0 ? "low-pass and reverb" : "low-pass and two reverb sends");
    }

    private void tune(int index, Response response) {
        float enclosed = response.enclosure();
        float size = response.delay() / .06f;
        alEffectf(reverb, AL_REVERB_DENSITY, .68f + .32f * size);
        alEffectf(reverb, AL_REVERB_DIFFUSION, .65f + .35f * enclosed);
        alEffectf(reverb, AL_REVERB_GAIN, .44f);
        alEffectf(reverb, AL_REVERB_GAINHF, response.brightness());
        alEffectf(reverb, AL_REVERB_DECAY_TIME, response.decay());
        alEffectf(reverb, AL_REVERB_DECAY_HFRATIO, .22f + .7f * response.brightness() - .08f * size);
        alEffectf(reverb, AL_REVERB_REFLECTIONS_GAIN, .62f - .34f * size);
        alEffectf(reverb, AL_REVERB_REFLECTIONS_DELAY, response.delay());
        float tail = .6f + enclosed * (.45f + .42f * size);
        alEffectf(reverb, AL_REVERB_LATE_REVERB_GAIN, tail * Math.min(1, .25f + 4 * enclosed));
        alEffectf(reverb, AL_REVERB_LATE_REVERB_DELAY, .006f + response.delay() * .42f);
        alAuxiliaryEffectSloti(slots[index], AL_EFFECTSLOT_EFFECT, reverb);
    }

    private void volume(int index, float gain) {
        alAuxiliaryEffectSlotf(slots[index], AL_EFFECTSLOT_GAIN, gain);
    }

    void move(Response target) {
        if (slots[0] == 0) {
            return;
        }
        if (fade == 0) {
            if (Math.abs(room.send() - target.send()) < .05f && Math.abs(room.decay() - target.decay()) < .12f
                    && Math.abs(room.delay() - target.delay()) < .004f && Math.abs(room.brightness() - target.brightness()) < .05f) {
                return;
            }
            next = target;
            if (slots[1] != 0) {
                tune(1 - active, next);
            }
        }
        float t = ++fade / (float) FADE;
        if (slots[1] != 0) {
            volume(active, room.send() * (1 - t));
            volume(1 - active, next.send() * t);
        } else if (fade <= FADE / 2) {
            volume(0, room.send() * (1 - t * 2));
            if (fade == FADE / 2) {
                tune(0, next);
            }
        } else {
            volume(0, next.send() * (t * 2 - 1));
        }
        if (fade == FADE) {
            room = next;
            active = slots[1] == 0 ? 0 : 1 - active;
            fade = 0;
        }
    }

    void radius(Channel channel, float radius) {
        if (AL.getCapabilities().AL_EXT_SOURCE_RADIUS) {
            AL10.alSourcef(((ChannelAccessor) channel).hotSprings$source(), EXTSourceRadius.AL_SOURCE_RADIUS, radius);
        }
    }

    void apply(Channel channel, Response initial, float gain, float high, float send) {
        if (!ready) {
            open(initial);
        }
        if (filter == 0) {
            ((SpringAudio.ChannelControl) channel).hotSprings$scale(gain);
            return;
        }
        int source = ((ChannelAccessor) channel).hotSprings$source();
        // EFX copies the current filter parameters when the filter is attached.
        alFilterf(filter, AL_LOWPASS_GAIN, gain);
        alFilterf(filter, AL_LOWPASS_GAINHF, high);
        AL10.alSourcei(source, AL_DIRECT_FILTER, filter);
        if (slots[0] != 0) {
            alFilterf(filter, AL_LOWPASS_GAIN, send);
            for (int i = 0; i < slots.length && slots[i] != 0; i++) {
                AL11.alSource3i(source, AL_AUXILIARY_SEND_FILTER, slots[i], i, filter);
            }
        }
    }

    void detach(Channel channel) {
        radius(channel, 0);
        if (filter == 0) {
            ((SpringAudio.ChannelControl) channel).hotSprings$scale(1);
            return;
        }
        int source = ((ChannelAccessor) channel).hotSprings$source();
        AL10.alSourcei(source, AL_DIRECT_FILTER, AL_FILTER_NULL);
        for (int i = 0; i < slots.length && slots[i] != 0; i++) {
            AL11.alSource3i(source, AL_AUXILIARY_SEND_FILTER, AL_EFFECTSLOT_NULL, i, AL_FILTER_NULL);
        }
    }

    void close() {
        for (int i = 0; i < slots.length; i++) {
            if (slots[i] != 0) {
                alDeleteAuxiliaryEffectSlots(slots[i]);
                slots[i] = 0;
            }
        }
        if (reverb != 0) {
            alDeleteEffects(reverb);
            reverb = 0;
        }
        if (filter != 0) {
            alDeleteFilters(filter);
            filter = 0;
        }
        active = 0;
        fade = 0;
        ready = false;
    }
}
