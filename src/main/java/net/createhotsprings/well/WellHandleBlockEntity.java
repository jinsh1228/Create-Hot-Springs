package net.createhotsprings.well;

import net.createhotsprings.registry.HSBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Remembers when the lever was last worked, so that every player's client can swing it. */
public class WellHandleBlockEntity extends BlockEntity {
    /** Ticks one stroke of the lever takes to go down and come back. */
    public static final int SWING_TICKS = 10;
    private long strokeTime = -1000;

    public WellHandleBlockEntity(BlockPos pos, BlockState state) {
        super(HSBlockEntities.WELL_HANDLE.get(), pos, state);
    }

    public void stroke(long gameTime) {
        strokeTime = gameTime;
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    public long strokeTime() {
        return strokeTime;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        var tag = new CompoundTag();
        tag.putLong("stroke", strokeTime);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        // A saved world's clock restarts nowhere near a stroke, so an old one is only ever at rest.
        strokeTime = tag.contains("stroke") ? tag.getLong("stroke") : -1000;
    }
}
