package net.createhotsprings.bath;

import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.createhotsprings.registry.HSMobEffects;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import java.util.Locale;
import java.util.Optional;

import net.createhotsprings.Inspectable;
import net.minecraft.world.level.block.CampfireBlock;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.registry.HSBlockEntities;
import net.createhotsprings.river.HotStreamBlock;
import net.createhotsprings.river.RiverPool;
import net.createhotsprings.river.RiverSprings;
import net.createhotsprings.item.YunohanaItem;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.spring.SpringClassification;
import net.createhotsprings.spring.SpringData;
import net.createhotsprings.spring.SpringSource;
import net.createhotsprings.spring.SpringSources;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.spring.WaterTemperature;
import net.minecraft.ChatFormatting;
import net.createhotsprings.worldgen.PlannedBasins;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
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
public class BathSpoutBlockEntity extends BlockEntity implements Inspectable {
    private final MineralDeposit minerals = new MineralDeposit();

    public MineralDeposit deposit() {
        return minerals;
    }

    private int beats = -1;

    /** Counts the ticks of the client, starting at a different one for each bath. */
    int beat(Level level) {
        if (beats < 0) {
            beats = level.random.nextInt(4);
        }
        beats = beats + 1 & 0xFFFF;
        return beats;
    }

    // Updated by the client bubble ticker. Never persisted or sent over the network.
    public java.util.Map<BlockPos, java.util.List<BlockPos>> foamCells = java.util.Map.of();
    /** The jets that blow into the bath, for drawing their foam. */
    public List<net.createhotsprings.spa.BathFittings.Jet> foamJets = List.of();
    private net.createhotsprings.spa.BathFittings fittings = net.createhotsprings.spa.BathFittings.NONE;
    private long nextFittings;

    /** The jets and electrodes in the walls, looked for once a second. Natural pools and lakes have none. */
    public net.createhotsprings.spa.BathFittings fittings() {
        if (level != null && level.getGameTime() >= nextFittings) {
            nextFittings = level.getGameTime() + 20;
            fittings = vent() || riverbed() || shape.columns().size() > 256 || !shape.loaded(level) ? net.createhotsprings.spa.BathFittings.NONE
                : net.createhotsprings.spa.BathFittings.survey(level, shape);
        }
        return fittings;
    }

    /**
     * A stroke of a yumomi board: cools a bath of {@code millibuckets} or less by {@code kelvin}, a larger one by less, and never below {@code enough}.
     * The water stays as it is otherwise. Returns by how much it cooled; the water of a natural pool keeps the heat of its spring.
     */
    public double stir(double kelvin, int millibuckets, double enough) {
        if (!shape.whole() || water.isEmpty() || vent() || riverbed() || water.kelvin() <= enough) {
            return 0;
        }
        double cooled = Math.min(water.kelvin() - enough, kelvin * Math.min(1, millibuckets / (double) water.amount()));
        water.setKelvin(water.kelvin() - cooled);
        changed();
        return cooled;
    }
    /** Ticks between looks at the bath's shape when nothing next to the spout tells it of a change (DESIGN.md 10.1). */
    public static final int CHECK_INTERVAL = 40;
    /** Ticks between looks for bathers. */
    public static final int SOAK_INTERVAL = 10;
    /** Ticks between updates of what clients see, when the water changed. */
    private static final int SYNC_INTERVAL = 10;
    /** A bather counts when the water stands at least this high above their feet; from {@link #FOOT_DEPTH} they are in a foot bath. */
    public static final double SOAK_DEPTH = 0.5;
    public static final double FOOT_DEPTH = 0.1;
    /** An animal or villager counts from this depth. */
    public static final double ANIMAL_DEPTH = 0.3;
    /** A foot bath (a one-deep bath set so at the spout) holds water to this height. */
    public static final double FOOT_BATH_LEVEL = 0.4;
    private static final String KEY = CreateHotSprings.MOD_ID + ".bath.";

    /**
     * Every millibucket that came in and where it went; poured = held + drained + overflowed to drains + spilled. Of what was poured,
     * {@code disinfectant} millibuckets were sodium hypochlorite solution.
     */
    public record Ledger(long poured, long drained, long toDrains, long spilled, long disinfectant) {
        public static final Ledger ZERO = new Ledger(0, 0, 0, 0, 0);

        Ledger pour(long amount, boolean disinfecting) {
            return new Ledger(poured + amount, drained, toDrains, spilled, disinfectant + (disinfecting ? amount : 0));
        }

        Ledger drain(long amount) {
            return new Ledger(poured, drained + amount, toDrains, spilled, disinfectant);
        }

        /** Water that overflowed to a drain and went back into the bath. */
        Ledger refund(long amount) {
            return new Ledger(poured, drained, toDrains - amount, spilled, disinfectant);
        }

        Ledger overflow(long toDrain, long spill) {
            return new Ledger(poured, drained, toDrains + toDrain, spilled + spill, disinfectant);
        }

        CompoundTag save() {
            var tag = new CompoundTag();
            tag.putLong("poured", poured);
            tag.putLong("drained", drained);
            tag.putLong("to_drains", toDrains);
            tag.putLong("spilled", spilled);
            tag.putLong("disinfectant", disinfectant);
            return tag;
        }

        static Ledger load(CompoundTag tag) {
            return new Ledger(tag.getLong("poured"), tag.getLong("drained"), tag.getLong("to_drains"), tag.getLong("spilled"),
                tag.getLong("disinfectant"));
        }
    }

    /** The notices of DESIGN.md 12 a bath shows, from what was done to its water. */
    public enum Label {
        SOURCE_FLOWING("source_flowing"),
        FLOWING("flowing"),
        ADDED_WATER("added_water"),
        HEATED("heated"),
        CIRCULATED("circulated"),
        BATH_ADDITIVE("bath_additive"),
        DISINFECTED("disinfected"),
        YUZU("yuzu");

        private final String id;

        Label(String id) {
            this.id = id;
        }

        public Component displayName() {
            return Component.translatable(KEY + "label." + id);
        }
    }

    /** Overflow within this many ticks counts as water flowing through the bath (かけ流し). */
    public static final int FLOWING_TICKS = 200;
    /** A share of 1% or more of added, warmed or circulated water is posted. */
    public static final double LABEL_SHARE = 0.01;
    /** Residual chlorine from this (mg/L) is posted as disinfection. */
    public static final double LABEL_CHLORINE = 0.05;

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
    /** Millibuckets of the bath's volume taken up by the bodies in it: the water they push aside runs over the rim. */
    private int displaced;
    /** What the bodies in the bath pushed to the overflow drains and no pump has taken: it flows back when they get out. */
    private int returnable;
    /** When the bath last overflowed, for the flowing-through notice. */
    private long lastOverflow = Long.MIN_VALUE / 2;
    /** Until when, and how much (mB per pour) water is running over the rim of a full bath; for the clients' sheets of water. */
    private long spillUntil = Long.MIN_VALUE / 2;
    private int spillRate;
    private java.util.List<SpillEdge> spillEdges;
    private java.util.List<SpillEdge> rim = java.util.List.of();
    private long spillEdgesFound;
    private java.util.List<SpillEdge> stainedEdges;
    /** When to look at the rim again because part of it was not loaded. */
    private long nextStainedEdges = Long.MAX_VALUE;

    /** A wall cell the water of a full bath runs over, and the way it falls. */
    public record SpillEdge(BlockPos wall, Direction side, Direction other) {
        /** The way it falls, in degrees of yaw: straight out of a wall, or diagonally round an outside corner. */
        public float yaw() {
            if (other == null) {
                return side.toYRot();
            }
            return (float) Math.toDegrees(Math.atan2(-(side.getStepX() + other.getStepX()), side.getStepZ() + other.getStepZ()));
        }

        /** The wall cell to look past for what the water lands on. */
        public BlockPos lookFrom() {
            return other == null ? wall : wall.relative(other);
        }
    }

    /** How much (mB) the last pour sent over the rim, while it is still running over. */
    public int spillRate() {
        // Clients hear of the next pour up to one update later; the water must not seem to stop in between.
        return level != null && level.getGameTime() <= spillUntil + (level.isClientSide ? SYNC_INTERVAL : 0) ? spillRate : 0;
    }

    /** The y of the water level of a brimful bath. */
    public double rimY() {
        return shape.surface(capacity());
    }

    /** Every wall cell at the height of the brimful water, straight out from the bath. */
    public java.util.List<SpillEdge> rim() {
        spillEdges();
        return rim;
    }

    /** Clients look at the walls again after this many ticks: they are not told when a block of the rim changes. */
    private static final int CLIENT_LOOK = 20;
    /** What the client has looked up to draw this bath. */
    public Object drawnView;
    private final float[][] spillDrops = new float[2][];
    private final Object[] spillDropsOf = new Object[2];
    private final long[] spillDropsFound = new long[2];

    /**
     * How far the water falls from each of {@code edges}, seen from {@code above} the rim, for drawing and sound: looked up a few times a second.
     * Each {@code use} has a height of its own.
     */
    public float[] spillDrops(java.util.List<SpillEdge> edges, double above, int use) {
        long now = net.minecraft.Util.getMillis();
        if (spillDropsOf[use] != edges || now - spillDropsFound[use] >= net.createhotsprings.flow.ChannelEntity.LOOK_AGAIN) {
            var drops = new float[edges.size()];
            for (int i = 0; i < drops.length; i++) {
                var edge = edges.get(i);
                drops[i] = net.createhotsprings.flow.ChannelEntity.spillDrop(level, edge.lookFrom(), edge.side(), rimY() + above);
            }
            spillDrops[use] = drops;
            spillDropsOf[use] = edges;
            spillDropsFound[use] = now;
        }
        return spillDrops[use];
    }

    /** A quick look at what the chunks round the pool list: false only when there is no hot stream in them at that height. */
    private boolean mayRunBeside(int y) {
        int x0 = Integer.MAX_VALUE;
        int z0 = Integer.MAX_VALUE;
        int x1 = Integer.MIN_VALUE;
        int z1 = Integer.MIN_VALUE;
        for (var column : shape.columns()) {
            x0 = Math.min(x0, column.getX());
            z0 = Math.min(z0, column.getZ());
            x1 = Math.max(x1, column.getX());
            z1 = Math.max(z1, column.getZ());
        }
        return new BlockCache(level).mayHold(x0 - 1, y - 1, z0 - 1, x1 + 1, y, z1 + 1, HotStreamBlock::river);
    }

    /** Whether a natural pool pours its surplus into a hot river that begins at its side. */
    private boolean runsIntoRiver() {
        int y = (int) Math.floor(rimY() - 1e-3);
        var cursor = new BlockPos.MutableBlockPos();
        if (!mayRunBeside(y)) {
            return false;
        }
        for (var column : shape.columns()) {
            for (var side : Direction.Plane.HORIZONTAL) {
                for (int down = 0; down < 2; down++) {
                    cursor.set(column.getX() + side.getStepX(), y - down, column.getZ() + side.getStepZ());
                    if (level.hasChunkAt(cursor) && HotStreamBlock.river(level.getBlockState(cursor))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Places along the wall where the surplus runs over (at most 24, spread over the whole rim and chosen by position so they stay put). */
    public java.util.List<SpillEdge> spillEdges() {
        // The walls and a river beside them can come with a chunk that is loaded later.
        long now = level == null ? 0 : level.getGameTime();
        if (spillEdges == null || Math.abs(now - spillEdgesFound) > (level != null && level.isClientSide ? CLIENT_LOOK : 100)) {
            var before = spillEdges;
            spillEdgesFound = now;
            var found = new ArrayList<SpillEdge>();
            var rimBefore = rim;
            rim = java.util.List.of();
            if (level != null && shape.whole()) {
                int y = (int) Math.floor(rimY() - 1e-3);
                var cursor = new BlockPos.MutableBlockPos();
                for (var column : shape.columns()) {
                    for (var side : Direction.Plane.HORIZONTAL) {
                        if (shape.contains(column.getX() + side.getStepX(), column.getZ() + side.getStepZ())) {
                            continue;
                        }
                        var wall = cursor.set(column.getX() + side.getStepX(), y, column.getZ() + side.getStepZ());
                        if (level.hasChunkAt(wall) && !level.getBlockState(wall).getCollisionShape(level, wall).isEmpty()) {
                            found.add(new SpillEdge(wall.immutable(), side, null));
                        }
                    }
                }
                rim = found.equals(rimBefore) ? rimBefore : java.util.List.copyOf(found);
                if (vent() && runsIntoRiver()) {
                    // Nothing is left over to run down the walls.
                    spillEdges = java.util.List.of();
                    return spillEdges;
                }
                // Round the outside corners too: where two walls meet, the water also runs over the cell between them.
                for (var column : shape.columns()) {
                    for (var side : Direction.Plane.HORIZONTAL) {
                        var other = side.getClockWise();
                        if (shape.contains(column.getX() + side.getStepX(), column.getZ() + side.getStepZ())
                            || shape.contains(column.getX() + other.getStepX(), column.getZ() + other.getStepZ())) {
                            continue;
                        }
                        var corner = cursor.set(column.getX() + side.getStepX() + other.getStepX(), y, column.getZ() + side.getStepZ() + other.getStepZ());
                        if (level.hasChunkAt(corner) && !level.getBlockState(corner).getCollisionShape(level, corner).isEmpty()) {
                            found.add(new SpillEdge(corner.immutable(), side, other));
                        }
                    }
                }
                found.sort(java.util.Comparator.comparingLong(edge -> edge.wall().asLong() * 31 + edge.side().ordinal()));
                // Spread over the whole rim: every n-th, not the first few.
                int step = Math.max(1, found.size() / 24);
                var picked = new ArrayList<SpillEdge>();
                for (int i = 0; i < found.size() && picked.size() < 24; i += step) {
                    picked.add(found.get(i));
                }
                found = picked;
            }
            // The same list again when nothing changed: what is drawn along it is kept with it.
            spillEdges = found.equals(before) ? before : found;
        }
        return spillEdges;
    }

    /** Rim cells looked at for mineral stains in the largest lake. */
    private static final int MAX_STAINED_EDGES = 2048;

    /** Where minerals settle on the rim: all round a natural pool, a lake or a river pool, and where a built bath runs over. */
    public java.util.List<SpillEdge> stainedEdges() {
        if (!vent() && !riverbed()) {
            return rim();
        }
        if (level == null || !shape.whole()) {
            return java.util.List.of();
        }
        if (stainedEdges == null || level.getGameTime() >= nextStainedEdges) {
            var found = new ArrayList<SpillEdge>();
            boolean missing = false;
            int y = (int) Math.floor(rimY() - 1e-3);
            for (var column : shape.columns()) {
                for (var side : Direction.Plane.HORIZONTAL) {
                    if (found.size() >= MAX_STAINED_EDGES || shape.contains(column.getX() + side.getStepX(), column.getZ() + side.getStepZ())) {
                        continue;
                    }
                    var wall = new BlockPos(column.getX() + side.getStepX(), y, column.getZ() + side.getStepZ());
                    if (!level.hasChunkAt(wall)) {
                        missing = true;
                    } else if (!level.getBlockState(wall).getCollisionShape(level, wall).isEmpty()) {
                        found.add(new SpillEdge(wall, side, null));
                    }
                    // The outside corner next to it.
                    var other = side.getClockWise();
                    var corner = wall.relative(other);
                    if (!shape.contains(column.getX() + other.getStepX(), column.getZ() + other.getStepZ()) && !shape.contains(corner.getX(), corner.getZ())
                        && level.hasChunkAt(corner) && !level.getBlockState(corner).getCollisionShape(level, corner).isEmpty()) {
                        found.add(new SpillEdge(corner, side, other));
                    }
                }
            }
            stainedEdges = found.equals(stainedEdges) ? stainedEdges : found;
            nextStainedEdges = level.isClientSide ? level.getGameTime() + CLIENT_LOOK : missing ? level.getGameTime() + 40 : Long.MAX_VALUE;
        }
        return stainedEdges;
    }

    /** The shares of the bath's columns under the open sky and under a bath cover, looked at with its shape. */
    private double openShare = 1;
    private double coveredShare;
    /** Whether the bath is kept shallow as a foot bath (only a one-deep bath). */
    private boolean footBath;
    /** People in the bath, a foot bather counting as half, and animals. */
    private double bathing;
    /** A spring vent's millibuckets not yet poured, below one. */
    private double ventCarry;
    /** Whether a spring vent has filled its pool the first time. */
    private boolean ventFilled;
    /** The basin as it was dug, until it has been mended once. Null for every other bath. */
    private BasinPlan plan;
    private int thawCursor;

    public boolean unlimitedVent() {
        return vent();
    }
    /** Ticks between a spring vent's pours. */
    public static final int VENT_INTERVAL = 20;
    /** Bath water warmer than this melts snow that falls into the bath. */
    public static final double MELTS_SNOW_KELVIN = 278.15;

    public BathSpoutBlockEntity(BlockPos pos, BlockState state) {
        super(HSBlockEntities.BATH_SPOUT.get(), pos, state);
    }

    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        // From the back, the sides and above; the front faces the water.
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, HSBlockEntities.BATH_SPOUT.get(),
            (spout, side) -> side == spout.facing() ? null : spout.inlet);
    }

    /** Heat supplied per tick by a kindled blaze burner, in joules; superheating doubles it. */
    public static final double BURNER_JOULES_PER_TICK = 418;

    public IFluidHandler inlet() {
        return inlet;
    }

    public Direction facing() {
        return getBlockState().getBlock() instanceof BathSpoutBlock block ? block.mouth(getBlockState()) : getBlockState().getValue(BathSpoutBlock.FACING);
    }

    public BathShape shape() {
        return shape;
    }

    /** Whether {@code pos} lies under the water of a bath. A bath is no wider than {@link BathShape#MAX_SIZE}, so its spout is a chunk away at most. */
    public static boolean underWater(net.minecraft.server.level.ServerLevel level, BlockPos pos) {
        var center = new net.minecraft.world.level.ChunkPos(pos);
        for (int x = center.x - 1; x <= center.x + 1; x++) {
            for (int z = center.z - 1; z <= center.z + 1; z++) {
                var chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) {
                    continue;
                }
                for (var entity : chunk.getBlockEntities().values()) {
                    if (entity instanceof BathSpoutBlockEntity spout && spout.water.amount() > 0
                            && spout.shape.containsWater(pos.getX(), pos.getY(), pos.getZ(), spout.shape.surface(spout.water.amount()))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    public BathWater water() {
        return water;
    }

    /**
     * The bath whose water lies between two points, the nearer first, among the loaded ones. Bath water is no block, so a pail dipped into it is
     * found this way.
     */
    public static Optional<BathSpoutBlockEntity> pointed(Level level, Vec3 start, Vec3 end) {
        BathSpoutBlockEntity found = null;
        double length = start.distanceTo(end);
        double nearest = length;
        var step = end.subtract(start).normalize();
        // A natural pool is the widest bath, and its spout may be that far from the water looked at.
        int reach = (net.createhotsprings.worldgen.AlpinePool.MAX_WIDTH >> 4) + 1;
        int chunkX = Mth.floor(end.x) >> 4;
        int chunkZ = Mth.floor(end.z) >> 4;
        for (int x = chunkX - reach; x <= chunkX + reach; x++) {
            for (int z = chunkZ - reach; z <= chunkZ + reach; z++) {
                var chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) {
                    continue;
                }
                for (var entity : chunk.getBlockEntities().values()) {
                    if (!(entity instanceof BathSpoutBlockEntity spout) || !spout.shape().whole() || spout.water().isEmpty()
                            || !spout.shape().bounds().intersects(start, end)) {
                        continue;
                    }
                    double surface = spout.shape().surface(spout.water().amount());
                    for (double along = 0; along < nearest; along += .05) {
                        var at = start.add(step.scale(along));
                        if (spout.shape().containsWater(Mth.floor(at.x), at.y, Mth.floor(at.z), surface)) {
                            nearest = along;
                            found = spout;
                            break;
                        }
                    }
                }
            }
        }
        return Optional.ofNullable(found);
    }

    public Ledger ledger() {
        return ledger;
    }

    public int bathers() {
        return bathers;
    }

    /** Whether the bath is a foot bath now: set so, and one block deep. */
    public boolean footBath() {
        return footBath && shape.depth() == 1;
    }

    /** Sets or clears the foot bath; water above the foot bath's level overflows. */
    public void setFootBath(boolean footBath) {
        this.footBath = footBath;
        if (shape.whole() && water.amount() > capacity()) {
            overflow(water.remove(water.amount() - capacity()));
        }
        changed();
    }

    /** Millibuckets the bath holds: its shape's capacity, or as much as stands {@link #FOOT_BATH_LEVEL} high in a foot bath. */
    public int capacity() {
        int full = shape.capacity();
        return footBath() ? (int) Math.round(full * FOOT_BATH_LEVEL) : full;
    }

    public double coveredShare() {
        return coveredShare;
    }

    /** What became of a mineral that was to be stirred into the water. */
    public enum Stirred { STIRRED, NO_WATER, OTHER_SPRING, FULL }

    /** Stirs a yunohana into the water (DESIGN.md 14). Returns false when the bath has no water to take it. */
    public boolean addYunohana() {
        return stirIn(CloudyMineral.SULFUR) == Stirred.STIRRED;
    }

    /** Clouds the water with one yunohana of any kind. That of sulfur also dissolves, however cloudy the water is. */
    public Stirred stirIn(CloudyMineral mineral) {
        if (!shape.whole() || water.isEmpty()) {
            return Stirred.NO_WATER;
        }
        if (!mineral.suits(water)) {
            return Stirred.OTHER_SPRING;
        }
        // Mud hides whatever is in it.
        boolean clouded = !shape.muddy() && water.addCloud(mineral);
        if (mineral == CloudyMineral.SULFUR) {
            water.addSulfur(YunohanaItem.SULFUR_PER_ITEM);
        } else if (!clouded) {
            return Stirred.FULL;
        }
        changed();
        return Stirred.STIRRED;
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
            conditions = Bathing.Conditions.of(water, labels().contains(Label.SOURCE_FLOWING));
        }
        return conditions;
    }

    /** Whether water overflowed out of the bath a moment ago. */
    public boolean flowing() {
        return level != null && level.getGameTime() - lastOverflow <= FLOWING_TICKS;
    }

    /**
     * The notices for the water now: "source flowing" when only spring water flows through it untreated, else flowing, added water,
     * heated, circulated and disinfected as they apply.
     */
    public List<Label> labels() {
        var labels = new ArrayList<Label>();
        if (water.isEmpty()) {
            return labels;
        }
        boolean spring = water.mainSpring().isPresent();
        if (spring && water.addedWaterShare() >= LABEL_SHARE) {
            labels.add(Label.ADDED_WATER);
        }
        if (water.heatedShare() >= LABEL_SHARE) {
            labels.add(Label.HEATED);
        }
        if (water.circulatedShare() >= LABEL_SHARE) {
            labels.add(Label.CIRCULATED);
        }
        if (water.additiveShare() >= LABEL_SHARE) {
            labels.add(Label.BATH_ADDITIVE);
        }
        if (water.chlorine() >= LABEL_CHLORINE) {
            labels.add(Label.DISINFECTED);
        }
        if (flowing()) {
            labels.addFirst(spring && labels.isEmpty() ? Label.SOURCE_FLOWING : Label.FLOWING);
        }
        if (!fruit.isEmpty()) {
            labels.add(Label.YUZU);
        }
        return labels;
    }

    /** {@code ticks} of standing water (the spout runs this every {@link BathHygiene#INTERVAL} ticks; tests may run longer steps). */
    public void age(int ticks) {
        if (!shape.whole() || water.isEmpty() || level == null) {
            return;
        }
        if (level instanceof ServerLevel && !vent() && BathShape.wall(level.getBlockState(worldPosition.below()))) {
            BlockState burner = level.getBlockState(worldPosition.below(2));
            double joules = 0;
            if (CampfireBlock.isLitCampfire(burner)) {
                joules = BURNER_JOULES_PER_TICK / 2;
            } else if (CreateHotSprings.hasCreate()) {
                joules = net.createhotsprings.compat.CreateHeat.perTick(level, worldPosition.below(2));
            }
            if (joules > 0 && ticks > 0) {
                water.addHeat(joules * ticks, false);
            }
        }
        BathHygiene.step(water, surroundings(), ticks, sourceKelvin());
        if (level instanceof ServerLevel server) {
            EggCooking.cook(server, shape, shape.surface(water.amount()), water.kelvin(), ticks);
        }
        changed();
    }

    /** Sets the dirt and bacteria of the water, as days of standing would: for Ponder scenes and screenshots, whose worlds do not run days. */
    public void soil(double dirt, double bacteria) {
        water.setDirt(dirt);
        water.setBacteria(bacteria);
        changed();
    }

    /** The air, sky and bathers around the bath. */
    public BathHygiene.Surroundings surroundings() {
        if (level == null) {
            return new BathHygiene.Surroundings(BathWater.PLAIN_WATER_SOURCE_KELVIN, openShare, coveredShare, false, shape.columns().size(), bathing);
        }
        var biome = level.getBiome(worldPosition);
        double ambient = BathHygiene.ambientKelvin(biome.value().getBaseTemperature());
        boolean raining = openShare > 0 && level.isRaining() && biome.value().getPrecipitationAt(worldPosition) == Biome.Precipitation.RAIN;
        return new BathHygiene.Surroundings(ambient, openShare, coveredShare, raining, shape.columns().size(), bathing);
    }

    /** Looks at what is over each column: a bath cover, the open sky or a roof. */
    // Initial points are fixed in the save. Bobbing and displacement run locally.
    private final List<Vec3> fruit = new ArrayList<>();
    private final List<Vec3> fruitView = java.util.Collections.unmodifiableList(fruit);
    private boolean fruitChanged;
    /** A bucket of actual rim spill carries one fruit away. Fractional progress survives saving. */
    private static final int YUZU_SPILL = 1000;
    private long yuzuSpill;
    private long yuzuWashed;

    public long yuzuWashed() {
        return yuzuWashed;
    }

    private void washYuzu(int amount) {
        if (fruit.isEmpty() || !(level instanceof ServerLevel)) {
            return;
        }
        var edges = YuzuFlow.openEdges(this);
        if (edges.isEmpty()) {
            yuzuSpill = 0;
            return;
        }
        yuzuSpill += amount;
        if (yuzuSpill < YUZU_SPILL) {
            return;
        }
        var flow = new YuzuFlow(this, edges);
        // Rank once per batch, without changing the order of the surviving spawn points.
        var ordered = new ArrayList<Integer>();
        double[] distance = new double[fruit.size()];
        for (int i = 0; i < fruit.size(); i++) {
            distance[i] = flow.distance(fruit.get(i));
            if (Double.isFinite(distance[i])) {
                ordered.add(i);
            }
        }
        ordered.sort(java.util.Comparator.comparingDouble(i -> distance[i]));
        int count = (int) Math.min(ordered.size(), yuzuSpill / YUZU_SPILL);
        boolean[] removed = new boolean[fruit.size()];
        for (int i = 0; i < count; i++) {
            removed[ordered.get(i)] = true;
        }
        if (count > 0) {
            int write = 0;
            for (int i = 0; i < fruit.size(); i++) {
                if (!removed[i]) {
                    fruit.set(write++, fruit.get(i));
                }
            }
            fruit.subList(write, fruit.size()).clear();
            yuzuWashed += count;
            fruitChanged = true;
            changed();
        }
        yuzuSpill = fruit.isEmpty() || count == ordered.size() ? 0 : yuzuSpill % YUZU_SPILL;
    }

    public List<Vec3> yuzu() {
        return fruitView;
    }

    public void takeYuzu(int index) {
        fruit.remove(index);
        if (fruit.isEmpty()) {
            yuzuSpill = 0;
        }
        fruitChanged = true;
        changed();
    }

    public boolean floatYuzu(Vec3 point) {
        if (!shape.whole() || water.isEmpty() || Bathing.Band.of(water.kelvin()) != Bathing.Band.COMFORTABLE) {
            return false;
        }
        double top = shape.surface(water.amount());
        int x = (int) Math.floor(point.x);
        int z = (int) Math.floor(point.z);
        if (!shape.contains(x, z) || shape.bottomY(x, z) >= top || covered(BlockPos.containing(x, rimY() - 1, z))) {
            return false;
        }
        fruit.add(new Vec3(point.x, top, point.z));
        fruitChanged = true;
        changed();
        return true;
    }

    // One long per fruit, 1/64 block resolution even at the world border.
    private void writeYuzu(CompoundTag tag) {
        long[] points = new long[fruit.size()];
        for (int i = 0; i < points.length; i++) {
            var p = fruit.get(i);
            points[i] = ((long) Math.floor(p.x * 64) << 32) | ((long) Math.floor(p.z * 64) & 0xffffffffL);
        }
        tag.putLongArray("Yuzu", points);
    }

    private void readYuzu(CompoundTag tag) {
        if (!tag.contains("Yuzu") && tag.getBoolean("keep_yuzu")) {
            return;
        }
        // /data merge can replace the fruit on an already tracked inlet.
        if (level instanceof ServerLevel && (!fruit.isEmpty() || tag.contains("Yuzu"))) {
            fruitChanged = true;
        }
        fruit.clear();
        for (long pair : tag.getLongArray("Yuzu")) {
            fruit.add(new Vec3((pair >> 32) / 64.0, worldPosition.getY(), (int) pair / 64.0));
        }
    }

    private final java.util.List<BlockPos> herbBags = new java.util.ArrayList<>();

    private boolean herbal(ServerLevel server, double surface) {
        for (var bag : herbBags) {
            if (bag.getY() < surface && server.getBlockState(bag).is(HSBlocks.HERB_BAG.get())) {
                if (server.getGameTime() % 20 < SOAK_INTERVAL) {
                    server.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER,
                        bag.getX() + .5, surface + .12, bag.getZ() + .5, 3, .32, .12, .32, .01);
                }
                return true;
            }
        }
        return false;
    }

    private void lookAtSky() {
        herbBags.clear();
        if (level == null || shape.columns().isEmpty()) {
            openShare = 1;
            coveredShare = 0;
            return;
        }
        int open = 0;
        int covered = 0;
        var blocks = new BlockCache(level);
        int top = shape.columns().getFirst().getY();
        var bounds = shape.bounds();
        boolean bags = blocks.mayHold((int) bounds.minX, (int) bounds.minY, (int) bounds.minZ, (int) bounds.maxX - 1, top, (int) bounds.maxZ - 1,
            state -> state.is(HSBlocks.HERB_BAG.get()));
        var above = new BlockPos.MutableBlockPos();
        for (var column : shape.columns()) {
            int x = column.getX();
            int z = column.getZ();
            if (bags) {
                for (int y = top; y >= shape.bottomY(x, z); y--) {
                    if (blocks.state(x, y, z).is(HSBlocks.HERB_BAG.get())) {
                        herbBags.add(new BlockPos(x, y, z));
                    }
                }
            }
            if (blocks.state(x, top + 1, z).is(HSBlocks.BATH_COVER.get())) {
                covered++;
            } else if (level.canSeeSky(above.set(x, top + 1, z))) {
                open++;
            }
        }
        openShare = open / (double) shape.columns().size();
        coveredShare = covered / (double) shape.columns().size();
    }

    /** Whether a bath cover lies over {@code column}. */
    public boolean covered(BlockPos column) {
        return level != null && level.getBlockState(column.above()).is(HSBlocks.BATH_COVER.get());
    }

    /** Has the vent of a newly dug basin mend it once the chunks round it stand. */
    public void plan(BasinPlan basin) {
        plan = basin;
        setChanged();
    }

    /** How often a vent whose pool was never whole has tried to mend it. */
    private int mends;
    private static final int MOST_MENDS = 3;
    /** Ticks somebody has to have been near for what stands in a basin to be their work. */
    private static final int NEW_GROUND = 6000;

    /**
     * A vent that has never filled its pool digs it again where something broke or filled it after it was dug: after the plan it was given, or that of
     * the world for the greater pools. So no vent stands beside a dry hollow. Where somebody has built in one meanwhile, that stays.
     */
    private boolean mendPlanned(ServerLevel server) {
        if (!vent() || townIntake != 0 || ventFilled || mends >= MOST_MENDS) {
            return false;
        }
        var basin = plan;
        if (basin == null && !shape.whole()) {
            basin = PlannedBasins.at(server, worldPosition).orElse(null);
        }
        if (basin != null && !basin.loaded(server)) {
            reshape(BathShape.NONE);
            return false;
        }
        boolean repaired = false;
        if (basin == null || !basin.cave() && basin.matches(shape)
                || server.getChunkAt(worldPosition).getInhabitedTime() > NEW_GROUND && (shape.whole() || basin.settled(server))) {
            mends = MOST_MENDS;
        } else if (basin.mend(server)) {
            repaired = true;
            mends++;
            if (basin.cave()) {
                mends = MOST_MENDS;
            }
        }
        if (plan != null && mends >= MOST_MENDS) {
            plan = null;
            setChanged();
        }
        return repaired;
    }

    void serverTick() {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        long now = server.getGameTime();
        keepSourceTemperature();
        if (!shape.loaded(server)) {
            reshape(BathShape.NONE);
            checkRequested = true;
        }
        if (checkRequested || now >= nextCheck) {
            lookRound(server, now);
            if (isRemoved()) {
                return;
            }
        }
        if (now % 100 == Math.floorMod(worldPosition.asLong(), 100) && shape.whole() && !vent()
                && !water.isEmpty() && shape.surface(water.amount()) > rimY() - .25) {
            if (minerals.expose(water, 100)) {
                changed();
            } else if (minerals.stage() < 3) {
                setChanged();
            }
        }
        if (now % 10 == Math.floorMod(worldPosition.asLong(), 10) && shape.whole() && !water.isEmpty() && water.kelvin() >= 313.15) {
            var cells = shape.columns();
            double surface = shape.surface(water.amount());
            int count = Math.min(96, cells.size());
            int y = (int) Math.ceil(surface) - 1;
            int radius = SnowMelt.radius(water.kelvin());
            var blocks = new BlockCache(server);
            var bounds = shape.bounds();
            // Over most water there is no snow anywhere, which the lists of the chunk sections tell without a look at the blocks.
            if (blocks.mayHold((int) bounds.minX - radius, y - 1, (int) bounds.minZ - radius, (int) bounds.maxX - 1 + radius, y + 1,
                    (int) bounds.maxZ - 1 + radius, SnowMelt::snow)) {
                for (int i = 0; i < count; i++) {
                    thawCursor = (thawCursor + 1) % cells.size();
                    var cell = cells.get(thawCursor);
                    if (surface > shape.bottomY(cell) && !covered(cell)) {
                        SnowMelt.within(server, blocks, cell.getX(), y, cell.getZ(), radius);
                    }
                }
            } else {
                thawCursor = (thawCursor + count) % cells.size();
            }
        }
        if (getBlockState().is(HSBlocks.POOL_INLET.get()) && water.isEmpty()) {
            server.removeBlock(worldPosition, false);
            return;
        }
        if ((vent() || townIntake > 0 || townFlume && (!ventFilled || guestBath)) && shape.whole() && now % VENT_INTERVAL == Math.floorMod(worldPosition.asLong() + 3, VENT_INTERVAL)) {
            wellUp(server);
        }
        if (riverbed() && shape.whole() && now % VENT_INTERVAL == Math.floorMod(worldPosition.asLong() + 3, VENT_INTERVAL)) {
            mixWithRiver(server);
        }
        if (now % BathHygiene.INTERVAL == Math.floorMod(worldPosition.asLong() + 7, BathHygiene.INTERVAL)) {
            age(BathHygiene.INTERVAL);
        }
        if (now % SOAK_INTERVAL == Math.floorMod(worldPosition.asLong(), SOAK_INTERVAL)) {
            soakBathers(server, now);
        }
        if (now % SYNC_INTERVAL == 0) {
            if (toldRate > 0 && steadyRate() == 0) {
                dirty = true;
            }
            if (dirty && !quiet(server, now)) {
                dirty = false;
                sync();
            }
        }
    }

    /** How long (ticks) clients may go without news of a natural pool that looks the same to them, and from how close (blocks) they are always told. */
    public static final int QUIET = 100;
    private static final int CLOSE = 24;
    /** What clients were last told of the look of the pool, and when. */
    private long toldAt = Long.MIN_VALUE / 2;
    private int toldAmount;
    private int toldRate;
    private int toldColor;

    /** The rate at which it runs over, also between two pours of a vent: it does not stop for those. */
    private int steadyRate() {
        return vent() && level != null && level.getGameTime() <= spillUntil + VENT_INTERVAL ? spillRate : spillRate();
    }

    /**
     * Whether a natural pool may go on without telling clients that its water was renewed. Only the figures in its account differ, which can
     * only be read close by, and a field of pools would else send hundreds of them every second.
     */
    public boolean quiet(ServerLevel server, long now) {
        if (!vent() || fruitChanged || shownShape != shape || now < showShapeUntil || now - toldAt >= QUIET || now < toldAt || water.amount() != toldAmount
                || steadyRate() != toldRate || BathWaterColor.of(water) != toldColor) {
            return false;
        }
        var bounds = shape.bounds();
        for (var player : server.players()) {
            if (bounds.distanceToSqr(player.position()) < CLOSE * CLOSE) {
                return false;
            }
        }
        return true;
    }

    /** Finds the walls of the bath, after what broke them was mended. */
    private void lookRound(ServerLevel server, long now) {
        checkRequested = false;
        nextCheck = now + CHECK_INTERVAL;
        if (riverbed()) {
            checkRiver(server);
        } else {
            if (!ventFilled && plan != null && !plan.loaded(server)) {
                reshape(BathShape.NONE);
                return;
            }
            meltSnow(server);
            reshape(BathShape.find(server, worldPosition, facing(), shape));
            boolean quenched = quenchLava(server);
            if (mendPlanned(server) || quenched) {
                reshape(BathShape.find(server, worldPosition, facing(), shape));
            }
            // Two separately decorated chunks can open onto the same terrace.
            // Retire only our own newly generated, still empty volcanic vent.
            if (!ventFilled && vent() && plan != null && plan.volcanic() && shape.problem() == BathShape.Problem.SECOND_SPOUT
                    && shape.at().getY() == worldPosition.getY() && server.getChunkAt(worldPosition).getInhabitedTime() <= NEW_GROUND
                    && server.getBlockEntity(shape.at()) instanceof BathSpoutBlockEntity other && other.vent() && other != this) {
                server.setBlockAndUpdate(worldPosition, plan.lining());
                other.requestCheck();
                return;
            }
            if (plan != null && plan.matches(shape)) {
                plan = null;
                setChanged();
            }
        }
        lookAtSky();
    }

    private void wellUp(ServerLevel server) {
        well(server);
        if (vent() && townIntake == 0 && !townFlume && !minerals.ancient() && minerals.settle(ventSource(server).map(SpringSource::data).orElse(null))) {
            changed();
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel server && awaitsWater()) {
            FarVents.await(server, worldPosition);
        }
    }

    /** Whether this natural pool or bath of a town still waits for its first water. */
    boolean awaitsWater() {
        return !ventFilled && (vent() || townIntake > 0 || townFlume);
    }

    /** Fills the pool as its first ticks would, for one that is seen from too far away to tick. */
    public void fillFromAfar(ServerLevel server) {
        lookRound(server, server.getGameTime());
        if (isRemoved()) {
            return;
        }
        if (shape.whole()) {
            wellUp(server);
        }
        dirty = false;
        sync();
    }

    /** Whether this is a natural pool's spring vent, which pours its chunk's spring by itself. */
    public boolean vent() {
        return getBlockState().getBlock() instanceof SpringVentBlock;
    }

    /** Water that rises through one block of hot river gravel, and that comes in through a quarter of a block of gap, in mB per tick. */
    public static final int SEEP_RATE = 10;
    public static final int INLET_RATE = 5;
    /** Ticks between looks at hot gravel in the open river, where only a new dam changes anything. */
    private static final int OPEN_CHECK_INTERVAL = 100;
    /** Blocks of water that well up at one look. */
    private static final int WELL_UP = 48;

    /** The y the river stands at beside the hole, as when it was dug. */
    private int riverLevel = RiverPool.UNKNOWN_LEVEL;
    private int riverInlet;
    private int riverSeeps;
    private boolean openToRiver;
    /** The hot gravel block that keeps the account of the pool this one rises into, when that is another. */
    private BlockPos riverLead;
    /** The temperature the water rises at, as clients last heard it. */
    private double seepKelvin;
    /** Whether the sea in a cave, rather than a river or a lake, stands over the gravel, as clients last heard it. */
    private boolean seaCave;
    /** The colour of the water that wells up, as clients last heard it: what shows on the river over open hot gravel. */
    private int seepColor = BathWaterColor.CLEAR;

    public int seepColor() {
        return seepColor;
    }

    /** Whether this is hot gravel in a river bed (川湯), whose pool is made of ordinary water blocks and mixes with the river. */
    public boolean riverbed() {
        return getBlockState().is(HSBlocks.HOT_SPRING_GRAVEL.get());
    }

    public void setRiverLevel(int y) {
        riverLevel = y;
        requestCheck();
        setChanged();
    }

    /** River water let into the pool, in quarters of a block of gap. */
    public int riverInlet() {
        return riverInlet;
    }

    /** Hot gravel blocks that feed the pool. */
    public int riverSeeps() {
        return riverSeeps;
    }

    /** Whether the river runs over this hot gravel with nothing to hold the hot water back. */
    public boolean openToRiver() {
        return openToRiver;
    }

    /** The hot gravel block that keeps the pool's water, for one that rises into the same pool as others. */
    public BathSpoutBlockEntity lead() {
        return riverLead != null && level != null && BathShape.loaded(level, riverLead)
            && level.getBlockEntity(riverLead) instanceof BathSpoutBlockEntity lead && lead.riverbed() ? lead : this;
    }

    private void checkRiver(ServerLevel server) {
        var pool = widest(server, RiverPool.survey(server, worldPosition, riverLevel));
        boolean wasOpen = openToRiver;
        openToRiver = pool.river();
        if (!pool.shape().whole()) {
            // Dozens of these lie in one river, so each looks at its own time.
            nextCheck = server.getGameTime() + (pool.river() ? OPEN_CHECK_INTERVAL + Math.floorMod(net.minecraft.util.Mth.getSeed(worldPosition), 40) : CHECK_INTERVAL);
            if (pool.river()) {
                // The current carries the hot water off.
                ledger = ledger.overflow(0, water.amount());
                water.clear();
                thaw(server);
            }
            follow(null);
            riverInlet = 0;
            riverSeeps = 0;
            reshape(pool.shape());
            dirty |= wasOpen != openToRiver;
            return;
        }
        var lead = leadOf(server, pool.seeps());
        if (lead != null && lead != this) {
            // Two pools that have become one: this one's water goes to the account of the other.
            if (!water.isEmpty()) {
                lead.takeOver(water, pool.shape().capacity());
                ledger = ledger.overflow(0, water.amount());
                water.clear();
            }
            follow(lead.getBlockPos());
            reshape(BathShape.NONE);
            return;
        }
        follow(null);
        int before = shape.whole() ? capacity() : 0;
        int risen = 0;
        for (var cell : pool.dry()) {
            // A pool another block found may be a few seconds old: whatever has been built in it since stays.
            var state = server.getBlockState(cell);
            if (!RiverPool.open(state) || state.getFluidState().isSource()) {
                continue;
            }
            if (risen >= WELL_UP) {
                checkRequested = true;
                break;
            }
            wellUp(server, cell);
            risen++;
        }
        reshape(pool.shape());
        // New room is filled by what filled it in the world: the holes by the spring, the rest by the river water that stood there.
        int room = Math.min(capacity() - before, capacity() - water.amount());
        int hot = Math.min(room, risen * BathShape.MILLIBUCKETS_PER_CELL);
        if (hot > 0) {
            pour(RiverSprings.springWater(RiverSprings.spring(server, worldPosition), hot), IFluidHandler.FluidAction.EXECUTE);
        }
        if (room > hot) {
            pour(RiverSprings.riverWater(server, worldPosition, room - Math.max(0, hot)), IFluidHandler.FluidAction.EXECUTE);
        }
        if (riverInlet != pool.inlet() || riverSeeps != pool.seeps().size()) {
            riverInlet = pool.inlet();
            riverSeeps = pool.seeps().size();
            changed();
        }
        if (water.kelvin() >= MELTS_SNOW_KELVIN) {
            for (var column : shape.columns()) {
                if (server.getBlockState(column).is(Blocks.ICE)) {
                    server.setBlockAndUpdate(column, Blocks.WATER.defaultBlockState());
                }
            }
        }
    }

    /** A wider pool another hot gravel block found round this one, who found it, and until when that counts. */
    private RiverPool offered;
    private BlockPos offeredBy;
    private long offeredUntil;
    /** The hot gravel blocks this one has told of its pool. */
    private List<BlockPos> told = List.of();

    /**
     * Hot gravel blocks in one stretch of water do not all see the same pool: one that lies in a gap, or deep in a narrow arm, sees more of it
     * or less than one out in the middle. So that they never pull the water back and forth, the widest pool that any of them finds round a
     * block is the pool of that block too.
     */
    private RiverPool widest(ServerLevel server, RiverPool own) {
        var seeps = own.shape().whole() ? own.seeps() : List.<BlockPos>of();
        for (var pos : told) {
            if (!seeps.contains(pos) && BathShape.loaded(server, pos) && server.getBlockEntity(pos) instanceof BathSpoutBlockEntity seep
                    && worldPosition.equals(seep.offeredBy)) {
                seep.forgetOffer();
            }
        }
        told = seeps;
        long now = server.getGameTime();
        for (var pos : seeps) {
            if (pos.equals(worldPosition) || !BathShape.loaded(server, pos) || !(server.getBlockEntity(pos) instanceof BathSpoutBlockEntity seep)) {
                continue;
            }
            if (seep.offered == null || now > seep.offeredUntil || worldPosition.equals(seep.offeredBy)
                    || own.shape().columns().size() > seep.offered.shape().columns().size()) {
                seep.offered = own;
                seep.offeredBy = worldPosition;
                seep.offeredUntil = now + 3 * CHECK_INTERVAL;
            }
        }
        if (offered != null && (now > offeredUntil || !BathShape.loaded(server, offeredBy)
                || !(server.getBlockEntity(offeredBy) instanceof BathSpoutBlockEntity by && by.riverbed()))) {
            forgetOffer();
        }
        // A block that finds no pool of its own lies in the open river, whatever was said before.
        return own.shape().whole() && offered != null && offered.shape().columns().size() > own.shape().columns().size() ? offered : own;
    }

    private void forgetOffer() {
        offered = null;
        offeredBy = null;
    }

    /** A block was placed or broken near: what was found before says nothing now. */
    public void riverChanged() {
        forgetOffer();
        requestCheck();
    }

    private void takeOver(BathWater other, int capacity) {
        int amount = other.amount();
        int surplus = water.merge(other, capacity);
        ledger = ledger.pour(amount, false);
        if (surplus > 0) {
            ledger = ledger.overflow(0, surplus);
        }
        changed();
    }

    /** One of the pool's hot gravel blocks keeps its water: the one that already does, or else the first by position. */
    private static BathSpoutBlockEntity leadOf(ServerLevel server, List<BlockPos> seeps) {
        BathSpoutBlockEntity best = null;
        boolean bestActive = false;
        for (var pos : seeps) {
            if (!BathShape.loaded(server, pos) || !(server.getBlockEntity(pos) instanceof BathSpoutBlockEntity seep)) {
                continue;
            }
            boolean active = !seep.water.isEmpty();
            if (best == null || active && !bestActive || active == bestActive && pos.asLong() < best.worldPosition.asLong()) {
                best = seep;
                bestActive = active;
            }
        }
        return best;
    }

    private void follow(BlockPos lead) {
        if (!java.util.Objects.equals(riverLead, lead)) {
            riverLead = lead;
            changed();
        }
    }

    /** Ground water rises into an empty cell. Plants give way as they do to flowing water. */
    private static void wellUp(ServerLevel server, BlockPos cell) {
        var state = server.getBlockState(cell);
        if (state.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED)) {
            server.setBlockAndUpdate(cell, state.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED, true));
            return;
        }
        if (!state.isAir() && state.getFluidState().isEmpty()) {
            server.destroyBlock(cell, true);
        }
        server.setBlockAndUpdate(cell, Blocks.WATER.defaultBlockState());
    }

    /** A frozen river stays open over hot gravel. */
    private void thaw(ServerLevel server) {
        var surface = worldPosition.mutable();
        for (int up = 1; up <= RiverPool.MAX_DEPTH; up++) {
            surface.setY(worldPosition.getY() + up);
            if (server.getBlockState(surface).is(Blocks.ICE)) {
                for (var pos : BlockPos.betweenClosed(surface.offset(-1, 0, -1), surface.offset(1, 0, 1))) {
                    if (BathShape.loaded(server, pos) && server.getBlockState(pos).is(Blocks.ICE)) {
                        server.setBlockAndUpdate(pos, Blocks.WATER.defaultBlockState());
                    }
                }
                return;
            }
        }
    }

    /**
     * A second of hot water from the bed and of river water through the gaps. Both are stirred in before the surplus runs off, so the pool
     * settles where the two flows balance, whatever its size.
     */
    public void mixWithRiver(ServerLevel server) {
        int hot = riverSeeps * SEEP_RATE * VENT_INTERVAL;
        int cold = riverInlet * INLET_RATE * VENT_INTERVAL;
        var spring = BathWater.Incoming.of(RiverSprings.springWater(RiverSprings.spring(server, worldPosition), Math.max(1, hot)));
        var river = BathWater.Incoming.of(RiverSprings.riverWater(server, worldPosition, Math.max(1, cold)));
        if (spring.isEmpty() || river.isEmpty() || hot + cold <= 0) {
            return;
        }
        int capacity = Math.max(0, capacity() - displaced);
        int surplus = water.add(spring.get(), hot, cold > 0 ? Integer.MAX_VALUE : capacity);
        surplus += water.add(river.get(), cold, capacity);
        ledger = ledger.pour(hot + cold, false);
        if (surplus > 0) {
            overflow(surplus);
        }
        changed();
    }

    /** Negative indices mark the uphill sources, positive indices the receiving bath fixtures. */
    private int townIntake;
    private ChunkPos supplyChunk;
    private BlockPos townOffset = BlockPos.ZERO;
    private long lastTownFeed = Long.MIN_VALUE;
    /** The heat water of a town's troughs arrives at, which the bath is kept at while it does. Small changes from batch to batch are passed over. */
    private double arrivalKelvin;
    private static final double ARRIVAL_STEP = .1;
    /** The heat a spring tower lets its water into the troughs at, or 0 for that of the spring. */
    private double townOutlet;
    /** A town bath fed by troughs: full when the town is first visited, and from then on given only what really arrives. */
    private boolean townFlume;
    private boolean guestBath;
    private static final int TOWN_FLUME_MEMORY = 200;

    // Search around the common downstream receiver of lane one, including for rotated town templates.
    private static final int TOWN_LAKE_RANGE = 160;
    private static final int TOWN_LAKE_SEARCH_INTERVAL = 200;
    private BlockPos townLakePos;
    private long nextTownLakeSearch = Long.MIN_VALUE;

    private boolean usableTownLake(ServerLevel server) {
        return !isRemoved() && townIntake == 0 && vent() && origin() == SpringVentBlock.Origin.SURFACE && shape.whole()
            // Ordinary natural pools have at most 21 surface cells.
            && shape.columns().size() > 21 && !water.isEmpty() && water.mainSpring().isPresent()
            && water.kelvin() >= 298.15 && shape.loaded(server);
    }

    private BathSpoutBlockEntity townLake(ServerLevel server) {
        if (Math.abs(townIntake) != 1) {
            return null;
        }
        long now = server.getGameTime();
        if (now >= nextTownLakeSearch) {
            nextTownLakeSearch = now + TOWN_LAKE_SEARCH_INTERVAL;
            townLakePos = null;
            var center = worldPosition.offset(townOffset);
            long nearest = (long) TOWN_LAKE_RANGE * TOWN_LAKE_RANGE;
            for (int x = (center.getX() - TOWN_LAKE_RANGE) >> 4; x <= (center.getX() + TOWN_LAKE_RANGE) >> 4; x++) {
                for (int z = (center.getZ() - TOWN_LAKE_RANGE) >> 4; z <= (center.getZ() + TOWN_LAKE_RANGE) >> 4; z++) {
                    var chunk = server.getChunkSource().getChunkNow(x, z);
                    if (chunk == null) {
                        continue;
                    }
                    for (var entity : chunk.getBlockEntities().values()) {
                        if (!(entity instanceof BathSpoutBlockEntity lake)) {
                            continue;
                        }
                        var pos = lake.getBlockPos();
                        long dx = (long) pos.getX() - center.getX();
                        long dz = (long) pos.getZ() - center.getZ();
                        long distance = dx * dx + dz * dz;
                        if (distance <= nearest && lake.usableTownLake(server)
                                && (townLakePos == null || distance < nearest || pos.asLong() < townLakePos.asLong())) {
                            nearest = distance;
                            townLakePos = pos.immutable();
                        }
                    }
                }
            }
        }
        if (townLakePos != null) {
            var chunk = server.getChunkSource().getChunkNow(townLakePos.getX() >> 4, townLakePos.getZ() >> 4);
            if (chunk != null && chunk.getBlockEntities().get(townLakePos) instanceof BathSpoutBlockEntity lake
                    && lake.usableTownLake(server)) {
                return lake;
            }
            townLakePos = null;
        }
        return null;
    }

    private FluidStack lakeWater(BathSpoutBlockEntity lake, int amount) {
        var stack = lake.drain(amount, IFluidHandler.FluidAction.EXECUTE);
        return townIntake > 0 && !stack.isEmpty()
            ? WaterTemperature.with(stack, net.createhotsprings.town.TownLine.regulate(WaterTemperature.kelvin(stack)))
            : stack;
    }

    /** Where a spring vent was placed: at the surface, in a cavern or in a sea cave. */
    public SpringVentBlock.Origin origin() {
        return getBlockState().getOptionalValue(SpringVentBlock.ORIGIN).orElse(SpringVentBlock.Origin.SURFACE);
    }

    /** The bath of a cave or sea cave spring. */
    public boolean underground() {
        return origin() != SpringVentBlock.Origin.SURFACE;
    }

    private Optional<SpringSource> caveSource;
    private Optional<SpringSource> lakeSource;

    private Optional<SpringSource> ventSource(ServerLevel server) {
        if (vent() && townIntake == 0 && origin() != SpringVentBlock.Origin.SURFACE) {
            if (caveSource == null) {
                caveSource = Optional.of(net.createhotsprings.spring.SpringGenerator.caveSource(server.getSeed(), server.dimension(),
                    new ChunkPos(worldPosition), origin().region(), net.createhotsprings.config.HSConfig.settings()));
            }
            return caveSource;
        }
        if (vent() && townIntake == 0 && net.createhotsprings.worldgen.HellValleys.biome(server, worldPosition)) {
            return Optional.of(net.createhotsprings.worldgen.HellValleys.source(server, worldPosition));
        }
        if (vent() && townIntake == 0) {
            if (lakeSource == null) {
                lakeSource = net.createhotsprings.worldgen.AlpinePool.source(server, worldPosition);
            }
            if (lakeSource.isPresent()) {
                return lakeSource;
            }
        }
        var sources = SpringSources.get(server);
        if (supplyChunk == null) {
            var center = new ChunkPos(worldPosition.offset(townOffset));
            supplyChunk = net.createhotsprings.town.TownSprings.select(sources, center, Math.abs(townIntake) - 1);
        }
        var source = sources.source(supplyChunk);
        return source.isPresent() || !vent() || townIntake != 0 ? source : Optional.of(nearest(server, sources));
    }

    /** The spring of a vent whose own chunk has none, as where the configuration of the springs was changed after the vent was made. */
    private SpringSource nearest(ServerLevel server, SpringSources sources) {
        for (int radius = 1; radius <= 2; radius++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    var source = sources.source(new ChunkPos(supplyChunk.x + dx, supplyChunk.z + dz));
                    if (source.isPresent()) {
                        return source.get();
                    }
                }
            }
        }
        return net.createhotsprings.spring.SpringGenerator.caveSource(server.getSeed(), server.dimension(), supplyChunk,
            net.createhotsprings.spring.SpringRegion.CAVE, net.createhotsprings.config.HSConfig.settings());
    }

    private void feedTownBath(ServerLevel server) {
        var receiver = worldPosition.offset(townOffset);
        if (!server.hasChunkAt(receiver) || !(server.getBlockEntity(receiver) instanceof BathSpoutBlockEntity header)
                || header == this || !header.shape.whole()) {
            return;
        }
        if (!exchanger(server, receiver)) {
            return;
        }
        // Two baths split each 80 mB/s line. Fresh water only; overflow is never returned.
        var fresh = header.drain(townIntake == 3 ? 80 : 40, IFluidHandler.FluidAction.EXECUTE);
        if (!fresh.isEmpty()) {
            lastTownFeed = server.getGameTime();
            double measured = WaterTemperature.kelvin(fresh);
            double regulated = net.createhotsprings.town.TownLine.regulate(measured);
            pour(WaterTemperature.with(fresh, regulated),
                IFluidHandler.FluidAction.EXECUTE);
        }
    }

    /** Take water a trough pours in. A town bath brings it to bathing heat with the exchanger under its spout, without diluting it. */
    public int arrive(FluidStack stack) {
        if (townFlume && level instanceof ServerLevel server && exchanger(server, worldPosition)) {
            lastTownFeed = server.getGameTime();
            double kelvin = net.createhotsprings.town.TownLine.regulate(WaterTemperature.kelvin(stack));
            stack = WaterTemperature.with(stack, kelvin);
            if (Math.abs(kelvin - arrivalKelvin) > ARRIVAL_STEP) {
                arrivalKelvin = kelvin;
            }
        }
        return pour(stack, IFluidHandler.FluidAction.EXECUTE);
    }

    boolean townBath() {
        return townFlume || townIntake != 0;
    }

    /** Whether a town's troughs have brought water here lately. */
    public boolean townFed() {
        return townFlume && level != null && lastTownFeed != Long.MIN_VALUE && level.getGameTime() - lastTownFeed <= TOWN_FLUME_MEMORY;
    }

    private static boolean exchanger(ServerLevel server, BlockPos spout) {
        var below = server.getBlockState(spout.below());
        return below.is(net.minecraft.world.level.block.Blocks.MAGMA_BLOCK) || below.is(net.minecraft.world.level.block.Blocks.COPPER_BLOCK);
    }

    void well(ServerLevel server) {
        if (guestBath && townFlume && ventFilled && supplyChunk != null && shape.whole()
                && exchanger(server, worldPosition)) {
            // The inn's small upstairs baths have their own concealed supply from the town spring.
            ventSource(server).ifPresent(source -> arrive(ventWater(source, 40)));
        }
        if (townFlume && ventFilled) {
            return;
        }
        if (townIntake > 0 && ventFilled) {
            feedTownBath(server);
            return;
        }
        if (!shape.whole()) {
            return;
        }
        var lake = townLake(server);
        if (lake != null) {
            boolean filling = !ventFilled || unlimitedVent() && water.amount() < capacity();
            int amount = filling ? capacity() - water.amount() : 80;
            if (amount <= 0) {
                ventFilled = true;
                return;
            }
            var fresh = lakeWater(lake, amount);
            if (!fresh.isEmpty()) {
                pour(fresh, IFluidHandler.FluidAction.EXECUTE);
                ventFilled = !filling || water.amount() >= capacity();
                return;
            }
        }
        var source = ventSource(server);
        if (source.isEmpty()) {
            return;
        }
        var spring = source.get();
        if (!ventFilled || unlimitedVent() && water.amount() < capacity()) {
            int room = capacity() - water.amount();
            if (room > 0) {
                pour(ventWater(spring, room), IFluidHandler.FluidAction.EXECUTE);
            }
            ventFilled = water.amount() >= capacity();
            if (ventFilled) {
                setChanged();
            }
            return;
        }
        ventCarry += spring.ventFlow() * VENT_INTERVAL;
        int amount = (int) ventCarry;
        if (amount > 0) {
            ventCarry -= amount;
            pour(ventWater(spring, amount), IFluidHandler.FluidAction.EXECUTE);
        }
    }

    /** The local spring fixes a natural pool's temperature. Other baths exchange heat with the air. */
    private double sourceKelvin() {
        // The heat exchanger only holds the bath at the heat of the fresh water while that is actually arriving.
        if ((townIntake > 0 || townFlume) && level instanceof ServerLevel server && lastTownFeed != Long.MIN_VALUE
                && server.getGameTime() - lastTownFeed <= (townFlume ? TOWN_FLUME_MEMORY : VENT_INTERVAL) && !water.isEmpty()) {
            return townFlume && arrivalKelvin > 0 ? arrivalKelvin : net.createhotsprings.town.TownLine.regulate(water.kelvin());
        }
        if (townOutlet > 0) {
            return townOutlet;
        }
        if (vent() && level instanceof ServerLevel server) {
            var lake = townLake(server);
            if (lake != null) {
                return lake.water.kelvin();
            }
            return ventSource(server)
                .map(s -> (double) s.data().sourceKelvin()).orElse(0.0);
        }
        return 0;
    }

    /** The temperature the water was last seen at, and when to look at its source again even though the water has stayed at it. */
    private double keptKelvin = Double.NaN;
    private long nextKeep = Long.MIN_VALUE;
    private static final int KEEP_INTERVAL = 20;

    private void keepSourceTemperature() {
        if (water.isEmpty()) {
            return;
        }
        long now = level == null ? 0 : level.getGameTime();
        if (water.kelvin() == keptKelvin && now < nextKeep && now >= nextKeep - KEEP_INTERVAL) {
            return;
        }
        double kelvin = sourceKelvin();
        if (kelvin > 0 && water.kelvin() != kelvin) {
            water.setKelvin(kelvin);
            changed();
        }
        keptKelvin = water.kelvin();
        nextKeep = now + KEEP_INTERVAL;
    }

    private FluidStack ventWater(SpringSource spring, int amount) {
        var stack = new FluidStack(spring.fluid().source().get(), amount);
        stack.set(HSComponents.SPRING.get(), spring.data());
        return WaterTemperature.with(stack, townIntake > 0 || townFlume ? 313.15 : townOutlet > 0 ? townOutlet : spring.data().sourceKelvin());
    }

    /** Snow that fell into warm bath water melts, so it does not break the bath. */
    private void meltSnow(ServerLevel server) {
        if (!shape.whole() || water.isEmpty() || water.kelvin() < MELTS_SNOW_KELVIN) {
            return;
        }
        var blocks = new BlockCache(server);
        var bounds = shape.bounds();
        int top = shape.columns().getFirst().getY();
        if (!blocks.mayHold((int) bounds.minX, (int) bounds.minY, (int) bounds.minZ, (int) bounds.maxX - 1, top, (int) bounds.maxZ - 1,
                state -> state.is(Blocks.SNOW))) {
            return;
        }
        for (var column : shape.columns()) {
            for (int down = 0; down < shape.depthAt(column); down++) {
                if (blocks.state(column.getX(), top - down, column.getZ()).is(Blocks.SNOW)) {
                    server.removeBlock(column.below(down), false);
                }
            }
        }
    }

    /**
     * A lava spring in the rock may run into the basin of a cave spring once the world ticks. Lava that meets the water sets, and so does the
     * small spring it came from. A lava lake stays, behind a wall of its own set lava.
     */
    private boolean quenchLava(ServerLevel server) {
        if (shape.problem() != BathShape.Problem.OPEN || !underground() || !lava(server, shape.at())) {
            return false;
        }
        var cells = new java.util.LinkedHashSet<BlockPos>();
        var queue = new java.util.ArrayDeque<BlockPos>();
        var sources = new java.util.ArrayList<BlockPos>();
        queue.add(shape.at());
        cells.add(shape.at());
        while (!queue.isEmpty() && cells.size() < 400 && sources.size() <= 4) {
            var cell = queue.remove();
            if (server.getFluidState(cell).isSource()) {
                sources.add(cell);
            }
            for (var side : Direction.values()) {
                var next = cell.relative(side);
                if (!cells.contains(next) && server.hasChunkAt(next) && lava(server, next)) {
                    cells.add(next);
                    queue.add(next);
                }
            }
        }
        if (cells.size() >= 400 || sources.size() > 4 || sources.isEmpty()) {
            server.setBlockAndUpdate(shape.at(), Blocks.SMOOTH_BASALT.defaultBlockState());
        } else {
            for (var cell : cells) {
                server.setBlock(cell, (sources.contains(cell) ? Blocks.SMOOTH_BASALT : Blocks.AIR).defaultBlockState(), net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
            }
        }
        server.playSound(null, shape.at(), net.minecraft.sounds.SoundEvents.LAVA_EXTINGUISH, net.minecraft.sounds.SoundSource.BLOCKS, .5f, 1);
        return true;
    }

    private static boolean lava(ServerLevel server, BlockPos pos) {
        return server.getFluidState(pos).is(net.minecraft.tags.FluidTags.LAVA);
    }

    /** Looks at the bath's shape now; Ponder scenes, whose world does not tick the spout, call this. */
    public void refreshShape() {
        if (level != null) {
            reshape(BathShape.find(level, worldPosition, facing(), shape));
            lookAtSky();
        }
    }

    /** The pool of a Ponder scene, whose small world has no river for {@link RiverPool} to find. */
    public void showRiver(BathShape pool, int seeps, int inlet) {
        reshape(pool);
        riverSeeps = seeps;
        riverInlet = inlet;
    }

    /** A new shape. A smaller bath spills what it can no longer hold; a broken one keeps its water until it is mended or the spout is broken. */
    void reshape(BathShape next) {
        if (next.equals(shape)) {
            return;
        }
        var oldDrains = shape.drains();
        shape = next;
        spillEdges = null;
        stainedEdges = null;
        if (shape.whole() && water.amount() > capacity()) {
            int spilled = water.remove(water.amount() - capacity());
            ledger = ledger.overflow(0, spilled);
        }
        if (level != null) {
            for (var drain : oldDrains) {
                if (!shape.drains().contains(drain) && BathShape.loaded(level, drain) && level.getBlockEntity(drain) instanceof BathDrainBlockEntity old) {
                    old.link(null);
                }
            }
            for (var drain : shape.drains()) {
                if (BathShape.loaded(level, drain) && level.getBlockEntity(drain) instanceof BathDrainBlockEntity linked) {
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
        if (!shape.whole() || stack.isEmpty() || level != null && !shape.loaded(level)) {
            return 0;
        }
        var incoming = BathWater.Incoming.of(stack);
        if (incoming.isEmpty()) {
            return 0;
        }
        if (action.simulate()) {
            return stack.getAmount();
        }
        int overflow = water.add(incoming.get(), stack.getAmount(), Math.max(0, capacity() - displaced));
        keepSourceTemperature();
        ledger = ledger.pour(stack.getAmount(), incoming.get().disinfectant());
        if (overflow > 0) {
            overflow(overflow);
        }
        changed();
        return stack.getAmount();
    }

    private void overflow(int overflow) {
        if (level != null) {
            lastOverflow = level.getGameTime();
        }
        int left = overflow;
        if (level != null) {
            var drains = new ArrayList<BathDrainBlockEntity>();
            for (var pos : shape.drains()) {
                if (BathShape.loaded(level, pos) && level.getBlockEntity(pos) instanceof BathDrainBlockEntity drain && drain.mode() == DrainMode.OVERFLOW) {
                    drains.add(drain);
                }
            }
            for (int index = 0; index < drains.size() && left > 0; index++) {
                int share = (int) Math.ceil(left / (double) (drains.size() - index));
                left -= drains.get(index).receiveOverflow(water.stack(share));
            }
        }
        ledger = ledger.overflow(overflow - left, left);
        // Over a river pool the surplus runs off with the river, not over a wall.
        if (left > 0 && level != null && !riverbed()) {
            spillUntil = level.getGameTime() + 12;
            spillRate = left;
            washYuzu(left);
        }
    }

    /** Lets water out through a floor drain, stopping when its terrace is exposed. */
    public FluidStack drainAt(BlockPos floor, int wanted, IFluidHandler.FluidAction action) {
        int belowDrain = shape.amountAtSurface(floor.getY() + 1);
        return drain(Math.min(wanted, Math.max(0, water.amount() - belowDrain)), action);
    }

    /** Lets {@code wanted} millibuckets out through a drain set to drain. */
    public FluidStack drain(int wanted, IFluidHandler.FluidAction action) {
        if (!shape.whole() || wanted <= 0 || water.isEmpty() || level != null && !shape.loaded(level)) {
            return FluidStack.EMPTY;
        }
        int amount = Math.min(wanted, water.amount());
        var stack = water.stack(amount);
        if (action.execute()) {
            water.remove(amount);
            ledger = ledger.drain(amount);
            if (unlimitedVent() && level instanceof ServerLevel server) {
                var lake = townLake(server);
                var fresh = lake == null ? FluidStack.EMPTY : lakeWater(lake, amount);
                if (!fresh.isEmpty()) {
                    pour(fresh, IFluidHandler.FluidAction.EXECUTE);
                }
                int remaining = amount - fresh.getAmount();
                if (remaining > 0) {
                    ventSource(server).ifPresent(spring ->
                        pour(ventWater(spring, remaining), IFluidHandler.FluidAction.EXECUTE));
                }
            }
            changed();
        }
        return stack;
    }

    /** Called after the immersion check, independent of temperature and spring chemistry. */
    public void applyMud(Player player) {
        if (shape.muddy() && !water.isEmpty()) {
            if (!player.hasEffect(HSMobEffects.MUDDY)) {
                player.addEffect(new MobEffectInstance(HSMobEffects.MUDDY, -1));
            }
            player.addEffect(new MobEffectInstance(HSMobEffects.BEAUTY, net.createhotsprings.effect.Hygiene.DURATION));
        }
    }

    private void soakBathers(ServerLevel server, long now) {
        int count = 0;
        double weight = 0;
        if (shape.whole() && !water.isEmpty() && !fittings().isEmpty()) {
            net.createhotsprings.spa.JetNozzleBlock.massage(server, this, SOAK_INTERVAL);
            net.createhotsprings.spa.ElectricBath.run(server, this, SOAK_INTERVAL, now);
        }
        var near = shape.whole() && !water.isEmpty() ? server.getEntitiesOfClass(LivingEntity.class, shape.bounds()) : List.<LivingEntity>of();
        if (!near.isEmpty()) {
            double surface = shape.surface(water.amount());
            boolean springBath = water.mainSpring().isPresent() && water.quality() != BathHygiene.Quality.ROTTEN;
            boolean herbs = springBath && herbal(server, surface);
            var bathers = new ArrayList<Player>();
            boolean company = false;
            for (var entity : near) {
                double depth = depth(entity, surface);
                if (entity instanceof Player player) {
                    if (player.isSpectator() || depth < FOOT_DEPTH) {
                        continue;
                    }
                    boolean foot = depth < SOAK_DEPTH;
                    applyMud(player);
                    Bathing.soak(player, conditions(), SOAK_INTERVAL, now, foot, shape.hinoki() && !footBath());
                    if (!foot && riverbed() && conditions().band() == Bathing.Band.COMFORTABLE) {
                        net.createhotsprings.registry.HSAdvancements.grant(player, net.createhotsprings.registry.HSAdvancements.RIVER_BATH);
                    }
                    if (!foot) {
                        bathers.add(player);
                        Chill.dipTowel(player);
                    }
                    if (!fruit.isEmpty() || (!foot && springBath)) {
                        net.createhotsprings.effect.Hygiene.bathe(player, now, SOAK_INTERVAL, herbs || !fruit.isEmpty());
                    }
                    count++;
                    weight += foot ? 0.5 : 1;
                } else if ((entity instanceof Animal || entity instanceof AbstractVillager) && depth >= ANIMAL_DEPTH) {
                    Bathing.soakAnimal(entity, conditions(), SOAK_INTERVAL, now);
                    weight += 1;
                    company = true;
                }
            }
            for (var player : bathers) {
                BathAdvancements.check(server, player, conditions(), shape.hinoki(), shape.muddy(), company);
            }
        }
        bathing = weight;
        // Whoever stands in the water pushes some of it aside: a body of this volume in a bath that was brimful sends as much over the rim.
        int volume = 0;
        // A river pool is real water blocks: its surface stays with them, and what a body pushes aside is back before anyone can see.
        if (!near.isEmpty() && shape.whole() && !water.isEmpty() && !riverbed()) {
            double surface = shape.surface(water.amount());
            for (var entity : near) {
                double depth = entity.isRemoved() ? -1 : depth(entity, surface);
                if (depth > 0.05 && !(entity instanceof Player player && player.isSpectator())) {
                    double width = entity.getBbWidth();
                    volume += (int) Math.round(width * width * Math.min(depth, entity.getBbHeight()) * 1000);
                }
            }
            volume = Math.min(volume, capacity() / 2);
        }
        displaced = volume;
        if (volume > 0 && water.amount() > capacity() - volume) {
            long before = ledger.toDrains();
            overflow(water.remove(water.amount() - (capacity() - volume)));
            returnable = (int) Math.min(BathDrainBlockEntity.BUFFER, returnable + ledger.toDrains() - before);
            dirty = true;
        }
        // A flow-through bath (an overflow drain) fills up again to the level it had once they have got out, with the water it had pushed aside.
        if (returnable > 0 && shape.whole() && !water.isEmpty()) {
            int missing = Math.min(returnable, capacity() - volume - water.amount());
            for (var pos : shape.drains()) {
                if (missing <= 0) {
                    break;
                }
                if (BathShape.loaded(server, pos) && server.getBlockEntity(pos) instanceof BathDrainBlockEntity drain) {
                    var back = drain.takeBack(missing);
                    var incoming = BathWater.Incoming.of(back);
                    if (!back.isEmpty() && incoming.isPresent()) {
                        water.add(incoming.get(), back.getAmount(), capacity());
                        ledger = ledger.refund(back.getAmount());
                        returnable -= back.getAmount();
                        missing -= back.getAmount();
                        dirty = true;
                    }
                }
            }
            // What a pump has since drawn off cannot come back.
            int held = 0;
            for (var pos : shape.drains()) {
                if (BathShape.loaded(server, pos) && server.getBlockEntity(pos) instanceof BathDrainBlockEntity drain) {
                    held += drain.held().getAmount();
                }
            }
            returnable = Math.min(returnable, held);
        }
        if (count != bathers) {
            bathers = count;
            dirty = true;
        }
    }

    /** How deep the water stands over {@code entity}'s feet; negative when it is not in the bath. */
    public double depth(Entity entity, double surface) {
        var feet = entity.blockPosition();
        double y = entity.getY();
        int bottom = shape.bottomY(feet);
        if (!shape.contains(feet.getX(), feet.getZ()) || surface <= bottom || y < bottom - 0.01) {
            return -1;
        }
        return surface - y;
    }

    /** Whether {@code player} stands in the bath with water at least half a block over their feet. */
    public boolean inWater(Player player, double surface) {
        return !player.isSpectator() && depth(player, surface) >= SOAK_DEPTH;
    }

    /** Nothing reads a bath with a comparator, so its neighbours are not told of every pour. */
    @Override
    public void setChanged() {
        if (level != null) {
            level.blockEntityChanged(worldPosition);
        }
    }

    private void changed() {
        conditions = null;
        dirty = true;
        setChanged();
    }

    /** Clients were last told of this shape, and until when it goes with every update, for whoever may have missed that. */
    private BathShape shownShape;
    private long showShapeUntil = Long.MIN_VALUE;
    private static final int SHOW_SHAPE_TICKS = 40;

    public void sync() {
        if (level != null && !level.isClientSide) {
            if (shownShape != shape) {
                shownShape = shape;
                showShapeUntil = level.getGameTime() + SHOW_SHAPE_TICKS;
            }
            toldAt = level.getGameTime();
            toldAmount = water.amount();
            toldRate = steadyRate();
            toldColor = BathWaterColor.of(water);
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    /** The spout is broken: the water is lost, as a bucket's would be (the goggles warn of it), and the drains are let go. */
    void broken() {
        if (riverbed() && level instanceof ServerLevel server && shape.whole() && !water.isEmpty()) {
            // The pool goes on over the hot gravel that is left.
            for (var column : shape.columns()) {
                var bed = new BlockPos(column.getX(), shape.bottomY(column) - 1, column.getZ());
                if (!bed.equals(worldPosition) && BathShape.loaded(server, bed) && server.getBlockEntity(bed) instanceof BathSpoutBlockEntity next
                    && next.riverbed() && !next.isRemoved()) {
                    next.water.load(water.save());
                    next.fruit.addAll(fruit);
                    next.yuzuSpill = yuzuSpill;
                    fruit.clear();
                    next.fruitChanged = true;
                    next.changed();
                    next.ledger = ledger;
                    next.posted = posted;
                    var stain = new CompoundTag();
                    minerals.save(stain);
                    next.minerals.load(stain);
                    next.requestCheck();
                    break;
                }
            }
        }
        if (level != null) {
            for (var drain : shape.drains()) {
                if (BathShape.loaded(level, drain) && level.getBlockEntity(drain) instanceof BathDrainBlockEntity linked) {
                    linked.link(null);
                }
            }
        }
        // With no inlet to store the fruit, return it in stacks instead of deleting it.
        if (level instanceof ServerLevel server && !fruit.isEmpty()) {
            var item = net.createhotsprings.registry.HSItems.YUZU.get();
            int limit = item.getDefaultInstance().getMaxStackSize();
            for (int left = fruit.size(); left > 0; left -= limit) {
                net.minecraft.world.level.block.Block.popResource(server, worldPosition,
                    new net.minecraft.world.item.ItemStack(item, Math.min(limit, left)));
            }
            fruit.clear();
        }
        water.clear();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        saveBath(tag, registries);
        if (!fruit.isEmpty()) {
            writeYuzu(tag);
        }
    }

    private void saveBath(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        minerals.save(tag);
        tag.put("water", water.save());
        tag.put("ledger", ledger.save());
        tag.putLong("last_overflow", lastOverflow);
        tag.putLong("spill_until", spillUntil);
        tag.putInt("spill_rate", spillRate);
        tag.putLong("yuzu_spill", yuzuSpill);
        tag.putLong("yuzu_washed", yuzuWashed);
        tag.putFloat("open_share", (float) openShare);
        tag.putFloat("covered_share", (float) coveredShare);
        tag.putBoolean("foot_bath", footBath);
        tag.putDouble("vent_carry", ventCarry);
        if (townIntake != 0) {
            tag.putInt("town_intake", townIntake);
            if (townOutlet > 0) {
                tag.putDouble("town_outlet", townOutlet);
            }
            tag.putLong("town_offset", townOffset.asLong());
            if (supplyChunk != null) {
                tag.putLong("town_supply", supplyChunk.toLong());
            }
        }
        if (riverLevel != RiverPool.UNKNOWN_LEVEL) {
            tag.putInt("river_level", riverLevel);
        }
        if (townFlume) {
            tag.putBoolean("town_flume", true);
            if (guestBath) {
                tag.putBoolean("guest_bath", true);
            }
            if (supplyChunk != null) {
                tag.putLong("town_supply", supplyChunk.toLong());
            }
        }
        tag.putBoolean("vent_filled", ventFilled);
        if (plan != null) {
            tag.put("basin_plan", plan.save());
        }
        posted.flatMap(spring -> SpringData.CODEC.encodeStart(NbtOps.INSTANCE, spring).result()).ifPresent(spring -> tag.put("posted", spring));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        readYuzu(tag);
        minerals.load(tag);
        water.load(tag.getCompound("water"));
        ledger = Ledger.load(tag.getCompound("ledger"));
        lastOverflow = tag.contains("last_overflow") ? tag.getLong("last_overflow") : Long.MIN_VALUE / 2;
        spillUntil = tag.contains("spill_until") ? tag.getLong("spill_until") : Long.MIN_VALUE / 2;
        spillRate = tag.getInt("spill_rate");
        yuzuSpill = tag.getLong("yuzu_spill");
        yuzuWashed = tag.getLong("yuzu_washed");
        openShare = tag.contains("open_share") ? tag.getFloat("open_share") : 1;
        coveredShare = tag.getFloat("covered_share");
        footBath = tag.getBoolean("foot_bath");
        ventCarry = tag.getDouble("vent_carry");
        townIntake = tag.getInt("town_intake");
        townOutlet = townIntake < 0 ? tag.getDouble("town_outlet") : 0;
        townFlume = tag.getBoolean("town_flume");
        guestBath = townFlume && tag.getBoolean("guest_bath");
        supplyChunk = (townIntake != 0 || townFlume) && tag.contains("town_supply") ? new ChunkPos(tag.getLong("town_supply")) : null;
        ventFilled = tag.getBoolean("vent_filled");
        plan = tag.contains("basin_plan") ? BasinPlan.load(tag.getCompound("basin_plan")) : null;
        riverLevel = tag.contains("river_level") ? tag.getInt("river_level") : RiverPool.UNKNOWN_LEVEL;
        riverInlet = tag.getInt("river_inlet");
        riverSeeps = tag.getInt("river_seeps");
        openToRiver = tag.getBoolean("open_to_river");
        riverLead = tag.contains("river_lead") ? BlockPos.of(tag.getLong("river_lead")) : null;
        seepKelvin = tag.getDouble("seep_kelvin");
        seaCave = tag.getBoolean("sea_cave");
        seepColor = tag.contains("seep_color") ? tag.getInt("seep_color") : BathWaterColor.CLEAR;
        townOffset = BlockPos.of(tag.getLong("town_offset"));
        townLakePos = null;
        nextTownLakeSearch = Long.MIN_VALUE;
        posted = tag.contains("posted") ? SpringData.CODEC.parse(NbtOps.INSTANCE, tag.get("posted")).result() : Optional.empty();
        if (tag.contains("shape")) {
            shape = BathShape.load(tag.getCompound("shape"));
            spillEdges = null;
            stainedEdges = null;
        }
        bathers = tag.getInt("bathers");
        drainModes = tag.getIntArray("drain_modes");
        ventShownFlow = tag.getDouble("vent_flow");
        ventKelvin = tag.getDouble("vent_kelvin");
        conditions = null;
    }

    /** A spring vent's trickle in mB per tick and the temperature it keeps the pool at, as clients last heard them (for the goggles). */
    private double ventShownFlow;
    private double ventKelvin;

    /** Source temperature maintained throughout the natural pool. */
    public double ventKelvin() {
        return ventKelvin;
    }

    /** The modes of the bath's drains, as clients last heard them (for the goggles). */
    private int[] drainModes = new int[0];

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return updateTag(registries, true);
    }

    /** What clients are told. The shape is most of it and hardly ever changes, so it is left out of an update to clients that have it. */
    private CompoundTag updateTag(HolderLookup.Provider registries, boolean withShape) {
        var tag = super.getUpdateTag(registries);
        saveBath(tag, registries);
        if (withShape || fruitChanged) {
            if (fruitChanged || !fruit.isEmpty()) {
                writeYuzu(tag);
            }
        } else if (!fruit.isEmpty()) {
            tag.putBoolean("keep_yuzu", true);
        }
        tag.remove("basin_plan");
        if (vent() && level != null && steadyRate() > 0) {
            // It goes on until clients hear otherwise.
            tag.putLong("spill_until", Math.max(spillUntil, level.getGameTime() + QUIET + SYNC_INTERVAL));
        }
        if (withShape) {
            tag.put("shape", shape.save());
        }
        tag.putInt("bathers", bathers);
        var modes = new int[shape.drains().size()];
        for (int index = 0; index < modes.length; index++) {
            modes[index] = level != null && BathShape.loaded(level, shape.drains().get(index)) && level.getBlockEntity(shape.drains().get(index)) instanceof BathDrainBlockEntity drain
                ? drain.mode().ordinal() : 0;
        }
        tag.putIntArray("drain_modes", modes);
        if (riverbed()) {
            tag.putInt("river_inlet", riverInlet);
            tag.putInt("river_seeps", riverSeeps);
            tag.putBoolean("open_to_river", openToRiver);
            if (riverLead != null) {
                tag.putLong("river_lead", riverLead.asLong());
            }
            if (level instanceof ServerLevel server) {
                var spring = RiverSprings.spring(server, worldPosition);
                tag.putDouble("seep_kelvin", spring.sourceKelvin());
                tag.putInt("seep_color", BathWaterColor.of(spring, BathHygiene.Quality.FRESH));
                if (RiverSprings.at(server, worldPosition).filter(RiverSprings.Field::cave).isPresent()) {
                    tag.putBoolean("sea_cave", true);
                }
            }
        }
        if (vent() && level instanceof ServerLevel server && shape.whole()) {
            var lake = townLake(server);
            if (lake != null) {
                tag.putDouble("vent_flow", 80.0 / VENT_INTERVAL);
                tag.putDouble("vent_kelvin", lake.water.kelvin());
            } else {
                ventSource(server).ifPresent(spring -> {
                    tag.putDouble("vent_flow", spring.ventFlow());
                    tag.putDouble("vent_kelvin", townOutlet > 0 ? townOutlet : spring.data().sourceKelvin());
                });
            }
        }
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        boolean known = shownShape == shape && level != null && level.getGameTime() > showShapeUntil;
        var packet = ClientboundBlockEntityDataPacket.create(this, (entity, registries) -> updateTag(registries, !known));
        fruitChanged = false;
        return packet;
    }

    /** Where the water surface may be drawn. */
    public AABB renderBounds() {
        var box = shape.whole() ? shape.bounds().minmax(new AABB(worldPosition)) : new AABB(worldPosition);
        if (riverbed()) {
            // The colour of its water reaches out over the river, above the gravel.
            return box.inflate(8, 0, 8).expandTowards(0, RiverPool.MAX_DEPTH + 1, 0);
        }
        if (getBlockState().getBlock() instanceof UpwardVentBlock) {
            // The water it throws up falls back round it.
            box = box.minmax(new AABB(worldPosition).inflate(2, 0, 2).expandTowards(0, UpwardVentBlock.HEIGHT + 1, 0));
        }
        // The surplus runs over the wall and falls below it.
        return spillRate() > 0 ? box.inflate(2).expandTowards(0, -24, 0) : box;
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean sneaking) {
        var lead = lead();
        if (lead != this) {
            return lead.addToGoggleTooltip(tooltip, sneaking);
        }
        String river = seaCave ? "river.cave." : "river.";
        tooltip.add(line(Component.translatable(KEY + (riverbed() ? river + "title" : "title"))));
        if (riverbed() && seepKelvin > 0) {
            tooltip.add(line(Component.translatable(KEY + "river.rises", format(seepKelvin - 273.15)).withStyle(ChatFormatting.AQUA)));
        }
        if (riverbed() && openToRiver) {
            tooltip.add(line(Component.translatable(KEY + river + "open").withStyle(ChatFormatting.GOLD)));
            tooltip.add(line(Component.translatable(KEY + river + "dam").withStyle(ChatFormatting.GRAY)));
            return true;
        }
        if (!shape.whole()) {
            var at = shape.at();
            tooltip.add(line(Component.translatable(KEY + (riverbed() ? "river.shape." : "shape.") + shape.problem().id(), at.getX(), at.getY(), at.getZ())
                .withStyle(ChatFormatting.RED)));
            if (!water.isEmpty()) {
                tooltip.add(line(Component.translatable(KEY + "kept", water.amount()).withStyle(ChatFormatting.GOLD)));
            }
            return true;
        }
        int capacity = capacity();
        tooltip.add(line(Component.translatable(KEY + "size", shape.columns().size(), shape.depth(), capacity)));
        if (shape.hinoki()) {
            tooltip.add(line(Component.translatable(KEY + "hinoki").withStyle(ChatFormatting.GOLD)));
        }
        if (riverbed()) {
            tooltip.add(line(Component.translatable(KEY + river + "flows", riverSeeps, riverSeeps * SEEP_RATE * 20,
                format(riverInlet / (double) RiverPool.OPEN_CELL), riverInlet * INLET_RATE * 20).withStyle(ChatFormatting.AQUA)));
        }
        if (unlimitedVent() && ventKelvin > 0) {
            tooltip.add(line(Component.translatable(KEY + "unlimited", format(ventKelvin - 273.15)).withStyle(ChatFormatting.AQUA)));
        } else if (vent() && ventShownFlow > 0) {
            tooltip.add(line(Component.translatable(KEY + "vent", format(ventShownFlow * 20), format(ventKelvin - 273.15))
                .withStyle(ChatFormatting.AQUA)));
        }
        if (footBath()) {
            tooltip.add(line(Component.translatable(KEY + "foot_bath", format(FOOT_BATH_LEVEL)).withStyle(ChatFormatting.AQUA)));
        }
        if (coveredShare > 0) {
            tooltip.add(line(Component.translatable(KEY + "covered", Math.round(coveredShare * shape.columns().size()), shape.columns().size())));
        }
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
            if (water.cloud().strength() > 0) {
                tooltip.add(line(Component.translatable(KEY + "cloud", Math.round(water.cloud().strength() * 100))));
            }
            var quality = water.quality();
            var qualityColor = switch (quality) {
                case FRESH, GOOD -> ChatFormatting.WHITE;
                case MURKY -> ChatFormatting.GOLD;
                case ROTTEN -> ChatFormatting.RED;
            };
            tooltip.add(line(Component.translatable(KEY + "quality", quality.displayName().copy().withStyle(qualityColor),
                Math.round(water.dirt()), Math.round(water.bacteria()))));
            tooltip.add(line(Component.translatable(KEY + "chlorine", String.format(Locale.ROOT, "%.2f", water.chlorine()))));
            var labels = labels();
            if (!labels.isEmpty()) {
                var names = Component.empty();
                for (int index = 0; index < labels.size(); index++) {
                    if (index > 0) {
                        names.append(Component.translatable(KEY + "label.separator"));
                    }
                    names.append(labels.get(index).displayName());
                }
                tooltip.add(line(Component.translatable(KEY + "labels", names).withStyle(ChatFormatting.AQUA)));
            }
        }
        tooltip.add(line(Component.translatable(KEY + "outflow." + outflow()).withStyle(ChatFormatting.GRAY)));
        if (bathers > 0) {
            tooltip.add(line(Component.translatable(KEY + "bathers", bathers)));
        }
        if (sneaking) {
            tooltip.add(line(Component.translatable(KEY + "ledger", ledger.poured(), ledger.drained(), ledger.toDrains(), ledger.spilled())
                .withStyle(ChatFormatting.DARK_GRAY)));
            if (ledger.disinfectant() > 0) {
                tooltip.add(line(Component.translatable(KEY + "ledger_disinfectant", ledger.disinfectant()).withStyle(ChatFormatting.DARK_GRAY)));
            }
        } else if (!water.isEmpty() && !riverbed()) {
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

    /** Where water goes when the bath is full or drained: "drain", "overflow", "rim", or back to the "river" or "sea" a pool was dammed off from. */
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
        return overflow ? "overflow" : riverbed() ? seaCave ? "sea" : "river" : "rim";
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
            return Math.max(BathShape.MILLIBUCKETS_PER_CELL, capacity());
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
