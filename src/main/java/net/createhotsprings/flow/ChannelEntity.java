package net.createhotsprings.flow;

import net.createhotsprings.bath.CloudyMineral;
import net.createhotsprings.bath.MineralDeposit;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.annotation.Nullable;

import net.createhotsprings.Inspectable;
import net.createhotsprings.bath.BathHygiene;
import net.createhotsprings.bath.BathWater;
import net.createhotsprings.bath.BathWaterColor;
import net.createhotsprings.registry.HSBlockEntities;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.spring.SpringData;
import net.createhotsprings.spring.WaterTemperature;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** One bounded mixing chamber. The inlet is fill-only: pumps cannot pull a column uphill through it. */
public class ChannelEntity extends BlockEntity implements Inspectable {
    private final MineralDeposit minerals = new MineralDeposit();

    public MineralDeposit deposit() {
        return minerals;
    }

    public static final int INTERVAL = 5;
    public static final int CAPACITY = 2000;
    public static final int MAX_GRADE = 7;
    private static final int FULL_FOAM = 6;
    private static final int MAX_FOAM = 10;
    private static final String KEY = "japanese_hot_springs.flow.";
    private final IFluidHandler inlet = new Inlet();
    private FluidStack held = FluidStack.EMPTY;
    private int grade;
    private int foam;
    private boolean freshBatch = true;
    // Local inlet bits for the currently held batch, retained across saves until the next fill of an empty trough.
    private int incomingPorts;
    private int cursor;
    private int lastFlow;
    private double lastKelvin;
    private SpringData lastSpring;
    private final int[] fallAmounts = new int[3];
    private final int[] falls = {-1, -1, -1};
    /** Where each branch's stream lands, in sixteenths of a block above the world's origin, or NO_SURFACE; the last landing seen, for drawing. */
    private final int[] surfaces = {NO_SURFACE, NO_SURFACE, NO_SURFACE};
    public static final int NO_SURFACE = Integer.MIN_VALUE;
    private long nextMove;
    private long nextSync;
    private boolean dirty;
    private int idle;
    private int visibleFlow;
    private final int[] visibleDrops = {-1, -1, -1};
    private int visibleTicks;
    private final BathWaterColor.Sample sample = new BathWaterColor.Sample();
    private int outgoingColor = BathWaterColor.CLEAR;

    public int waterColor() {
        return held.isEmpty() ? outgoingColor : sample.of(held);
    }

    public int outgoingColor() {
        return outgoingColor;
    }

    public ChannelEntity(BlockPos pos, BlockState state) {
        super(HSBlockEntities.CHANNEL.get(), pos, state);
    }

    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, HSBlockEntities.CHANNEL.get(), (channel, side) ->
            channel.gate() || side == Direction.DOWN || side == channel.facing()
                || side != null && channel.isDisconnected(side)
                || (channel.slope() && side != null && side != Direction.UP && side != channel.facing().getOpposite())
                ? null : channel.inlet);
    }

    public boolean gate() {
        return getBlockState().is(HSBlocks.SLUICE_GATE.get());
    }

    public Direction facing() {
        return getBlockState().getValue(ChannelBlock.FACING);
    }

    public boolean slope() {
        return ChannelBlock.isSlope(getBlockState());
    }

    public float inletOffset() {
        return ChannelBlock.inletOffset(getBlockState()) * .5f;
    }

    public float outletOffset() {
        return ChannelBlock.outletOffset(getBlockState()) * .5f;
    }

    public int grade() {
        return grade;
    }

    /** Each section halves the foam it receives. A slope or a fall can replenish it. */
    private int outgoingFoam(int accepted, int drop) {
        if (drop > 0) {
            return impactFoam(perInterval(accepted, transferPeriod(level.getGameTime())), drop);
        }
        return slope() ? Math.max(foam / 2, Math.round(FULL_FOAM * (inletOffset() - outletOffset()))) : foam / 2;
    }

    private static int impactFoam(float flow, int drop) {
        return Math.min(MAX_FOAM, Math.round(16 * (flow / (flow + 12)) * (drop / (drop + 3f))));
    }

    /** Midpoint between the inlet and outlet, relative to a full slope. */
    public float residualFoam() {
        return foam > 0 && flow() > 0 ? (foam + foam / 2) / (2f * FULL_FOAM) : 0;
    }

    public int flow() {
        return Math.max(lastFlow, visibleFlow);
    }

    /** The world height the stream of a branch lands on, or NaN when the drawing should work it out from the drop. */
    public float surface(int index) {
        return surfaces[index] == NO_SURFACE ? Float.NaN : surfaces[index] / 16f;
    }

    public int fall(int index) {
        return lastFlow > 0 ? falls[index] : visibleDrops[index];
    }

    /** Keep the most recent reading between transfer ticks without retaining any fluid. */
    public java.util.Optional<SpringData> measuredSpring() {
        return java.util.Optional.ofNullable(held.isEmpty() ? lastSpring : held.get(HSComponents.SPRING.get()));
    }

    public double kelvin() {
        return held.isEmpty() ? lastKelvin : WaterTemperature.kelvin(held);
    }

    /** A copy of the water in the flume. */
    public FluidStack heldWater() {
        return held.copy();
    }

    public int amount() {
        return held.getAmount();
    }

    /** How far the sluice gate is open (0 to 4); every other flume has no setting. */
    public int settingIndex() {
        return gate() ? getBlockState().getValue(ChannelBlock.OPENING) : 0;
    }

    /** The sides water leaves by, in the port bits of {@link FlumePorts}: the neighbours decide them, and a side opened with the paddle adds to them. */
    private int outlets() {
        return (ChannelBlock.outputs(getBlockState()) | manualPorts) & 7;
    }

    private static final CloudyMineral[] MINERALS = CloudyMineral.values();
    /** The most mg of sulfur the boards hold, and the most of all the other kinds together. */
    private static final double FULL = Settling.MAX_YUNOHANA * Settling.SULFUR_PER_YUNOHANA;

    /** Whole yunohana (湯の花) of every kind on the boards. */
    public int yunohana() {
        int count = 0;
        for (var mineral : MINERALS) {
            count += yunohana(mineral);
        }
        return count;
    }

    /** Whole yunohana of one kind on the boards, at most {@link Settling#MAX_YUNOHANA}. */
    public int yunohana(CloudyMineral mineral) {
        return (int) Math.min(Settling.MAX_YUNOHANA, Math.floor(deposits[mineral.ordinal()] / Settling.SULFUR_PER_YUNOHANA));
    }

    /** How full the boards are of yunohana, from 0 (clean) to 1. */
    public float depositFraction() {
        double sum = 0;
        for (double deposit : deposits) {
            sum += deposit;
        }
        return (float) Math.min(1, sum / FULL);
    }

    /** The mg of each kind on the boards, in the order of {@link CloudyMineral}. */
    public double[] deposits() {
        return deposits.clone();
    }

    /** Whether the deposits are still those of an earlier {@link #deposits()}. */
    public boolean holds(double[] earlier) {
        return Arrays.equals(deposits, earlier);
    }

    /** Display only, for scenes and documentation shots: the sulfur (mg) that days of flow would have left on the boards. */
    public void previewDeposit(double sulfurMg) {
        previewDeposit(CloudyMineral.SULFUR, sulfurMg);
    }

    /** Display only: the same for one kind of yunohana. */
    public void previewDeposit(CloudyMineral mineral, double mg) {
        deposits[mineral.ordinal()] = Math.clamp(mg, 0, FULL);
        changed();
    }

    /** What water leaves on the boards. The other kinds share their room by how much of each settles, and what finds none runs on. */
    public void settle(Map<CloudyMineral, Double> left, double kilograms) {
        double lying = 0;
        double more = 0;
        for (var mineral : MINERALS) {
            if (mineral != CloudyMineral.SULFUR) {
                lying += deposits[mineral.ordinal()];
                more += left.getOrDefault(mineral, 0.0) * kilograms;
            }
        }
        double room = more <= 0 ? 0 : Math.clamp((FULL - lying) / more, 0, 1);
        left.forEach((mineral, amount) -> {
            int kind = mineral.ordinal();
            deposits[kind] = Math.min(FULL, deposits[kind] + amount * kilograms * (mineral == CloudyMineral.SULFUR ? 1 : room));
        });
    }

    /** Takes the whole yunohana off the boards, a stack for each kind; what is less than one stays. */
    public List<ItemStack> takeYunohana() {
        var taken = harvest();
        for (var mineral : MINERALS) {
            deposits[mineral.ordinal()] -= yunohana(mineral) * Settling.SULFUR_PER_YUNOHANA;
        }
        if (!taken.isEmpty()) {
            changed();
        }
        return taken;
    }

    /** What {@link #takeYunohana()} would take. */
    private List<ItemStack> harvest() {
        var stacks = new java.util.ArrayList<ItemStack>();
        for (var mineral : MINERALS) {
            if (yunohana(mineral) > 0) {
                stacks.add(new ItemStack(HSItems.yunohana(mineral), yunohana(mineral)));
            }
        }
        return stacks;
    }

    public Component setting() {
        if (gate()) {
            return Component.translatable(KEY + "opening", settingIndex() * 25, settingIndex() * 20);
        }
        if (slope()) {
            String key = getBlockState().hasProperty(ChannelBlock.UPPER)
                ? (getBlockState().getValue(ChannelBlock.UPPER) ? "upper" : "lower") : "slope";
            return Component.translatable(KEY + key);
        }
        int outlets = outlets();
        var names = new java.util.ArrayList<Component>();
        for (int bit = 1; bit <= 4; bit <<= 1) {
            if ((outlets & bit) != 0) {
                names.add(Component.translatable(KEY + "outlet." + (bit == 1 ? "front" : bit == 2 ? "left" : "right")));
            }
        }
        if (names.isEmpty()) {
            return Component.translatable(KEY + "outlets", Component.translatable(KEY + "outlet.none"));
        }
        var list = Component.empty();
        for (int i = 0; i < names.size(); i++) {
            list.append(i == 0 ? names.get(i) : Component.literal(" / ").append(names.get(i)));
        }
        return Component.translatable(KEY + "outlets", list);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> lines, boolean sneaking) {
        lines.add(getBlockState().getBlock().getName());
        lines.add(setting());
        lines.add(Component.translatable(KEY + "rate", rate(), amount()));
        for (var mineral : MINERALS) {
            if (deposits[mineral.ordinal()] > 0) {
                lines.add(mineral == CloudyMineral.SULFUR ? Component.translatable(KEY + "yunohana", yunohana(mineral), Settling.MAX_YUNOHANA)
                    : Component.translatable(KEY + "other_yunohana", HSItems.yunohana(mineral).getDescription(), yunohana(mineral)));
            }
        }
        if (kelvin() > 0) {
            lines.add(Component.translatable(KEY + "temperature", String.format(Locale.ROOT, "%.1f", kelvin() - 273.15)));
        }
        return true;
    }

    // Transient spray lasts just long enough to bridge the five-tick transfer batches.
    private int spillTicks;
    private int spillRate;

    /**
     * How far water that spills over the rim toward {@code side} falls before it meets something: from the rim at {@code rimY} (a world height)
     * down to the top of the first solid shape below the cell beside the flume, at most 24 blocks.
     */
    public static float spillDrop(net.minecraft.world.level.Level level, BlockPos pos, Direction side, double rimY) {
        var cell = pos.relative(side).mutable();
        for (int step = 0; step <= 24 && level.isInWorldBounds(cell); step++) {
            var shape = level.getBlockState(cell).getCollisionShape(level, cell);
            if (!shape.isEmpty()) {
                double top = cell.getY() + shape.max(Direction.Axis.Y);
                if (top <= rimY + 1e-3) {
                    // A floor level with the rim counts as a drop of nothing, so the water lies on it.
                    return (float) Math.max(0, rimY - top);
                }
            }
            cell.move(Direction.DOWN);
        }
        return 24f;
    }

    /** What the client has drawn of the crust, lid and water in this flume, kept until they change. */
    public Object drawnCrust;
    public Object drawnLid;
    public Object drawnWater;
    /** How long a look at what lies below a rim holds for drawing and sound, in milliseconds. */
    public static final long LOOK_AGAIN = 200;
    private final float[] spillDrops = new float[4];
    private final double[] spillRims = new double[4];
    private final long[] spillLooks = new long[4];

    /** {@link #spillDrop(net.minecraft.world.level.Level, BlockPos, Direction, double)} for drawing: looked up now and then, not in every frame. */
    public float spillDrop(Direction side, double rimY) {
        int i = side.get2DDataValue();
        long now = net.minecraft.Util.getMillis();
        if (spillLooks[i] == 0 || spillRims[i] != rimY || now - spillLooks[i] >= LOOK_AGAIN) {
            spillDrops[i] = spillDrop(level, worldPosition, side, rimY);
            spillRims[i] = rimY;
            spillLooks[i] = now;
        }
        return spillDrops[i];
    }

    private static float perInterval(int amount, int period) {
        return amount * (float) INTERVAL / (period > 0 ? period : INTERVAL);
    }

    /** Millibuckets per five ticks, including the interval between batches. */
    public float currentFlow() {
        return perInterval(flow(), period);
    }

    public float fallFlow(int index) {
        return perInterval(fallAmounts[index] > 0 ? fallAmounts[index] : flow(), period);
    }

    /** How far beyond its lip a fall lands: by the flow, the height, and the grade of the flume it leaves. */
    public static float fallReach(int flow, float height, float grade) {
        float fallen = Math.max(.05f, height);
        float reach = (float) Math.min(.88, (.27 + .042 * Math.sqrt(flow)) * Math.sqrt(fallen)) / (1 + .48f * grade);
        return Math.min(reach, fallen / (grade + .1f));
    }

    public int spillRate() {
        return spillTicks > 0 ? spillRate : 0;
    }

    private boolean endsAtRim() {
        if (gate() || level == null) {
            return false;
        }
        var state = getBlockState();
        int outlets = outlets();
        for (int bit = 1; bit <= 4; bit <<= 1) {
            if ((outlets & bit) == 0) {
                continue;
            }
            Direction side = bit == 1 ? facing() : bit == 2 ? facing().getCounterClockWise() : facing().getClockWise();
            var next = worldPosition.relative(side);
            if (!level.hasChunkAt(next)) {
                return false;
            }
            if (FlumePorts.open(state, bit) && (level.getBlockEntity(next) != null
                || !level.getBlockState(next).isSolidRender(level, next))) {
                return false;
            }
        }
        return true;
    }

    public int fill(FluidStack stack, int incomingGrade, boolean simulate) {
        if (slope()) {
            incomingGrade = 0;
        }
        if (gate() || incomingGrade > MAX_GRADE || incomingGrade < 0 || stack.isEmpty()) {
            return 0;
        }
        var incoming = BathWater.Incoming.of(stack);
        int room = CAPACITY - amount() + owed;
        int accepted = Math.min(room, stack.getAmount());
        if (stack.getAmount() > room && endsAtRim()) {
            accepted += Math.min(stack.getAmount() - room, INTERVAL * 16);
        }
        if (incoming.isEmpty() || incoming.get().disinfectant() || accepted <= 0) {
            return 0;
        }
        if (!simulate) {
            int excess = Math.max(0, accepted - room);
            // The bucket was filled ahead of the water: what comes now is in it already.
            int paid = Math.min(owed, accepted);
            owed -= paid;
            int kept = accepted - paid - excess;
            if (paid > 0 && kept + excess == 0) {
                changed();
                return accepted;
            }
            if (excess > 0) {
                spillTicks = INTERVAL * 3;
                spillRate = excess;
            }
            if (freshBatch || held.isEmpty()) {
                foam = 0;
                freshBatch = false;
            }
            if (held.isEmpty()) {
                held = stack.copyWithAmount(kept);
                grade = incomingGrade;
                incomingPorts = 0;
                nextMove = level == null ? 0 : level.getGameTime() + INTERVAL;
            } else {
                grade = Math.max(grade, incomingGrade);
                if (FluidStack.isSameFluidSameComponents(held, stack)) {
                    held.grow(kept);
                } else {
                    var blend = new BathWater();
                    blend.add(BathWater.Incoming.of(held).orElseThrow(), amount(), CAPACITY);
                    blend.add(incoming.get(), kept + excess, CAPACITY);
                    held = blend.stack(blend.amount());
                }
            }
            changed();
        }
        return accepted;
    }

    /** What was taken out in a bucket before it had come, in mB. It is held back from the water that comes next. */
    private int owed;
    /** The water that left last. */
    private FluidStack left = FluidStack.EMPTY;

    public boolean owes() {
        return owed > 0;
    }

    /**
     * Takes {@code wanted} mB out at once, on the server, or nothing. A running flume holds only a moment's water, so the rest is held back from
     * what comes next; one in which nothing runs gives only what stands in it.
     */
    public FluidStack scoop(int wanted) {
        boolean runs = level != null && ranWithin(level.getGameTime());
        var water = held.isEmpty() ? left : held;
        if (gate() || owed > 0 || water.isEmpty() || amount() < wanted && !runs) {
            return FluidStack.EMPTY;
        }
        var taken = water.copyWithAmount(wanted);
        int here = Math.min(wanted, amount());
        owed = wanted - here;
        held.shrink(here);
        if (held.isEmpty()) {
            held = FluidStack.EMPTY;
        }
        changed();
        return taken;
    }

    private boolean ranWithin(long time) {
        return time >= flowedAt && time - flowedAt < MISSED_TICKS;
    }

    int fillFrom(FluidStack stack, int upstreamGrade, Direction side, @Nullable ChannelEntity source, Landing landing) {
        boolean levelTransfer = landing.drop() == 0 && !landing.resetsGrade();
        int accepted = fill(stack, levelTransfer ? upstreamGrade + 1 : 0, false);
        if (accepted > 0 && levelTransfer) {
            incomingPorts |= FlumePorts.bit(facing(), side);
        }
        if (accepted > 0 && source != null && (landing.drop() > 0 || !slope())) {
            foam = Math.max(foam, source.outgoingFoam(accepted, landing.drop()));
        }
        return accepted;
    }

    /** A level lateral joint may carry water either way, but a batch must not return by its inlet. */
    private boolean canSend(ServerLevel server, Direction side) {
        var next = worldPosition.relative(side);
        if (!server.hasChunkAt(next) || FlumePorts.disconnected(server, worldPosition, getBlockState(), side)) {
            return false;
        }
        if (slope() || side.getAxis() == facing().getAxis()
            || !(server.getBlockEntity(next) instanceof ChannelEntity other)
            || other.gate() || other.slope() || side.getAxis() == other.facing().getAxis()) {
            return true;
        }
        // Mixing raises a batch's grade to the highest incoming grade. A reciprocal outlet
        // must not raise the grade of water already held in its neighbour.
        return (incomingPorts & FlumePorts.bit(facing(), side)) == 0
            && (other.held.isEmpty() || grade < other.grade);
    }

    /** Fraction of the excess over ambient remaining after a shallow reach and an aerated drop. */
    public static double cooled(double kelvin, double ambient, double rate, int drop, boolean trough) {
        double exposure = (trough ? 0.013 : 0) + 0.0475 * Math.sqrt(drop);
        double factor = Math.sqrt(2.0 / Math.max(0.2, rate));
        return kelvin - Math.max(0, kelvin - Math.max(BathHygiene.MIN_KELVIN, ambient)) * -Math.expm1(-exposure * factor);
    }

    private void draw(ServerLevel server) {
        if (settingIndex() == 0) {
            return;
        }
        var behind = worldPosition.relative(facing().getOpposite());
        if (!server.hasChunkAt(behind)) {
            return;
        }
        var pool = Landing.basin(server, behind, false);
        if (pool == null || !pool.shape().whole()) {
            return;
        }
        // Count only the actual water above the sill, including on a terraced shore.
        int available = pool.water().amount() - pool.shape().amountAtSurface(worldPosition.getY() + .125);
        int wanted = Math.min(settingIndex() * INTERVAL, available);
        if (wanted <= 0) {
            return;
        }
        var stack = pool.drain(wanted, IFluidHandler.FluidAction.SIMULATE);
        int moved = send(server, stack, facing(), 0);
        if (moved > 0) {
            pool.drain(moved, IFluidHandler.FluidAction.EXECUTE);
        }
    }

    private int send(ServerLevel server, FluidStack stack, Direction direction, int index) {
        var landing = Landing.trace(server, worldPosition.relative(direction), getBlockState(), direction);
        if (landing == null || stack.isEmpty() || landing.drop() == 0 && grade >= MAX_GRADE && !landing.open()
            && !landing.resetsGrade()) {
            return 0;
        }
        double ambient = BathHygiene.ambientKelvin(biome(server).value().getBaseTemperature());
        double temp = cooled(WaterTemperature.kelvin(stack), ambient, townRate > 0 ? townRate : stack.getAmount() / (double) INTERVAL,
            landing.drop(), !gate() && !covered);
        var outgoing = WaterTemperature.with(stack, temp);
        var settled = gate() || slope() ? Map.<CloudyMineral, Double>of() : settling.pass(outgoing);
        int sent = landing.receive(server, direction, outgoing, grade, this);
        if (sent > 0) {
            settle(settled, sent / 1000.0);
            falls[index] = landing.drop();
            fallAmounts[index] = sent;
            float height = landing.drop() > 0 ? landing.surface(server) : Float.NaN;
            surfaces[index] = Float.isNaN(height) ? NO_SURFACE : Math.round(height * 16);
            lastFlow += sent;
            lastKelvin = temp;
            lastSpring = outgoing.get(HSComponents.SPRING.get());
            left = outgoing;
            outgoingColor = sample.of(outgoing);
            changed();
        }
        return sent;
    }

    /** What the boards did to the water last: the same water runs through a flume for hours. */
    private final Settling.Memory settling = new Settling.Memory();
    private Holder<Biome> biome;
    private long biomeAt;

    private Holder<Biome> biome(ServerLevel server) {
        long time = server.getGameTime();
        if (biome == null || time - biomeAt >= 40 || time < biomeAt) {
            biome = server.getBiome(worldPosition);
            biomeAt = time;
        }
        return biome;
    }

    private static final int WEIGHT_NODES = 256;
    private int[] cachedWeights = new int[3];
    private int cachedMask = -1;
    private long weightsAt = Long.MIN_VALUE;

    /** For each outlet in {@code mask} (front, left, right), how many end branches lie beyond it; 0 for the others. Cached for a second. */
    private int[] branchWeights(ServerLevel server, int mask) {
        long time = server.getGameTime();
        if (Integer.bitCount(mask) == 1) {
            return new int[] {(mask & 1) != 0 ? 1 : 0, (mask & 2) != 0 ? 1 : 0, (mask & 4) != 0 ? 1 : 0};
        }
        if (cachedMask != mask || time - weightsAt >= 20) {
            cachedWeights = new int[3];
            for (int index = 0; index < 3; index++) {
                if ((mask & (1 << index)) != 0) {
                    cachedWeights[index] = Math.max(1, branchesBeyond(server, index, new java.util.HashSet<>(java.util.Set.of(worldPosition)), new int[] {WEIGHT_NODES}));
                }
            }
            cachedMask = mask;
            weightsAt = time;
        }
        return cachedWeights;
    }

    /** The end branches beyond one outlet of this flume: the ends of everything the water can run on to, each counted once. */
    private int branchesBeyond(ServerLevel server, int index, java.util.Set<BlockPos> seen, int[] budget) {
        Direction side = index == 0 ? facing() : index == 1 ? facing().getCounterClockWise() : facing().getClockWise();
        var landing = Landing.trace(server, worldPosition.relative(side), getBlockState(), side);
        if (landing == null || landing.open() || !(server.getBlockEntity(landing.pos()) instanceof ChannelEntity next) || next.gate()
            || --budget[0] <= 0 || !seen.add(landing.pos())) {
            return 1;
        }
        int ends = 0;
        int outlets = next.outlets();
        for (int bit = 0; bit < 3; bit++) {
            if ((outlets & (1 << bit)) != 0 && FlumePorts.open(next.getBlockState(), 1 << bit)) {
                Direction onward = bit == 0 ? next.facing() : bit == 1 ? next.facing().getCounterClockWise() : next.facing().getClockWise();
                if (!FlumePorts.disconnected(server, next.worldPosition, next.getBlockState(), onward)) {
                    ends += next.branchesBeyond(server, bit, seen, budget);
                }
            }
        }
        return Math.max(1, ends);
    }

    private void distribute(ServerLevel server) {
        int mask = outlets();
        for (int bit = 1; bit <= 4; bit <<= 1) {
            Direction side = bit == 1 ? facing() : bit == 2 ? facing().getCounterClockWise() : facing().getClockWise();
            if (!FlumePorts.open(getBlockState(), bit) || !canSend(server, side)) {
                mask &= ~bit;
            }
        }
        if (mask == 0) {
            return;
        }
        int total = Math.min(amount(), INTERVAL * 16);
        // Every branch gets the same share: an outlet counts for as many branches as end beyond it, so a fork that leads to two more forks
        // gives each of the end branches as much as one that leads to a single end.
        int[] weight = branchWeights(server, mask);
        int sum = weight[0] + weight[1] + weight[2];
        int[] part = new int[3];
        int given = 0;
        for (int index = 0; index < 3; index++) {
            part[index] = (int) ((long) total * weight[index] / sum);
            given += part[index];
        }
        int nextCursor = cursor;
        // The remainder goes one millibucket at a time to the outlets in turn, starting where the last one stopped.
        for (int step = 0; step < 3 && given < total; step++) {
            int index = (step + cursor) % 3;
            if (weight[index] > 0) {
                part[index]++;
                given++;
                nextCursor = (index + 1) % 3;
            }
        }
        for (int index = 0; index < 3; index++) {
            Direction outlet = switch (index) {
                case 1 -> facing().getCounterClockWise();
                case 2 -> facing().getClockWise();
                default -> facing();
            };
            if (part[index] > 0) {
                held.shrink(send(server, held.copyWithAmount(part[index]), outlet, index));
            }
        }
        if (held.isEmpty()) {
            held = FluidStack.EMPTY;
        }
        cursor = nextCursor;
    }

    /** Display only, for scenes without a ticking server. */
    public void preview(double kelvin, int millibucketsPerFiveTicks, int frontDrop, int leftDrop, int rightDrop, int grade) {
        this.grade = grade;
        preview(kelvin, millibucketsPerFiveTicks, frontDrop, leftDrop, rightDrop);
    }

    public void preview(double kelvin, int millibucketsPerFiveTicks, int frontDrop, int leftDrop, int rightDrop) {
        spillTicks = 0;
        lastKelvin = kelvin;
        lastFlow = millibucketsPerFiveTicks;
        Arrays.fill(fallAmounts, 0);
        falls[0] = frontDrop;
        falls[1] = leftDrop;
        falls[2] = rightDrop;
        keepShown();
    }

    public void previewRunoff(float slope) {
        foam = Math.round(FULL_FOAM * slope) >> grade;
    }

    public void previewImpact(int drop) {
        foam = impactFoam(currentFlow(), drop) >> grade;
    }

    public void previewLid() {
        covered = true;
    }

    public void previewRim() {
        preview(343, 16, -1, -1, -1);
        spillTicks = 120;
        spillRate = 16;
    }

    private int manualPorts;
    private int disconnectedPorts;
    /** mg of each kind settled on the boards, in the order of {@link CloudyMineral}. */
    private final double[] deposits = new double[MINERALS.length];
    private boolean covered;
    private BlockState lining;
    private ItemStack liningItem = ItemStack.EMPTY;

    /**
     * The mB per tick a trough of a town was planned for, or 0. Water cools there as it would at that rate, so that it comes to the baths at the
     * planned heat also while a branch of the line lies in chunks that are not loaded, or while batches run together.
     */
    private float townRate;

    public boolean framed() {
        return getBlockState().hasProperty(ChannelBlock.FRAMED) && getBlockState().getValue(ChannelBlock.FRAMED);
    }

    @Nullable
    public BlockState lining() {
        return lining;
    }

    public void line(@Nullable BlockState material, ItemStack item) {
        lining = material;
        liningItem = item;
        changed();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    ItemStack removeFramePart() {
        if (lining != null) {
            var back = liningItem;
            line(null, ItemStack.EMPTY);
            return back;
        }
        level.setBlockAndUpdate(worldPosition, getBlockState().setValue(ChannelBlock.FRAMED, false));
        return new ItemStack(HSItems.PIPE_FRAME.get());
    }

    void dropFrame() {
        Block.popResource(level, worldPosition, new ItemStack(HSItems.PIPE_FRAME.get()));
        if (lining != null) {
            Block.popResource(level, worldPosition, liningItem);
            liningItem = ItemStack.EMPTY;
            lining = null;
        }
    }

    public boolean covered() {
        return covered;
    }

    public boolean setCovered(boolean value) {
        if (level == null || level.isClientSide || !getBlockState().hasProperty(FlumePorts.FRONT) || covered == value || value && framed()) {
            return false;
        }
        covered = value;
        changed();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
        return true;
    }

    private static final int STRUCK_TICKS = 40;
    private long struckUntil;

    /** Water that falls in from above knocks the lid off. Returns the amount. */
    int struck(int amount) {
        if (amount > 0 && level != null) {
            struckUntil = level.getGameTime() + STRUCK_TICKS;
            if (framed() && !level.isClientSide) {
                dropFrame();
                level.setBlockAndUpdate(worldPosition, getBlockState().setValue(ChannelBlock.FRAMED, false));
            }
            if (setCovered(false)) {
                Block.popResource(level, worldPosition, new ItemStack(HSItems.FLUME_LID.get()));
            }
        }
        return amount;
    }

    /** Whether water has fallen in from above within the last moments, so that no lid can lie on it. */
    public boolean underFall() {
        return level != null && level.getGameTime() < struckUntil;
    }

    public boolean isDisconnected(Direction side) {
        return FlumePorts.supports(getBlockState(), side) && (disconnectedPorts & FlumePorts.bit(facing(), side)) != 0;
    }

    private void setDisconnected(Direction side, boolean value) {
        int bit = FlumePorts.bit(facing(), side);
        disconnectedPorts = value ? disconnectedPorts | bit : disconnectedPorts & ~bit;
        level.invalidateCapabilities(worldPosition);
        changed();
    }

    public String toggleConnection(Direction side) {
        var state = getBlockState();
        if (level == null || level.isClientSide || !FlumePorts.supports(state, side)) {
            return "end_only";
        }
        boolean disconnect = !FlumePorts.disconnected(level, worldPosition, state, side);
        var peer = FlumePorts.peer(level, worldPosition, state, side);
        setDisconnected(side, disconnect);
        if (peer != null) {
            peer.setDisconnected(side.getOpposite(), disconnect);
        }
        level.setBlockAndUpdate(worldPosition, ChannelBlock.connected(state, level, worldPosition));
        if (peer != null) {
            level.setBlockAndUpdate(peer.worldPosition, ChannelBlock.connected(peer.getBlockState(), level, peer.worldPosition));
        }
        return disconnect ? "disconnected" : "reconnected";
    }

    /** Whether a side was opened with the paddle or a joint cut with the wrench. */
    boolean hasSettings() {
        return manualPorts != 0 || disconnectedPorts != 0;
    }

    int manualPorts() {
        return manualPorts;
    }

    public String togglePort(Direction side) {
        var state = getBlockState();
        int bit = FlumePorts.bit(facing(), side);
        if (level == null || !state.hasProperty(FlumePorts.FRONT) || slope() && (bit & 6) != 0) {
            return "end_only";
        }
        if (FlumePorts.disconnected(level, worldPosition, state, side)) {
            return "disconnected";
        }
        if (FlumePorts.open(FlumePorts.connected(state, level, worldPosition, 0), bit)) {
            return "connected";
        }
        manualPorts ^= bit;
        level.setBlockAndUpdate(worldPosition, FlumePorts.connected(state, level, worldPosition, manualPorts));
        changed();
        return (manualPorts & bit) != 0 ? "opened" : "closed";
    }

    private boolean checkConnections = true;

    public void tick() {
        if (level == null) {
            return;
        }
        if (spillTicks > 0) {
            spillTicks--;
        }
        if (level.isClientSide) {
            if (visibleTicks > 0 && --visibleTicks == 0) {
                visibleFlow = 0;
                Arrays.fill(visibleDrops, -1);
            }
            ChannelEffects.tick(this, level);
            return;
        }
        long time = level.getGameTime();
        if (time % INTERVAL != 0 || !(level instanceof ServerLevel server)) {
            return;
        }
        if (!covered && time % 40 == Math.floorMod(worldPosition.asLong(), 8) * INTERVAL && (!held.isEmpty() || lastFlow > 0)) {
            net.createhotsprings.bath.SnowMelt.around(server, worldPosition, kelvin());
        }
        if (checkConnections || getBlockState().hasProperty(FlumePorts.FRONT)
                && time % 40 == Math.floorMod(worldPosition.hashCode(), 8) * INTERVAL) {
            // Old worlds, commands and structures may lack the derived inlet properties.
            var updated = ChannelBlock.connected(getBlockState(), server, worldPosition);
            if (updated != getBlockState()) {
                server.setBlockAndUpdate(worldPosition, updated);
            }
            checkConnections = false;
        }
        int before = lastFlow;
        lastFlow = 0;
        Arrays.fill(falls, -1);
        if (gate()) {
            draw(server);
        } else if (!held.isEmpty() && time >= nextMove) {
            distribute(server);
        }
        if (!gate() && lastFlow > 0 && minerals.exposeFlow(lastSpring, INTERVAL)) {
            dirty = true;
        }
        if (before != lastFlow) {
            dirty = true;
        }
        if (lastFlow > 0 || !held.isEmpty()) {
            idle = 0;
        } else if (++idle == 4) {
            lastKelvin = 0;
            lastSpring = null;
            dirty = true;
        }
        settleShown(time);
        if (dirty && time >= nextSync) {
            if (needsUpdate()) {
                level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
            }
            nextSync = time + INTERVAL;
            dirty = false;
        }
    }

    /**
     * A flume that ticks before the one it is fed by passes water on every other time. Its flow counts as stopped only when no batch has left it
     * for this many ticks, which is as long as clients go on drawing the last one.
     */
    private static final int MISSED_TICKS = 3 * INTERVAL;
    /** The flume as it was when water last left it, which is what clients are shown between two batches. */
    private int shownFlow;
    private double shownKelvin;
    private FluidStack shownWater = FluidStack.EMPTY;
    private final int[] shownFalls = {-1, -1, -1};
    private boolean between;
    private long flowedAt = Long.MIN_VALUE / 2;
    /** Ticks between the last two batches that left, or 0 when there was only one. */
    private int period;

    private int transferPeriod(long time) {
        long since = time - flowedAt;
        return since > 0 && since <= MISSED_TICKS ? (int) since : 0;
    }

    /** Called when this tick's batch, if there was one, has left. */
    private void settleShown(long time) {
        if (lastFlow > 0) {
            freshBatch = true;
            period = transferPeriod(time);
            flowedAt = time;
            between = false;
            keepShown();
            return;
        }
        boolean wasShown = shownFlow > 0;
        between = wasShown && period != INTERVAL && time >= flowedAt && time - flowedAt < MISSED_TICKS;
        if (!between) {
            shownFlow = 0;
            period = 0;
            if (wasShown) {
                Arrays.fill(fallAmounts, 0);
                dirty = true;
            }
        }
    }

    private void keepShown() {
        // Only a split fall needs an amount of its own on the wire.
        for (int i = 0; i < falls.length; i++) {
            if (falls[i] <= 0 || fallAmounts[i] == lastFlow) {
                fallAmounts[i] = 0;
            }
        }
        shownFlow = lastFlow;
        shownKelvin = lastKelvin;
        shownWater = held.isEmpty() ? FluidStack.EMPTY : held.copy();
        System.arraycopy(falls, 0, shownFalls, 0, falls.length);
    }

    /** Whether water runs, as clients see it: also between two batches. */
    private boolean running() {
        return lastFlow > 0 || between;
    }

    private int seenFlow() {
        return running() ? shownFlow : 0;
    }

    private double seenKelvin() {
        return running() ? shownKelvin : lastKelvin;
    }

    private FluidStack seenWater() {
        return running() ? shownWater : held;
    }

    private int[] seenFalls() {
        return running() ? shownFalls : falls;
    }

    /** What runs through a second, in mB. */
    private int rate() {
        return lastFlow * 20 / (period > 0 ? period : INTERVAL);
    }

    // Compare actual fields, not a hash. An unchanged running channel needs no repeated fluid NBT.
    private FluidStack sentWater;
    private int sentFlow, sentPeriod, sentGrade, sentFoam, sentTint, sentPorts, sentDisconnect;
    private boolean sentCover;
    private int sentMineralStage, sentMineralColor;
    private float sentMineralStrength;
    private double sentTemperature;
    private final double[] sentDeposits = new double[MINERALS.length];
    private final int[] sentFallAmounts = new int[3];
    private final int[] sentDrops = new int[3];
    private final int[] sentSurfaces = new int[3];

    private boolean needsUpdate() {
        var water = seenWater();
        int visibleFoam = running() ? foam : 0;
        if (sentWater != null && spillRate() == 0 && sentFlow == seenFlow() && sentPeriod == period && sentGrade == grade
                && sentFoam == visibleFoam && sentTint == outgoingColor && sentPorts == manualPorts && sentDisconnect == disconnectedPorts
                && sentCover == covered && !temperatureShows() && !depositShows() && Arrays.equals(sentDrops, seenFalls())
                && Arrays.equals(sentSurfaces, surfaces) && Arrays.equals(sentFallAmounts, fallAmounts)
                && sentMineralStage == minerals.stage() && sentMineralColor == minerals.color()
                && (minerals.stage() == 0 || sentMineralStrength == minerals.strength())
                && water.getAmount() == sentWater.getAmount()
                && (water.isEmpty() && sentWater.isEmpty() || FluidStack.isSameFluidSameComponents(water, sentWater))) {
            return false;
        }
        sentWater = water.copy();
        sentFlow = seenFlow();
        sentPeriod = period;
        sentGrade = grade;
        sentFoam = visibleFoam;
        sentTint = outgoingColor;
        sentPorts = manualPorts;
        sentDisconnect = disconnectedPorts;
        sentCover = covered;
        sentTemperature = seenKelvin();
        System.arraycopy(deposits, 0, sentDeposits, 0, deposits.length);
        sentMineralStage = minerals.stage();
        sentMineralColor = minerals.color();
        sentMineralStrength = minerals.strength();
        System.arraycopy(seenFalls(), 0, sentDrops, 0, falls.length);
        System.arraycopy(fallAmounts, 0, sentFallAmounts, 0, fallAmounts.length);
        System.arraycopy(surfaces, 0, sentSurfaces, 0, surfaces.length);
        return true;
    }

    /** Readings are given to a tenth of a degree. */
    private boolean temperatureShows() {
        double kelvin = seenKelvin();
        return sentTemperature != kelvin && (sentTemperature == 0 || kelvin == 0 || Math.abs(kelvin - sentTemperature) >= .05);
    }

    /** Minerals settle with every batch, far less than can be seen: they are told of in steps of a fiftieth of a yunohana. */
    private boolean depositShows() {
        for (int kind = 0; kind < deposits.length; kind++) {
            if (depositShows(sentDeposits[kind], deposits[kind])) {
                return true;
            }
        }
        return false;
    }

    private static boolean depositShows(double sentDeposit, double deposit) {
        return sentDeposit != deposit && (sentDeposit == 0 || deposit == 0 || Math.abs(deposit - sentDeposit) >= DEPOSIT_STEP
            || Math.floor(deposit / Settling.SULFUR_PER_YUNOHANA) != Math.floor(sentDeposit / Settling.SULFUR_PER_YUNOHANA));
    }

    private static final double DEPOSIT_STEP = Settling.SULFUR_PER_YUNOHANA / 50;

    /** Nothing reads a flume with a comparator, so its neighbours are not told of every batch. */
    @Override
    public void setChanged() {
        if (level != null) {
            level.blockEntityChanged(worldPosition);
        }
    }

    private void changed() {
        setChanged();
        dirty = true;
    }

    /** Sulfur keeps the name it had when it was the only kind. */
    private static String depositKey(CloudyMineral mineral) {
        return mineral == CloudyMineral.SULFUR ? "Deposit" : mineral.prefix() + "deposit";
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        minerals.save(tag);
        if (!held.isEmpty()) {
            tag.put("Water", held.save(registries));
        }
        tag.putInt("Grade", grade);
        tag.putInt("IncomingPorts", incomingPorts);
        tag.putInt("Cursor", cursor);
        tag.putInt("ManualPorts", manualPorts);
        tag.putInt("DisconnectedPorts", disconnectedPorts);
        tag.putBoolean("Covered", covered);
        if (lining != null) {
            tag.put("Lining", NbtUtils.writeBlockState(lining));
            tag.put("LiningItem", liningItem.saveOptional(registries));
        }
        if (owed > 0) {
            tag.putInt("Owed", owed);
        }
        if (townRate > 0) {
            tag.putFloat("TownRate", townRate);
        }
        for (var mineral : MINERALS) {
            if (deposits[mineral.ordinal()] > 0) {
                tag.putDouble(depositKey(mineral), deposits[mineral.ordinal()]);
            }
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        minerals.load(tag);
        held = FluidStack.parseOptional(registries, tag.getCompound("Water"));
        grade = tag.getInt("Grade");
        foam = Math.clamp(tag.getByte("SlopeFoam"), 0, MAX_FOAM);
        incomingPorts = tag.getInt("IncomingPorts") & 15;
        cursor = tag.getInt("Cursor");
        manualPorts = tag.getInt("ManualPorts") & 15;
        disconnectedPorts = tag.getInt("DisconnectedPorts") & 15;
        townRate = tag.getFloat("TownRate");
        owed = Math.clamp(tag.getInt("Owed"), 0, CAPACITY);
        for (var mineral : MINERALS) {
            deposits[mineral.ordinal()] = tag.getDouble(depositKey(mineral));
        }
        covered = tag.getBoolean("Covered") && getBlockState().hasProperty(FlumePorts.FRONT) && !framed();
        var before = lining;
        lining = framed() && tag.contains("Lining") ? NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), tag.getCompound("Lining")) : null;
        if (lining != null && lining.isAir()) {
            lining = null;
        }
        liningItem = lining == null ? ItemStack.EMPTY : tag.contains("LiningItem")
            ? ItemStack.parseOptional(registries, tag.getCompound("LiningItem")) : new ItemStack(lining.getBlock());
        if (before != lining && level != null && level.isClientSide) {
            requestModelDataUpdate();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 16);
        }
        spillRate = tag.getInt("Spill");
        spillTicks = spillRate > 0 ? INTERVAL * 3 : 0;
        lastFlow = tag.getInt("Flow");
        period = tag.getInt("Period");
        int[] amounts = tag.getIntArray("FallAmounts");
        if (amounts.length == fallAmounts.length) {
            System.arraycopy(amounts, 0, fallAmounts, 0, amounts.length);
        } else {
            Arrays.fill(fallAmounts, 0);
        }
        lastKelvin = tag.getDouble("Temperature");
        if (tag.contains("FlowColor")) {
            outgoingColor = tag.getInt("FlowColor");
        }
        if (tag.contains("Surfaces") && tag.getIntArray("Surfaces").length == 3) {
            System.arraycopy(tag.getIntArray("Surfaces"), 0, surfaces, 0, 3);
        }
        if (tag.contains("Falls") && tag.getIntArray("Falls").length == 3) {
            System.arraycopy(tag.getIntArray("Falls"), 0, falls, 0, 3);
            if (lastFlow > 0) {
                // Bridge the gap between batches when neighbours tick in reverse order.
                visibleFlow = lastFlow;
                visibleTicks = 3 * INTERVAL;
                System.arraycopy(falls, 0, visibleDrops, 0, 3);
            } else {
                visibleFlow = 0;
                visibleTicks = 0;
                Arrays.fill(visibleDrops, -1);
            }
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        var tag = saveWithoutMetadata(registries);
        tag.putInt("Spill", spillRate());
        tag.remove("Water");
        if (!seenWater().isEmpty()) {
            tag.put("Water", seenWater().save(registries));
        }
        tag.putInt("Flow", seenFlow());
        if (running() && foam > 0) {
            tag.putByte("SlopeFoam", (byte) foam);
        }
        tag.putInt("Period", period);
        tag.putInt("FlowColor", outgoingColor);
        tag.putDouble("Temperature", seenKelvin());
        tag.putIntArray("Falls", seenFalls());
        if (running() && (fallAmounts[0] | fallAmounts[1] | fallAmounts[2]) != 0) {
            tag.putIntArray("FallAmounts", fallAmounts);
        }
        tag.putIntArray("Surfaces", surfaces);
        return tag;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    private final class Inlet implements IFluidHandler {
        public int getTanks() { return 1; }
        public int getTankCapacity(int tank) { return CAPACITY; }
        public FluidStack getFluidInTank(int tank) { return held.copy(); }
        public boolean isFluidValid(int tank, FluidStack stack) { return fill(stack, FluidAction.SIMULATE) > 0; }
        public int fill(FluidStack stack, FluidAction action) { return ChannelEntity.this.fill(stack, 0, action.simulate()); }
        public FluidStack drain(FluidStack stack, FluidAction action) { return FluidStack.EMPTY; }
        public FluidStack drain(int amount, FluidAction action) { return FluidStack.EMPTY; }
    }
}
