package net.createhotsprings.bath;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import net.createhotsprings.Inspectable;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.registry.HSBlockEntities;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.item.SpringWaterReading;
import net.createhotsprings.spring.SpringClassification;
import net.createhotsprings.spring.SpringData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.DyeColor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What a notice board shows: the analysis sheet put on it, and the nearest bath's notices, temperature and state, looked at every
 * {@link #CHECK_INTERVAL} ticks. A report board keeps the reading of the sheet used on it instead.
 */
public class NoticeBoardBlockEntity extends BlockEntity implements Inspectable {
    /** Blocks around the board in which it looks for a bath's spout. */
    public static final int RANGE = 8;
    public static final int CHECK_INTERVAL = 40;
    private static final String KEY = CreateHotSprings.MOD_ID + ".notice_board.";

    private Optional<SpringWaterReading> report = Optional.empty();
    private Optional<SpringData> posted = Optional.empty();
    private Optional<BlockPos> bath = Optional.empty();
    private List<BathSpoutBlockEntity.Label> labels = List.of();
    private double bathKelvin;
    private BathHygiene.Quality quality = BathHygiene.Quality.FRESH;
    private DyeColor ink = DyeColor.BLACK;

    public DyeColor ink() {
        return ink;
    }

    public void setInk(DyeColor color) {
        ink = color;
        sync(true);
    }

    private BlockState background = Blocks.AIR.defaultBlockState();

    public BlockState background() {
        return background;
    }

    public void setBackground(BlockState pattern) {
        background = pattern;
        sync(true);
    }

    private void loadBackground(String name) {
        var id = ResourceLocation.tryParse(name);
        background = id == null ? Blocks.AIR.defaultBlockState() : BuiltInRegistries.BLOCK.get(id).defaultBlockState();
    }

    private String backgroundId() {
        return BuiltInRegistries.BLOCK.getKey(background.getBlock()).toString();
    }

    private String sent = "";

    public NoticeBoardBlockEntity(BlockPos pos, BlockState state) {
        super(HSBlockEntities.NOTICE_BOARD.get(), pos, state);
    }

    public Optional<SpringWaterReading> report() {
        return report;
    }

    /** Whether this is a report board, of more than one block: it shows a sheet's table and follows no bath. */
    public boolean reportBoard() {
        return getBlockState().getValue(NoticeBoardBlock.PART) != NoticeBoardBlock.Part.SINGLE;
    }

    public void setReport(SpringWaterReading reading) {
        report = Optional.of(reading);
        posted = Optional.empty();
        bath = Optional.empty();
        labels = List.of();
        bathKelvin = 0;
        quality = BathHygiene.Quality.FRESH;
        sync(true);
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        input.get(HSComponents.LARGE_REPORT.get());
        input.get(HSComponents.PORTRAIT_REPORT.get());
        var spring = input.get(HSComponents.SPRING.get());
        var kelvin = input.get(HSComponents.TEMPERATURE_K.get());
        if (spring != null && kelvin != null) {
            ink = input.getOrDefault(HSComponents.REPORT_INK.get(), DyeColor.BLACK);
            loadBackground(input.getOrDefault(HSComponents.BACKGROUND.get(), ""));
            setReport(new SpringWaterReading(kelvin, spring));
        }
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        report.ifPresent(reading -> {
            if (ink != DyeColor.BLACK) {
                builder.set(HSComponents.REPORT_INK.get(), ink);
            }
            if (!background.isAir()) {
                builder.set(HSComponents.BACKGROUND.get(), backgroundId());
            }
            if (getBlockState().getValue(NoticeBoardBlock.PART).isLarge()) {
                builder.set(HSComponents.LARGE_REPORT.get(), true);
            }
            if (getBlockState().getValue(NoticeBoardBlock.PART).isPortrait()) {
                builder.set(HSComponents.PORTRAIT_REPORT.get(), true);
            }
            builder.set(HSComponents.SPRING.get(), reading.spring());
            builder.set(HSComponents.TEMPERATURE_K.get(), reading.kelvin());
        });
    }

    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        super.removeComponentsFromTag(tag);
        tag.remove("report_spring");
        tag.remove("report_kelvin");
        tag.remove("board_background");
        tag.remove("report_ink");
    }

    public Optional<SpringData> posted() {
        return posted;
    }

    public Optional<BlockPos> bath() {
        return bath;
    }

    public List<BathSpoutBlockEntity.Label> labels() {
        return labels;
    }

    public double bathKelvin() {
        return bathKelvin;
    }

    public BathHygiene.Quality quality() {
        return quality;
    }

    /** Puts up {@code spring}'s analysis; if it is the nearest bath's main spring, the bath counts as analysed. */
    public void post(SpringData spring) {
        if (report.isPresent()) {
            return;
        }
        posted = Optional.of(spring);
        look();
        if (spout() instanceof BathSpoutBlockEntity spout) {
            var main = spout.water().mainSpring();
            if (main.isPresent() && main.get().dimension().equals(spring.dimension()) && main.get().chunkX() == spring.chunkX()
                && main.get().chunkZ() == spring.chunkZ()) {
                spout.post(spring);
            }
        }
        sync(true);
    }

    public void takeDown() {
        posted = Optional.empty();
        sync(true);
    }

    void serverTick() {
        if (report.isEmpty() && !reportBoard() && level != null && level.getGameTime() % CHECK_INTERVAL == Math.floorMod(worldPosition.asLong(), CHECK_INTERVAL)) {
            look();
            sync(false);
        }
    }

    /** Finds the nearest bath and reads its notices; Ponder scenes and tests call this too. */
    public void look() {
        if (level == null || report.isPresent() || reportBoard()) {
            return;
        }
        BathSpoutBlockEntity nearest = null;
        double best = Double.MAX_VALUE;
        for (var spout : spouts()) {
            double distance = spout.getBlockPos().distSqr(worldPosition);
            if (distance < best || distance == best && nearest != null && before(spout.getBlockPos(), nearest.getBlockPos())) {
                best = distance;
                nearest = spout;
            }
        }
        if (nearest == null) {
            bath = Optional.empty();
            labels = List.of();
            return;
        }
        bath = Optional.of(nearest.getBlockPos());
        labels = List.copyOf(nearest.labels());
        bathKelvin = nearest.water().kelvin();
        quality = nearest.water().quality();
        if (nearest.water().isEmpty()) {
            labels = List.of();
        }
    }

    /** Of two baths as far away, the one further north, then the lower, then the one further west is taken. */
    private static boolean before(BlockPos a, BlockPos b) {
        return a.getZ() != b.getZ() ? a.getZ() < b.getZ() : a.getY() != b.getY() ? a.getY() < b.getY() : a.getX() < b.getX();
    }

    private boolean within(BlockPos pos) {
        return Math.abs(pos.getX() - worldPosition.getX()) <= RANGE && Math.abs(pos.getY() - worldPosition.getY()) <= RANGE
            && Math.abs(pos.getZ() - worldPosition.getZ()) <= RANGE;
    }

    /** The baths within {@link #RANGE} blocks. The loaded chunks around know their block entities, so there is no need to go through every block. */
    private List<BathSpoutBlockEntity> spouts() {
        var found = new ArrayList<BathSpoutBlockEntity>();
        if (level instanceof ServerLevel server) {
            for (int x = worldPosition.getX() - RANGE >> 4; x <= worldPosition.getX() + RANGE >> 4; x++) {
                for (int z = worldPosition.getZ() - RANGE >> 4; z <= worldPosition.getZ() + RANGE >> 4; z++) {
                    var chunk = server.getChunkSource().getChunkNow(x, z);
                    if (chunk == null) {
                        continue;
                    }
                    for (var entity : chunk.getBlockEntities().values()) {
                        if (entity instanceof BathSpoutBlockEntity spout && within(spout.getBlockPos())
                            && !spout.isRemoved() && spout.shape().whole()) {
                            found.add(spout);
                        }
                    }
                }
            }
            return found;
        }
        for (var pos : BlockPos.betweenClosed(worldPosition.offset(-RANGE, -RANGE, -RANGE), worldPosition.offset(RANGE, RANGE, RANGE))) {
            if (level.getBlockEntity(pos) instanceof BathSpoutBlockEntity spout && spout.shape().whole()) {
                found.add(spout);
            }
        }
        return found;
    }

    private BlockEntity spout() {
        return level == null || bath.isEmpty() ? null : level.getBlockEntity(bath.get());
    }

    private void sync(boolean always) {
        // The board is saved, and clients hear of it, only when what it shows changes.
        String now = posted.map(SpringData::toString).orElse("") + bath + labels + Math.round(bathKelvin * 10) + quality;
        if (!always && now.equals(sent)) {
            return;
        }
        setChanged();
        if (level != null && !level.isClientSide) {
            sent = now;
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    /** The lines the board shows, for its renderer and goggles. */
    public List<Component> lines() {
        var lines = new ArrayList<Component>();
        if (report.isPresent()) {
            var reading = report.get();
            lines.add(Component.translatable(KEY + "report"));
            lines.add(SpringClassification.of(reading.spring()).name());
            lines.add(Component.translatable(CreateHotSprings.MOD_ID + ".meter.temperature", format(reading.kelvin() - 273.15)));
            return lines;
        }
        if (reportBoard()) {
            lines.add(Component.translatable(KEY + "no_sheet").withStyle(ChatFormatting.GRAY));
            return lines;
        }
        if (posted.isPresent()) {
            var spring = posted.get();
            lines.add(SpringClassification.of(spring).name());
            lines.add(Component.translatable(KEY + "source", format(spring.sourceKelvin() - 273.15)));
            lines.add(Component.translatable(KEY + "ph", format(spring.ph())));
        } else {
            lines.add(Component.translatable(KEY + "no_sheet").withStyle(ChatFormatting.GRAY));
        }
        if (bath.isPresent()) {
            if (!labels.isEmpty()) {
                var names = Component.empty();
                for (int index = 0; index < labels.size(); index++) {
                    if (index > 0) {
                        names.append(Component.translatable(CreateHotSprings.MOD_ID + ".bath.label.separator"));
                    }
                    names.append(labels.get(index).displayName());
                }
                lines.add(names.withStyle(ChatFormatting.DARK_AQUA));
            }
            lines.add(Component.translatable(KEY + "bath", format(bathKelvin - 273.15)));
            lines.add(quality.displayName());
        }
        return lines;
    }

    /** Writes the composition table of {@code reading} into the saved data of a board. */
    public static void print(CompoundTag tag, SpringWaterReading reading) {
        SpringData.CODEC.encodeStart(NbtOps.INSTANCE, reading.spring()).result().ifPresent(spring -> tag.put("report_spring", spring));
        tag.putDouble("report_kelvin", reading.kelvin());
    }

    private static String format(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        report.ifPresent(reading -> {
            print(tag, reading);
            tag.putString("board_background", backgroundId());
            tag.putString("report_ink", ink.getName());
        });
        posted.flatMap(spring -> SpringData.CODEC.encodeStart(NbtOps.INSTANCE, spring).result()).ifPresent(spring -> tag.put("posted", spring));
        bath.ifPresent(pos -> tag.putLong("bath", pos.asLong()));
        tag.putIntArray("labels", labels.stream().mapToInt(Enum::ordinal).toArray());
        tag.putDouble("bath_kelvin", bathKelvin);
        tag.putInt("quality", quality.ordinal());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        ink = DyeColor.byName(tag.getString("report_ink"), DyeColor.BLACK);
        loadBackground(tag.getString("board_background"));
        report = tag.contains("report_spring") && tag.contains("report_kelvin", Tag.TAG_ANY_NUMERIC)
            ? SpringData.CODEC.parse(NbtOps.INSTANCE, tag.get("report_spring")).result()
                .map(spring -> new SpringWaterReading(tag.getDouble("report_kelvin"), spring))
            : Optional.empty();
        posted = tag.contains("posted") ? SpringData.CODEC.parse(NbtOps.INSTANCE, tag.get("posted")).result() : Optional.empty();
        bath = tag.contains("bath") ? Optional.of(BlockPos.of(tag.getLong("bath"))) : Optional.empty();
        var all = BathSpoutBlockEntity.Label.values();
        var read = new ArrayList<BathSpoutBlockEntity.Label>();
        for (int ordinal : tag.getIntArray("labels")) {
            read.add(all[Math.floorMod(ordinal, all.length)]);
        }
        labels = List.copyOf(read);
        bathKelvin = tag.getDouble("bath_kelvin");
        var qualities = BathHygiene.Quality.values();
        quality = qualities[Math.floorMod(tag.getInt("quality"), qualities.length)];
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
        if (report.isEmpty()) {
            tooltip.add(Component.literal("    ").append(Component.translatable(KEY + "title")));
        }
        posted.ifPresent(spring -> tooltip.add(Component.literal("    ").append(SpringClassification.of(spring).fullName())));
        for (var line : lines()) {
            tooltip.add(Component.literal("    ").append(line));
        }
        if (report.isEmpty() && !reportBoard() && bath.isEmpty()) {
            tooltip.add(Component.literal("    ").append(Component.translatable(KEY + "no_bath", RANGE).withStyle(ChatFormatting.GRAY)));
        }
        return true;
    }
}
