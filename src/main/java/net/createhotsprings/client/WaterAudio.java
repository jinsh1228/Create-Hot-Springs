package net.createhotsprings.client;

import java.util.EnumMap;
import net.createhotsprings.flow.ChannelEffects;
import net.createhotsprings.flow.ChannelEffects.WaterSound;
import net.createhotsprings.flow.FallAcoustics;
import net.createhotsprings.flow.WaterSurface;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Independent positional loops, with a bounded mix even on a wide river. */
final class WaterAudio {
    private static final int LIMIT = 4;
    private static final EnumMap<WaterSound, Mix> mixes = new EnumMap<>(WaterSound.class);
    private static Level level;
    // SPR traces the normal positional sound sources. No second echo or low-pass filter.
    private static final boolean PHYSICS = LoopSound.PHYSICS;
    private static int ticks;
    private static int nextDrop;

    static void emit(Level world, Vec3 pos, WaterSound kind, float rate, float drop, long key, Vec3 end) {
        if (world != Minecraft.getInstance().level || rate <= 0) return;
        if (level != world) {
            reset(world);
        }
        if (!PHYSICS && !SpringAudio.enabled()) {
            pos = Vec3.atCenterOf(BlockPos.containing(pos));
        }
        float flow = Mth.sqrt(Math.min(1, rate / 16));
        float energy = Mth.sqrt(Mth.clamp(drop / 12, 0, 1));
        // Falling water carries further the harder it strikes. The rest is only heard close by.
        boolean falls = kind == WaterSound.FALL || kind == WaterSound.SPILL_IMPACT;
        float range = falls ? 20 + (ChannelEffects.HEARD - 20) * flow * energy : 20;
        float reference = falls ? 3 + 4 * flow * energy : 3;
        float near = FallAcoustics.carry(SpringAudio.ear().distanceTo(pos), reference, range);
        if (near <= 0) return;
        var surface = end != null && SpringAudio.enabled() ? jet(kind, key, pos, end) : null;
        var heard = new Source(key, pos, near, reference, range, end, surface);
        switch (kind) {
            case STREAM -> {
                // Equal-power crossfades: quiet rivulets, open channel, then turbulent rush.
                float mix = Mth.clamp(flow * 2 + .14f * drop, 0, 2);
                float gain = (.054f + .36f * flow) * (1 + .18f * drop);
                layer(heard, WaterSound.TRICKLE, gain * Mth.sqrt(Math.max(0, 1 - mix)), 1);
                layer(heard, WaterSound.STREAM, gain * Mth.sqrt(1 - Math.abs(mix - 1)), 1);
                layer(heard, WaterSound.RUSH, gain * Mth.sqrt(Math.max(0, mix - 1)), 1);
            }
            case FALL -> {
                layer(heard, kind, (.12f + .6f * flow) * (.55f + energy), 1.07f - energy * .14f);
                layer(heard, WaterSound.TRICKLE, .22f * (1 - flow), 1);
            }
            case OVERFLOW -> layer(heard, kind, .055f + .35f * flow, 1);
            case SPILL_IMPACT -> layer(heard, kind, (.12f + .5f * flow) * (.45f + energy), 1);
            case OUTLET -> layer(heard, kind, .06f + .37f * flow, 1);
            case SHOWER -> layer(heard, kind, (.10f + .61f * flow) * (.78f + energy), 1.04f - energy * .08f);
            case BUBBLES -> layer(heard, kind, .38f, 1);
            default -> { }
        }
        if ((kind == WaterSound.FALL || kind == WaterSound.SHOWER || kind == WaterSound.SPILL_IMPACT) && rate <= 2 && ticks >= nextDrop
                && world.random.nextFloat() < .24f) {
            nextDrop = ticks + 5 + world.random.nextInt(14);
            world.playLocalSound(pos.x, PHYSICS || SpringAudio.enabled() ? pos.y : pos.y - .15, pos.z, ChannelEffects.DRIP.get(),
                SoundSource.BLOCKS, .22f, .94f + world.random.nextFloat() * .12f, false);
        }
    }

    private static WaterSurface jet(WaterSound kind, long key, Vec3 pos, Vec3 end) {
        var mix = mixes.get(kind);
        if (mix != null) {
            for (var voice : mix.voices) {
                if (voice != null && voice.key == key && voice.source.surface != null
                        && pos.equals(voice.source.pos) && end.equals(voice.source.end)) {
                    return voice.source.surface;
                }
            }
        }
        return WaterSurface.jet(pos, end);
    }

    /** A place that water is heard from. */
    private record Source(long key, Vec3 pos, float near, float reference, float range, Vec3 end, WaterSurface surface) { }

    private static void layer(Source source, WaterSound kind, float gain, float pitch) {
        // Louder than the game can play is as loud as it can.
        gain = Math.min(1, gain);
        float score = gain * source.near;
        if (score >= .003f) {
            mixes.computeIfAbsent(kind, Mix::new).offer(source, score, gain, pitch);
        }
    }

    private static void reset(Level world) {
        for (var mix : mixes.values()) {
            for (var voice : mix.voices) {
                if (voice != null) {
                    Minecraft.getInstance().getSoundManager().stop(voice.sound);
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
        Source source;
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

        void offer(Source source, float score, float gain, float pitch) {
            // Keep the existing loop when two sources at the edge of the mix are almost tied.
            float priority = score * SpringAudio.audibility(source.pos, source.surface);
            for (var voice : voices) {
                if (voice != null && voice.key == source.key) {
                    priority *= 1.08f;
                    break;
                }
            }
            var heard = candidate(source.key, priority);
            if (heard == null) return;
            heard.source = source;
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
                if (heard.source.key == key) {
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
                if (voice.sound.isStopped() || !manager.isActive(voice.sound)) {
                    voices[i] = null;
                    continue;
                }
                // A server clock correction can skip a four-tick report.
                if (ticks - voice.last >= 16) {
                    voice.sound.silence();
                    voice.score = 0;
                }
                for (int j = 0; j < count; j++) {
                    if (best[j].source.key == voice.key) {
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
                    voices[slot].sound.retire();
                }
                var voice = new Voice(best[i].source.key, new LoopSound(kind.event.get(), best[i].source.pos));
                voice.listen(best[i]);
                voices[slot] = voice;
                manager.play(voice.sound);
            }
            count = 0;

            // Limit the combined power without letting a faint, distant source duck a nearby one.
            float power = 0;
            float peak = 0;
            for (var voice : voices) {
                if (voice != null && voice.score > 0) {
                    power += voice.score * voice.score;
                    peak = Math.max(peak, voice.score);
                }
            }
            float scale = power > 0 ? Math.min(1, 1.2f * peak / Mth.sqrt(power)) : 1;
            for (var voice : voices) {
                if (voice == null) continue;
                voice.aim(scale);
                if (voice.sound.stale()) {
                    voice.sound = voice.sound.renew(kind.event.get());
                    manager.play(voice.sound);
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

    /** The loop that plays for one source. */
    private static final class Voice {
        final long key;
        LoopSound sound;
        private Source source;
        private float gain;
        private float pitch;
        float score;
        int last;

        Voice(long key, LoopSound sound) {
            this.key = key;
            this.sound = sound;
        }

        void listen(Heard heard) {
            last = ticks;
            source = heard.source;
            gain = heard.gain;
            pitch = heard.pitch;
            score = heard.score;
        }

        void aim(float scale) {
            if (score > 0) {
                sound.aim(source.pos, gain * scale, source.reference, source.range, pitch, source.surface);
            }
        }
    }
}
