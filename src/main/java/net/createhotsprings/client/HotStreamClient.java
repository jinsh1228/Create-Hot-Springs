package net.createhotsprings.client;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.createhotsprings.bath.MineralDeposit;
import net.createhotsprings.flow.ChannelEffects;
import net.createhotsprings.flow.ChannelEffects.WaterSound;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSFluids;
import net.createhotsprings.river.FallFan;
import net.createhotsprings.river.HotStreamBlock;
import net.createhotsprings.river.SpillChunk;
import net.createhotsprings.river.StreamChunk;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.AddSectionGeometryEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;

/** How a hot river looks and sounds: the colour of its water by stretch, steam over it, spray at its falls and the murmur of its bed. */
public final class HotStreamClient {
    /** Water clearer than this could hardly be seen running over pale rock. */
    static final int LEAST_ALPHA = 0x80;
    /** Shallow running water catches the sky, the less the cloudier it is. */
    private static final int LIGHT = 0xFFE4F6FA;
    private static final float RUNNING_LIGHT = 0.16f;
    /** How much of the ripples of the texture is lost on the thickest water, as in baths. */
    private static final float CALM = .6f;
    /** The most sheets of haze in a river, which is seldom deeper than a few blocks. */
    private static final int SHEETS = 5;
    /** How much of what is under water as deep as it is clear is hidden, as an exponent. */
    private static final float DENSE = 2.6f;
    /**
     * How much more the minerals hide in a river than in as shallow a pool: running water stirs them up. A river is seldom deeper than a block, in which
     * all but the thickest water would look clear beside the lake it comes from.
     */
    private static final float STIRRED = 2.5f;
    /** Colours blend across this many blocks where waters meet. */
    private static final int BLEND = 3;

    /**
     * A chunk's water with the colour of each stretch, how opaque it is by its minerals alone and what it leaves on the rock. Bit x of row z: there is
     * water in that column. Read by the threads that build chunk meshes.
     */
    private record Tinted(StreamChunk water, int[] colors, int[] opacity, List<MineralDeposit> deposits, int low, int high, List<StreamChunk.Water> falls,
        short[] rows) { }

    /** How many chunks away the feet of falls are drawn. */
    private static final int FEET = 5;
    private static final Map<Long, Tinted> CHUNKS = new ConcurrentHashMap<>();

    /** Water that has left the river, with the colour and opacity of each stretch it comes from. */
    private record Spilled(SpillChunk water, int[] colors, int[] opacity, short[] rows) { }

    private static final Map<Long, Spilled> SPILLS = new ConcurrentHashMap<>();

    private HotStreamClient() { }

    static void receive(LevelChunk chunk, StreamChunk water) {
        int[] colors = colors(water.reaches());
        int low = water.columns().stream().mapToInt(StreamChunk.Water::floor).min().orElse(0);
        int high = water.columns().stream().mapToInt(StreamChunk.Water::top).max().orElse(-1);
        var deposits = water.reaches().stream().map(reach -> MineralDeposit.lasting(reach.water())).toList();
        CHUNKS.put(chunk.getPos().toLong(), new Tinted(water, colors, opacity(water.reaches()), deposits, low, high,
            water.columns().stream().filter(StreamChunk.Water::falls).toList(), rows((x, z) -> water.at(x, z) != null)));
        FallCurtains.changedAround(chunk.getPos());
        changed = true;
        WaterfallSounds.changed(chunk.getPos().toLong());
        if (chunk.getLevel() instanceof ClientLevel level && high >= low) {
            var pos = chunk.getPos();
            // The mesh may already have been built without the colour, and its neighbours blend with it.
            Minecraft.getInstance().execute(() -> {
                for (int y = SectionPos.blockToSectionCoord(low); y <= SectionPos.blockToSectionCoord(high); y++) {
                    level.setSectionDirtyWithNeighbors(pos.x, y, pos.z);
                }
            });
        }
    }

    private static int[] colors(List<StreamChunk.Reach> reaches) {
        return reaches.stream().mapToInt(reach -> running(reach.color())).toArray();
    }

    /** What water of a colour looks like in a river. */
    static int running(int color) {
        int alpha = FastColor.ARGB32.alpha(color);
        return lighten(FastColor.ARGB32.color(Math.max(LEAST_ALPHA, alpha), color), RUNNING_LIGHT * (1 - Haze.cover(alpha)));
    }

    private static int[] opacity(List<StreamChunk.Reach> reaches) {
        return reaches.stream().mapToInt(reach -> FastColor.ARGB32.alpha(reach.color())).toArray();
    }

    private interface Columns {
        boolean test(int x, int z);
    }

    private static short[] rows(Columns columns) {
        var rows = new short[16];
        for (int i = 0; i < 256; i++) {
            if (columns.test(i & 15, i >> 4)) {
                rows[i >> 4] |= (short) (1 << (i & 15));
            }
        }
        return rows;
    }

    /** Whether there is water of a hot river in a column no further away than this to each side. For every block of water of the game, so it has to be cheap. */
    static boolean within(int x, int z, int reach) {
        if (CHUNKS.isEmpty() && SPILLS.isEmpty()) {
            return false;
        }
        for (int cx = x - reach >> 4; cx <= x + reach >> 4; cx++) {
            for (int cz = z - reach >> 4; cz <= z + reach >> 4; cz++) {
                long key = ChunkPos.asLong(cx, cz);
                var chunk = CHUNKS.get(key);
                var spill = SPILLS.get(key);
                if (chunk == null && spill == null) {
                    continue;
                }
                int from = Math.max(0, x - reach - (cx << 4));
                int to = Math.min(15, x + reach - (cx << 4));
                int mask = (2 << to) - (1 << from);
                for (int row = Math.max(0, z - reach - (cz << 4)); row <= Math.min(15, z + reach - (cz << 4)); row++) {
                    if ((((chunk == null ? 0 : chunk.rows()[row]) | (spill == null ? 0 : spill.rows()[row])) & mask) != 0) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** @param late whether the blocks are there already. Otherwise the water is about to come, and the mesh is built then. */
    static void spilled(LevelChunk chunk, SpillChunk water, boolean late) {
        var poured = water.pouredColumns();
        SPILLS.put(chunk.getPos().toLong(), new Spilled(water, colors(water.reaches()), opacity(water.reaches()),
            rows((x, z) -> water.index(x, z) >= 0 || poured.get(x | z << 4))));
        if (late && chunk.getLevel() instanceof ClientLevel level) {
            var pos = chunk.getPos();
            Minecraft.getInstance().execute(() -> {
                for (int i = 0; i < chunk.getSectionsCount(); i++) {
                    if (chunk.getSection(i).maybeHas(state -> state.is(HSBlocks.HOT_STREAM.get()))) {
                        level.setSectionDirtyWithNeighbors(pos.x, chunk.getSectionYFromSectionIndex(i), pos.z);
                    }
                }
            });
        }
    }

    static void onChunkUnload(ChunkEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            SPILLS.remove(event.getChunk().getPos().toLong());
            OrdinaryFalls.unloaded(event.getChunk().getPos());
            WaterfallSounds.unloaded(event.getChunk().getPos().toLong());
            if (CHUNKS.remove(event.getChunk().getPos().toLong()) != null) {
                FallCurtains.changedAround(event.getChunk().getPos());
                changed = true;
            }
        }
    }

    static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        CHUNKS.clear();
        SPILLS.clear();
        OrdinaryFalls.clear();
        WaterfallSounds.clear();
        FallCurtains.clear();
        JetFoot.clear();
        RiverMouth.clear();
        feet = new StreamFoot();
        feetCentre = null;
    }

    private static StreamFilm.Source source(int x, int z) {
        var chunk = CHUNKS.get(ChunkPos.asLong(x >> 4, z >> 4));
        var column = chunk == null ? null : chunk.water().at(x, z);
        return column == null ? null : new StreamFilm.Source(column, chunk.deposits().get(column.reach()));
    }

    private static List<StreamChunk.Water> falls(long key) {
        var chunk = CHUNKS.get(key);
        return OrdinaryFalls.append(key, chunk == null ? List.of() : chunk.falls());
    }

    /** How much water comes down at a place of a river, 1 for a full block of it. Elsewhere it is that. */
    static float body(int x, int z) {
        var chunk = CHUNKS.get(ChunkPos.asLong(x >> 4, z >> 4));
        var column = chunk == null ? null : chunk.water().at(x, z);
        return column == null ? 1 : Mth.clamp(.6f + chunk.water().reaches().get(column.reach()).flow() / 50f, .6f, 1.5f);
    }

    private static StreamChunk.Water column(int x, int z) {
        var chunk = CHUNKS.get(ChunkPos.asLong(x >> 4, z >> 4));
        return chunk == null ? null : chunk.water().at(x, z);
    }

    /** Draws the pools under the falls of the river and the crust on the rock around it into the mesh of a chunk section. */
    static void onSectionGeometry(AddSectionGeometryEvent event) {
        var origin = event.getSectionOrigin().immutable();
        if (event.getLevel() != Minecraft.getInstance().level) {
            return;
        }
        long place = ChunkPos.asLong(origin.getX() >> 4, origin.getZ() >> 4);
        OrdinaryFalls.rebuilt(place);
        WaterfallSounds.changed(place);
        if (OrdinaryFalls.surfaces(origin)) {
            event.addRenderer(context -> OrdinaryFalls.surfaces(context.getRegion(), context.getPoseStack().last(),
                context.getOrCreateChunkBuffer(RenderType.translucent()), origin, ShaderPacks.active()));
        }
        if ((WaterLook.natural() || !SPILLS.isEmpty()) && StoppedWater.any(Minecraft.getInstance().level, origin)) {
            event.addRenderer(context -> StoppedWater.draw(context.getRegion(), context.getPoseStack().last(),
                context.getOrCreateChunkBuffer(RenderType.translucent()), origin));
        }
        var spill = SPILLS.get(place);
        if (spill != null && cloudy(spill.opacity())) {
            event.addRenderer(context -> spilledClouds(context, origin, spill));
        }
        if (CHUNKS.isEmpty() || !near(origin)) {
            return;
        }
        // A section is built again when a block or the light in it has changed.
        var here = CHUNKS.get(place);
        if (here != null && !here.falls().isEmpty()) {
            FallCurtains.changed(place);
        }
        event.addRenderer(context -> {
            var out = context.getOrCreateChunkBuffer(RenderType.translucent());
            boolean packs = ShaderPacks.active();
            var clouds = here != null && cloudy(here.opacity()) ? new Clouds(context) : null;
            var film = new StreamFilm(context.getRegion(), context.getPoseStack().last(), packs ? ShaderWater.faint(out) : out, origin, HotStreamClient::source,
                pos -> true);
            for (int x = origin.getX(); x < origin.getX() + 16; x++) {
                for (int z = origin.getZ(); z < origin.getZ() + 16; z++) {
                    film.column(x, z, origin.getY(), origin.getY() + 16);
                    var column = column(x, z);
                    if (clouds != null && column != null && column.surface() >= origin.getY() && column.surface() < origin.getY() + 16) {
                        clouds.draw(origin, new BlockPos(x, column.surface(), z), column.floor());
                    }
                    // Only the water that lies flat. All that hangs over other water is in FallCurtains, for shader packs this as well.
                    if (column != null && column.falls() && !packs && column.surface() >= origin.getY() && column.surface() < origin.getY() + 16) {
                        StreamFall.pool(context.getRegion(), context.getPoseStack().last(), out, origin, x, z, column,
                            blended(new BlockPos(x, column.surface(), z)), true);
                    }
                }
            }
        });
    }

    /** The same for the water that has left the river, wherever it stands in this section. */
    private static void spilledClouds(AddSectionGeometryEvent.SectionRenderingContext context, BlockPos origin, Spilled spill) {
        var level = context.getRegion();
        var clouds = new Clouds(context);
        for (int x = origin.getX(); x < origin.getX() + 16; x++) {
            for (int z = origin.getZ(); z < origin.getZ() + 16; z++) {
                if ((spill.rows()[z & 15] & 1 << (x & 15)) == 0) {
                    continue;
                }
                for (int y = origin.getY(); y < origin.getY() + 16; y++) {
                    var pos = new BlockPos(x, y, z);
                    var state = level.getBlockState(pos);
                    if (state.is(HSBlocks.HOT_STREAM.get()) && !HotStreamBlock.river(state) && !level.getBlockState(pos.above()).is(HSBlocks.HOT_STREAM.get())) {
                        clouds.draw(origin, pos, y - 1);
                    }
                }
            }
        }
    }

    private static boolean cloudy(int[] opacity) {
        for (int alpha : opacity) {
            if (Haze.murk(alpha) > .02f) {
                return true;
            }
        }
        return false;
    }

    /** What the minerals in the water hide of the bed: sheets as in a bath, or for shader packs a body of the colour of the water. */
    private static final class Clouds {
        private final BlockAndTintGetter level;
        private final PoseStack.Pose pose;
        private final boolean packs = ShaderPacks.active();
        private final boolean veiled = ShaderPacks.glaresUnderWater();
        private final boolean painted = ShaderPacks.paintsWater();
        private final VertexConsumer thin;
        private final VertexConsumer solid;
        private final TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(packs ? BathSpoutRenderer.CLOUD : BathSpoutRenderer.FOAM);
        private final int[] colors = new int[4];

        Clouds(AddSectionGeometryEvent.SectionRenderingContext context) {
            level = context.getRegion();
            pose = context.getPoseStack().last();
            var out = context.getOrCreateChunkBuffer(RenderType.translucent());
            thin = packs ? ShaderWater.faint(out) : out;
            solid = packs && !veiled ? context.getOrCreateChunkBuffer(RenderType.solid()) : null;
        }

        /**
         * @param pos   the uppermost water
         * @param floor the rock under it
         */
        void draw(BlockPos origin, BlockPos pos, int floor) {
            if (!level.getBlockState(pos).is(HSBlocks.HOT_STREAM.get())) {
                return;
            }
            int opacity = opacity(pos);
            float surface = pos.getY() + level.getFluidState(pos).getOwnHeight() - .01f;
            float depth = surface - floor - 1;
            var mix = WaterMeeting.mix(pos);
            int color = blended(pos);
            int light = LevelRenderer.getLightColor(level, pos.above());
            if (!packs) {
                var haze = Haze.of(STIRRED * Haze.murk(opacity), depth, SHEETS);
                for (int layer = 0; layer < haze.layers(); layer++) {
                    sheet(origin, pos, surface - haze.depth(layer), color, haze.alpha() / 255f, mix, 1, light);
                }
                return;
            }
            // Where a pack paints all water alike, the colour of the water also lies on it.
            if (painted && ShaderWater.veilAlpha(opacity) > 0) {
                sheet(origin, pos, surface + ShaderWater.VEIL_RISE, color, ShaderWater.veilAlpha(opacity) / 255f, mix, mix == null ? 1 : 4, light);
            }
            float clearness = ShaderWater.clearness(opacity << 24) / STIRRED + .05f;
            if (clearness == Float.POSITIVE_INFINITY) {
                return;
            }
            if (solid != null && mix == null && clearness < depth - .02f) {
                ShaderWater.body(pose.pose(), solid, sprite, pos, pos.getX() - origin.getX(), surface - clearness - origin.getY(), pos.getZ() - origin.getZ(),
                    color, light);
                return;
            }
            float hidden = 1 - (float) Math.exp(-DENSE * Math.min(1, depth / clearness));
            sheet(origin, pos, surface - Math.min(clearness, depth - .02f), veiled ? ShaderWater.dull(color, opacity) : color,
                veiled ? hidden * ShaderWater.veil(opacity) : hidden, mix, mix == null ? 1 : 4, light);
        }

        /** @param pieces how many times to cut it each way: for a pack, a piece is as faint in one corner as in another */
        private void sheet(BlockPos origin, BlockPos pos, float y, int color, float alpha, WaterMeeting.Mix mix, int pieces, int light) {
            for (int corner = 0; corner < 4; corner++) {
                double drift = StreamFilm.noise((pos.getX() + (corner >> 1)) * .37, pos.getY(), (pos.getZ() + (corner == 1 || corner == 2 ? 1 : 0)) * .37);
                colors[corner] = Math.round(255 * alpha * (mix == null ? 1 : mix.cloud(corner))) << 24
                    | FastColor.ARGB32.lerp((float) drift * .22f, 0xFF000000 | color, 0xFFFFFFFF) & 0xFFFFFF;
            }
            if ((colors[0] | colors[1] | colors[2] | colors[3]) >>> 24 == 0) {
                return;
            }
            for (int i = 0; i < pieces * pieces; i++) {
                for (int corner = 0; corner < 4; corner++) {
                    float u = (i % pieces + (corner >> 1)) / (float) pieces;
                    float v = (i / pieces + (corner == 1 || corner == 2 ? 1 : 0)) / (float) pieces;
                    int tint = FastColor.ARGB32.lerp(u, FastColor.ARGB32.lerp(v, colors[0], colors[1]), FastColor.ARGB32.lerp(v, colors[3], colors[2]));
                    thin.addVertex(pose, pos.getX() - origin.getX() + u, y - origin.getY(), pos.getZ() - origin.getZ() + v).setColor(tint)
                        .setUv(sprite.getU(packs ? u : .5f), sprite.getV(packs ? v : .5f)).setLight(light).setNormal(pose, 0, 1, 0);
                }
            }
        }
    }

    /** Whether river water is near enough to a section to mark its rock. */
    private static boolean near(BlockPos origin) {
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                var chunk = CHUNKS.get(ChunkPos.asLong((origin.getX() >> 4) + x, (origin.getZ() >> 4) + z));
                if (chunk != null && chunk.high() + StreamFilm.RANGE >= origin.getY() && chunk.low() - StreamFilm.RANGE < origin.getY() + 16) {
                    return true;
                }
            }
        }
        return false;
    }

    /** The feet of the falls around the player, looked up now and then. */
    private static StreamFoot feet = new StreamFoot();
    /** Where and of what waters they were looked up: the river itself never moves. */
    private static ChunkPos feetCentre;
    private static volatile boolean changed;

    static void mouthChanged() {
        changed = true;
    }

    // Older saves lack the four upstream bits. Use the visible bath mouths there.
    private static final FallFan.Columns FALL_COLUMNS = new FallFan.Columns() {
        public StreamChunk.Water at(int x, int z) {
            return column(x, z);
        }

        public boolean pool(int x, int y, int z) {
            return RiverMouth.pool(x, y, z);
        }
    };

    private static StreamFoot feet(ChunkPos centre) {
        var found = new StreamFoot();
        var falls = new FallFan.Falls(FALL_COLUMNS);
        for (int cx = centre.x - FEET; cx <= centre.x + FEET; cx++) {
            for (int cz = centre.z - FEET; cz <= centre.z + FEET; cz++) {
                var chunk = CHUNKS.get(ChunkPos.asLong(cx, cz));
                if (chunk == null) {
                    continue;
                }
                for (var column : chunk.falls()) {
                    found.add(falls, (cx << 4) + column.x(), (cz << 4) + column.z(),
                        chunk.water().reaches().get(column.reach()).flow(), Minecraft.getInstance().level);
                }
            }
        }
        OrdinaryFalls.feet(Minecraft.getInstance().level, found, centre, FEET);
        return found;
    }

    /** The feet of the falls move and so are no part of a mesh. They lie on the water, which has to be drawn before them. */
    static void onRender(RenderLevelStageEvent event) {
        var mc = Minecraft.getInstance();
        boolean before = event.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES;
        if (!before && event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || mc.level == null || ShaderPacks.shadows()) {
            return;
        }
        // Seen from under water everything above lies behind the surface, which would hide what is drawn after it.
        var at = event.getCamera().getBlockPosition();
        boolean under = !ShaderPacks.active() && !Minecraft.useShaderTransparency()
            && event.getCamera().getPosition().y < at.getY() + mc.level.getFluidState(at).getHeight(mc.level, at);
        if (before) {
            stage = null;
            if (under) {
                falls(event, mc, true);
            } else {
                stage = event;
            }
            return;
        }
        FallCurtains.update(mc.level, HotStreamClient::falls, FALL_COLUMNS, HotStreamClient::blended);
        var buffers = mc.renderBuffers().bufferSource();
        JetFoot.finish(event.getPoseStack(), buffers, event.getCamera().getPosition());
        if (ShaderPacks.active()) {
            // The froth of the baths waits there too.
            ShaderWater.finishFoam(buffers);
        }
        if (!under) {
            falls(event, mc, false);
        }
    }

    /** The last stage before the water of the chunks, when the falls behind it are to be drawn. */
    private static RenderLevelStageEvent stage;

    /** Everything but the water of the chunks and what comes after it has been drawn. */
    public static void beforeWater() {
        var event = stage;
        stage = null;
        if (event == null || !BehindWater.ready() || !FallCurtains.seen(event)) {
            return;
        }
        if (!ShaderPacks.active()) {
            heaps(event, StreamFoot.Heaps.BEHIND);
        }
        FallCurtains.draw(event);
        BehindWater.before();
        BehindWater.lend(() -> FallCurtains.hide(event));
    }

    private static void heaps(RenderLevelStageEvent event, StreamFoot.Heaps which) {
        if (feet.landings().isEmpty()) {
            return;
        }
        var mc = Minecraft.getInstance();
        var eye = event.getCamera().getPosition();
        var buffers = mc.renderBuffers().bufferSource();
        feet.drawHeaps(mc.level, event.getPoseStack(), ShaderWater.foam(buffers), eye, eye, FEET * 16, time(event), which);
        ShaderWater.finishFoam(buffers);
    }

    private static float time(RenderLevelStageEvent event) {
        return (Minecraft.getInstance().level.getGameTime() % 24000 + event.getPartialTick().getGameTimeDeltaPartialTick(false)) / 20f;
    }

    /** @param under whether the water that is yet to be drawn lies before all of it, so that nothing may hide it */
    private static void falls(RenderLevelStageEvent event, Minecraft mc, boolean under) {
        var eye = event.getCamera().getPosition();
        var buffers = mc.renderBuffers().bufferSource();
        // None of these write any depth: foam on the water, the falls that come down in front of it, the white water heaped up before them.
        // Each heap goes with the side of its fall on which it lies.
        if (!feet.landings().isEmpty()) {
            feet.drawFoam(mc.level, event.getPoseStack(), ShaderWater.foam(buffers), eye, eye, FEET * 16, time(event));
            ShaderWater.finishFoam(buffers);
        }
        boolean packs = ShaderPacks.active();
        if (packs) {
            heaps(event, StreamFoot.Heaps.BEHIND);
        }
        boolean again = !under && BehindWater.begin();
        if (!packs) {
            heaps(event, StreamFoot.Heaps.BEHIND);
        }
        FallCurtains.draw(event);
        if (again) {
            BehindWater.end();
        }
        if (!under) {
            FallCurtains.hide(event);
        }
        heaps(event, StreamFoot.Heaps.BEFORE);
    }

    /** Whether the water still comes down there. The edges of a broad fall may strike the banks. */
    private static boolean lands(ClientLevel level, StreamFoot.Landing landing) {
        var at = landing.strike();
        var state = level.getBlockState(BlockPos.containing(at.x, at.y - 0.5, at.z));
        return state.is(net.minecraft.world.level.block.Blocks.WATER) || state.is(HSBlocks.HOT_STREAM.get()) || landing.free() && !state.isAir();
    }

    /** Spray thrown from the foot of a fall, and its mist. */
    private static void spray(ClientLevel level, StreamFoot.Landing landing, Vec3 eye) {
        var random = level.random;
        var at = landing.strike();
        double distance = eye.distanceToSqr(at);
        double maxSteamSqr = 64 * 64 * SteamLook.rangeSquared(level);
        if (distance > Math.max(32 * 32, maxSteamSqr) || !lands(level, landing)) {
            return;
        }
        float force = landing.force();
        double dx = landing.dx();
        double dz = landing.dz();
        float sprayShare = SteamLook.sprayShare(level);
        if (distance < 32 * 32 && sprayShare > 0f && random.nextFloat() < (.15f + .85f * force) * sprayShare) {
            for (int i = 0; i < 1 + 5 * force; i++) {
                double angle = (random.nextDouble() - 0.5) * Math.PI * 1.1;
                double speed = (0.04 + 0.16 * random.nextDouble()) * (0.5 + 0.9 * force);
                double along = (random.nextDouble() * 2 - 1) * landing.half();
                level.addParticle(ChannelEffects.SPRAY.get(), at.x - dz * along + dx * 0.15, at.y + 0.05, at.z + dx * along + dz * 0.15,
                    (dx * Math.cos(angle) - dz * Math.sin(angle)) * speed, 0.06 + (0.1 + 0.34 * force) * Math.pow(random.nextDouble(), 1.4),
                    (dz * Math.cos(angle) + dx * Math.sin(angle)) * speed);
            }
        }
        if (force > .35f && distance <= maxSteamSqr) {
            ChannelEffects.billow(level, at, dx, dz, landing.half(), force, random);
        }
    }

    /** The colour at a place of the river, blended with the hot water around it. {@link WaterMeeting} mixes it with ordinary water. A Ponder scene is a level of its own and shows plain water. */
    static int color(BlockAndTintGetter level, BlockPos pos) {
        boolean scene = level instanceof Level other && other != Minecraft.getInstance().level;
        if (scene) {
            return lighten(HSFluids.HOT_SPRING_WATER.color(), RUNNING_LIGHT);
        }
        int color = blended(pos);
        // What the ripples lose on thick water is made up for by the clouds in it.
        return ShaderPacks.active() ? color : FallLip.faded(color, 1 - CALM * Haze.thickness(opacity(pos)));
    }

    /** How opaque the minerals make the water at a place, from 0 to 255, blended with the water around it. */
    static int opacity(BlockPos pos) {
        return blended(pos, true) >>> 24;
    }

    private static int lighten(int color, float share) {
        return FastColor.ARGB32.color(FastColor.ARGB32.alpha(color), FastColor.ARGB32.lerp(share, color, LIGHT));
    }

    private static int blended(BlockPos pos) {
        return blended(pos, false);
    }

    /** @param pure whether to have the opacity that comes from the minerals alone, without a colour */
    private static int blended(BlockPos pos, boolean pure) {
        int alpha = 0;
        int red = 0;
        int green = 0;
        int blue = 0;
        int count = 0;
        long at = ChunkPos.INVALID_CHUNK_POS;
        Tinted chunk = null;
        Spilled spill = null;
        for (int dx = -BLEND; dx <= BLEND; dx++) {
            for (int dz = -BLEND; dz <= BLEND; dz++) {
                int x = pos.getX() + dx;
                int z = pos.getZ() + dz;
                long key = ChunkPos.asLong(x >> 4, z >> 4);
                if (key != at) {
                    at = key;
                    chunk = CHUNKS.get(key);
                    spill = SPILLS.get(key);
                }
                var column = chunk == null ? null : chunk.water().at(x, z);
                int spilled = spill == null ? -1 : spill.water().poured(x, pos.getY(), z);
                if (spilled < 0 && spill != null && (column == null || pos.getY() <= column.floor() || pos.getY() > column.top())) {
                    spilled = spill.water().index(x, z);
                }
                if (spilled >= 0 && spilled < spill.colors().length) {
                    column = null;
                } else if (column == null) {
                    continue;
                }
                int color = pure ? (column != null ? chunk.opacity()[column.reach()] : spill.opacity()[spilled]) << 24
                    : column != null ? chunk.colors()[column.reach()] : spill.colors()[spilled];
                alpha += FastColor.ARGB32.alpha(color);
                red += FastColor.ARGB32.red(color);
                green += FastColor.ARGB32.green(color);
                blue += FastColor.ARGB32.blue(color);
                count++;
            }
        }
        if (count == 0) {
            return pure ? 0 : lighten(HSFluids.HOT_SPRING_WATER.color(), RUNNING_LIGHT);
        }
        return RiverMouth.like(pos, FastColor.ARGB32.color(alpha / count, red / count, green / count, blue / count), pure);
    }

    static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) {
            return;
        }
        long now = mc.level.getGameTime();
        var ear = SpringAudio.ear();
        if (now % 2 == 0 && OrdinaryFalls.tick(mc.level, Mth.floor(ear.y))) {
            changed = true;
            WaterfallSounds.regroup();
        }
        var eye = mc.gameRenderer.getMainCamera().getPosition();
        var at = BlockPos.containing(eye);
        var centre = new ChunkPos(at);
        if (mc.level.getBlockState(at).is(HSBlocks.HOT_STREAM.get()) && eye.y < at.getY() + mc.level.getFluidState(at).getHeight(mc.level, at)) {
            PoolMist.submerge(color(mc.level, at));
        }
        if (now % 20 == 0) {
            RiverMouth.prune();
        }
        if (now % 10 == 0 && (changed || !centre.equals(feetCentre))) {
            changed = false;
            feetCentre = centre;
            feet = feet(centre);
        }
        for (var landing : feet.landings()) {
            spray(mc.level, landing, eye);
        }
        if (CHUNKS.isEmpty()) {
            return;
        }
        for (int x = centre.x - 2; x <= centre.x + 2; x++) {
            for (int z = centre.z - 2; z <= centre.z + 2; z++) {
                var chunk = CHUNKS.get(ChunkPos.asLong(x, z));
                if (chunk != null) {
                    effects(mc.level, new ChunkPos(x, z), chunk.water(), eye, ear, now);
                }
            }
        }
    }

    private static void effects(ClientLevel level, ChunkPos chunk, StreamChunk water, Vec3 eye, Vec3 ear, long now) {
        var random = level.random;
        double rangeSqr = SteamLook.rangeSquared(level);
        double closeSteamSqr = 40 * 40 * rangeSqr;
        double farSteamSqr = 64 * 64 * rangeSqr;
        boolean allowSteam = SteamLook.particleShare(level) > 0f;
        for (var column : water.columns()) {
            double distance = eye.distanceToSqr(chunk.getMinBlockX() + column.x() + .5, column.surface() + .5, chunk.getMinBlockZ() + column.z() + .5);
            int drop = column.top() - column.surface();
            if (distance > closeSteamSqr && (drop < 6 || distance > farSteamSqr) && distance > 400) {
                continue;
            }
            boolean steams = allowSteam && (distance <= closeSteamSqr || drop >= 6 && distance <= farSteamSqr) && random.nextInt(24) == 0;
            // The falls are heard by WaterfallSounds. Here it is only the river that runs on.
            boolean sounds = now % 4 == 0 && drop == 0
                && ear.distanceToSqr(chunk.getMinBlockX() + column.x() + .5, column.surface() + .5, chunk.getMinBlockZ() + column.z() + .5) < 400;
            if (!steams && !sounds) {
                continue;
            }
            var pos = new BlockPos(chunk.getMinBlockX() + column.x(), column.surface(), chunk.getMinBlockZ() + column.z());
            if (!level.getBlockState(pos).is(HSBlocks.HOT_STREAM.get())) {
                continue;
            }
            var reach = water.reaches().get(column.reach());
            double surface = pos.getY() + 0.9;
            if (steams) {
                ChannelEffects.mist(level, pos, surface, reach.kelvin(), 0.7, random, true);
            }
            if (sounds) {
                var at = new Vec3(pos.getX() + .5, column.surface() + .5, pos.getZ() + .5);
                ChannelEffects.audio.emit(level, at, WaterSound.STREAM, Math.min(16, reach.flow() * 0.6f) * 0.5f, 0, pos.asLong());
            }
        }
    }
}
