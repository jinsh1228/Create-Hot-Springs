package net.createhotsprings.client;

import java.util.Arrays;
import java.util.EnumMap;
import net.createhotsprings.flow.ChannelEffects;
import net.createhotsprings.flow.ChannelEffects.WaterSound;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** One spatial loop per recording. Nearby blocks compete by audible level, never by tick order. */
final class WaterAudio {
    private static final EnumMap<WaterSound, Voice> voices = new EnumMap<>(WaterSound.class);
    // SPR traces the normal positional sound sources. No second echo or low-pass filter.
    private static final boolean PHYSICS = ModList.get().isLoaded("sound_physics_remastered");
    private static int ticks;
    private static int nextDrop;

    static void emit(Level world, Vec3 pos, WaterSound kind, float rate, float drop) {
        if (world != Minecraft.getInstance().level || rate <= 0) return;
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
                layer(pos, WaterSound.TRICKLE, near, gain * Mth.sqrt(Math.max(0, 1 - mix)), 1);
                layer(pos, WaterSound.STREAM, near, gain * Mth.sqrt(1 - Math.abs(mix - 1)), 1);
                layer(pos, WaterSound.RUSH, near, gain * Mth.sqrt(Math.max(0, mix - 1)), 1);
            }
            case FALL -> {
                layer(pos, kind, near, (.045f + .55f * flow) * (.45f + energy), 1.07f - energy * .14f);
                layer(pos, WaterSound.TRICKLE, near, .19f * (1 - flow), 1);
            }
            case OVERFLOW -> layer(pos, kind, near, .055f + .35f * flow, 1);
            case SPILL_IMPACT -> layer(pos, kind, near, (.075f + .45f * flow) * (.35f + energy), 1);
            case OUTLET -> layer(pos, kind, near, .06f + .37f * flow, 1);
            case SHOWER -> layer(pos, kind, near, (.10f + .61f * flow) * (.78f + energy), 1.04f - energy * .08f);
            case BUBBLES -> layer(pos, kind, near, .38f, 1);
            default -> { }
        }
        if ((kind == WaterSound.FALL || kind == WaterSound.SHOWER || kind == WaterSound.SPILL_IMPACT) && rate <= 2 && ticks >= nextDrop
                && world.random.nextFloat() < .24f) {
            nextDrop = ticks + 5 + world.random.nextInt(14);
            world.playLocalSound(pos.x, PHYSICS ? pos.y : pos.y - .15, pos.z, ChannelEffects.DRIP.get(),
                SoundSource.BLOCKS, .22f, .94f + world.random.nextFloat() * .12f, false);
        }
    }

    private static void layer(Vec3 pos, WaterSound kind, float near, float gain, float pitch) {
        float score = gain * near;
        if (score < .003f) return;
        Voice voice = voices.computeIfAbsent(kind, k -> new Voice(k, pos));
        if (score > voice.heard[0].score) {
            voice.heard[0] = new Heard(score, pos, gain, pitch);
        }
    }

    /** The loudest source of one stretch of four ticks. */
    private record Heard(float score, Vec3 source, float gain, float tone) {
        static final Heard NOTHING = new Heard(0, Vec3.ZERO, 0, 1);
    }

    /**
     * Sources report every fourth tick of the world, but the clock of the world is set by the server and jumps, so that a stretch of four ticks here
     * may pass without a report from water that runs on. A voice only falls silent, or turns to a quieter source, after this many of them.
     */
    private static final int REMEMBERED = 4;

    static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (mc.level == null) {
            voices.values().forEach(Voice::finish);
            voices.clear();
            return;
        }
        if (mc.isPaused() || ++ticks % 4 != 0) return;
        var manager = mc.getSoundManager();
        voices.values().removeIf(v -> {
            if (v.isStopped() || (v.started && !manager.isActive(v))) return true;
            v.listen();
            if (!v.started) {
                v.started = true;
                manager.play(v);
            }
            return false;
        });
    }

    private static final class Voice extends AbstractTickableSoundInstance {
        Vec3 source;
        float tone = 1;
        float target;
        boolean started;
        /** What was heard lately, the present stretch first. */
        final Heard[] heard = new Heard[REMEMBERED];

        Voice(WaterSound kind, Vec3 pos) {
            super(kind.event.get(), SoundSource.BLOCKS, RandomSource.create());
            Arrays.fill(heard, Heard.NOTHING);
            source = pos;
            looping = true;
            volume = .005f;
            x = pos.x;
            y = pos.y;
            z = pos.z;
        }

        void finish() { stop(); }

        /** Turns to the loudest source heard lately and begins a new stretch. */
        void listen() {
            var loudest = Heard.NOTHING;
            for (var one : heard) {
                if (one.score > loudest.score) {
                    loudest = one;
                }
            }
            target = loudest.gain;
            if (loudest.score > 0) {
                source = loudest.source;
                tone = loudest.tone;
            }
            System.arraycopy(heard, 0, heard, 1, REMEMBERED - 1);
            heard[0] = Heard.NOTHING;
        }

        @Override
        public void tick() {
            volume += .23f * (target - volume);
            pitch += .10f * (tone - pitch);
            // Sliding between two different jets can put the sound inside a wall.
            if (PHYSICS) {
                x = source.x;
                y = source.y;
                z = source.z;
            } else {
                x += .24 * (source.x - x);
                y += .24 * (source.y - y);
                z += .24 * (source.z - z);
            }
            if (target == 0 && volume < .002f) stop();
        }
    }
}
