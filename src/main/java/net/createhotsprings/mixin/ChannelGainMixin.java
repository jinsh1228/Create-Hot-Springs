package net.createhotsprings.mixin;

import com.mojang.blaze3d.audio.Channel;
import net.createhotsprings.client.SpringAudio;
import org.lwjgl.openal.AL10;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Keep the game's gain separate on devices without low-pass filters. */
@Mixin(Channel.class)
abstract class ChannelGainMixin implements SpringAudio.Gain {
    @Shadow @Final private int source;
    @Unique private float hotSprings$volume;
    @Unique private float hotSprings$scale = 1;

    @ModifyVariable(method = "setVolume", at = @At("HEAD"), argsOnly = true)
    private float hotSprings$volume(float gain) {
        hotSprings$volume = gain;
        return gain * hotSprings$scale;
    }

    @Override
    public void hotSprings$scale(float scale) {
        hotSprings$scale = scale;
        AL10.alSourcef(source, AL10.AL_GAIN, hotSprings$volume * scale);
    }
}
