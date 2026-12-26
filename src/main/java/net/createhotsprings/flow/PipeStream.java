package net.createhotsprings.flow;

import net.createhotsprings.bath.BathHygiene;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.bath.BathWater;
import net.createhotsprings.bath.BathWaterColor;
import net.createhotsprings.registry.HSFluids;
import net.createhotsprings.spring.WaterTemperature;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * Hot spring water running out of the open end of a Create pipe. Create would let it vanish, since this water has no block of its own; instead
 * it falls like the water of a flume's end into the bath, flume or ground below. One belongs to each open end (see {@code mixin.create}), which
 * saves it with the pipe. This class names nothing of Create.
 */
public final class PipeStream {
    /** What a pipe end carries on, for the mixin into Create's class. */
    public interface Holder {
        PipeStream hotSprings$stream();
    }

    /** Told on a client every tick of an open end, whether water runs or not. Set where there is something to draw. */
    @FunctionalInterface
    public interface Viewer {
        void see(Level level, PipeStream stream);
    }

    public static Viewer viewer = (level, stream) -> { };

    public static final int INTERVAL = ChannelEntity.INTERVAL;
    /** Enough for what the fastest pump moves between two pours, 128 mB a tick. Water that cannot fall stays in and holds back the pipe. */
    public static final int CAPACITY = 128 * INTERVAL;
    /** A stronger flow than this, in millibuckets an interval, is drawn no broader. */
    public static final int BROADEST = 240;
    /** The world height, above the bottom of its block, of the water leaving a level pipe. */
    public static final float LIP = .42f;
    /** Height of the water welling over the mouth of a pipe that points up, above the bottom of the pipe's block. */
    public static final float CREST = 1.12f;
    /** Half the width of the falling water. */
    public static final float HALF_WIDTH = .2f;
    /** The clients hear of a steady stream this often, since a pipe forgets its ends whenever the network is laid out anew. */
    private static final int REMINDER = 8;

    private final BlockPos pipe;
    private final Direction side;
    private final BathWaterColor.Sample sample = new BathWaterColor.Sample();
    private FluidStack held = FluidStack.EMPTY;
    private int flow;
    private double kelvin;
    private int color = BathWaterColor.CLEAR;
    private float bottom;
    /** The way the water runs off; for an upright pipe that points up, the side it spills over. */
    private Direction runs;
    private long lastTick = Long.MIN_VALUE;
    private int sentFlow = -1;
    private float sentBottom;
    private double sentKelvin;
    private int unsent;
    private boolean known;

    public PipeStream(BlockPos pipe, Direction side) {
        this.pipe = pipe.immutable();
        this.side = side;
        runs = side.getAxis().isHorizontal() ? side : Direction.NORTH;
    }

    /** Only the waters of this mod fall as a stream. Plain water, lava and the fluids of other mods keep Create's behaviour. */
    public static boolean carries(FluidStack stack) {
        for (var fluid : HSFluids.all()) {
            if (stack.getFluid().isSame(fluid.source().get())) {
                return true;
            }
        }
        return false;
    }

    public BlockPos pipe() {
        return pipe;
    }

    public Direction side() {
        return side;
    }

    public Direction runs() {
        return runs;
    }

    public int amount() {
        return held.getAmount();
    }

    /** Millibuckets that fell in the last interval. */
    public int flow() {
        return flow;
    }

    public double kelvin() {
        return kelvin;
    }

    public int waterColor() {
        return color;
    }

    /** The world height of what the stream lands on. */
    public float bottom() {
        return bottom;
    }

    /** The world height the water leaves the pipe at. */
    public float lip() {
        return pipe.getY() + (side == Direction.UP ? CREST : side == Direction.DOWN ? 0 : LIP);
    }

    /** Whether the mouth lies under the surface of the water it runs into, so that nothing falls. */
    public boolean drowned() {
        return bottom >= lip() - .02f;
    }

    /** Where the water lands, or where it stirs the surface over a drowned mouth. */
    public Vec3 strike() {
        double span = side == Direction.DOWN || side == Direction.UP && drowned() ? 0
            : .5 + ChannelEntity.fallReach(Math.max(2, Math.min(BROADEST, flow) / 3), lip() - bottom, 0);
        return new Vec3(pipe.getX() + .5 + runs.getStepX() * span, bottom, pipe.getZ() + .5 + runs.getStepZ() * span);
    }

    private final FallCatch.Look look = new FallCatch.Look();

    /** For drawing: the flume the stream comes down on, where it matters to how it falls. */
    @javax.annotation.Nullable
    public FallCatch caught(Level level) {
        var flume = pipe.relative(runs);
        return look.look(level, pipe, runs, new BlockPos(flume.getX(), net.minecraft.util.Mth.floor(bottom), flume.getZ()), lip() - pipe.getY());
    }

    /** How far below the pipe water falls that misses a flume. */
    public float beside() {
        return -look.lowest();
    }

    /** How hard the water lands, as for the falls of the flumes. */
    public float force() {
        return ChannelEffects.jetForce(drowned() ? .1f : lip() - bottom, Math.min(BROADEST, flow), HALF_WIDTH);
    }

    /** Whether the water pushed up through the floor of a bath still heaves its surface. */
    public boolean heaves() {
        return side == Direction.UP && drowned() && bottom - lip() < 2;
    }

    /** Whether a client has heard of this stream from the server, or only found the open end by itself. */
    public boolean known() {
        return known;
    }

    /** Display only, for scenes without a server. */
    public PipeStream preview(double temperature, int millibucketsPerInterval, float surface) {
        kelvin = temperature;
        flow = millibucketsPerInterval;
        bottom = surface;
        known = true;
        return this;
    }

    /** Whether water can leave here at all: into air, or where only plants stand in the way. Another fluid is left to Create. */
    public boolean open(Level level) {
        var state = level.getBlockState(pipe.relative(side));
        return state.isAir() || state.canBeReplaced() && state.getFluidState().isEmpty();
    }

    public int fill(FluidStack stack, boolean simulate) {
        int accepted = Math.min(CAPACITY - held.getAmount(), stack.getAmount());
        if (accepted <= 0 || !carries(stack)) {
            return 0;
        }
        if (simulate) {
            return accepted;
        }
        if (held.isEmpty()) {
            held = stack.copyWithAmount(accepted);
            return accepted;
        }
        if (FluidStack.isSameFluidSameComponents(held, stack)) {
            held.grow(accepted);
            return accepted;
        }
        // The water in the pipe has changed: mix it with what waits here, so that neither its heat nor its minerals are lost.
        var before = BathWater.Incoming.of(held);
        var incoming = BathWater.Incoming.of(stack);
        if (before.isEmpty() || incoming.isEmpty()) {
            return 0;
        }
        var blend = new BathWater();
        blend.add(before.get(), held.getAmount(), CAPACITY);
        blend.add(incoming.get(), accepted, CAPACITY);
        held = blend.stack(blend.amount());
        return accepted;
    }

    /** Lets the water fall. Returns whether the clients should be told. */
    public boolean tick(ServerLevel level) {
        long now = level.getGameTime();
        if (now == lastTick || now % INTERVAL != Math.floorMod(pipe.asLong() + side.ordinal(), INTERVAL)) {
            return false;
        }
        lastTick = now;
        flow = held.isEmpty() ? 0 : pour(level);
        boolean told = flow > 0
            ? sentFlow <= 0 || Math.abs(flow - sentFlow) > Math.max(4, sentFlow / 8) || Math.abs(bottom - sentBottom) > .03f
                || Math.abs(kelvin - sentKelvin) > .5 || ++unsent >= REMINDER
            : sentFlow > 0;
        if (told) {
            sentFlow = flow;
            sentBottom = bottom;
            sentKelvin = kelvin;
            unsent = 0;
        }
        return told;
    }

    private int pour(ServerLevel level) {
        var mouth = pipe.relative(side);
        if (!level.hasChunkAt(mouth)) {
            return 0;
        }
        if (!level.getBlockState(mouth).isAir() && open(level)) {
            level.destroyBlock(mouth, true);
        }
        if (side != Direction.UP) {
            return fall(level, mouth, side);
        }
        // An upright pipe under water, the usual inlet in the floor of a bath, feeds the bath without a fall.
        var pool = Landing.basin(level, mouth, false);
        if (pool == null && level.getBlockEntity(mouth) instanceof BathSpoutBlockEntity controller && controller.shape().whole()) {
            pool = controller;
        }
        if (pool != null && pool.shape().whole()) {
            int sent = pool.pour(held.copy(), net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
            if (sent > 0) {
                look(held, WaterTemperature.kelvin(held), (float) pool.shape().surface(pool.water().amount()));
                shrink(sent);
            }
            return sent;
        }
        if (!level.getBlockState(mouth).isAir()) {
            return 0;
        }
        // In the open it wells up and runs over one side, the first with room below; it keeps to that side while it can.
        int sent = fall(level, mouth.relative(runs), runs);
        for (var next : Direction.Plane.HORIZONTAL) {
            if (sent > 0) {
                break;
            }
            sent = fall(level, mouth.relative(next), next);
            if (sent > 0) {
                runs = next;
            }
        }
        return sent;
    }

    private int fall(ServerLevel level, BlockPos start, Direction direction) {
        var landing = Landing.trace(level, start, level.getBlockState(pipe), direction);
        if (landing == null) {
            return 0;
        }
        var ambient = BathHygiene.ambientKelvin(level.getBiome(pipe).value().getBaseTemperature());
        double temperature = ChannelEntity.cooled(WaterTemperature.kelvin(held), ambient, held.getAmount() / (double) INTERVAL,
            landing.drop(), false);
        var outgoing = WaterTemperature.with(held, temperature);
        int sent = landing.receive(level, direction, outgoing, 0);
        if (sent > 0) {
            float surface = landing.surface(level);
            look(outgoing, temperature, Float.isNaN(surface) ? landing.pos().getY() + .2f : surface);
            shrink(sent);
        }
        return sent;
    }

    private void look(FluidStack water, double temperature, float surface) {
        kelvin = temperature;
        color = sample.of(water);
        bottom = surface;
    }

    private void shrink(int amount) {
        held.shrink(amount);
        if (held.isEmpty()) {
            held = FluidStack.EMPTY;
        }
    }

    public CompoundTag save(HolderLookup.Provider registries) {
        var tag = new CompoundTag();
        if (!held.isEmpty()) {
            tag.put("Water", held.save(registries));
        }
        tag.putInt("Flow", flow);
        tag.putDouble("Temperature", kelvin);
        tag.putInt("Color", color);
        tag.putFloat("Bottom", bottom);
        tag.putInt("Runs", runs.get2DDataValue());
        return tag;
    }

    public void load(CompoundTag tag, HolderLookup.Provider registries) {
        held = FluidStack.parseOptional(registries, tag.getCompound("Water"));
        flow = tag.getInt("Flow");
        kelvin = tag.getDouble("Temperature");
        color = tag.contains("Color") ? tag.getInt("Color") : BathWaterColor.CLEAR;
        bottom = tag.getFloat("Bottom");
        runs = Direction.from2DDataValue(tag.getInt("Runs"));
        sentFlow = flow;
        sentBottom = bottom;
        sentKelvin = kelvin;
        known = true;
    }
}
