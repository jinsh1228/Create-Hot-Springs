package net.createhotsprings.bath;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.registry.HSBlockEntities;
import net.createhotsprings.spring.SpringClassification;
import net.createhotsprings.spring.SpringData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/**
 * The bath's spout and controller. It finds the inside of the bath, takes hot spring water and plain water from pipes on its back and
 * sides, keeps the bath water and its accounts, sends what overflows to drains set to overflow (or over the rim), and soaks the players
 * in the water.
 */
public class BathSpoutBlockEntity extends BlockEntity implements IHaveGoggleInformation {
    /** Ticks between looks at the bath's shape when nothing next to the spout tells it of a change (DESIGN.md 10.1). */
    public static final int CHECK_INTERVAL = 40;
    /** Ticks between looks for bathers. */
    public static final int SOAK_INTERVAL = 10;
    /** Ticks between updates of what clients see, when the water changed. */
    private static final int SYNC_INTERVAL = 10;
    /** A bather counts when the water stands at least this high above their feet. */
    public static final double SOAK_DEPTH = 0.5;
    private static final String KEY = CreateHotSprings.MOD_ID + ".bath.";

    /** Every millibucket that came in and where it went; poured = held + drained + overflowed to drains + spilled. */
    public record Ledger(long poured, long drained, long toDrains, long spilled) {
        public static final Ledger ZERO = new Ledger(0, 0, 0, 0);

        Ledger pour(long amount) {
            return new Ledger(poured + amount, drained, toDrains, spilled);
        }

        Ledger drain(long amount) {
            return new Ledger(poured, drained + amount, toDrains, spilled);
        }

        Ledger overflow(long toDrain, long spill) {
            return new Ledger(poured, drained, toDrains + toDrain, spilled + spill);
        }

        CompoundTag save() {
            var tag = new CompoundTag();
            tag.putLong("poured", poured);
            tag.putLong("drained", drained);
            tag.putLong("to_drains", toDrains);
            tag.putLong("spilled", spilled);
            return tag;
        }

        static Ledger load(CompoundTag tag) {
            return new Ledger(tag.getLong("poured"), tag.getLong("drained"), tag.getLong("to_drains"), tag.getLong("spilled"));
        }
    }

    private final IFluidHandler inlet = new Inlet();
    private final BathWater water = new BathWater();
    private BathShape shape = BathShape.NONE;
    private Ledger ledger = Ledger.ZERO;
    private Optional<SpringData> posted = Optional.empty();
    private boolean checkRequested = true;
    private long nextCheck;
    private boolean dirty;
    private Bathing.Conditions conditions;
    private int bathers;

    public BathSpoutBlockEntity(BlockPos pos, BlockState state) {
        super(HSBlockEntities.BATH_SPOUT.get(), pos, state);
    }

    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        // From the back, the sides and above; the front faces the water.
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, HSBlockEntities.BATH_SPOUT.get(),
            (spout, side) -> side == spout.facing() ? null : spout.inlet);
    }

    public IFluidHandler inlet() {
        return inlet;
    }

    public Direction facing() {
        return getBlockState().getValue(BathSpoutBlock.FACING);
    }

    public BathShape shape() {
        return shape;
    }

    public BathWater water() {
        return water;
    }

    public Ledger ledger() {
        return ledger;
    }

    public int bathers() {
        return bathers;
    }

    public void requestCheck() {
        checkRequested = true;
    }

    /** A drain's mode changed: clients see where the water goes at the next update. */
    void requestSync() {
        dirty = true;
    }

    /** Whether the analysis of the bath's main spring is posted at the spout, which lets the goggles name the bath water. */
    public boolean analyzed() {
        var main = water.mainSpring();
        return main.isPresent() && posted.isPresent() && posted.get().dimension().equals(main.get().dimension())
            && posted.get().chunkX() == main.get().chunkX() && posted.get().chunkZ() == main.get().chunkZ();
    }

    public void post(SpringData spring) {
        posted = Optional.of(spring);
        changed();
    }

    /** What the water does to a bather now. */
    public Bathing.Conditions conditions() {
        if (conditions == null) {
            conditions = Bathing.Conditions.of(water);
        }
        return conditions;
    }

    void serverTick() {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        long now = server.getGameTime();
        if (checkRequested || now >= nextCheck) {
            checkRequested = false;
            nextCheck = now + CHECK_INTERVAL;
            reshape(BathShape.find(server, worldPosition, facing()));
        }
        if (now % SOAK_INTERVAL == Math.floorMod(worldPosition.asLong(), SOAK_INTERVAL)) {
            soakBathers(server, now);
        }
        if (dirty && now % SYNC_INTERVAL == 0) {
            dirty = false;
            sync();
        }
    }

    /** Looks at the bath's shape now; Ponder scenes, whose world does not tick the spout, call this. */
    public void refreshShape() {
        if (level != null) {
            reshape(BathShape.find(level, worldPosition, facing()));
        }
    }

    /** A new shape. A smaller bath spills what it can no longer hold; a broken one keeps its water until it is mended or the spout is broken. */
    void reshape(BathShape next) {
        if (next.equals(shape)) {
            return;
        }
        var oldDrains = shape.drains();
        shape = next;
        if (shape.whole() && water.amount() > shape.capacity()) {
            int spilled = water.remove(water.amount() - shape.capacity());
            ledger = ledger.overflow(0, spilled);
        }
        if (level != null) {
            for (var drain : oldDrains) {
                if (!shape.drains().contains(drain) && level.getBlockEntity(drain) instanceof BathDrainBlockEntity old) {
                    old.link(null);
                }
            }
            for (var drain : shape.drains()) {
                if (level.getBlockEntity(drain) instanceof BathDrainBlockEntity linked) {
                    linked.link(worldPosition);
                }
            }
        }
        changed();
    }

    /**
     * Pours {@code stack} in, all of it: what a full bath cannot hold goes to its drains set to overflow, as far as they take it, and the
     * rest over the rim. Returns how much was taken: nothing when the bath is not whole or the fluid cannot go into a bath.
     */
    public int pour(FluidStack stack, IFluidHandler.FluidAction action) {
        if (!shape.whole() || stack.isEmpty()) {
            return 0;
        }
        var incoming = BathWater.Incoming.of(stack);
        if (incoming.isEmpty()) {
            return 0;
        }
        if (action.simulate()) {
            return stack.getAmount();
        }
        int overflow = water.add(incoming.get(), stack.getAmount(), shape.capacity());
        ledger = ledger.pour(stack.getAmount());
        if (overflow > 0) {
            overflow(overflow);
        }
        changed();
        return stack.getAmount();
    }

    private void overflow(int overflow) {
        int left = overflow;
        if (level != null) {
            var drains = new ArrayList<BathDrainBlockEntity>();
            for (var pos : shape.drains()) {
                if (level.getBlockEntity(pos) instanceof BathDrainBlockEntity drain && drain.mode() == DrainMode.OVERFLOW) {
                    drains.add(drain);
                }
            }
            for (int index = 0; index < drains.size() && left > 0; index++) {
                int share = (int) Math.ceil(left / (double) (drains.size() - index));
                left -= drains.get(index).receiveOverflow(water.stack(share));
            }
        }
        ledger = ledger.overflow(overflow - left, left);
    }

    /** Lets {@code wanted} millibuckets out through a drain set to drain. */
    FluidStack drain(int wanted, IFluidHandler.FluidAction action) {
        if (!shape.whole() || wanted <= 0 || water.isEmpty()) {
            return FluidStack.EMPTY;
        }
        int amount = Math.min(wanted, water.amount());
        var stack = water.stack(amount);
        if (action.execute()) {
            water.remove(amount);
            ledger = ledger.drain(amount);
            changed();
        }
        return stack;
    }

    private void soakBathers(ServerLevel server, long now) {
        int count = 0;
        if (shape.whole() && !water.isEmpty()) {
            double surface = shape.surface(water.amount());
            AABB bounds = shape.bounds();
            for (var player : server.getEntitiesOfClass(Player.class, bounds)) {
                if (inWater(player, surface)) {
                    Bathing.soak(player, conditions(), SOAK_INTERVAL, now);
                    count++;
                }
            }
        }
        if (count != bathers) {
            bathers = count;
            dirty = true;
        }
    }

    /** Whether {@code player} stands in the bath with water at least half a block over their feet. */
    public boolean inWater(Player player, double surface) {
        if (player.isSpectator()) {
            return false;
        }
        var feet = player.blockPosition();
        double y = player.getY();
        return shape.contains(feet.getX(), feet.getZ()) && y >= shape.bottomY() - 0.01 && surface - y >= SOAK_DEPTH;
    }

    private void changed() {
        conditions = null;
        dirty = true;
        setChanged();
    }

    private void sync() {
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    /** The spout is broken: the water is lost, as a bucket's would be (the goggles warn of it), and the drains are let go. */
    void broken() {
        if (level != null) {
            for (var drain : shape.drains()) {
                if (level.getBlockEntity(drain) instanceof BathDrainBlockEntity linked) {
                    linked.link(null);
                }
            }
        }
        water.clear();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("water", water.save());
        tag.put("ledger", ledger.save());
        posted.flatMap(spring -> SpringData.CODEC.encodeStart(NbtOps.INSTANCE, spring).result()).ifPresent(spring -> tag.put("posted", spring));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        water.load(tag.getCompound("water"));
        ledger = Ledger.load(tag.getCompound("ledger"));
        posted = tag.contains("posted") ? SpringData.CODEC.parse(NbtOps.INSTANCE, tag.get("posted")).result() : Optional.empty();
        if (tag.contains("shape")) {
            shape = BathShape.load(tag.getCompound("shape"));
        }
        bathers = tag.getInt("bathers");
        drainModes = tag.getIntArray("drain_modes");
        conditions = null;
    }

    /** The modes of the bath's drains, as clients last heard them (for the goggles). */
    private int[] drainModes = new int[0];

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        var tag = super.getUpdateTag(registries);
        saveAdditional(tag, registries);
        tag.put("shape", shape.save());
        tag.putInt("bathers", bathers);
        var modes = new int[shape.drains().size()];
        for (int index = 0; index < modes.length; index++) {
            modes[index] = level != null && level.getBlockEntity(shape.drains().get(index)) instanceof BathDrainBlockEntity drain
                ? drain.mode().ordinal() : 0;
        }
        tag.putIntArray("drain_modes", modes);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** Where the water surface may be drawn. */
    public AABB renderBounds() {
        return shape.whole() ? shape.bounds().minmax(new AABB(worldPosition)) : new AABB(worldPosition);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean sneaking) {
        tooltip.add(line(Component.translatable(KEY + "title")));
        if (!shape.whole()) {
            var at = shape.at();
            tooltip.add(line(Component.translatable(KEY + "shape." + shape.problem().id(), at.getX(), at.getY(), at.getZ())
                .withStyle(ChatFormatting.RED)));
            if (!water.isEmpty()) {
                tooltip.add(line(Component.translatable(KEY + "kept", water.amount()).withStyle(ChatFormatting.GOLD)));
            }
            return true;
        }
        int capacity = shape.capacity();
        tooltip.add(line(Component.translatable(KEY + "size", shape.columns().size(), shape.depth(), capacity)));
        if (water.isEmpty()) {
            tooltip.add(line(Component.translatable(KEY + "empty").withStyle(ChatFormatting.GRAY)));
        } else {
            tooltip.add(line(Component.translatable(KEY + "type", typeName())));
            tooltip.add(line(Component.translatable(KEY + "temperature", format(water.kelvin() - 273.15), Bathing.Band.of(water.kelvin()).displayName())));
            tooltip.add(line(Component.translatable(KEY + "amount", water.amount(), capacity, Math.round(water.amount() * 100.0 / capacity))));
            double added = water.addedWaterShare();
            if (added >= 0.005 && water.mainSpring().isPresent()) {
                tooltip.add(line(Component.translatable(KEY + "added_water", Math.round(added * 100))));
            }
        }
        tooltip.add(line(Component.translatable(KEY + "outflow." + outflow()).withStyle(ChatFormatting.GRAY)));
        if (bathers > 0) {
            tooltip.add(line(Component.translatable(KEY + "bathers", bathers)));
        }
        if (sneaking) {
            tooltip.add(line(Component.translatable(KEY + "ledger", ledger.poured(), ledger.drained(), ledger.toDrains(), ledger.spilled())
                .withStyle(ChatFormatting.DARK_GRAY)));
        } else if (!water.isEmpty()) {
            tooltip.add(line(Component.translatable(KEY + "break_warning").withStyle(ChatFormatting.DARK_GRAY)));
        }
        return true;
    }

    private Component typeName() {
        var analysis = water.analysis();
        if (analysis.isEmpty()) {
            return Component.translatable(KEY + "plain_water");
        }
        return analyzed() ? SpringClassification.of(analysis.get()).name() : Component.translatable(KEY + "not_analyzed");
    }

    /** Where water goes when the bath is full or drained: "drain", "overflow" or "rim". */
    private String outflow() {
        var modes = DrainMode.values();
        boolean overflow = false;
        for (int mode : drainModes) {
            var drainMode = modes[Math.floorMod(mode, modes.length)];
            if (drainMode == DrainMode.DRAIN) {
                return "drain";
            }
            overflow |= drainMode == DrainMode.OVERFLOW;
        }
        return overflow ? "overflow" : "rim";
    }

    private static MutableComponent line(Component text) {
        return Component.literal("    ").append(text);
    }

    private static String format(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    /** Takes hot spring water and plain water; holds nothing a pipe could draw back. */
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
            return Math.max(BathShape.MILLIBUCKETS_PER_CELL, shape.capacity());
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return BathWater.Incoming.of(stack).isPresent();
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return pour(resource, action);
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
}
