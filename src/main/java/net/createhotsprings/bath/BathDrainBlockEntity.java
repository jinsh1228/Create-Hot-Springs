package net.createhotsprings.bath;

import java.util.List;
import net.createhotsprings.flow.ChannelEffects;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;


import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.Inspectable;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.createhotsprings.registry.HSBlockEntities;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/**
 * A drain in the bath floor. Pumps draw from its sides and bottom: the bath water itself when it is set to drain, or only what the full
 * bath overflowed (held here, up to {@link #BUFFER}) when it is set to overflow.
 */
public class BathDrainBlockEntity extends BlockEntity implements Inspectable {
    /** Millibuckets of overflow a drain holds for the pump; more goes over the rim. */
    public static final int BUFFER = 1000;
    private static final String KEY = CreateHotSprings.MOD_ID + ".bath_drain.";

    private final IFluidHandler outlet = new Outlet();
    private DrainMode mode = DrainMode.CLOSED;
    private BlockPos spout;
    private FluidStack held = FluidStack.EMPTY;

    public BathDrainBlockEntity(BlockPos pos, BlockState state) {
        super(HSBlockEntities.BATH_DRAIN.get(), pos, state);
    }

    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        // Reusable water is available only with Create. Above is the bath.
        if (!CreateHotSprings.hasCreate()) {
            return;
        }
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, HSBlockEntities.BATH_DRAIN.get(),
            (drain, side) -> side == Direction.UP ? null : drain.outlet);
    }

    private void sendData() {
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
        }
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        var tag = saveWithoutMetadata(registries);
        if (spout != null) {
            tag.putLong("spout", spout.asLong());
        }
        return tag;
    }

    public IFluidHandler outlet() {
        return outlet;
    }

    public DrainMode mode() {
        return mode;
    }

    public void setMode(DrainMode value) {
        mode = value;
        sendData();
        var linked = spoutEntity();
        if (linked != null) {
            linked.requestSync();
        }
    }

    /** Overflow held for the pump. */
    public FluidStack held() {
        return held.copy();
    }

    /** The spout of the bath this drain is in, set by the spout each time it finds its shape. */
    void link(BlockPos spout) {
        if (spout == null ? this.spout != null : !spout.equals(this.spout)) {
            this.spout = spout;
            sendData();
        }
    }

    // Aggregate actual intake, never simulations or the later removal of buffered overflow.
    private int intake;
    private long audibleUntil;
    private float audibleRate;

    void flushIntake(Level world) {
        if (intake > 0) {
            world.blockEvent(worldPosition, getBlockState().getBlock(), 1, Math.min(255, intake));
            intake = 0;
        }
    }

    void beginDrainSound(long now, int amount) {
        audibleUntil = now + 10;
        audibleRate = amount / 10f;
    }

    void drainSound(Level world) {
        if (world.getGameTime() < audibleUntil && audibleRate > 0) {
            ChannelEffects.audio.emit(world, Vec3.atBottomCenterOf(worldPosition).add(0, 1.02, 0),
                ChannelEffects.WaterSound.DRAIN, audibleRate, 0);
        }
    }

    /** An open outlet discards water by gravity. */
    void gravityFlow() {
        if (mode == DrainMode.CLOSED || level == null) {
            return;
        }
        var below = worldPosition.below();
        if (level.isEmptyBlock(below)) {
            take(250, IFluidHandler.FluidAction.EXECUTE);
        }
    }

    public boolean linked() {
        return spout != null;
    }

    private BathSpoutBlockEntity spoutEntity() {
        return spout != null && level != null && level.getBlockEntity(spout) instanceof BathSpoutBlockEntity linked ? linked : null;
    }

    /** Takes what the bath overflowed, as far as there is room; returns how much. */
    int receiveOverflow(FluidStack overflow) {
        int room = BUFFER - held.getAmount();
        int taken = Math.min(room, overflow.getAmount());
        if (taken <= 0) {
            return 0;
        }
        // The overflow is the bath water as it is now; what is held already takes its make-up, since it came out of the same bath.
        intake += taken;
        held = overflow.copyWithAmount(held.getAmount() + taken);
        setChanged();
        return taken;
    }

    /** Gives back to the bath what it overflowed here and no pump has drawn off yet, up to {@code wanted}. */
    FluidStack takeBack(int wanted) {
        int amount = Math.min(wanted, held.getAmount());
        if (amount <= 0 || mode() != DrainMode.OVERFLOW) {
            return FluidStack.EMPTY;
        }
        var stack = held.copyWithAmount(amount);
        held = held.getAmount() == amount ? FluidStack.EMPTY : held.copyWithAmount(held.getAmount() - amount);
        setChanged();
        return stack;
    }

    private FluidStack take(int wanted, IFluidHandler.FluidAction action) {
        if (wanted <= 0) {
            return FluidStack.EMPTY;
        }
        switch (mode()) {
            case DRAIN -> {
                var linked = spoutEntity();
                var removed = linked == null ? FluidStack.EMPTY : linked.drainAt(worldPosition, wanted, action);
                if (action.execute()) {
                    intake += removed.getAmount();
                }
                return removed;
            }
            case OVERFLOW -> {
                int amount = Math.min(wanted, held.getAmount());
                if (amount <= 0) {
                    return FluidStack.EMPTY;
                }
                var stack = held.copyWithAmount(amount);
                if (action.execute()) {
                    held = held.getAmount() == amount ? FluidStack.EMPTY : held.copyWithAmount(held.getAmount() - amount);
                    setChanged();
                }
                return stack;
            }
            default -> {
                return FluidStack.EMPTY;
            }
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("ScrollValue", mode.ordinal());
        if (!held.isEmpty()) {
            tag.put("held", held.save(registries));
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        int index = tag.getInt("ScrollValue");
        mode = index >= 0 && index < DrainMode.values().length ? DrainMode.values()[index] : DrainMode.CLOSED;
        held = tag.contains("held") ? FluidStack.parseOptional(registries, tag.getCompound("held")) : FluidStack.EMPTY;
        if (level != null && level.isClientSide) {
            spout = tag.contains("spout") ? BlockPos.of(tag.getLong("spout")) : null;
        }
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean sneaking) {
        tooltip.add(Component.literal("    ").append(Component.translatable(KEY + "title")));
        if (spout == null) {
            tooltip.add(Component.literal("    ").append(Component.translatable(KEY + "unlinked").withStyle(ChatFormatting.RED)));
        }
        tooltip.add(Component.literal("    ").append(Component.translatable(KEY + "current", Component.translatable(mode().getTranslationKey()))));
        if (!held.isEmpty()) {
            tooltip.add(Component.literal("    ").append(Component.translatable(KEY + "held", held.getAmount(), BUFFER)));
        }
        return true;
    }

    /** Gives the bath water to pumps; nothing can be poured in through a drain. */
    private final class Outlet implements IFluidHandler {
        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            return CreateHotSprings.hasCreate() && tank == 0 ? take(Integer.MAX_VALUE, FluidAction.SIMULATE) : FluidStack.EMPTY;
        }

        @Override
        public int getTankCapacity(int tank) {
            return BUFFER;
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return false;
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return 0;
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            if (!CreateHotSprings.hasCreate() || resource.isEmpty()) {
                return FluidStack.EMPTY;
            }
            var available = take(resource.getAmount(), FluidAction.SIMULATE);
            if (available.isEmpty() || !FluidStack.isSameFluidSameComponents(available, resource)) {
                return FluidStack.EMPTY;
            }
            return take(resource.getAmount(), action);
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            return CreateHotSprings.hasCreate() ? take(maxDrain, action) : FluidStack.EMPTY;
        }
    }
}
