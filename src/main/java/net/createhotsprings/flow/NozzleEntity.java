package net.createhotsprings.flow;

import net.createhotsprings.bath.MineralDeposit;
import net.createhotsprings.bath.BathHygiene;
import net.createhotsprings.bath.BathWater;
import net.createhotsprings.bath.BathWaterColor;
import net.createhotsprings.registry.HSBlockEntities;
import net.createhotsprings.spring.WaterTemperature;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/**
 * The tank and the stream of a {@link NozzleBlock}. A shower spout takes water by its back only, holds up to {@link #CAPACITY} mB and lets
 * {@link #RATE} mB a tick arc out of its open front into whatever lies below: a bath, a flume or the ground. The stone outlets take a pipe from
 * behind or from below, and hold and pour as much as their {@link NozzleBlock.Kind} says.
 */
public class NozzleEntity extends BlockEntity {
    private final MineralDeposit minerals = new MineralDeposit();

    public MineralDeposit deposit() {
        return minerals;
    }

    public static final int INTERVAL = ChannelEntity.INTERVAL;
    public static final int CAPACITY = 200;
    /** Millibuckets a tick: a fifth of a flume's flow. */
    public static final int RATE = 3;
    /** The lightness a bather gets under the stream: ten minutes. */
    public static final int LIGHTNESS_TICKS = 12000;
    /** Level II, which digs 20% faster. */
    public static final int LIGHTNESS_AMPLIFIER = 1;

    private final IFluidHandler inlet = new Inlet();
    private final BathWaterColor.Sample sample = new BathWaterColor.Sample();
    private FluidStack held = FluidStack.EMPTY;
    /** What fell in the last interval, the temperature, colour and the height of the surface it fell on (a world y), for drawing. */
    private int flow;
    private double kelvin;
    private int color = BathWaterColor.CLEAR;
    private float bottom;
    private int fall = -1;
    private int idle;
    private int sentFlow;
    private int sentColor = BathWaterColor.CLEAR;
    private float sentBottom;
    /** What a cold spring pours in an interval; worked out from the seed once, and never saved. */
    private FluidStack spring;
    /** Set for the sitting baths of a hot spring town: a heat exchanger brings the water to the warmth of a bath, as under the spouts there. */
    private boolean town;

    public NozzleEntity(BlockPos pos, BlockState state) {
        super(HSBlockEntities.NOZZLE.get(), pos, state);
    }

    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, HSBlockEntities.NOZZLE.get(), (nozzle, side) ->
            nozzle.kind() == NozzleBlock.Kind.SPRING || nozzle.kind().needsCreate() && !net.createhotsprings.CreateHotSprings.hasCreate() ? null
            : side == null || nozzle.isInlet(side) ? nozzle.inlet : null);
    }

    public NozzleBlock.Kind kind() {
        return getBlockState().getBlock() instanceof NozzleBlock block ? block.kind() : NozzleBlock.Kind.SHOWER;
    }

    /**
     * Whether {@code side} is a face that takes water: the one behind the front, or for a corner outlet either of the two behind its diagonal.
     * A pipe may also come up from below into a bath outlet, hidden in the rim of the bath.
     */
    public boolean isInlet(Direction side) {
        if (kind() == NozzleBlock.Kind.SPRING) {
            return false;
        }
        if (side == Direction.DOWN) {
            return kind() != NozzleBlock.Kind.SHOWER && net.createhotsprings.CreateHotSprings.hasCreate();
        }
        return side == facing().getOpposite() || kind().diagonal() && side == facing().getClockWise().getOpposite();
    }

    /** The cell the stream leaves into: beyond the front face, or diagonally beyond the cut corner. */
    public BlockPos mouthCell() {
        var cell = worldPosition.relative(facing());
        return kind().diagonal() ? cell.relative(facing().getClockWise()) : cell;
    }

    public Direction facing() {
        return getBlockState().getValue(NozzleBlock.FACING);
    }

    public int amount() {
        return held.getAmount();
    }

    /** Millibuckets that fell in the last interval. */
    public int flow() {
        return flow;
    }

    public int waterColor() {
        return color;
    }

    public double kelvin() {
        return kelvin;
    }

    /** The world height of what the stream lands on, valid while {@link #flow()} is above 0. */
    public float bottom() {
        return bottom;
    }

    /** Blocks the stream falls from the pipe to the landing; -1 when nothing falls. */
    public int fall() {
        return fall;
    }

    /** Display only, for scenes without a ticking server. */
    public void preview(double temperature, int millibucketsPerInterval, float surface) {
        kelvin = temperature;
        flow = millibucketsPerInterval;
        bottom = surface;
        fall = flow > 0 ? Math.max(0, (int) Math.floor(getBlockPos().getY() - surface)) : -1;
        color = BathWaterColor.CLEAR;
    }

    public int fill(FluidStack stack, boolean simulate) {
        if (stack.isEmpty()) {
            return 0;
        }
        var incoming = BathWater.Incoming.of(stack);
        int accepted = Math.min(kind().capacity() - held.getAmount(), stack.getAmount());
        if (incoming.isEmpty() || incoming.get().disinfectant() || accepted <= 0) {
            return 0;
        }
        if (!simulate) {
            if (town) {
                stack = WaterTemperature.with(stack, net.createhotsprings.town.TownLine.regulate(WaterTemperature.kelvin(stack)));
                incoming = BathWater.Incoming.of(stack);
            }
            if (held.isEmpty()) {
                held = stack.copyWithAmount(accepted);
            } else if (FluidStack.isSameFluidSameComponents(held, stack)) {
                held.grow(accepted);
            } else {
                var blend = new BathWater();
                blend.add(BathWater.Incoming.of(held).orElseThrow(), held.getAmount(), kind().capacity());
                blend.add(incoming.get(), accepted, kind().capacity());
                held = blend.stack(blend.amount());
            }
            setChanged();
        }
        return accepted;
    }

    /** Nothing reads a nozzle with a comparator, so its neighbours are not told of every batch. */
    @Override
    public void setChanged() {
        if (level != null) {
            level.blockEntityChanged(worldPosition);
        }
    }

    public void serverTick(Level level) {
        if (!(level instanceof ServerLevel server) || server.getGameTime() % INTERVAL != Math.floorMod(worldPosition.asLong(), INTERVAL)) {
            return;
        }
        if (kind() == NozzleBlock.Kind.SEAT) {
            share(server);
        }
        boolean rises = kind() == NozzleBlock.Kind.SPRING;
        if (rises) {
            if (spring == null) {
                spring = ColdSpring.water(ColdSpring.source(server, worldPosition), kind().rate() * INTERVAL);
            }
            held = spring.copy();
        }
        flow = 0;
        boolean mineralChanged = !held.isEmpty() && pour(server);
        if (rises) {
            held = FluidStack.EMPTY;
        }
        if (flow > 0) {
            idle = 0;
        } else if (++idle == 3) {
            kelvin = 0;
            fall = -1;
        }
        int shown = shownFlow();
        if (mineralChanged || shown != sentFlow || shown > 0 && (sentBottom != bottom || sentColor != color)) {
            sentFlow = shown;
            sentBottom = bottom;
            sentColor = color;
            server.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
        }
    }

    /** Like the flume upstream, keep the stream visible between batches without delivering the water twice. */
    private int shownFlow() {
        if (flow == 0 && sentFlow > 0 && idle < 3) {
            var kind = kind();
            if (kind == NozzleBlock.Kind.MASU || kind == NozzleBlock.Kind.LOG || kind == NozzleBlock.Kind.ROCK) {
                return sentFlow;
            }
        }
        return flow;
    }

    private boolean pour(ServerLevel server) {
        var landing = Landing.trace(server, mouthCell(), getBlockState(), facing());
        if (landing == null) {
            return false;
        }
        var stack = held.copyWithAmount(Math.min(held.getAmount(), kind().rate() * INTERVAL));
        var ambient = BathHygiene.ambientKelvin(server.getBiome(worldPosition).value().getBaseTemperature());
        double temp = ChannelEntity.cooled(WaterTemperature.kelvin(stack), ambient, stack.getAmount() / (double) INTERVAL, landing.drop(), false);
        var outgoing = WaterTemperature.with(stack, temp);
        boolean rises = kind() == NozzleBlock.Kind.SPRING;
        int sent = rises ? landing.receiveSpring(server, facing(), outgoing) : landing.receive(server, facing(), outgoing, 0);
        if (sent <= 0) {
            return false;
        }
        boolean mineralChanged = !rises && minerals.exposeFlow(stack.get(net.createhotsprings.registry.HSComponents.SPRING.get()), INTERVAL);
        held.shrink(sent);
        if (held.isEmpty()) {
            held = FluidStack.EMPTY;
        }
        flow = sent;
        kelvin = temp;
        color = sample.of(outgoing);
        bottom = surface(server, landing);
        fall = Math.max(0, (int) Math.floor(worldPosition.getY() - bottom));
        if (kind() == NozzleBlock.Kind.SHOWER) {
            invigorate(server);
        } else if (kind() == NozzleBlock.Kind.SEAT) {
            warm(server, outgoing);
        }
        if (!rises) {
            setChanged();
        }
        return mineralChanged;
    }

    private final FallCatch.Look look = new FallCatch.Look();

    /** For drawing: the flume the stream comes down on, where it matters to how it falls. */
    @javax.annotation.Nullable
    public FallCatch caught(float lip) {
        var flume = worldPosition.relative(facing());
        return look.look(level, worldPosition, facing(), new BlockPos(flume.getX(), net.minecraft.util.Mth.floor(bottom), flume.getZ()), lip);
    }

    /** How far below this block water falls that misses a flume. */
    public float beside() {
        return -look.lowest();
    }

    /** How far beyond its front face the arc of a stream falling {@code height} blocks lands; a flume's stream of the same height lands as far. */
    public static double reach(int flow, double height) {
        return Math.min(.88, (.27 + .042 * Math.sqrt(Math.max(2, flow / 3))) * Math.sqrt(Math.max(.05, height)));
    }

    /** Seats side by side pass water along, so that one flume serves a row: each evens out with the seat on its clockwise side. */
    private void share(ServerLevel server) {
        var beside = worldPosition.relative(facing().getClockWise());
        if (!server.hasChunkAt(beside) || !(server.getBlockEntity(beside) instanceof NozzleEntity next) || next.kind() != NozzleBlock.Kind.SEAT
            || next.facing() != facing()) {
            return;
        }
        var from = held.getAmount() >= next.held.getAmount() ? this : next;
        var to = from == this ? next : this;
        int moved = (from.held.getAmount() - to.held.getAmount()) / 2;
        if (moved > 0) {
            from.held.shrink(to.fill(from.held.copyWithAmount(moved), false));
            from.setChanged();
        }
    }

    /** The warm film down the back of whoever sits here: as gentle as a foot bath, so it can be enjoyed for long. */
    private void warm(ServerLevel server, FluidStack stack) {
        for (var seat : server.getEntitiesOfClass(net.createhotsprings.sauna.SeatEntity.class, new net.minecraft.world.phys.AABB(worldPosition))) {
            if (seat.getFirstPassenger() instanceof net.minecraft.world.entity.player.Player player) {
                var water = new BathWater();
                water.add(BathWater.Incoming.of(stack).orElseThrow(), stack.getAmount(), kind().capacity());
                boolean untouched = water.mainSpring().isPresent() && water.addedWaterShare() < .05 && water.heatedShare() < .05 && water.circulatedShare() < .05
                    && water.chlorine() <= 0;
                net.createhotsprings.bath.Bathing.soak(player, net.createhotsprings.bath.Bathing.Conditions.of(water, untouched), INTERVAL,
                    server.getGameTime(), true);
                net.createhotsprings.registry.HSAdvancements.grant(player, net.createhotsprings.registry.HSAdvancements.SITTING_BATH);
            }
        }
    }

    /** Long-lasting lightness for whoever stands under the stream where it lands. */
    private void invigorate(ServerLevel server) {
        double height = worldPosition.getY() + .22 - bottom;
        double reach = reach(flow, height);
        var front = facing();
        double x = worldPosition.getX() + .5 + front.getStepX() * (.5 + reach);
        double z = worldPosition.getZ() + .5 + front.getStepZ() * (.5 + reach);
        var area = new net.minecraft.world.phys.AABB(x - .3, bottom - .2, z - .3, x + .3, Math.min(worldPosition.getY() + .9, bottom + 2), z + .3);
        for (var entity : server.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, area)) {
            var current = entity.getEffect(net.createhotsprings.registry.HSMobEffects.LIGHTNESS);
            if (current == null || current.getAmplifier() < LIGHTNESS_AMPLIFIER || current.getDuration() < LIGHTNESS_TICKS - 2 * INTERVAL) {
                entity.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.createhotsprings.registry.HSMobEffects.LIGHTNESS, LIGHTNESS_TICKS, LIGHTNESS_AMPLIFIER, true, true));
            }
        }
    }

    /** The world height the stream lands on: the water of a bath, the top of the ground, or just above the floor of a trough. */
    private static float surface(ServerLevel server, Landing landing) {
        float height = landing.surface(server);
        return Float.isNaN(height) ? landing.pos().getY() + .2f : height;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        minerals.save(tag);
        if (town) {
            tag.putBoolean("town_flume", true);
        }
        if (!held.isEmpty()) {
            tag.put("Water", held.save(registries));
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        minerals.load(tag);
        town = tag.getBoolean("town_flume");
        held = FluidStack.parseOptional(registries, tag.getCompound("Water"));
        flow = tag.getInt("Flow");
        kelvin = tag.getDouble("Temperature");
        if (tag.contains("Color")) {
            color = tag.getInt("Color");
        }
        bottom = tag.getFloat("Bottom");
        fall = flow > 0 ? Math.max(0, (int) Math.floor(worldPosition.getY() - bottom)) : -1;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        var tag = saveWithoutMetadata(registries);
        tag.putInt("Flow", shownFlow());
        tag.putDouble("Temperature", kelvin);
        tag.putInt("Color", color);
        tag.putFloat("Bottom", bottom);
        return tag;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    private final class Inlet implements IFluidHandler {
        public int getTanks() { return 1; }
        public int getTankCapacity(int tank) { return kind().capacity(); }
        public FluidStack getFluidInTank(int tank) { return held.copy(); }
        public boolean isFluidValid(int tank, FluidStack stack) { return NozzleEntity.this.fill(stack, true) > 0; }
        public int fill(FluidStack stack, FluidAction action) { return NozzleEntity.this.fill(stack, action.simulate()); }
        public FluidStack drain(FluidStack stack, FluidAction action) { return FluidStack.EMPTY; }
        public FluidStack drain(int amount, FluidAction action) { return FluidStack.EMPTY; }
    }
}
