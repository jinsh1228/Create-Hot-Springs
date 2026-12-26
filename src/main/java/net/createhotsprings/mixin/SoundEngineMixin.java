package net.createhotsprings.mixin;

import java.util.Map;

import net.createhotsprings.client.SpringAudio;
import net.minecraft.client.Camera;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SoundEngine.class)
abstract class SoundEngineMixin {
    @Shadow @Final private Map<SoundInstance, ChannelAccess.ChannelHandle> instanceToChannel;
    @Shadow @Final private ChannelAccess channelAccess;

    // Queue the filters after initial gain and position but before either buffer can start playing.
    @Inject(method = "play", at = @At(value = "INVOKE", shift = At.Shift.AFTER, ordinal = 0,
        target = "Lnet/minecraft/client/sounds/ChannelAccess$ChannelHandle;execute(Ljava/util/function/Consumer;)V"))
    private void hotSprings$prepare(SoundInstance sound, CallbackInfo ci) {
        SpringAudio.prepare(sound, instanceToChannel, channelAccess);
    }

    @Inject(method = "updateSource", at = @At("TAIL"))
    private void hotSprings$align(Camera camera, CallbackInfo ci) {
        SpringAudio.align(camera);
    }

    @Inject(method = "stopAll", at = @At("TAIL"))
    private void hotSprings$release(CallbackInfo ci) {
        SpringAudio.release();
    }
}
