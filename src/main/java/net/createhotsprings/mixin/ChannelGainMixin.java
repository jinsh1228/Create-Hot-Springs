package net.createhotsprings.mixin;

import com.mojang.blaze3d.audio.Channel;
import net.createhotsprings.client.SpringAudio;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.openal.AL10;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Preserve the game's gain and source position across tickable sound updates. */
@Mixin(Channel.class)
abstract class ChannelGainMixin implements SpringAudio.ChannelControl {
    @Shadow @Final private int source;
    @Unique private float hotSprings$volume;
    @Unique private float hotSprings$scale = 1;
    @Unique private Vec3 hotSprings$offset = Vec3.ZERO;

    @ModifyVariable(method = "setSelfPosition", at = @At("HEAD"), argsOnly = true)
    private Vec3 hotSprings$position(Vec3 position) {
        return hotSprings$offset == Vec3.ZERO ? position : position.add(hotSprings$offset);
    }

    @Override
    public void hotSprings$offset(Vec3 offset, Vec3 position) {
        hotSprings$offset = offset;
        AL10.alSource3f(source, AL10.AL_POSITION, (float) (position.x + offset.x), (float) (position.y + offset.y), (float) (position.z + offset.z));
    }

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
