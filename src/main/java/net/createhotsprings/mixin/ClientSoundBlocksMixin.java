package net.createhotsprings.mixin;

import net.createhotsprings.client.ClientBlocks;
import net.createhotsprings.client.SpringAudio;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
abstract class ClientSoundBlocksMixin {
    @Inject(method = "sendBlockUpdated", at = @At("HEAD"))
    private void hotSprings$changed(BlockPos pos, BlockState before, BlockState after, int flags, CallbackInfo ci) {
        if (before != after) {
            var level = (ClientLevel) (Object) this;
            SpringAudio.changed(level, pos);
            ClientBlocks.changed(level, pos);
        }
    }
}
