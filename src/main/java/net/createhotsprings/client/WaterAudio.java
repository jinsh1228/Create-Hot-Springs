package net.createhotsprings.client;

import java.util.EnumMap;
import net.createhotsprings.flow.ChannelEffects;
import net.createhotsprings.flow.ChannelEffects.WaterSound;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Independent positional loops, with a bounded mix even on a wide river. */
final class WaterAudio {
    private static final float[] SPEED = {1, 1.009f, .991f, 1.018f};
    private static final int LIMIT = SPEED.length;
    private static final EnumMap<WaterSound, Mix> mixes = new EnumMap<>(WaterSound.class);
    private static Level level;
    // SPR traces the normal positional sound sources. No second echo or low-pass filter.
    private static final boolean PHYSICS = ModList.get().isLoaded("sound_physics_remastered");
    private static int ticks;
    private static int nextDrop;

    static void emit(Level world, Vec3 pos, WaterSound kind, float rate, float drop, long key) {
        if (world != Minecraft.getInstance().level || rate <= 0) return;
        if (level != world) {
            reset(world);
        }
        if (!PHYSICS) pos = Vec3.atCenterOf(BlockPos.containing(pos));
        double squared = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(pos);
        if (squared >= 256) return;
        double distance = Math.sqrt(squared);
        float near = 1 - (float)distance / 16;
        float flow = Mth.sqrt(Math.min(1, rate / 16));
        float energy = Mth.sqrt(Mth.clamp(drop / 12, 0, 1));
        switch (kind) {
            case STREAM -> {
                // Equal-power crossfades: quiet rivulets, open channel, then turbulent rush.
                float mix = Mth.clamp(flow * 2 + .14f * drop, 0, 2);
                float gain = (.054f + .36f * flow) * (1 + .18f * drop);
                layer(key, pos, WaterSound.TRICKLE, near, gain * Mth.sqrt(Math.max(0, 1 - mix)), 1);
                layer(key, pos, WaterSound.STREAM, near, gain * Mth.sqrt(1 - Math.abs(mix - 1)), 1);
                layer(key, pos, WaterSound.RUSH, near, gain * Mth.sqrt(Math.max(0, mix - 1)), 1);
            }
            case FALL -> {
                layer(key, pos, kind, near, (.045f + .55f * flow) * (.45f + energy), 1.07f - energy * .14f);
                layer(key, pos, WaterSound.TRICKLE, near, .19f * (1 - flow), 1);
            }
            case OVERFLOW -> layer(key, pos, kind, near, .055f + .35f * flow, 1);
            case SPILL_IMPACT -> layer(key, pos, kind, near, (.075f + .45f * flow) * (.35f + energy), 1);
            case OUTLET -> layer(key, pos, kind, near, .06f + .37f * flow, 1);
            case SHOWER -> layer(key, pos, kind, near, (.10f + .61f * flow) * (.78f + energy), 1.04f - energy * .08f);
            case BUBBLES -> layer(key, pos, kind, near, .38f, 1);
            default -> { }
        }
        if ((kind == WaterSound.FALL || kind == WaterSound.SHOWER || kind == WaterSound.SPILL_IMPACT) && rate <= 2 && ticks >= nextDrop
                && world.random.nextFloat() < .24f) {
            nextDrop = ticks + 5 + world.random.nextInt(14);
            world.playLocalSound(pos.x, PHYSICS ? pos.y : pos.y - .15, pos.z, ChannelEffects.DRIP.get(),
                SoundSource.BLOCKS, .22f, .94f + world.random.nextFloat() * .12f, false);
        }
    }

    private static void layer(long key, Vec3 pos, WaterSound kind, float near, float gain, float pitch) {
        float score = gain * near;
        if (score >= .003f) {
            mixes.computeIfAbsent(kind, Mix::new).offer(key, pos, score, gain, pitch);
        }
    }

    private static void reset(Level world) {
        for (var mix : mixes.values()) {
            for (var voice : mix.voices) {
                if (voice != null) {
                    voice.finish();
                }
            }
        }
        mixes.clear();
        level = world;
        nextDrop = 0;
    }

    static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (level != mc.level) {
            reset(mc.level);
        }
        if (level == null || mc.isPaused() || ++ticks % 4 != 0) return;
        for (var mix : mixes.values()) {
            mix.play(mc.getSoundManager());
        }
    }

    private static final class Heard {
        long key;
        Vec3 pos;
        float score;
        float gain;
        float pitch;
        float priority;
        boolean matched;
    }

    private static final class Mix {
        final WaterSound kind;
        final Heard[] best = new Heard[LIMIT];
        final Voice[] voices = new Voice[LIMIT];
        int count;

        Mix(WaterSound kind) {
            this.kind = kind;
            for (int i = 0; i < LIMIT; i++) {
                best[i] = new Heard();
            }
        }

        void offer(long key, Vec3 pos, float score, float gain, float pitch) {
            // Keep the existing loop when two sources at the edge of the mix are almost tied.
            float priority = score;
            for (var voice : voices) {
                if (voice != null && voice.key == key) {
                    priority *= 1.08f;
                    break;
                }
            }
            var heard = candidate(key, priority);
            if (heard == null) return;
            heard.key = key;
            heard.pos = pos;
            heard.score = score;
            heard.priority = priority;
            heard.gain = gain;
            heard.pitch = pitch;
            heard.matched = false;
        }

        private Heard candidate(long key, float priority) {
            var weakest = best[0];
            for (int i = 0; i < count; i++) {
                var heard = best[i];
                if (heard.key == key) {
                    return priority > heard.priority ? heard : null;
                }
                if (heard.priority < weakest.priority) {
                    weakest = heard;
                }
            }
            if (count < LIMIT) return best[count++];
            return priority > weakest.priority ? weakest : null;
        }

        void play(SoundManager manager) {
            for (int i = 0; i < LIMIT; i++) {
                var voice = voices[i];
                if (voice == null) continue;
                if (voice.isStopped() || !manager.isActive(voice)) {
                    voices[i] = null;
                    continue;
                }
                // A server clock correction can skip a four-tick report.
                if (ticks - voice.last >= 16) {
                    voice.target = 0;
                }
                for (int j = 0; j < count; j++) {
                    if (best[j].key == voice.key) {
                        voice.listen(best[j]);
                        best[j].matched = true;
                        break;
                    }
                }
            }
            for (int i = 0; i < count; i++) {
                if (best[i].matched) continue;
                int slot = available();
                if (voices[slot] != null) {
                    voices[slot].fade();
                }
                var voice = new Voice(kind, best[i], slot);
                voices[slot] = voice;
                manager.play(voice);
            }
            count = 0;

            // Limit the combined power without letting a faint, distant source duck a nearby one.
            float power = 0;
            float peak = 0;
            for (var voice : voices) {
                if (voice != null && voice.target > 0) {
                    power += voice.score * voice.score;
                    peak = Math.max(peak, voice.score);
                }
            }
            float scale = power > 0 ? Math.min(1, 1.2f * peak / Mth.sqrt(power)) : 1;
            for (var voice : voices) {
                if (voice != null) {
                    voice.scale = scale;
                }
            }
        }

        private int available() {
            int oldest = 0;
            for (int i = 0; i < LIMIT; i++) {
                if (voices[i] == null) return i;
                if (voices[i].last < voices[oldest].last) {
                    oldest = i;
                }
            }
            return oldest;
        }
    }

    private static final class Voice extends AbstractTickableSoundInstance {
        final long key;
        final float variation;
        Vec3 pos;
        float tone;
        float target;
        float score;
        float scale = 1;
        int last;
        int fading;

        Voice(WaterSound kind, Heard heard, int slot) {
            super(kind.event.get(), SoundSource.BLOCKS, RandomSource.create());
            key = heard.key;
            // Loops of the same recording must not play in lockstep.
            variation = SPEED[slot];
            listen(heard);
            looping = true;
            volume = .005f;
            pitch = tone;
            x = pos.x;
            y = pos.y;
            z = pos.z;
        }

        void listen(Heard heard) {
            last = ticks;
            pos = heard.pos;
            tone = heard.pitch * variation;
            target = heard.gain;
            score = heard.score;
        }

        void finish() {
            stop();
        }

        void fade() {
            fading = 4;
        }

        @Override
        public void tick() {
            if (fading > 0) {
                volume *= (fading - 1f) / fading;
                if (--fading == 0) {
                    stop();
                }
                return;
            }
            volume += .23f * (target * scale - volume);
            pitch += .10f * (tone - pitch);
            if (PHYSICS) {
                x = pos.x;
                y = pos.y;
                z = pos.z;
            } else {
                x += .24 * (pos.x - x);
                y += .24 * (pos.y - y);
                z += .24 * (pos.z - z);
            }
            if (target == 0 && volume < .002f) stop();
        }
    }
}
