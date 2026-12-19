package net.createhotsprings.bath;

import java.util.List;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.CenteredSideValueBoxTransform;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollOptionBehaviour;

import net.createhotsprings.CreateHotSprings;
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
public class BathDrainBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation {
    /** Millibuckets of overflow a drain holds for the pump; more goes over the rim. */
    public static final int BUFFER = 1000;
    private static final String KEY = CreateHotSprings.MOD_ID + ".bath_drain.";

    private final IFluidHandler outlet = new Outlet();
    private ScrollOptionBehaviour<DrainMode> mode;
    private BlockPos spout;
    private FluidStack held = FluidStack.EMPTY;

    public BathDrainBlockEntity(BlockPos pos, BlockState state) {
        super(HSBlockEntities.BATH_DRAIN.get(), pos, state);
    }

    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        // Not upward: above is the bath.
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, HSBlockEntities.BATH_DRAIN.get(),
            (drain, side) -> side == Direction.UP ? null : drain.outlet);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
        mode = new ScrollOptionBehaviour<>(DrainMode.class, Component.translatable(KEY + "mode"), this,
            new CenteredSideValueBoxTransform((state, direction) -> direction == Direction.UP));
        mode.withCallback(value -> {
            if (spoutEntity() instanceof BathSpoutBlockEntity linked) {
                linked.requestSync();
            }
        });
        behaviours.add(mode);
    }

    public IFluidHandler outlet() {
        return outlet;
    }

    public DrainMode mode() {
        return mode == null ? DrainMode.CLOSED : mode.get();
    }

    public void setMode(DrainMode value) {
        mode.setValue(value.ordinal());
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
        held = overflow.copyWithAmount(held.getAmount() + taken);
        setChanged();
        return taken;
    }

    private FluidStack take(int wanted, IFluidHandler.FluidAction action) {
        if (wanted <= 0) {
            return FluidStack.EMPTY;
        }
        switch (mode()) {
            case DRAIN -> {
                var linked = spoutEntity();
                return linked == null ? FluidStack.EMPTY : linked.drain(wanted, action);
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
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        if (!held.isEmpty()) {
            tag.put("held", held.save(registries));
        }
        if (clientPacket && spout != null) {
            tag.putLong("spout", spout.asLong());
        }
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        held = tag.contains("held") ? FluidStack.parseOptional(registries, tag.getCompound("held")) : FluidStack.EMPTY;
        if (clientPacket) {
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
            return tank == 0 ? take(Integer.MAX_VALUE, FluidAction.SIMULATE) : FluidStack.EMPTY;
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
            if (resource.isEmpty()) {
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
            return take(maxDrain, action);
        }
    }
}
