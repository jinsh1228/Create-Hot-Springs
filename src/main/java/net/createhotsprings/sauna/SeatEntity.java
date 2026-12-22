package net.createhotsprings.sauna;

import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** The invisible seat a rest chair or a floor cushion puts a player on. It is never saved: it goes when its rider gets up or the chair is broken. */
public class SeatEntity extends Entity {
    public SeatEntity(EntityType<?> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    /** Sits {@code player} on the chair at {@code pos}; false if somebody already sits there. */
    public static boolean sit(Level level, BlockPos pos, Player player) {
        return sit(level, pos, player, .3);
    }

    /** The same on any seat; {@code height} is how far above the bottom of the block the seat itself stands. */
    public static boolean sit(Level level, BlockPos pos, Player player, double height) {
        if (!level.getEntitiesOfClass(SeatEntity.class, new net.minecraft.world.phys.AABB(pos)).isEmpty()) {
            return false;
        }
        var seat = new SeatEntity(HSEntities.SEAT.get(), level);
        seat.setPos(pos.getX() + .5, pos.getY() + height, pos.getZ() + .5);
        level.addFreshEntity(seat);
        player.startRiding(seat);
        return true;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            return;
        }
        if (getPassengers().isEmpty() || !seat()) {
            discard();
        }
    }

    private boolean seat() {
        var block = level().getBlockState(blockPosition());
        return onRestChair() || block.getBlock() instanceof net.createhotsprings.decor.ZabutonBlock;
    }

    /** Only a rest chair gives the rest that follows a cold bath. */
    public boolean onRestChair() {
        return level().getBlockState(blockPosition()).is(HSBlocks.REST_CHAIR.get());
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) { }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) { }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) { }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    protected boolean canRide(Entity entity) {
        return true;
    }

    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity passenger, net.minecraft.world.entity.EntityDimensions dimensions, float scale) {
        return Vec3.ZERO;
    }
}
