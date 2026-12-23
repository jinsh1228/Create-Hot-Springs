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

    /** Lays {@code player} on the slab at {@code foot}, with the head toward {@code head}. */
    public static boolean lie(Level level, BlockPos foot, net.minecraft.core.Direction head, Player player, double height) {
        if (!level.getEntitiesOfClass(SeatEntity.class, new net.minecraft.world.phys.AABB(foot)).isEmpty()) {
            return false;
        }
        var seat = new SeatEntity(HSEntities.SEAT.get(), level);
        // A lying body reaches from the seat to the head end.
        seat.setPos(foot.getX() + .5 - head.getStepX() * .36, foot.getY() + height, foot.getZ() + .5 - head.getStepZ() * .36);
        seat.setYRot(head.toYRot());
        level.addFreshEntity(seat);
        player.startRiding(seat);
        return true;
    }

    /** Whether the rider lies down instead of sitting. */
    public boolean lying() {
        return level().getBlockState(blockPosition()).getBlock() instanceof net.createhotsprings.spa.StoneBathBlock;
    }

    @Override
    public boolean shouldRiderSit() {
        return !lying();
    }

    @Override
    protected void addPassenger(Entity passenger) {
        super.addPassenger(passenger);
        if (passenger instanceof Player player && lying()) {
            player.setForcedPose(net.minecraft.world.entity.Pose.SLEEPING);
        }
    }

    @Override
    protected void removePassenger(Entity passenger) {
        super.removePassenger(passenger);
        if (passenger instanceof Player player && player.getForcedPose() == net.minecraft.world.entity.Pose.SLEEPING) {
            player.setForcedPose(null);
        }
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
        return onRestChair() || lying() || block.is(HSBlocks.SAUNA_BENCH.get()) || block.getBlock() instanceof net.createhotsprings.decor.ZabutonBlock
            || block.getBlock() instanceof net.createhotsprings.flow.NozzleBlock nozzle && nozzle.kind() == net.createhotsprings.flow.NozzleBlock.Kind.SEAT;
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
