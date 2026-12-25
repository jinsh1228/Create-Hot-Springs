package net.createhotsprings.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import net.createhotsprings.bath.SpringBody;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** A server that forbids flying would take one who floats in a deep bath, which is no block of water, for someone who flies, and throw them out. */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class ServerGamePacketListenerImplMixin {
    @Shadow
    public ServerPlayer player;

    @ModifyExpressionValue(method = "handleMovePlayer",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;noBlocksAround(Lnet/minecraft/world/entity/Entity;)Z"))
    private boolean floatsInSprings(boolean inTheAir) {
        return inTheAir && !SpringBody.wet(player);
    }
}
