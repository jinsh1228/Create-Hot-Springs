package net.createhotsprings.bath;

import java.util.List;
import java.util.Locale;

import net.createhotsprings.Inspectable;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.registry.HSBlockEntities;
import net.createhotsprings.registry.HSComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/**
 * A sand filter for bath water (DESIGN.md 11.3, 14). Water drained from a bath goes in at the back; the sand holds back a share of its dirt,
 * and the water waits at the front for a pump. The sand does not take out bacteria, and the dirt it holds clogs it: it filters less the
 * fuller it is, and from half full the dirt in it breeds bacteria into the water passing through, until it is backwashed. Water that never
 * was in a bath (no treatment) passes as it is.
 */
public class BathFilterBlockEntity extends BlockEntity implements Inspectable {
    /** Millibuckets of filtered water held for the pump. */
    public static final int BUFFER = 1000;
    /** Share of the dirt clean sand holds back in one pass. */
    public static final double FILTER_SHARE = 0.6;
    /** Dirt (units of dirt × 1000 mB) the sand holds when fully clogged: about a week of one bather's dirt. */
    public static final double MAX_LOAD = 4000;
    /** From this share of {@link #MAX_LOAD} the sand breeds bacteria, up to this much more in the water at a full load. */
    public static final double BREEDING_LOAD = 0.5;
    public static final double CLOGGED_BACTERIA = 20;
    private static final String KEY = CreateHotSprings.MOD_ID + ".bath_filter.";

    private final IFluidHandler inlet = new Inlet();
    private final IFluidHandler outlet = new Outlet();
    private FluidStack held = FluidStack.EMPTY;
    private double load;

    public BathFilterBlockEntity(BlockPos pos, BlockState state) {
        super(HSBlockEntities.BATH_FILTER.get(), pos, state);
    }

    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        if (!CreateHotSprings.hasCreate()) {
            return;
        }
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, HSBlockEntities.BATH_FILTER.get(), (filter, side) -> {
            var facing = filter.getBlockState().getValue(BathFilterBlock.FACING);
            if (side == facing) {
                return filter.outlet;
            }
            return side == facing.getOpposite() ? filter.inlet : null;
        });
    }

    public FluidStack held() {
        return held.copy();
    }

    /** The dirt the sand holds, as a share of what clogs it. */
    public double clogging() {
        return Math.min(1, load / MAX_LOAD);
    }

    /** Washes the dirt out of the sand. */
    public void backwash() {
        if (!CreateHotSprings.hasCreate()) {
            return;
        }
        load = 0;
        changed();
    }

    /**
     * {@code stack} after a pass through the sand as it is now: less dirt, and more bacteria from a clogged bed. Returns the filtered stack and
     * adds what was held back to the load when {@code execute}.
     */
    public FluidStack filter(FluidStack stack, boolean execute) {
        var treatment = stack.get(HSComponents.TREATMENT.get());
        if (!CreateHotSprings.hasCreate() || treatment == null || stack.isEmpty()) {
            return stack.copy();
        }
        double share = FILTER_SHARE * (1 - clogging());
        double removed = treatment.dirt() * share;
        double breeding = Math.max(0, (clogging() - BREEDING_LOAD) / (1 - BREEDING_LOAD)) * CLOGGED_BACTERIA;
        var filtered = stack.copy();
        filtered.set(HSComponents.TREATMENT.get(), treatment.withDirt(treatment.dirt() - removed, Math.min(100, treatment.bacteria() + breeding)));
        if (execute) {
            load = Math.min(MAX_LOAD, load + removed * stack.getAmount() / 1000.0);
        }
        return filtered;
    }

    /** What clients last heard: the clogging in percent and the water held to the hundred millibuckets. */
    private long sent = -1;

    private void changed() {
        setChanged();
        long now = Math.round(clogging() * 100) * 100 + held.getAmount() / 100;
        if (level != null && !level.isClientSide && now != sent) {
            sent = now;
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!held.isEmpty()) {
            tag.put("held", held.save(registries));
        }
        tag.putDouble("load", load);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        held = tag.contains("held") ? FluidStack.parseOptional(registries, tag.getCompound("held")) : FluidStack.EMPTY;
        load = tag.getDouble("load");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        var tag = super.getUpdateTag(registries);
        saveAdditional(tag, registries);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean sneaking) {
        tooltip.add(Component.literal("    ").append(Component.translatable(KEY + "title")));
        double clogging = clogging();
        var color = clogging >= BREEDING_LOAD ? ChatFormatting.GOLD : ChatFormatting.WHITE;
        tooltip.add(Component.literal("    ").append(Component.translatable(KEY + "clogging", Math.round(clogging * 100)).withStyle(color)));
        tooltip.add(Component.literal("    ").append(Component.translatable(KEY + "share",
            String.format(Locale.ROOT, "%.0f", FILTER_SHARE * (1 - clogging) * 100))));
        if (clogging >= BREEDING_LOAD) {
            tooltip.add(Component.literal("    ").append(Component.translatable(KEY + "breeding").withStyle(ChatFormatting.GOLD)));
        }
        if (!held.isEmpty()) {
            tooltip.add(Component.literal("    ").append(Component.translatable(KEY + "held", held.getAmount(), BUFFER).withStyle(ChatFormatting.GRAY)));
        }
        return true;
    }

    /** Takes water at the back, filtered as it comes in; it waits with water of the same make-up only. */
    private final class Inlet implements IFluidHandler {
        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            return FluidStack.EMPTY;
        }

        @Override
        public int getTankCapacity(int tank) {
            return BUFFER;
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            var incoming = BathWater.Incoming.of(stack);
            return CreateHotSprings.hasCreate() && incoming.isPresent() && !incoming.get().disinfectant();
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            if (resource.isEmpty() || !isFluidValid(0, resource)) {
                return 0;
            }
            var filtered = filter(resource, false);
            if (!held.isEmpty() && !FluidStack.isSameFluidSameComponents(held, filtered)) {
                return 0;
            }
            int amount = Math.min(resource.getAmount(), BUFFER - held.getAmount());
            if (amount <= 0) {
                return 0;
            }
            if (action.execute()) {
                var taken = filter(resource.copyWithAmount(amount), true);
                if (held.isEmpty()) {
                    held = taken;
                } else {
                    held.grow(amount);
                }
                changed();
            }
            return amount;
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            return FluidStack.EMPTY;
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            return FluidStack.EMPTY;
        }
    }

    /** Gives the filtered water to a pump at the front. */
    private final class Outlet implements IFluidHandler {
        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            return CreateHotSprings.hasCreate() ? held.copy() : FluidStack.EMPTY;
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
            if (held.isEmpty() || !FluidStack.isSameFluidSameComponents(held, resource)) {
                return FluidStack.EMPTY;
            }
            return drain(resource.getAmount(), action);
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            if (!CreateHotSprings.hasCreate()) {
                return FluidStack.EMPTY;
            }
            int amount = Math.min(maxDrain, held.getAmount());
            if (amount <= 0) {
                return FluidStack.EMPTY;
            }
            var drained = held.copyWithAmount(amount);
            if (action.execute()) {
                held.shrink(amount);
                if (held.isEmpty()) {
                    held = FluidStack.EMPTY;
                }
                changed();
            }
            return drained;
        }
    }
}
