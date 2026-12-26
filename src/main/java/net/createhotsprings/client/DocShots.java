package net.createhotsprings.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathWaterColor;
import net.createhotsprings.bath.BathHygiene;
import net.createhotsprings.bath.BathSpoutBlock;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.bath.BathWater;
import net.createhotsprings.bath.NoticeBoardBlockEntity;
import net.createhotsprings.bath.NoticeBoardBlock;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.river.RiverDigging;
import net.createhotsprings.river.RiverSprings;
import net.createhotsprings.flow.ChannelEntity;
import net.createhotsprings.flow.ChannelBlock;
import net.createhotsprings.flow.Settling;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.spring.SpringArchetype;
import net.createhotsprings.spring.SpringData;
import net.createhotsprings.spring.SpringRegion;
import net.createhotsprings.spring.SpringSource;
import net.createhotsprings.spring.SpringSources;
import net.createhotsprings.town.TownSurvey;
import net.createhotsprings.well.WellheadBlockEntity;
import net.createhotsprings.spring.WaterTemperature;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.DyeColor;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.slf4j.Logger;

/**
 * Explicit -PdocShots=&lt;file.json&gt; fixture for the documentation screenshots, after Create Frontier Science's of the same name. It opens a
 * fresh flat world (in the spec's {@code "language"}, which build.gradle writes to run/options.txt before the client starts), runs {@code "setup"} commands, puts {@code "springs"} under chunks, then for each entry of {@code "shots"}: runs its
 * commands, places the camera, right-clicks a block, opens a Ponder scene, clicks and types into the open screen, waits and saves
 * {@code run/screenshots/<name>.png}. Never installed by ordinary gameplay. Format: docs/screenshots.md.
 */
public final class DocShots {
    private static final Logger LOG = LogUtils.getLogger();
    private static final String WORLD = "chs-doc-shots";
    private static JsonObject spec;
    private static List<JsonObject> shots;
    private static final List<SoundInstance> waterfalls = new ArrayList<>();
    private static final List<String> entries = new ArrayList<>();
    private static int shot = -1;
    private static int step;
    private static int wait;
    private static int delay;
    private static int ticks;
    private static int frame;
    private static boolean started;
    private static boolean ready;
    private static boolean done;
    /** Points still to be looked at with the use key held down; null lifts it. */
    private static final List<Vec3> PEN = new ArrayList<>();
    /** While a natural pool is being looked for; then the vent found, if any. */
    private static volatile boolean searching;
    private static volatile BlockPos poolVent;
    private static volatile net.createhotsprings.worldgen.AlpinePool.Site lakeSite;

    private DocShots() {
    }

    /** "probe": [{"ticks": 40, "forward": true, "jump": true, "sneak": false, "sprint": false, "pitch": 0}] presses those keys in turn and logs the player's motion each tick. */
    private static JsonArray probe;
    private static int probeTick;
    /** For "measure": the frames drawn since then, and the time the render thread had worked before. */
    private static int paced;
    private static long pacedSince;
    private static long pacedWork;

    private static void probeTick(Minecraft mc) {
        if (probe == null || mc.player == null) {
            return;
        }
        int left = probeTick++;
        JsonObject phase = null;
        for (JsonElement element : probe) {
            var candidate = element.getAsJsonObject();
            if (left < candidate.get("ticks").getAsInt()) {
                phase = candidate;
                break;
            }
            left -= candidate.get("ticks").getAsInt();
        }
        boolean on = phase != null;
        mc.options.keyUp.setDown(on && phase.has("forward") && phase.get("forward").getAsBoolean());
        mc.options.keyJump.setDown(on && phase.has("jump") && phase.get("jump").getAsBoolean());
        mc.options.keyShift.setDown(on && phase.has("sneak") && phase.get("sneak").getAsBoolean());
        mc.options.keySprint.setDown(on && phase.has("sprint") && phase.get("sprint").getAsBoolean());
        if (on && phase.has("pitch")) {
            mc.player.setXRot(phase.get("pitch").getAsFloat());
        }
        if (!on) {
            probe = null;
            return;
        }
        var p = mc.player;
        if (shots.get(shot).has("probeGain")) {
            var range = shots.get(shot).getAsJsonArray("probeGain");
            for (var sound : waterfalls) {
                if (mc.getSoundManager().isActive(sound)) {
                    var at = new Vec3(sound.getX(), sound.getY(), sound.getZ());
                    float gain = SpringAudio.audibility(at, sound instanceof LoopSound loop ? loop.surface() : null);
                    LOG.info("PROBE fall={} y={} gain={} volume={} sprint={}", at.x, at.y, gain, sound.getVolume(), p.isSprinting());
                    if (gain < range.get(0).getAsFloat() || gain > range.get(1).getAsFloat()) {
                        throw new IllegalStateException("Unexpected waterfall gain during motion at " + at);
                    }
                }
            }
        }
        var effects = new StringBuilder();
        p.getActiveEffects().forEach(e -> effects.append(e.getEffect().getRegisteredName()).append(' '));
        LOG.info("PROBE t={} pos=({}, {}, {}) vy={} ground={} fall={} pose={} air={} effects=[{}]", probeTick - 1, String.format("%.2f", p.getX()),
            String.format("%.2f", p.getY()), String.format("%.2f", p.getZ()), String.format("%.3f", p.getDeltaMovement().y), p.onGround(),
            String.format("%.1f", p.fallDistance), p.getPose(), p.getAirSupply(), effects.toString().trim());
    }

    public static void register() {
        String file = System.getProperty("createhotsprings.docShots");
        if (file == null) {
            return;
        }
        try {
            spec = JsonParser.parseString(Files.readString(Path.of(file))).getAsJsonObject();
        } catch (IOException | RuntimeException e) {
            LOG.error("DOC SHOTS: cannot read {}", file, e);
            return;
        }
        shots = new ArrayList<>();
        for (JsonElement element : spec.getAsJsonArray("shots")) {
            shots.add(element.getAsJsonObject());
        }
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(DocShots::client);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(DocShots::server);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderFrameEvent.Post event) -> paced++);
    }

    /** "creativeTab": the ID of a tab; opens the creative inventory on it. "clicks", "scroll" and "keys" then work on the screen. */
    private static void openCreativeTab(Minecraft mc, String id) {
        var tab = net.minecraft.core.registries.BuiltInRegistries.CREATIVE_MODE_TAB.get(ResourceLocation.parse(id));
        var screen = new net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen(mc.player,
            mc.player.connection.enabledFeatures(), false);
        mc.setScreen(screen);
        for (int i = 0; i < net.neoforged.neoforge.common.CreativeModeTabRegistry.getSortedCreativeModeTabs().size() / 10 + 2; i++) {
            if (screen.getCurrentPage().getVisibleTabs().contains(tab)) {
                break;
            }
            // The page button to the right.
            screen.mouseClicked(screen.getGuiLeft() + screen.getXSize() - 10, screen.getGuiTop() - 40, 0);
        }
        try {
            var select = screen.getClass().getDeclaredMethod("selectTab", net.minecraft.world.item.CreativeModeTab.class);
            select.setAccessible(true);
            select.invoke(screen, tab);
        } catch (ReflectiveOperationException e) {
            LOG.error("DOC SHOTS: cannot open creative tab {}", id, e);
        }
    }

    private static void run(Minecraft mc, JsonArray commands) {
        if (commands == null || commands.isEmpty()) {
            return;
        }
        var server = mc.getSingleplayerServer();
        List<String> list = new ArrayList<>();
        for (JsonElement command : commands) {
            list.add(command.getAsString());
        }
        server.execute(() -> {
            var source = server.createCommandSourceStack().withPermission(4).withSuppressedOutput();
            for (String command : list) {
                server.getCommands().performPrefixedCommand(source, command);
            }
        });
    }

    /**
     * "springs": [{"block": [x, z], "archetype": "chloride", "celsius": 68, "yield": 5, "artesian": false, "seed": 1}] puts a spring of that
     * kind under the chunk holding the block, in place of the seed's, so a flat world has one where the shot needs it.
     * "analyzed": [[x, y, z]] posts the spring's analysis sheet on the wellhead there.
     */
    private static void placeSprings(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        var dimension = mc.level.dimension();
        server.execute(() -> {
            var level = server.getLevel(dimension);
            if (spec.has("springs")) {
                for (JsonElement element : spec.getAsJsonArray("springs")) {
                    var entry = element.getAsJsonObject();
                    var block = entry.getAsJsonArray("block");
                    var chunk = new ChunkPos(new BlockPos(block.get(0).getAsInt(), 0, block.get(1).getAsInt()));
                    var archetype = SpringArchetype.valueOf(entry.get("archetype").getAsString().toUpperCase(java.util.Locale.ROOT));
                    var composition = archetype.compose(new XoroshiroRandomSource(entry.has("seed") ? entry.get("seed").getAsLong() : 1L));
                    var data = new SpringData(dimension, chunk.x, chunk.z, (float) (entry.get("celsius").getAsDouble() + 273.15),
                        (float) composition.ph(), composition.constituents());
                    var source = new SpringSource(data, entry.has("yield") ? entry.get("yield").getAsInt() : 5,
                        entry.has("artesian") && entry.get("artesian").getAsBoolean(), SpringRegion.LOWLAND, archetype);
                    SpringSources.get(level).place(chunk, Optional.of(source));
                }
            }
        });
    }

    /** "pours": [{"at": [x, y, z], "from": [x, z], "celsius": 45}] empties a bucket there, of the spring under the chunk of the block "from". */
    private static void pourOnTheGround(Minecraft mc) {
        if (!spec.has("pours")) {
            return;
        }
        var server = mc.getSingleplayerServer();
        var dimension = mc.level.dimension();
        server.execute(() -> {
            var level = server.getLevel(dimension);
            for (JsonElement element : spec.getAsJsonArray("pours")) {
                var entry = element.getAsJsonObject();
                var at = entry.getAsJsonArray("at");
                var from = entry.getAsJsonArray("from");
                var source = SpringSources.get(level).source(new ChunkPos(from.get(0).getAsInt() >> 4, from.get(1).getAsInt() >> 4)).orElseThrow();
                net.createhotsprings.river.StreamSpill.pour(level, new BlockPos(at.get(0).getAsInt(), at.get(1).getAsInt(), at.get(2).getAsInt()),
                    new net.createhotsprings.river.StreamChunk.Reach(entry.get("celsius").getAsDouble() + 273.15, 0, source.data()));
            }
        });
    }

    /**
     * "baths": [{"spout": [x, y, z], "celsius": 41, "amount": 9000, "analyzed": true}] fills the bath of that spout with the water of the
     * spring under the spout's chunk, at that temperature, and posts its analysis. Optional: "water" (mB of plain water then added),
     * "overflow" (mB of spring water poured into the full bath, so that it
     * flows through), "dirt" and "bacteria" (as standing would leave them), "footBath" (true makes it a foot bath) and "yunohana" (that many
     * dissolved at the spout), and "cloud": {"mineral": "iron", "count": 2} (that many yunohana of a kind).
     */
    private static void fillBaths(Minecraft mc) {
        if (!spec.has("baths")) {
            return;
        }
        var server = mc.getSingleplayerServer();
        var dimension = mc.level.dimension();
        server.execute(() -> {
            var level = server.getLevel(dimension);
            for (JsonElement element : spec.getAsJsonArray("baths")) {
                var entry = element.getAsJsonObject();
                var p = entry.getAsJsonArray("spout");
                var pos = new BlockPos(p.get(0).getAsInt(), p.get(1).getAsInt(), p.get(2).getAsInt());
                var source = SpringSources.get(level).source(new ChunkPos(pos));
                if (!(level.getBlockEntity(pos) instanceof BathSpoutBlockEntity spout) || source.isEmpty()) {
                    LOG.error("DOC SHOTS: no bath spout on a spring at {}", pos);
                    continue;
                }
                spout.refreshShape();
                var water = new FluidStack(source.get().fluid().source().get(), entry.get("amount").getAsInt());
                water.set(HSComponents.SPRING.get(), source.get().data());
                water = WaterTemperature.with(water, entry.get("celsius").getAsDouble() + 273.15);
                spout.pour(water.copy(), IFluidHandler.FluidAction.EXECUTE);
                if (entry.has("yuzu")) {
                    for (var fruit : entry.getAsJsonArray("yuzu")) {
                        var point = fruit.getAsJsonArray();
                        if (!spout.floatYuzu(new Vec3(point.get(0).getAsDouble(), pos.getY(), point.get(1).getAsDouble()))) {
                            throw new IllegalStateException("Cannot float yuzu at " + point);
                        }
                    }
                }
                if (entry.has("water")) {
                    var plain = new FluidStack(Fluids.WATER, entry.get("water").getAsInt());
                    spout.pour(WaterTemperature.with(plain, 298.15), IFluidHandler.FluidAction.EXECUTE);
                }
                if (entry.has("overflow")) {
                    spout.pour(water.copyWithAmount(entry.get("overflow").getAsInt()), IFluidHandler.FluidAction.EXECUTE);
                }
                if (entry.has("dirt") || entry.has("bacteria")) {
                    spout.soil(entry.has("dirt") ? entry.get("dirt").getAsDouble() : 0, entry.has("bacteria") ? entry.get("bacteria").getAsDouble() : 0);
                }
                if (entry.has("analyzed") && entry.get("analyzed").getAsBoolean()) {
                    spout.post(source.get().data());
                }
                if (entry.has("footBath") && entry.get("footBath").getAsBoolean()) {
                    spout.setFootBath(true);
                }
                if (entry.has("cloud")) {
                    var cloud = entry.getAsJsonObject("cloud");
                    var mineral = net.createhotsprings.bath.CloudyMineral.valueOf(cloud.get("mineral").getAsString().toUpperCase(java.util.Locale.ROOT));
                    for (int i = 0; i < cloud.get("count").getAsInt(); i++) {
                        LOG.info("DOC SHOTS: {} at {}: {}", mineral, pos, spout.stirIn(mineral));
                    }
                }
                for (int i = 0; entry.has("yunohana") && i < entry.get("yunohana").getAsInt(); i++) {
                    spout.addYunohana();
                }
            }
        });
    }

    /**
     * "troughs": [{"start": [x, y, z], "count": 8, "celsius": 95, "gather": 400}] fills a row of that many flumes, from the one at start along
     * the way it faces, with the water of the spring under the first flume's chunk, each holding the water as the flumes before it passed it on.
     * Optional "gather": buckets of the spring water passed through each flume first, so that yunohana lie on the boards as days of flow would
     * leave them.
     * "boards": [{"pos": [x, y, z], "spring": [x, y, z]}] posts the analysis of the spring under the chunk of "spring" on the notice board.
     */
    private static void fillTroughsAndBoards(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        var dimension = mc.level.dimension();
        server.execute(() -> {
            var level = server.getLevel(dimension);
            if (spec.has("hydrothermalVent")) {
                var base = position(spec.getAsJsonArray("hydrothermalVent"));
                if (!net.createhotsprings.worldgen.HydrothermalVentFeature.placeGroup(level, base, net.minecraft.util.RandomSource.create(101))) {
                    LOG.error("DOC SHOTS: invalid vent site at {}", base);
                }
            }
            if (spec.has("troughs")) {
                for (JsonElement element : spec.getAsJsonArray("troughs")) {
                    var entry = element.getAsJsonObject();
                    var pos = position(entry.getAsJsonArray("start"));
                    var source = SpringSources.get(level).source(new ChunkPos(pos));
                    if (source.isEmpty()) {
                        LOG.error("DOC SHOTS: no spring under the flumes at {}", pos);
                        continue;
                    }
                    var water = new FluidStack(source.get().fluid().source().get(), 500);
                    water.set(HSComponents.SPRING.get(), source.get().data());
                    water = WaterTemperature.with(water, entry.get("celsius").getAsDouble() + 273.15);
                    int gather = entry.has("gather") ? entry.get("gather").getAsInt() : 0;
                    for (int i = 0; i < entry.get("count").getAsInt(); i++) {
                        if (!(level.getBlockEntity(pos) instanceof ChannelEntity flume)) {
                            LOG.error("DOC SHOTS: no flume at {}", pos);
                            break;
                        }
                        var pass = Settling.pass(water);
                        flume.settle(pass.left(), gather);
                        water = pass.water();
                        flume.fill(water.copy(), 0, false);
                        pos = pos.relative(flume.facing());
                    }
                }
            }
            if (spec.has("boards")) {
                for (JsonElement element : spec.getAsJsonArray("boards")) {
                    var entry = element.getAsJsonObject();
                    var pos = position(entry.getAsJsonArray("pos"));
                    var source = SpringSources.get(level).source(new ChunkPos(position(entry.getAsJsonArray("spring"))));
                    boolean large = entry.has("large") && entry.get("large").getAsBoolean();
                    boolean portrait = entry.has("portrait") && entry.get("portrait").getAsBoolean();
                    if (large || portrait) {
                        var state = net.createhotsprings.registry.HSBlocks.NOTICE_BOARD.get().defaultBlockState()
                            .setValue(NoticeBoardBlock.FACING, Direction.SOUTH);
                        var first = portrait ? (large ? NoticeBoardBlock.Part.TALL_0 : NoticeBoardBlock.Part.PORTRAIT_0)
                            : NoticeBoardBlock.Part.BIG_0;
                        for (int row = 0; row < first.height(); row++) {
                            for (int col = 0; col < first.width(); col++) {
                                level.setBlock(pos.offset(col, row, 0), state.setValue(NoticeBoardBlock.PART, first.at(col, row)), 18);
                            }
                        }
                    }
                    if (level.getBlockEntity(pos) instanceof NoticeBoardBlockEntity board && source.isPresent()) {
                        if (entry.has("reportCelsius")) {
                            board.setReport(new net.createhotsprings.item.SpringWaterReading(
                                entry.get("reportCelsius").getAsDouble() + 273.15, source.get().data()));
                            if (entry.has("ink")) {
                                board.setInk(DyeColor.byName(entry.get("ink").getAsString(), DyeColor.BLACK));
                            }
                            if (entry.has("background")) {
                                var id = net.minecraft.resources.ResourceLocation.parse(entry.get("background").getAsString());
                                board.setBackground(net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(id).defaultBlockState());
                            }
                        } else {
                            board.post(source.get().data());
                        }
                        board.look();
                    } else {
                        LOG.error("DOC SHOTS: no notice board at {} or no spring", pos);
                    }
                }
            }
        });
    }

    /**
     * "kawayu": [{"at": [x, z], "radius": 14, "celsius": 62, "salt": 1, "seed": 1, "archetype": "simple"}] lays hot ground under the flat world.
     * "digKawayu": [[x, y, z]] in a shot digs those holes as a player would.
     */
    private static void placeKawayu(Minecraft mc) {
        if (!spec.has("kawayu")) {
            return;
        }
        var server = mc.getSingleplayerServer();
        server.execute(() -> {
            for (JsonElement element : spec.getAsJsonArray("kawayu")) {
                var entry = element.getAsJsonObject();
                int x = entry.getAsJsonArray("at").get(0).getAsInt();
                int z = entry.getAsJsonArray("at").get(1).getAsInt();
                var archetype = SpringArchetype.valueOf(entry.get("archetype").getAsString().toUpperCase(java.util.Locale.ROOT));
                var composition = archetype.compose(new XoroshiroRandomSource(entry.get("seed").getAsLong()));
                var data = new SpringData(server.overworld().dimension(), x >> 4, z >> 4, (float) (entry.get("celsius").getAsDouble() + 273.15),
                    (float) composition.ph(), composition.constituents());
                var field = new RiverSprings.Field(x, z, entry.get("radius").getAsInt(), entry.get("salt").getAsLong(), data);
                RiverSprings.place(server.overworld(), field);
            }
        });
    }

    private static void digKawayu(Minecraft mc, JsonArray holes) {
        var server = mc.getSingleplayerServer();
        server.execute(() -> {
            for (var hole : holes) {
                var pos = position(hole.getAsJsonArray());
                server.overworld().setBlockAndUpdate(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
                if (!RiverDigging.dig(server.overworld(), pos)) {
                    LOG.warn("DOC SHOTS: no hot water at {}", pos);
                }
            }
        });
    }

    /**
     * "findKawayu": {"radius": 12, "skip": 0, "ring": true} looks for hot ground by a river in a normal world, cell by cell from the spawn or
     * from the cell "from": [x, z], and logs all it finds. "cave": true asks for that in sea caves instead. Shots then place the camera with
     * "kawayuCamera": [dx, up, dz], from its middle at the water's surface, looking back at it.
     */
    private static void findKawayu(Minecraft mc) {
        if (!spec.has("findKawayu")) {
            return;
        }
        var find = spec.getAsJsonObject("findKawayu");
        int radius = find.get("radius").getAsInt();
        searching = true;
        var server = mc.getSingleplayerServer();
        server.execute(() -> {
            try {
                var level = server.overworld();
                int skip = find.has("skip") ? find.get("skip").getAsInt() : 0;
                boolean cave = find.has("cave") && find.get("cave").getAsBoolean();
                var from = find.getAsJsonArray("from");
                int fromX = from == null ? 0 : from.get(0).getAsInt();
                int fromZ = from == null ? 0 : from.get(1).getAsInt();
                int found = 0;
                int cells = 0;
                for (int ring = 0; ring <= radius; ring++) {
                    for (int x = -ring; x <= ring; x++) {
                        for (int z = -ring; z <= ring; z++) {
                            if (Math.max(Math.abs(x), Math.abs(z)) != ring) {
                                continue;
                            }
                            cells++;
                            var field = cave ? RiverSprings.cave(level, fromX + x, fromZ + z) : RiverSprings.cell(level, fromX + x, fromZ + z);
                            if (field.isEmpty()) {
                                continue;
                            }
                            found++;
                            if (poolVent != null) {
                                continue;
                            }
                            var at = field.get();
                            level.getChunk(at.x() >> 4, at.z() >> 4);
                            int hot = 0;
                            for (var pos : BlockPos.betweenClosed(at.x() - at.radius(), level.getSeaLevel() - 9, at.z() - at.radius(),
                                at.x() + at.radius(), level.getSeaLevel(), at.z() + at.radius())) {
                                hot += level.getBlockState(pos).is(HSBlocks.HOT_SPRING_GRAVEL.get()) ? 1 : 0;
                            }
                            BlockPos stones = null;
                            for (var pos : BlockPos.betweenClosed((at.x() >> 4) * 16, level.getSeaLevel() - 1, (at.z() >> 4) * 16,
                                (at.x() >> 4) * 16 + 15, level.getSeaLevel() - 1, (at.z() >> 4) * 16 + 15)) {
                                var state = level.getBlockState(pos);
                                if (stones == null && (state.is(net.minecraft.world.level.block.Blocks.COBBLESTONE)
                                    || state.is(net.minecraft.world.level.block.Blocks.MOSSY_COBBLESTONE))) {
                                    stones = pos.immutable();
                                }
                            }
                            LOG.info("DOC SHOTS: kawayu at {} {} radius {}, {} °C, biome {}, {} open seeps, ring {}", at.x(), at.z(), at.radius(),
                                Math.round(at.spring().sourceKelvin() - 273.15), level.getBiome(new BlockPos(at.x(), level.getSeaLevel(), at.z())).unwrapKey(), hot, stones);
                            if (find.has("ring") && find.get("ring").getAsBoolean() && stones == null || skip-- > 0) {
                                continue;
                            }
                            poolVent = new BlockPos(stones == null ? at.x() : stones.getX() + 2, level.getSeaLevel() - 1, stones == null ? at.z() : stones.getZ());
                        }
                    }
                }
                LOG.info("DOC SHOTS: {} patches of hot ground in {} cells", found, cells);
            } finally {
                searching = false;
            }
        });
    }

    private static Optional<double[]> kawayuCamera(JsonArray offset) {
        if (poolVent == null) {
            return Optional.empty();
        }
        double dx = offset.get(0).getAsDouble();
        double up = offset.get(1).getAsDouble();
        double dz = offset.get(2).getAsDouble();
        return Optional.of(new double[] {poolVent.getX() + 0.5 + dx, poolVent.getY() + 1 + up, poolVent.getZ() + 0.5 + dz,
            Math.toDegrees(Math.atan2(dx, -dz)), Math.toDegrees(Math.atan2(up + 1.62, Math.hypot(dx, dz)))});
    }

    /**
     * "findPool": {"radius": 96, "regions": ["peaks"]} looks for a natural pool the world generator dug, nearest the spawn first, in a chunk
     * whose spring wells up at the surface and whose region is listed. Shots then place the camera with "poolCamera": [forward, up, right, lookY]
     * from the middle of the pool in the vent's frame (forward is the way the vent faces), looking at the vent. Only for a normal world ("normalWorld": true).
     */
    private static void findPool(Minecraft mc) {
        if (!spec.has("findPool")) {
            return;
        }
        var find = spec.getAsJsonObject("findPool");
        boolean large = find.has("large") && find.get("large").getAsBoolean();
        var center = find.getAsJsonArray("center");
        int cx = center == null ? 0 : center.get(0).getAsInt();
        int cz = center == null ? 0 : center.get(1).getAsInt();
        int radius = find.has("radius") ? find.get("radius").getAsInt() : 64;
        var regions = new java.util.HashSet<String>();
        if (find.has("regions")) {
            find.getAsJsonArray("regions").forEach(region -> regions.add(region.getAsString()));
        }
        searching = true;
        var server = mc.getSingleplayerServer();
        server.execute(() -> {
            try {
                var level = server.overworld();
                if (find.has("cloudyRivers")) {
                    findCloudyRivers(level, find.get("cloudyRivers").getAsInt());
                }
                if (find.has("river")) {
                    findRiver(level, find.getAsJsonArray("river"));
                    return;
                }
                if (find.has("cold")) {
                    findColdSprings(level, cx, cz, radius, find.get("cold").getAsInt());
                    return;
                }
                if (find.has("alpine") && find.get("alpine").getAsBoolean()) {
                    for (int ring = 0; ring <= radius; ring++) {
                        if (ring % 5 == 0) {
                            LOG.info("DOC SHOTS: checking alpine ring {}", ring);
                        }
                        for (int dx = -ring; dx <= ring; dx++) {
                            for (int dz = -ring; dz <= ring; dz++) {
                                if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
                                var site = net.createhotsprings.worldgen.AlpinePool.site(level, cx + dx, cz + dz);
                                if (site.isEmpty()) continue;
                                var lake = site.get();
                                if (find.has("summit") && find.get("summit").getAsBoolean() && !lake.summit()
                                    || find.has("kind") && !find.get("kind").getAsString().equals(lake.kind().id())) {
                                    continue;
                                }
                                LOG.info("DOC SHOTS: summit {}, tectonic {}, biome {}", lake.summit(), SpringSources.tectonic(level.registryAccess()), level.getBiome(lake.centre()).unwrapKey());
                                LOG.info("DOC SHOTS: alpine site grid {},{} {}, source K {}", cx + dx, cz + dz, lake,
                                    net.createhotsprings.worldgen.AlpinePool.source(level, lake).map(source -> source.data().sourceKelvin()));
                                lakeSite = lake;
                                poolVent = lake.centre();
                                return;
                            }
                        }
                    }
                    LOG.warn("DOC SHOTS: no alpine site");
                    return;
                }
                var sources = SpringSources.get(level);
                int candidates = 0;
                var counts = new java.util.TreeMap<String, Integer>();
                for (int ring = 0; ring <= radius && poolVent == null; ring++) {
                    for (int dx = -ring; dx <= ring && poolVent == null; dx++) {
                        for (int dz = -ring; dz <= ring && poolVent == null; dz++) {
                            if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) {
                                continue;
                            }
                            var chunk = new ChunkPos(cx + dx, cz + dz);
                            if (large && net.createhotsprings.worldgen.AlpinePool.covering(level, chunk).isPresent()) continue;
                            if (large && !net.createhotsprings.worldgen.MountainPool.largeCandidate(chunk, level.getSeed())) {
                                continue;
                            }
                            var source = sources.source(chunk);
                            if (source.isPresent()) {
                                counts.merge(source.get().region().id() + (source.get().exposed() ? "+pool" : ""), 1, Integer::sum);
                            }
                            if (source.isEmpty() || !source.get().exposed() || !regions.isEmpty() && !regions.contains(source.get().region().id())) {
                                continue;
                            }
                            candidates++;
                            var loaded = level.getChunk(chunk.x, chunk.z);
                            for (var pos : BlockPos.betweenClosed(chunk.getMinBlockX(), level.getMinBuildHeight(), chunk.getMinBlockZ(),
                                chunk.getMaxBlockX(), level.getMaxBuildHeight() - 1, chunk.getMaxBlockZ())) {
                                if (loaded.getBlockState(pos).getBlock() instanceof net.createhotsprings.bath.SpringVentBlock) {
                                    if (large) {
                                        var shape = net.createhotsprings.bath.BathShape.find(level, pos,
                                            loaded.getBlockState(pos).getValue(BathSpoutBlock.FACING));
                                        if (!shape.whole() || shape.columns().size() < 90) {
                                            continue;
                                        }
                                        LOG.info("DOC SHOTS: large basin {} columns", shape.columns().size());
                                    }
                                    var bottom = pos.below();
                                    while (bottom.getY() > level.getMinBuildHeight() && loaded.getBlockState(bottom).is(HSBlocks.SPRING_COLUMN.get())) {
                                        bottom = bottom.below();
                                    }
                                    LOG.info("DOC SHOTS: shaft depth {}, bottom {}", pos.getY() - bottom.getY() - 1, loaded.getBlockState(bottom));
                                    poolVent = pos.immutable();
                                    LOG.info("DOC SHOTS: biome {}, Tectonic terrain {}",
                                        level.getBiome(poolVent).unwrapKey(), SpringSources.tectonic(level.registryAccess()));
                                    LOG.info("DOC SHOTS: natural pool at {} in {} ({} °C)", poolVent, source.get().region().id(),
                                        Math.round(source.get().data().sourceKelvin() - 273.15));
                                    break;
                                }
                            }
                        }
                    }
                }
                LOG.info("DOC SHOTS: {} candidate chunks looked at; springs by region {}", candidates, counts);
                if (poolVent == null) {
                    LOG.warn("DOC SHOTS: no natural pool within {} chunks", radius);
                }
            } finally {
                searching = false;
            }
        });
    }

    /** "findPool": {"cold": 3, ...} looks for the cold springs in mountainsides nearest the centre, logs that many of them and keeps the last. */
    private static void findColdSprings(net.minecraft.server.level.ServerLevel level, int cx, int cz, int radius, int wanted) {
        int candidates = 0;
        int searched = 0;
        int found = 0;
        double chance = net.createhotsprings.config.HSConfig.mountainColdChance();
        for (int ring = 0; ring <= radius && found < wanted; ring++) {
            for (int dx = -ring; dx <= ring && found < wanted; dx++) {
                for (int dz = -ring; dz <= ring && found < wanted; dz++) {
                    var chunk = new ChunkPos(cx + dx, cz + dz);
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring
                        || !net.createhotsprings.spring.SpringGenerator.mountainColdCandidate(level.getSeed(), chunk, chance)) {
                        continue;
                    }
                    candidates++;
                    if (!net.createhotsprings.worldgen.MountainPool.mountain(SpringSources.get(level).region(chunk))) {
                        continue;
                    }
                    searched++;
                    // Those of a chunk that does not tick yet are still pending, so their places are asked for.
                    var places = ChunkPos.rangeClosed(chunk, 1).flatMap(near -> level.getChunk(near.x, near.z).getBlockEntitiesPos().stream()).toList();
                    for (var place : places) {
                        var state = level.getBlockState(place);
                        if (state.is(HSBlocks.COLD_SPRING.get())) {
                            found++;
                            poolVent = place;
                            LOG.info("DOC SHOTS: cold spring at {} facing {} in {}, {} °C", place, state.getValue(BathSpoutBlock.FACING),
                                level.getBiome(place).unwrapKey(), net.createhotsprings.flow.ColdSpring.source(level, place).sourceKelvin() - 273.15);
                        }
                    }
                }
            }
        }
        LOG.info("DOC SHOTS: {} cold springs in {} mountain chunks of {} candidates", found, searched, candidates);
    }

    /**
     * "caveCamera": the nearest cave spring to the player with at least "columns" of water, seen from the point over its shore, "heights" above
     * the water, from which most of the water and of the roof is in sight.
     */
    private static Optional<double[]> caveCamera(Minecraft mc, JsonObject ask) {
        int least = ask.has("columns") ? ask.get("columns").getAsInt() : 1;
        double low = ask.has("low") ? ask.get("low").getAsDouble() : 2;
        double high = ask.has("high") ? ask.get("high").getAsDouble() : 5;
        var server = mc.getSingleplayerServer();
        return server.submit(() -> {
            var level = server.overworld();
            var player = server.getPlayerList().getPlayers().getFirst();
            BathSpoutBlockEntity found = null;
            for (int x = -8; x <= 8; x++) {
                for (int z = -8; z <= 8; z++) {
                    var chunk = level.getChunkSource().getChunkNow(player.chunkPosition().x + x, player.chunkPosition().z + z);
                    if (chunk == null) {
                        continue;
                    }
                    for (var entity : chunk.getBlockEntities().values()) {
                        if (entity instanceof BathSpoutBlockEntity bath && bath.underground() && bath.shape().columns().size() >= least
                            && (found == null || bath.getBlockPos().distSqr(player.blockPosition()) < found.getBlockPos().distSqr(player.blockPosition()))) {
                            found = bath;
                        }
                    }
                }
            }
            if (found == null) {
                LOG.warn("DOC SHOTS: no cave spring near {}", player.blockPosition());
                return Optional.<double[]>empty();
            }
            var columns = found.shape().columns();
            var middle = Vec3.ZERO;
            for (var column : columns) {
                middle = middle.add(column.getCenter().scale(1.0 / columns.size()));
            }
            double[] best = null;
            double bestScore = -1;
            int reach = 5;
            for (var around : columns) {
                if (Math.floorMod(around.hashCode(), Math.max(1, columns.size() / 90)) != 0) {
                    continue;
                }
                for (double height = low; height <= high; height += 1) {
                    for (var side : Direction.Plane.HORIZONTAL) {
                        var eye = around.relative(side, columns.size() > 60 ? 0 : reach - 2).getCenter().add(0, height, 0);
                        if (!level.getBlockState(BlockPos.containing(eye)).isAir() || !level.getBlockState(BlockPos.containing(eye).above()).isAir()) {
                            continue;
                        }
                        double score = 0;
                        for (int i = 0; i < 80; i++) {
                            var target = columns.get(i * columns.size() / 80).getCenter().add(0, .7 + (i % 3 == 0 ? 6 : 0), 0);
                            var look = middle.subtract(eye).multiply(1, 0, 1).normalize();
                            var line = target.subtract(eye);
                            if (line.multiply(1, 0, 1).normalize().dot(look) < .72 || line.length() < 3) {
                                continue;
                            }
                            var hit = level.clip(new net.minecraft.world.level.ClipContext(eye, target, net.minecraft.world.level.ClipContext.Block.VISUAL,
                                net.minecraft.world.level.ClipContext.Fluid.NONE, player));
                            if (hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS || i % 3 == 0 && hit.getLocation().distanceTo(eye) > 8) {
                                score += Math.min(12, line.length());
                            }
                        }
                        if (score > bestScore) {
                            bestScore = score;
                            var look = middle.add(0, columns.size() > 60 ? 2 : .5, 0).subtract(eye);
                            best = new double[] {eye.x, eye.y - 1.62, eye.z, Math.toDegrees(Math.atan2(-look.x, look.z)),
                                -Math.toDegrees(Math.atan2(look.y, look.horizontalDistance()))};
                        }
                    }
                }
            }
            LOG.info("DOC SHOTS: cave spring {} {} columns, {} °C, {}, camera {}", found.getBlockPos(), columns.size(), found.water().kelvin() - 273.15,
                found.origin(), java.util.Arrays.toString(best));
            return Optional.ofNullable(best);
        }).join();
    }

    /**
     * "findPool": {"river": [x, z]} works out the hot rivers of that square of {@link net.createhotsprings.river.HotRivers#REGION_CHUNKS} chunks
     * and logs their courses, so that a shot can name places along them.
     */
    private static void findRiver(net.minecraft.server.level.ServerLevel level, JsonArray square) {
        long started = System.nanoTime();
        var plan = net.createhotsprings.river.HotRivers.region(level, square.get(0).getAsInt(), square.get(1).getAsInt());
        LOG.info("DOC SHOTS: {} hot rivers, {} ms", plan.rivers().size(), (System.nanoTime() - started) / 1000000);
        for (var river : plan.rivers()) {
            var course = river.course();
            LOG.info("DOC SHOTS: river from {} (lake {}), {} blocks to {}, joins {} at {}, sea {}, highest fall {}", river.head().centre(),
                river.head().lake().isPresent(), course.size(), course.getLast(), river.joins(), river.joinsAt(), river.sea(), river.highestFall());
            var line = new StringBuilder();
            for (int i = 0; i < course.size(); i++) {
                var reach = plan.reaches().get(river.reaches().get(i));
                int drop = i == 0 ? 0 : course.get(i - 1).getY() - course.get(i).getY();
                if (drop >= 3 || i % 20 == 0) {
                    line.append(String.format(java.util.Locale.ROOT, " %d:(%s)%s %.1fC %08X", i, course.get(i).toShortString(), drop >= 3 ? " fall " + drop : "",
                        reach.kelvin() - 273.15, net.createhotsprings.bath.BathWaterColor.of(reach.water(), net.createhotsprings.bath.BathHygiene.Quality.FRESH)));
                }
            }
            LOG.info("DOC SHOTS: course{}", line);
        }
        if (!plan.rivers().isEmpty()) {
            poolVent = plan.rivers().getFirst().head().centre();
        }
    }

    /** "findPool": {"cloudyRivers": 6, ...} logs the rivers of cloudy water within that many squares of the middle of the world. */
    private static void findCloudyRivers(net.minecraft.server.level.ServerLevel level, int radius) {
        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                var plan = net.createhotsprings.river.HotRivers.region(level, x, z);
                for (var river : plan.rivers()) {
                    int color = BathWaterColor.of(plan.reaches().get(river.reaches().getFirst()).water(), BathHygiene.Quality.FRESH);
                    if (color >>> 24 > 0x99) {
                        LOG.info("DOC SHOTS: cloudy river {} in {},{} from {} over {} to {}", Integer.toHexString(color), x, z, river.course().getFirst(),
                            river.course().get(river.course().size() / 2), river.course().getLast());
                    }
                }
            }
        }
    }

    /** The camera for a shot of the pool found: placed from the middle of the pool, looking at the vent. */
    private static Optional<double[]> poolCamera(Minecraft mc, JsonArray offset) {
        var vent = poolVent;
        if (vent == null || mc.level == null) {
            return Optional.empty();
        }
        if (spec.getAsJsonObject("findPool").has("alpine") && spec.getAsJsonObject("findPool").get("alpine").getAsBoolean()) {
            return Optional.of(new double[] {vent.getX() + offset.get(0).getAsDouble(), vent.getY() + offset.get(1).getAsDouble(),
                vent.getZ() + offset.get(2).getAsDouble(), offset.get(3).getAsDouble(), offset.get(4).getAsDouble()});
        }
        var facing = mc.level.getBlockState(vent).getOptionalValue(BathSpoutBlock.FACING).orElse(Direction.NORTH);
        var centre = vent.relative(facing, 2);
        // The offset runs in the vent's own frame: forward is the way it faces (across the pool), then up, then to its right.
        double forward = offset.get(0).getAsDouble();
        double right = offset.get(2).getAsDouble();
        var side = facing.getClockWise();
        double x = centre.getX() + 0.5 + facing.getStepX() * forward + side.getStepX() * right;
        double y = centre.getY() + offset.get(1).getAsDouble();
        double z = centre.getZ() + 0.5 + facing.getStepZ() * forward + side.getStepZ() * right;
        double lookY = offset.size() > 3 ? offset.get(3).getAsDouble() : 0.5;
        double tx = vent.getX() + 0.5 - x;
        double ty = vent.getY() + lookY - (y + 1.62);
        double tz = vent.getZ() + 0.5 - z;
        float yaw = (float) Math.toDegrees(Math.atan2(-tx, tz));
        float pitch = (float) -Math.toDegrees(Math.atan2(ty, Math.sqrt(tx * tx + tz * tz)));
        return Optional.of(new double[] {x, y, z, yaw, pitch});
    }

    /** "fallReport": 4 logs the falling water in that many chunks around the player, and which of it is drawn as a fall and which as blocks. */
    private static void fallReport(Minecraft mc, int radius) {
        var level = mc.level;
        var middle = mc.player.chunkPosition();
        var counts = new java.util.TreeMap<String, Integer>();
        var cursor = new BlockPos.MutableBlockPos();
        for (int x = (middle.x - radius) * 16; x < (middle.x + radius + 1) * 16; x++) {
            for (int z = (middle.z - radius) * 16; z < (middle.z + radius + 1) * 16; z++) {
                for (int y = level.getMaxBuildHeight() - 1; y > level.getMinBuildHeight(); y--) {
                    if (!OrdinaryFalls.falling(level.getBlockState(cursor.set(x, y, z)))) {
                        continue;
                    }
                    int from = y;
                    while (OrdinaryFalls.falling(level.getBlockState(cursor.set(x, y, z)))) {
                        y--;
                    }
                    var top = level.getFluidState(cursor.set(x, from + 1, z));
                    var line = (OrdinaryFalls.measure(level, new BlockPos(x, from + 1, z)) != null ? "fall" : "blocks") + ", " + (from - y > 1 ? "2 or more" : "1")
                        + " high, under " + (top.isSource() ? "a source" : top.isEmpty() ? "nothing" : "running water");
                    counts.merge(line, 1, Integer::sum);
                    if (from - y > 1) {
                        var around = new StringBuilder();
                        for (var side : Direction.Plane.HORIZONTAL) {
                            var edge = new BlockPos(x, from + 1, z).relative(side);
                            var water = level.getFluidState(edge);
                            var below = level.getFluidState(edge.below());
                            around.append(side.getName().charAt(0)).append(water.getAmount()).append(water.isSource() ? "s" : OrdinaryFalls.falling(level.getBlockState(edge)) ? "f" : "")
                                .append('/').append(below.getAmount()).append(below.isSource() ? "s" : OrdinaryFalls.falling(level.getBlockState(edge.below())) ? "f" : "").append(' ');
                        }
                        LOG.info("DOC SHOTS: falling water at {} {} {}, {} high, {}, top {}, beside {}", x, from, z, from - y, line, top.getAmount(), around);
                    }
                }
            }
        }
        LOG.info("DOC SHOTS: falling water {}", counts);
    }

    private static BlockPos position(JsonArray p) {
        return new BlockPos(p.get(0).getAsInt(), p.get(1).getAsInt(), p.get(2).getAsInt());
    }

    /** A view given in the cells of a town building, [name, which one, x, y, z, yaw, pitch], turned with the building. */
    private static Optional<double[]> townCamera(Minecraft mc, JsonArray c) {
        var world = mc.getSingleplayerServer().overworld();
        var start = TownSurvey.find(world, position(spec.getAsJsonArray("naturalTown")));
        if (start.isEmpty()) {
            LOG.warn("DOC SHOTS: no town at {}", spec.get("naturalTown"));
            return Optional.empty();
        }
        var found = TownSurvey.buildings(start.get()).stream().filter(placed -> placed.building().name().equals(c.get(0).getAsString()))
            .skip(c.get(1).getAsInt()).findFirst();
        if (found.isEmpty()) {
            LOG.warn("DOC SHOTS: the town has no {} {}", c.get(0), c.get(1));
            return Optional.empty();
        }
        var placed = found.get();
        var turned = net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.transform(
            new net.minecraft.world.phys.Vec3(c.get(2).getAsDouble(), c.get(3).getAsDouble(), c.get(4).getAsDouble()),
            net.minecraft.world.level.block.Mirror.NONE, placed.rotation(), BlockPos.ZERO);
        double yaw = c.get(5).getAsDouble() + placed.rotation().ordinal() * 90;
        return Optional.of(new double[] {placed.origin().getX() + turned.x, placed.origin().getY() + turned.y, placed.origin().getZ() + turned.z,
            yaw, c.get(6).getAsDouble()});
    }

    /** Posts the analyses once the setup has placed the wellheads. */
    private static void postAnalyses(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        var dimension = mc.level.dimension();
        server.execute(() -> {
            var level = server.getLevel(dimension);
            if (spec.has("analyzed")) {
                for (JsonElement element : spec.getAsJsonArray("analyzed")) {
                    var p = element.getAsJsonArray();
                    var pos = new BlockPos(p.get(0).getAsInt(), p.get(1).getAsInt(), p.get(2).getAsInt());
                    if (level.getBlockEntity(pos) instanceof WellheadBlockEntity wellhead) {
                        wellhead.setAnalyzed(true);
                    } else {
                        LOG.error("DOC SHOTS: no wellhead at {}", pos);
                    }
                }
            }
        });
    }

    /** "handPump": [[x, y, z]] works the wellhead there like a well handle on top of it, one stroke every 10 ticks, once the setup has run. */
    private static void pump(Minecraft mc) {
        if (!spec.has("handPump") || ticks % WellheadBlockEntity.STROKE_TICKS != 0 || mc.level == null) {
            return;
        }
        var server = mc.getSingleplayerServer();
        var dimension = mc.level.dimension();
        server.execute(() -> {
            var level = server.getLevel(dimension);
            for (JsonElement element : spec.getAsJsonArray("handPump")) {
                if (level.getBlockEntity(position(element.getAsJsonArray())) instanceof WellheadBlockEntity wellhead) {
                    wellhead.handPump(net.minecraft.core.Direction.UP);
                }
            }
        });
    }

    /** "nozzles": [{"pos": [x, y, z], "celsius": 55}] keeps a shower spout or bath outlet there topped up with the spring water of its chunk; with a "side", the open end of a Create pipe there. */
    private static void nozzles(net.minecraft.server.level.ServerLevel level) {
        if (!spec.has("nozzles")) {
            return;
        }
        for (JsonElement element : spec.getAsJsonArray("nozzles")) {
            var entry = element.getAsJsonObject();
            var pos = position(entry.getAsJsonArray("pos"));
            var source = SpringSources.get(level).source(new ChunkPos(pos));
            if (source.isEmpty()) {
                continue;
            }
            if (entry.has("side")) {
                var falling = new FluidStack(source.get().fluid().source().get(), 80);
                falling.set(HSComponents.SPRING.get(), source.get().data());
                PipeFlow.keep(level, pos, net.minecraft.core.Direction.byName(entry.get("side").getAsString()),
                    WaterTemperature.with(falling, entry.get("celsius").getAsDouble() + 273.15));
                continue;
            }
            if (!(level.getBlockEntity(pos) instanceof net.createhotsprings.flow.NozzleEntity nozzle)) {
                continue;
            }
            var water = new FluidStack(source.get().fluid().source().get(), nozzle.kind().capacity());
            water.set(HSComponents.SPRING.get(), source.get().data());
            nozzle.fill(WaterTemperature.with(water, entry.get("celsius").getAsDouble() + 273.15), false);
        }
    }

    /** Where the camera is, and whether the spills run yet: set by the client, read by the server. */
    private static volatile net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> watched;
    private static volatile boolean pouring;

    /** Water that must keep coming is poured in the server's own ticks: a client held back by a heavy shader pack ticks too seldom to keep it running. */
    private static void server(ServerTickEvent.Post event) {
        var dimension = watched;
        if (done || dimension == null || event.getServer().getTickCount() % 5 != 0) {
            return;
        }
        var level = event.getServer().getLevel(dimension);
        if (level == null) {
            return;
        }
        nozzles(level);
        if (pouring) {
            spills(level);
        }
    }


    /** "spills": [{"spout": [x, y, z], "celsius": 41, "amount": 40}] keeps pouring into a brimful bath (or a flume at that place), so that the surplus keeps running over its rim. */
    private static void spills(net.minecraft.server.level.ServerLevel level) {
        if (!spec.has("spills")) {
            return;
        }
        for (JsonElement element : spec.getAsJsonArray("spills")) {
            var entry = element.getAsJsonObject();
            var pos = position(entry.getAsJsonArray("spout"));
            var source = SpringSources.get(level).source(new ChunkPos(pos));
            if (source.isEmpty()) {
                continue;
            }
            var water = new FluidStack(source.get().fluid().source().get(), entry.get("amount").getAsInt());
            water.set(HSComponents.SPRING.get(), source.get().data());
            water = WaterTemperature.with(water, entry.get("celsius").getAsDouble() + 273.15);
            if (level.getBlockEntity(pos) instanceof BathSpoutBlockEntity spout) {
                spout.pour(water, IFluidHandler.FluidAction.EXECUTE);
            } else if (level.getBlockEntity(pos) instanceof net.createhotsprings.flow.ChannelEntity flume) {
                flume.fill(water, 0, false);
            }
        }
    }

    private static void client(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (done) {
            return;
        }
        pump(mc);
        watched = mc.level == null ? null : mc.level.dimension();
        pouring = shot >= 0 || !spec.has("spillAfterFill");
        if (++ticks % 200 == 0) {
            LOG.info("DOC SHOTS: tick {}, screen {}, level {}", ticks, mc.screen == null ? "none" : mc.screen.getClass().getName(), mc.level != null);
        }
        if (mc.screen instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen) {
            mc.options.onboardAccessibility = false;
            mc.options.save();
            mc.setScreen(new TitleScreen());
            return;
        }
        if (mc.level == null) {
            if (!started && mc.screen instanceof TitleScreen && ++wait > 40) {
                started = true;
                wait = 0;
                mc.options.hideGui = false;
                // A fresh world every run, so the last run's blocks are not in the next.
                var old = mc.getLevelSource().getBaseDir().resolve(WORLD);
                if (Files.exists(old)) {
                    try (var paths = Files.walk(old)) {
                        paths.sorted(java.util.Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
                    } catch (IOException e) {
                        LOG.error("DOC SHOTS: cannot delete the old world", e);
                    }
                }
                var settings = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT);
                // A normal world when the shots need the world generator's work, such as a natural pool.
                boolean normal = spec.has("normalWorld") && spec.get("normalWorld").getAsBoolean();
                long seed = spec.has("seed") ? spec.get("seed").getAsLong() : 1L;
                var preset = normal ? WorldPresets.NORMAL : WorldPresets.FLAT;
                mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(seed, spec.has("naturalTown"), false),
                    access -> access.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(preset).value().createWorldDimensions(),
                    mc.screen);
            }
            return;
        }
        if (mc.player == null || mc.getSingleplayerServer() == null) {
            return;
        }
        probeTick(mc);
        wait++;
        if (!ready) {
            if (wait < 60) {
                return;
            }
            ready = true;
            wait = 0;
            mc.options.hideGui = true;
            if (shots.stream().anyMatch(s -> s.has("waterfallX"))) {
                var fall = CreateHotSprings.id("falling_water");
                mc.getSoundManager().addListener((sound, sounds, range) -> {
                    if (sound.getLocation().equals(fall)) {
                        waterfalls.add(sound);
                    }
                });
            }
            if (shots.stream().anyMatch(s -> s.has("entrySounds"))) {
                mc.getSoundManager().addListener((sound, sounds, range) -> {
                    var id = sound.getLocation();
                    if (id.getNamespace().equals(CreateHotSprings.MOD_ID) && id.getPath().startsWith("spring_")) {
                        LOG.info("DOC SHOTS: {} at {} volume={} pitch={}", id, sound.getY(), sound.getVolume(), sound.getPitch());
                        entries.add(id.getPath());
                    }
                });
            }
            // "naturalWater": ordinary water as this mod can draw it. The setting itself is left alone.
            if (spec.has("naturalWater")) {
                WaterLook.set(spec.get("naturalWater").getAsBoolean());
            }
            var setup = new JsonArray();
            for (String rule : List.of("doDaylightCycle false", "doWeatherCycle false", "doMobSpawning false", "sendCommandFeedback false",
                "announceAdvancements false", "doImmediateRespawn true")) {
                setup.add("gamerule " + rule);
            }
            setup.add("gamemode creative @a");
            setup.add("time set 6000");
            setup.add("weather clear");
            if (spec.has("setup")) {
                setup.addAll(spec.getAsJsonArray("setup"));
            }
            placeSprings(mc);
            run(mc, setup);
            findPool(mc);
            placeKawayu(mc);
            findKawayu(mc);
            delay = spec.has("setupWait") ? spec.get("setupWait").getAsInt() : 60;
            return;
        }
        if (wait < delay || searching) {
            return;
        }
        if (!PEN.isEmpty()) {
            var point = PEN.removeFirst();
            if (point != null) {
                mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, point);
                mc.player.yRotO = mc.player.getYRot();
                mc.player.xRotO = mc.player.getXRot();
            }
            mc.options.keyUse.setDown(point != null && PEN.getFirst() != null);
            // Long enough for a frame to be drawn, and for the key to be noticed.
            delay = 8;
            wait = 0;
            return;
        }
        if (shot < 0 && step == 0) {
            postAnalyses(mc);
            fillBaths(mc);
            pourOnTheGround(mc);
            fillTroughsAndBoards(mc);
        }
        wait = 0;
        delay = 0;
        if (shot < 0 || step > 4) {
            shot++;
            step = 0;
            if (shot >= shots.size()) {
                LOG.info("DOC SHOTS DONE: {} saved", shots.size());
                done = true;
                mc.stop();
                return;
            }
        }
        var current = shots.get(shot);
        switch (step++) {
            case 0 -> {
                if (!current.has("keepScreen")) {
                    mc.setScreen(null);
                }
                mc.options.hideGui = !(current.has("hud") && current.get("hud").getAsBoolean());
                if (spec.has("clouds") && !spec.get("clouds").getAsBoolean()) {
                    mc.options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
                }
                // "fov": 30 to 110 degrees, for this shot alone.
                mc.options.fov().set(current.has("fov") ? current.get("fov").getAsInt() : 70);
                if (current.has("thirdPerson")) {
                    mc.options.setCameraType(switch (current.get("thirdPerson").getAsString()) {
                        case "front" -> net.minecraft.client.CameraType.THIRD_PERSON_FRONT;
                        case "back" -> net.minecraft.client.CameraType.THIRD_PERSON_BACK;
                        default -> net.minecraft.client.CameraType.FIRST_PERSON;
                    });
                }
                int scale = current.has("guiScale") ? current.get("guiScale").getAsInt() : spec.has("guiScale") ? spec.get("guiScale").getAsInt() : 0;
                if (mc.options.guiScale().get() != scale) {
                    mc.options.guiScale().set(scale);
                    mc.resizeDisplay();
                }
                if (current.has("slot")) {
                    mc.player.getInventory().selected = current.get("slot").getAsInt();
                }
                if (current.has("shaderPack")) {
                    DocShotsShaders.use(current.get("shaderPack").getAsString());
                }
                if (current.has("clientCommand")) {
                    // Typed by the player, as the server does not know it.
                    mc.player.connection.sendCommand(current.get("clientCommand").getAsString());
                }
                run(mc, current.getAsJsonArray("commands"));
                if (current.has("digKawayu")) {
                    digKawayu(mc, current.getAsJsonArray("digKawayu"));
                }
                Optional<double[]> camera = Optional.empty();
                if (current.has("lakeGate") && poolVent != null) {
                    var server = mc.getSingleplayerServer();
                    var site = lakeSite;
                    var edge = site.centre();
                    while (site.water(edge.getX(), edge.getZ())) {
                        edge = edge.east();
                    }
                    var gate = edge;
                    var opening = current.get("lakeGate").getAsInt();
                    server.execute(() -> {
                        var level = server.overworld();
                        if (opening == 0) {
                            // Clear a walkway beside the outlet for the camera. Leave the lake intact.
                            for (var p : BlockPos.betweenClosed(gate.offset(0, 1, -1), gate.offset(7, 6, 4))) {
                                level.setBlockAndUpdate(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
                            }
                            for (int i = 1; i <= 6; i++) {
                                var pos = gate.east(i);
                                level.setBlockAndUpdate(pos.above(), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
                                level.setBlockAndUpdate(pos, HSBlocks.FLUME.get().defaultBlockState()
                                    .setValue(ChannelBlock.FACING, Direction.EAST));
                            }
                        }
                        level.setBlockAndUpdate(gate, HSBlocks.SLUICE_GATE.get().defaultBlockState()
                            .setValue(ChannelBlock.FACING, Direction.EAST).setValue(ChannelBlock.OPENING, opening));
                        LOG.info("DOC SHOTS: lake gate {}, vent {}", gate, site.vent());
                    });
                    camera = Optional.of(new double[] {gate.getX() + 5.5, gate.getY() + 2.6, gate.getZ() + 1.6, 109, 51});
                } else if (current.has("kawayuCamera")) {
                    camera = kawayuCamera(current.getAsJsonArray("kawayuCamera"));
                } else if (current.has("poolCamera")) {
                    camera = poolCamera(mc, current.getAsJsonArray("poolCamera"));
                } else if (current.has("sleepCamera")) {
                    var origin = mc.player.position();
                    var sleepers = mc.level.getEntitiesOfClass(net.minecraft.world.entity.npc.Villager.class,
                        mc.player.getBoundingBox().inflate(24), v -> v.isSleeping());
                    sleepers.sort(java.util.Comparator.comparingDouble(v -> v.distanceToSqr(origin)));
                    for (var sleeper : sleepers) {
                        var bed = sleeper.getSleepingPos().orElseThrow();
                        var state = mc.level.getBlockState(bed);
                        if (state.getBlock() instanceof net.minecraft.world.level.block.BedBlock) {
                            var facing = state.getValue(net.minecraft.world.level.block.BedBlock.FACING);
                            var pos = bed.getCenter().relative(facing.getOpposite(), 3.15)
                                .relative(facing.getCounterClockWise(), 1.15);
                            camera = Optional.of(new double[] {pos.x, bed.getY() + .18, pos.z, facing.toYRot() + 20, 21});
                            break;
                        }
                    }
                } else if (current.has("townCamera")) {
                    camera = townCamera(mc, current.getAsJsonArray("townCamera"));
                } else if (current.has("caveCamera")) {
                    camera = caveCamera(mc, current.getAsJsonObject("caveCamera"));
                } else if (current.has("camera")) {
                    var c = current.getAsJsonArray("camera");
                    camera = Optional.of(new double[] {c.get(0).getAsDouble(), c.get(1).getAsDouble(), c.get(2).getAsDouble(), c.get(3).getAsDouble(),
                        c.get(4).getAsDouble()});
                }
                if (camera.isPresent()) {
                    double x = camera.get()[0];
                    double y = camera.get()[1];
                    double z = camera.get()[2];
                    float yaw = (float) camera.get()[3];
                    float pitch = (float) camera.get()[4];
                    var server = mc.getSingleplayerServer();
                    server.execute(() -> {
                        var player = server.getPlayerList().getPlayers().getFirst();
                        player.getAbilities().flying = !current.has("probe");
                        player.onUpdateAbilities();
                        player.connection.teleport(x, y, z, yaw, pitch);
                    });
                }
                delay = current.has("commandWait") ? current.get("commandWait").getAsInt() : 10;
            }
            case 1 -> {
                // "draw": strokes of a finger on fogged glass, each a list of points, "drawAt": [x, y, z] of 0, 0 and the scale.
                if (current.has("draw")) {
                    var base = current.getAsJsonArray("drawAt");
                    for (JsonElement stroke : current.getAsJsonArray("draw")) {
                        var points = new ArrayList<Vec3>();
                        for (JsonElement point : stroke.getAsJsonArray()) {
                            double scale = base.get(3).getAsDouble();
                            points.add(new Vec3(base.get(0).getAsDouble() + point.getAsJsonArray().get(0).getAsDouble() * scale,
                                base.get(1).getAsDouble() + point.getAsJsonArray().get(1).getAsDouble() * scale, base.get(2).getAsDouble()));
                        }
                        PEN.add(points.getFirst());
                        PEN.addAll(points);
                        PEN.add(points.getLast());
                        PEN.add(null);
                    }
                    var view = current.getAsJsonArray("camera");
                    PEN.add(null);
                    var eye = new Vec3(view.get(0).getAsDouble(), view.get(1).getAsDouble() + mc.player.getEyeHeight(), view.get(2).getAsDouble());
                    PEN.add(eye.add(Vec3.directionFromRotation(view.get(4).getAsFloat(), view.get(3).getAsFloat()).scale(4)));
                    PEN.add(null);
                }
                if (current.has("probe")) {
                    probe = current.getAsJsonArray("probe");
                    probeTick = 0;
                }
                if (current.has("use")) {
                    var u = current.getAsJsonArray("use");
                    var pos = new BlockPos(u.get(0).getAsInt(), u.get(1).getAsInt(), u.get(2).getAsInt());
                    var face = u.size() > 3 ? Direction.byName(u.get(3).getAsString()) : Direction.UP;
                    if (current.has("sneak")) {
                        mc.player.setShiftKeyDown(true);
                    }
                    mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos).relative(face, .5), face, pos, false));
                    mc.player.setShiftKeyDown(false);
                }
                if (current.has("trade")) {
                    var merchants = mc.level.getEntitiesOfClass(net.minecraft.world.entity.npc.Villager.class,
                        mc.player.getBoundingBox().inflate(4));
                    if (!merchants.isEmpty()) {
                        mc.gameMode.interact(mc.player, merchants.getFirst(), InteractionHand.MAIN_HAND);
                    }
                }
                if (current.has("useItem")) {
                    mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
                }
                if (current.has("advancements")) {
                    var advancements = mc.player.connection.getAdvancements();
                    var tab = advancements.get(net.createhotsprings.CreateHotSprings.id("root"));
                    advancements.setSelectedTab(tab, false);
                    mc.setScreen(new net.minecraft.client.gui.screens.advancements.AdvancementsScreen(advancements));
                }
                if (current.has("creativeTab")) {
                    openCreativeTab(mc, current.get("creativeTab").getAsString());
                }
                if (current.has("ponder")) {
                    var p = current.getAsJsonObject("ponder");
                    CreatePonder.open(mc, p);
                }
                delay = current.has("openWait") ? current.get("openWait").getAsInt() : 20;
            }
            case 2 -> {
                var screen = mc.screen;
                if (screen != null && current.has("clicks")) {
                    for (JsonElement click : current.getAsJsonArray("clicks")) {
                        var c = click.getAsJsonArray();
                        double x = c.get(0).getAsDouble();
                        double y = c.get(1).getAsDouble();
                        int button = c.size() > 2 ? c.get(2).getAsInt() : 0;
                        screen.mouseClicked(x, y, button);
                        screen.mouseReleased(x, y, button);
                    }
                }
                if (screen != null && current.has("scroll")) {
                    var c = current.getAsJsonArray("scroll");
                    screen.mouseScrolled(screen.width / 2.0, screen.height / 2.0, c.get(0).getAsDouble(), c.get(1).getAsDouble());
                }
                if (screen != null && current.has("keys")) {
                    for (JsonElement key : current.getAsJsonArray("keys")) {
                        screen.keyPressed(key.getAsInt(), 0, 0);
                    }
                }
                delay = current.has("wait") ? current.get("wait").getAsInt() : 60;
            }
            case 3 -> {
                mc.getToasts().clear();
                if (mc.gui != null && !current.has("keepChat")) {
                    mc.gui.getChat().clearMessages(false);
                }
                delay = 2;
                // "measure": the pace of the frames over this many ticks, without a limit.
                if (current.has("measure")) {
                    mc.options.enableVsync().set(false);
                    mc.options.framerateLimit().set(260);
                    delay = current.get("measure").getAsInt();
                    paced = 0;
                    pacedSince = System.nanoTime();
                    pacedWork = java.lang.management.ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime();
                    LOG.info("DOC SHOTS: measuring {}", current.get("name").getAsString());
                }
            }
            default -> {
                if (current.has("measure") && frame == 0) {
                    double passed = (System.nanoTime() - pacedSince) / 1e6;
                    double work = (java.lang.management.ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime() - pacedWork) / 1e6;
                    LOG.info("DOC SHOTS: {} took {} ms a frame, {} ms of them on the render thread, over {} frames", current.get("name").getAsString(),
                        String.format("%.1f", passed / Math.max(1, paced)), String.format("%.1f", work / Math.max(1, paced)), paced);
                }
                if (current.has("burst")) {
                    var nozzle = position(current.getAsJsonArray("burst"));
                    int phase = net.createhotsprings.worldgen.GeyserBlock.phase(nozzle, mc.level.getGameTime());
                    if (phase < 42 || phase > 90) {
                        step--;
                        return;
                    }
                }
                String name = current.get("name").getAsString();
                if (current.has("entrySounds")) {
                    var expected = new ArrayList<String>();
                    for (var sound : current.getAsJsonArray("entrySounds")) {
                        expected.add(sound.getAsString());
                    }
                    if (!entries.equals(expected)) {
                        throw new IllegalStateException("Unexpected water entry sounds in " + name + ": " + entries);
                    }
                    entries.clear();
                }
                if (current.has("waterfallX")) {
                    var expected = new ArrayList<Integer>();
                    for (var x : current.getAsJsonArray("waterfallX")) {
                        expected.add(x.getAsInt());
                    }
                    var playing = waterfalls.stream().filter(mc.getSoundManager()::isActive).toList();
                    if (playing.stream().map(SoundInstance::getPitch).distinct().count() > 1) {
                        throw new IllegalStateException("Waterfall loops drift apart in " + name);
                    }
                    if (current.has("muffledX")) {
                        var muffled = new ArrayList<Integer>();
                        for (var x : current.getAsJsonArray("muffledX")) {
                            muffled.add(x.getAsInt());
                        }
                        for (var sound : playing) {
                            int x = (int) Math.floor(sound.getX());
                            float gain = SpringAudio.audibility(new Vec3(sound.getX(), sound.getY(), sound.getZ()),
                                sound instanceof LoopSound loop ? loop.surface() : null);
                            LOG.info("DOC SHOTS: {} fall x {} gain {}", name, x, gain);
                            if (muffled.contains(x) ? gain > .65f : gain < .86f) {
                                throw new IllegalStateException("Unexpected obstruction in " + name);
                            }
                        }
                    }
                    var active = playing.stream().map(sound -> (int) Math.floor(sound.getX())).sorted().toList();
                    LOG.info("DOC SHOTS: {} has waterfalls at x {}, {} starts", name, active, waterfalls.size());
                    if (!active.equals(expected) || current.has("waterfallStarts") && waterfalls.size() != current.get("waterfallStarts").getAsInt()) {
                        throw new IllegalStateException("Unexpected waterfall sounds in " + name);
                    }
                }
                if (current.has("decay")) {
                    var expected = current.getAsJsonArray("decay");
                    var room = SpringAudio.response();
                    LOG.info("DOC SHOTS: {} acoustics {}", name, room);
                    if (current.has("send")) {
                        var send = current.getAsJsonArray("send");
                        if (room.send() < send.get(0).getAsFloat() || room.send() > send.get(1).getAsFloat()) {
                            throw new IllegalStateException("Unexpected room send in " + name);
                        }
                    }
                    if (room.decay() < expected.get(0).getAsFloat() || room.decay() > expected.get(1).getAsFloat()) {
                        throw new IllegalStateException("Unexpected room decay in " + name);
                    }
                }
                int frames = current.has("frames") ? current.get("frames").getAsInt() : 1;
                String file = frames > 1 ? String.format("%s-%02d.png", name, frame) : name + ".png";
                Screenshot.grab(mc.gameDirectory, file, mc.getMainRenderTarget(), message -> { });
                if (++frame < frames) {
                    step--;
                    return;
                }
                frame = 0;
                if (poolVent != null && spec.has("findPool") && spec.getAsJsonObject("findPool").has("alpine")) {
                    if (current.has("lakeGate")) {
                        var edge = lakeSite.centre();
                        while (lakeSite.water(edge.getX(), edge.getZ())) {
                            edge = edge.east();
                        }
                        if (mc.level.getBlockEntity(edge) instanceof ChannelEntity gate
                            && mc.level.getBlockEntity(edge.east(6)) instanceof ChannelEntity last) {
                            LOG.info("DOC SHOTS: gate flow {}, terminal flume {} mB", gate.flow(), last.amount());
                        }
                    }
                    var level = mc.level;
                    var eye = mc.gameRenderer.getMainCamera().getPosition();
                    if (level.getBlockEntity(lakeSite.vent()) instanceof net.createhotsprings.bath.BathSpoutBlockEntity pool) {
                        LOG.info("DOC SHOTS: alpine depth {} water {} mB, {} K, {} cells, climate {}, camera {}", pool.shape().depth(), pool.water().amount(),
                            pool.water().kelvin(), pool.shape().columns().size(), level.getBiome(BlockPos.containing(eye)).value().getBaseTemperature(), eye);
                    }
                }
                if (current.has("checkResidents")) {
                    var server = mc.getSingleplayerServer();
                    server.execute(() -> {
                        var world = server.overworld();
                        var camera = server.getPlayerList().getPlayers().getFirst().position();
                        var nearby = world.getEntitiesOfClass(net.minecraft.world.entity.npc.Villager.class,
                            new net.minecraft.world.phys.AABB(camera, camera).inflate(160));
                        var assigned = nearby.stream().filter(v -> v.getPersistentData().contains("japanese_hot_springs:lodging")).toList();
                        long sleeping = assigned.stream().filter(v -> v.isSleeping()).count();
                        LOG.info("DOC SHOTS: time {} villagers {} residents {} sleeping {}", world.getDayTime(), nearby.size(), assigned.size(), sleeping);
                        for (var villager : nearby) {
                            if (villager.distanceToSqr(camera) < 24 * 24) {
                                LOG.info("DOC SHOTS: resident {} at {} sleeping {} health {} plan {}",
                                    villager.getId(), villager.blockPosition(), villager.isSleeping(), villager.getHealth(), villager.getPersistentData().get("japanese_hot_springs:lodging"));
                            }
                        }
                    });
                }
                if (current.has("inspectTown")) {
                    var server = mc.getSingleplayerServer();
                    server.execute(() -> TownSurvey.find(server.overworld(), position(spec.getAsJsonArray("naturalTown"))).ifPresentOrElse(
                        start -> TownSurvey.report(server.overworld(), start).forEach(line -> LOG.info("DOC SHOTS: {}", line)),
                        () -> LOG.warn("DOC SHOTS: no town at {}", spec.get("naturalTown"))));
                }
                if (current.has("fallReport")) {
                    fallReport(mc, current.get("fallReport").getAsInt());
                }
                LOG.info("DOC SHOTS: saved {} ({}/{}), screen {}", name, shot + 1, shots.size(), mc.screen == null ? "none" : mc.screen.getClass().getSimpleName());
                delay = 5;
            }
        }
    }
}
