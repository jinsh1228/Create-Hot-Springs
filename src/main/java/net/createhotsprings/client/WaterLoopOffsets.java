package net.createhotsprings.client;

import java.util.Arrays;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import net.createhotsprings.mixin.ChannelAccessor;
import net.neoforged.neoforge.client.event.sound.PlaySoundSourceEvent;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.AL11;

/** Starts another copy in the widest gap between playheads of the same buffer. Only the sound thread touches OpenAL. */
final class WaterLoopOffsets {
    private static final IntOpenHashSet sources = new IntOpenHashSet();

    private WaterLoopOffsets() { }

    static void start(PlaySoundSourceEvent event) {
        if (!(event.getSound() instanceof LoopSound)) {
            return;
        }
        int source = ((ChannelAccessor) event.getChannel()).hotSprings$source();
        int buffer = AL10.alGetSourcei(source, AL10.AL_BUFFER);
        if (buffer == 0) {
            return;
        }
        int[] offsets = new int[sources.size()];
        int count = 0;
        for (var it = sources.iterator(); it.hasNext();) {
            int other = it.nextInt();
            if (other == source || !AL10.alIsSource(other) || AL10.alGetSourcei(other, AL10.AL_SOURCE_STATE) == AL10.AL_STOPPED) {
                it.remove();
            } else if (AL10.alGetSourcei(other, AL10.AL_BUFFER) == buffer) {
                offsets[count++] = AL10.alGetSourcei(other, AL11.AL_SAMPLE_OFFSET);
            }
        }
        sources.add(source);
        if (count == 0) {
            return;
        }
        int bytes = AL10.alGetBufferi(buffer, AL10.AL_CHANNELS) * AL10.alGetBufferi(buffer, AL10.AL_BITS) / 8;
        int frames = bytes > 0 ? AL10.alGetBufferi(buffer, AL10.AL_SIZE) / bytes : 0;
        if (frames > 0) {
            AL10.alSourcei(source, AL11.AL_SAMPLE_OFFSET, midpoint(offsets, count, frames));
        }
    }

    private static int midpoint(int[] offsets, int count, int frames) {
        Arrays.sort(offsets, 0, count);
        int start = offsets[count - 1];
        int gap = frames - start + offsets[0];
        for (int i = 1; i < count; i++) {
            if (offsets[i] - offsets[i - 1] > gap) {
                start = offsets[i - 1];
                gap = offsets[i] - start;
            }
        }
        return (start + gap / 2) % frames;
    }
}
