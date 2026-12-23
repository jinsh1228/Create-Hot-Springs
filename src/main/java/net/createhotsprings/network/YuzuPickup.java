package net.createhotsprings.network;

import io.netty.buffer.ByteBuf;
import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.registry.HSItems;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;

/** Drift is local. Check the visible point against the bath and the saved fruit against the server list. */
public record YuzuPickup(BlockPos inlet, int index, long origin, double x, double z) implements CustomPacketPayload {
    public static final Type<YuzuPickup> TYPE = new Type<>(CreateHotSprings.id("pick_yuzu"));
    public static final StreamCodec<ByteBuf, YuzuPickup> CODEC = StreamCodec.composite(
        BlockPos.STREAM_CODEC, YuzuPickup::inlet,
        ByteBufCodecs.VAR_INT, YuzuPickup::index,
        ByteBufCodecs.VAR_LONG, YuzuPickup::origin,
        ByteBufCodecs.DOUBLE, YuzuPickup::x,
        ByteBufCodecs.DOUBLE, YuzuPickup::z, YuzuPickup::new);

    @Override
    public Type<YuzuPickup> type() {
        return TYPE;
    }

    public static long key(Vec3 p) {
        return ((long) Math.floor(p.x * 64) << 32) | ((long) Math.floor(p.z * 64) & 0xffffffffL);
    }

    public boolean collect(Player player) {
        if (!(player.level() instanceof ServerLevel level) || player.isSpectator() || !player.isAlive()
                || !player.getMainHandItem().isEmpty() || !Double.isFinite(x) || !Double.isFinite(z)
                || !level.hasChunkAt(inlet) || !(level.getBlockEntity(inlet) instanceof BathSpoutBlockEntity bath)
                || !bath.shape().whole() || index < 0 || index >= bath.yuzu().size() || key(bath.yuzu().get(index)) != origin) {
            return false;
        }
        int i = (int) Math.floor(x);
        int j = (int) Math.floor(z);
        if (!bath.shape().contains(i, j)) {
            return false;
        }
        double top = bath.shape().surface(bath.water().amount());
        var point = new Vec3(x, Math.max(top + .03, bath.shape().bottomY(i, j) + .105), z);
        var eye = player.getEyePosition();
        if (!eye.closerThan(point, player.blockInteractionRange() + .2)
                || bath.covered(BlockPos.containing(x, bath.rimY() - 1, z))
                || level.clip(new ClipContext(eye, point, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player))
                    .getType() != net.minecraft.world.phys.HitResult.Type.MISS) {
            return false;
        }
        bath.takeYuzu(index);
        var stack = new ItemStack(HSItems.YUZU.get());
        if (!player.addItem(stack)) {
            player.drop(stack, false);
        }
        level.playSound(null, BlockPos.containing(point), net.minecraft.sounds.SoundEvents.ITEM_PICKUP,
            net.minecraft.sounds.SoundSource.PLAYERS, .35f, 1.2f);
        return true;
    }
}
