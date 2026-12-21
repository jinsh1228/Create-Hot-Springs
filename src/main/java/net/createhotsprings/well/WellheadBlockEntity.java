package net.createhotsprings.well;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

import net.createhotsprings.Inspectable;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.registry.HSBlockEntities;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.spring.SpringClassification;
import net.createhotsprings.spring.SpringData;
import net.createhotsprings.spring.SpringSource;
import net.createhotsprings.spring.SpringSources;
import net.createhotsprings.spring.WaterTemperature;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.createhotsprings.flow.ChannelEntity;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/**
 * Checks the column under the wellhead, gives the spring's water to whatever drains a side (a Create pump through a pipe), lets an artesian
 * spring flow into neighbouring tanks by itself, and shows the well on Create's goggles. It holds no water of its own: what a pump drains is
 * made from the spring as it is that tick, at the temperature the spring's water level gives.
 */
public class WellheadBlockEntity extends BlockEntity implements Inspectable {
    /** Ticks between checks of the column when nothing tells the wellhead it changed (DESIGN.md 5.1). */
    public static final int CHECK_INTERVAL = 100;
    /** Ticks over which the shown rate is averaged and the goggles are brought up to date. */
    private static final int SYNC_INTERVAL = 20;
    private static final String KEY = CreateHotSprings.MOD_ID + ".wellhead.";

    private final IFluidHandler outlet = new Outlet();
    private WellColumn.Result column = new WellColumn.Result(WellColumn.Problem.NO_PIPE, 0);
    private boolean checkRequested = true;
    private long nextCheck;
    private boolean analyzed;
    private long lastDrained = Long.MIN_VALUE;
    private int drainedInWindow;
    private View view = View.NONE;

    /** What the goggles show, as the server last sent it. */
    private record View(WellColumn.Problem problem, int brokenY, Optional<SpringData> spring, int yield, int maxRate, int artesianFlow,
        double outletKelvin, double drawdown, float rate) {
        static final View NONE = new View(WellColumn.Problem.NO_PIPE, 0, Optional.empty(), 0, 0, 0, 0, 0, 0);
    }

    public WellheadBlockEntity(BlockPos pos, BlockState state) {
        super(HSBlockEntities.WELLHEAD.get(), pos, state);
    }

    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        // Not downward: the column below is casing, not a way for water.
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, HSBlockEntities.WELLHEAD.get(),
            (wellhead, side) -> side == Direction.DOWN ? null : wellhead.outlet);
    }

    public IFluidHandler outlet() {
        return outlet;
    }

    /** Whether the wellhead stands on a spring, as last worked out for the goggles and Display Links. */
    public boolean shownSpring() {
        return view.spring().isPresent();
    }

    public double shownOutletKelvin() {
        return view.outletKelvin();
    }

    /** Millibuckets a tick drawn over the last second. */
    public double shownRate() {
        return view.rate();
    }

    public double shownDrawdown() {
        return view.drawdown();
    }

    public void requestCheck() {
        checkRequested = true;
    }

    public WellColumn.Result column() {
        return column;
    }

    /** Whether the spring's analysis is posted at this wellhead, which lets the goggles name the spring type. */
    public boolean analyzed() {
        return analyzed;
    }

    public void setAnalyzed(boolean analyzed) {
        this.analyzed = analyzed;
        setChanged();
        sync();
    }

    /** The spring this wellhead stands on, whether or not the well is whole. */
    public Optional<SpringSource> source() {
        return level instanceof ServerLevel server ? SpringSources.get(server).source(new ChunkPos(worldPosition)) : Optional.empty();
    }

    void serverTick() {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        long now = server.getGameTime();
        if (checkRequested || now >= nextCheck) {
            checkRequested = false;
            nextCheck = now + CHECK_INTERVAL;
            column = WellColumn.check(server, worldPosition);
        }
        flowByItself(server, now);
        if (now % SYNC_INTERVAL == Math.floorMod(worldPosition.asLong(), SYNC_INTERVAL)) {
            var next = view(server);
            drainedInWindow = 0;
            if (!next.equals(view)) {
                view = next;
                sync();
            }
        }
    }

    private static int pressureFlow(int yield, boolean artesian) {
        return Math.max(1, Math.round(yield * (artesian ? .5f : .25f)));
    }

    /** Open flumes can receive a low-pressure discharge. Sealed tanks still require power or an artesian source. */
    private void flowByItself(ServerLevel server, long now) {
        var source = flowingSource();
        boolean powered = server.hasNeighborSignal(worldPosition);
        if (source.isEmpty() || lastDrained >= now - 1) {
            return;
        }
        var sources = SpringSources.get(server);
        var chunk = new ChunkPos(worldPosition);
        var spring = source.get();
        int pressure = pressureFlow(spring.yield(), spring.artesian());
        int available = sources.available(chunk, spring);
        int left = Math.min(powered ? spring.yield() : pressure, available);
        int initial = left;
        // Rotate the first outlet so even a 1 mB/t source can feed several channels.
        for (int i = 0; i < 4 && left > 0; i++) {
            var direction = Direction.from2DDataValue((int) (now + i) & 3);
            var pos = worldPosition.relative(direction);
            if (!server.hasChunkAt(pos) || !(server.getBlockEntity(pos) instanceof ChannelEntity channel)
                || channel.gate() || channel.heater() || channel.slope() || channel.facing() != direction
                || channel.isDisconnected(direction.getOpposite())) {
                continue;
            }
            left -= channel.fill(water(spring, left, server), 0, false);
        }
        int sent = initial - left;
        if (sent > 0) {
            sources.pump(chunk, spring, sent);
            drainedInWindow += sent;
        }
        left = Math.min(left, (powered ? spring.yield() : spring.artesianFlow()) - sent);
        if (left <= 0) {
            return;
        }
        for (var direction : Direction.values()) {
            if (left <= 0 || direction == Direction.DOWN) {
                continue;
            }
            var pos = worldPosition.relative(direction);
            if (!server.hasChunkAt(pos) || server.getBlockEntity(pos) instanceof ChannelEntity channel && !channel.heater()) {
                continue;
            }
            var target = server.getCapability(Capabilities.FluidHandler.BLOCK, pos, direction.getOpposite());
            if (target == null || target == outlet) {
                continue;
            }
            int filled = target.fill(water(source.get(), left, server), IFluidHandler.FluidAction.EXECUTE);
            if (filled > 0) {
                sources.pump(chunk, source.get(), filled);
                drainedInWindow += filled;
                left -= filled;
            }
        }
    }

    /** The spring, when the well is whole and a spring is there. */
    public Optional<SpringSource> flowingSource() {
        return column.whole() ? source() : Optional.empty();
    }

    private FluidStack water(SpringSource source, int amount, ServerLevel server) {
        var stack = new FluidStack(source.fluid().source().get(), amount);
        stack.set(HSComponents.SPRING.get(), source.data());
        // A tenth of a kelvin, so that water drawn a moment apart stacks.
        double kelvin = Math.round(SpringSources.get(server).outletKelvin(new ChunkPos(worldPosition), source) * 10) / 10.0;
        return WaterTemperature.with(stack, kelvin);
    }

    private FluidStack take(int max, IFluidHandler.FluidAction action) {
        if (max <= 0 || !(level instanceof ServerLevel server)) {
            return FluidStack.EMPTY;
        }
        var source = flowingSource();
        if (source.isEmpty()) {
            return FluidStack.EMPTY;
        }
        var sources = SpringSources.get(server);
        var chunk = new ChunkPos(worldPosition);
        int amount = Math.min(max, sources.available(chunk, source.get()));
        if (amount <= 0) {
            return FluidStack.EMPTY;
        }
        if (action.execute()) {
            sources.pump(chunk, source.get(), amount);
            lastDrained = server.getGameTime();
            drainedInWindow += amount;
        }
        return water(source.get(), amount, server);
    }

    private View view(ServerLevel server) {
        var source = source();
        if (source.isEmpty()) {
            return new View(column.problem(), column.y(), Optional.empty(), 0, 0, 0, 0, 0, drainedInWindow / (float) SYNC_INTERVAL);
        }
        var spring = source.get();
        var sources = SpringSources.get(server);
        var chunk = new ChunkPos(worldPosition);
        double drawdown = Math.round(sources.drawdown(chunk) * 1000) / 1000.0;
        double kelvin = Math.round(sources.outletKelvin(chunk, spring) * 10) / 10.0;
        return new View(column.problem(), column.y(), Optional.of(spring.data()), spring.yield(), sources.maxRate(chunk, spring), spring.artesianFlow(),
            kelvin, drawdown, drainedInWindow / (float) SYNC_INTERVAL);
    }

    private void sync() {
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean("analyzed", analyzed);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        analyzed = tag.getBoolean("analyzed");
        if (tag.contains("view")) {
            var shown = tag.getCompound("view");
            var problems = WellColumn.Problem.values();
            view = new View(problems[Math.floorMod(shown.getInt("problem"), problems.length)], shown.getInt("broken_y"),
                SpringData.CODEC.parse(NbtOps.INSTANCE, shown.get("spring")).result(), shown.getInt("yield"), shown.getInt("max_rate"),
                shown.getInt("artesian_flow"), shown.getDouble("outlet_kelvin"), shown.getDouble("drawdown"), shown.getFloat("rate"));
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        var tag = super.getUpdateTag(registries);
        tag.putBoolean("analyzed", analyzed);
        var shown = new CompoundTag();
        shown.putInt("problem", view.problem().ordinal());
        shown.putInt("broken_y", view.brokenY());
        view.spring().flatMap(spring -> SpringData.CODEC.encodeStart(NbtOps.INSTANCE, spring).result()).ifPresent(spring -> shown.put("spring", spring));
        shown.putInt("yield", view.yield());
        shown.putInt("max_rate", view.maxRate());
        shown.putInt("artesian_flow", view.artesianFlow());
        shown.putDouble("outlet_kelvin", view.outletKelvin());
        shown.putDouble("drawdown", view.drawdown());
        shown.putFloat("rate", view.rate());
        tag.put("view", shown);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean sneaking) {
        tooltip.add(line(Component.translatable(KEY + "title")));
        if (view.spring().isEmpty()) {
            tooltip.add(line(Component.translatable(KEY + "no_spring").withStyle(ChatFormatting.GRAY)));
            return true;
        }
        var spring = view.spring().get();
        if (view.problem() == WellColumn.Problem.WHOLE) {
            tooltip.add(line(Component.translatable(KEY + "flowing").withStyle(ChatFormatting.AQUA)));
        } else {
            tooltip.add(line(Component.translatable(KEY + "column." + view.problem().id(), view.brokenY()).withStyle(ChatFormatting.RED)));
        }
        Component type = analyzed ? SpringClassification.of(spring).name() : Component.translatable(KEY + "not_analyzed");
        tooltip.add(line(Component.translatable(KEY + "type", type)));
        tooltip.add(line(Component.translatable(KEY + "temperature", celsius(view.outletKelvin()), celsius(spring.sourceKelvin()))));
        tooltip.add(line(Component.translatable(KEY + "rate", format(view.rate()), view.yield(), view.maxRate())));
        var level = Component.translatable(KEY + "water_level", Math.round((1 - view.drawdown()) * 100));
        tooltip.add(line(view.drawdown() > 0 ? level.withStyle(ChatFormatting.GOLD) : level));
        if (view.problem() == WellColumn.Problem.WHOLE) {
            tooltip.add(line(Component.translatable(KEY + "pressure_flow", pressureFlow(view.yield(), view.artesianFlow() > 0))));
        }
        if (view.artesianFlow() > 0) {
            tooltip.add(line(Component.translatable(KEY + "artesian", view.artesianFlow())));
        }
        return true;
    }

    private static MutableComponent line(Component text) {
        return Component.literal("    ").append(text);
    }

    private static String celsius(double kelvin) {
        return format(kelvin - 273.15);
    }

    private static String format(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    /** One tank holding what may be pumped this tick; it cannot be filled. */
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
            return tank == 0 ? source().map(spring -> spring.yield() * SpringSource.MAX_RATE_FACTOR).orElse(0) : 0;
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
            var water = take(resource.getAmount(), FluidAction.SIMULATE);
            if (water.isEmpty() || !FluidStack.isSameFluid(water, resource)) {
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
