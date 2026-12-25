package net.createhotsprings.client;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.createhotsprings.bath.BathHygiene;
import net.createhotsprings.bath.BathWaterColor;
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
final class HotStreamClient {
    /** Water clearer than this could hardly be seen running over pale rock. */
    private static final int LEAST_ALPHA = 0xA0;
    /** Shallow running water catches the sky. */
    private static final int LIGHT = 0xFFE4F6FA;
    private static final float RUNNING_LIGHT = 0.35f;
    /** Colours blend across this many blocks where waters meet. */
    private static final int BLEND = 3;

    /** A chunk's water with the colour of each stretch and what it leaves on the rock. Read by the threads that build chunk meshes. */
    private record Tinted(StreamChunk water, int[] colors, float[] clearness, List<MineralDeposit> deposits, int low, int high, List<StreamChunk.Water> falls) { }

    /** How many chunks away the feet of falls are drawn. */
    private static final int FEET = 5;
    private static final Map<Long, Tinted> CHUNKS = new ConcurrentHashMap<>();

    /** Water that has left the river, with the colour and clearness of each stretch it comes from. */
    private record Spilled(SpillChunk water, int[] colors, float[] clearness) { }

    private static final Map<Long, Spilled> SPILLS = new ConcurrentHashMap<>();

    private HotStreamClient() { }

    static void receive(LevelChunk chunk, StreamChunk water) {
        int[] colors = colors(water.reaches());
        float[] clearness = clearness(water.reaches());
        int low = water.columns().stream().mapToInt(StreamChunk.Water::floor).min().orElse(0);
        int high = water.columns().stream().mapToInt(StreamChunk.Water::top).max().orElse(-1);
        var deposits = water.reaches().stream().map(reach -> MineralDeposit.lasting(reach.water())).toList();
        CHUNKS.put(chunk.getPos().toLong(), new Tinted(water, colors, clearness, deposits, low, high,
            water.columns().stream().filter(StreamChunk.Water::falls).toList()));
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
        return reaches.stream().mapToInt(reach -> {
            int color = BathWaterColor.of(reach.water(), BathHygiene.Quality.FRESH);
            return lighten(FastColor.ARGB32.color(Math.max(LEAST_ALPHA, FastColor.ARGB32.alpha(color)), color), RUNNING_LIGHT);
        }).toArray();
    }

    private static float[] clearness(List<StreamChunk.Reach> reaches) {
        float[] clearness = new float[reaches.size()];
        for (int i = 0; i < clearness.length; i++) {
            clearness[i] = ShaderWater.clearness(BathWaterColor.of(reaches.get(i).water(), BathHygiene.Quality.FRESH));
        }
        return clearness;
    }

    /** @param late whether the blocks are there already. Otherwise the water is about to come, and the mesh is built then. */
    static void spilled(LevelChunk chunk, SpillChunk water, boolean late) {
        SPILLS.put(chunk.getPos().toLong(), new Spilled(water, colors(water.reaches()), clearness(water.reaches())));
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
        if (spill != null && ShaderPacks.active()) {
            event.addRenderer(context -> bodies(context, origin, spill));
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
            var solid = here != null && packs ? context.getOrCreateChunkBuffer(RenderType.solid()) : null;
            var film = new StreamFilm(context.getRegion(), context.getPoseStack().last(), packs ? ShaderWater.faint(out) : out, origin, HotStreamClient::source,
                pos -> true);
            boolean veiled = ShaderPacks.glaresUnderWater();
            var thin = packs ? ShaderWater.faint(out) : out;
            for (int x = origin.getX(); x < origin.getX() + 16; x++) {
                for (int z = origin.getZ(); z < origin.getZ() + 16; z++) {
                    film.column(x, z, origin.getY(), origin.getY() + 16);
                    var column = column(x, z);
                    if (solid != null && column != null && column.surface() >= origin.getY() && column.surface() < origin.getY() + 16) {
                        body(context.getRegion(), context.getPoseStack().last(), veiled ? thin : solid, veiled, origin,
                            new BlockPos(x, column.surface(), z), column.floor(), here.clearness()[column.reach()]);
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
    private static void bodies(AddSectionGeometryEvent.SectionRenderingContext context, BlockPos origin, Spilled spill) {
        var level = context.getRegion();
        boolean veiled = ShaderPacks.glaresUnderWater();
        var out = veiled ? ShaderWater.faint(context.getOrCreateChunkBuffer(RenderType.translucent())) : context.getOrCreateChunkBuffer(RenderType.solid());
        for (int x = origin.getX(); x < origin.getX() + 16; x++) {
            for (int z = origin.getZ(); z < origin.getZ() + 16; z++) {
                int reach = spill.water().index(x, z);
                if (reach < 0 || reach >= spill.clearness().length) {
                    continue;
                }
                for (int y = origin.getY(); y < origin.getY() + 16; y++) {
                    var pos = new BlockPos(x, y, z);
                    var state = level.getBlockState(pos);
                    if (state.is(HSBlocks.HOT_STREAM.get()) && !HotStreamBlock.river(state) && !level.getBlockState(pos.above()).is(HSBlocks.HOT_STREAM.get())) {
                        body(level, context.getPoseStack().last(), out, veiled, origin, pos, y - 1, spill.clearness()[reach]);
                    }
                }
            }
        }
    }

    /**
     * What clouds the water, for shader packs.
     *
     * @param pos   the uppermost water
     * @param floor the rock under it
     */
    private static void body(BlockAndTintGetter level, PoseStack.Pose pose, VertexConsumer out, boolean veiled, BlockPos origin, BlockPos pos, int floor,
            float clearness) {
        int x = pos.getX();
        int z = pos.getZ();
        var fluid = level.getFluidState(pos);
        float y = pos.getY() + fluid.getOwnHeight() - .03f - clearness;
        if (y < floor + 1.02f || !level.getBlockState(pos).is(HSBlocks.HOT_STREAM.get())) {
            return;
        }
        var sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(BathSpoutRenderer.CLOUD);
        int light = LevelRenderer.getLightColor(level, pos.above());
        if (veiled) {
            ShaderWater.veil(pose.pose(), out, sprite, pos, x - origin.getX(), y - origin.getY(), z - origin.getZ(), blended(pos), light);
        } else {
            ShaderWater.body(pose.pose(), out, sprite, pos, x - origin.getX(), y - origin.getY(), z - origin.getZ(), blended(pos), light);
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
            if (under) {
                falls(event, mc, true);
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

    /** @param under whether the water that is yet to be drawn lies before all of it, so that nothing may hide it */
    private static void falls(RenderLevelStageEvent event, Minecraft mc, boolean under) {
        var eye = event.getCamera().getPosition();
        var buffers = mc.renderBuffers().bufferSource();
        float time = (mc.level.getGameTime() % 24000 + event.getPartialTick().getGameTimeDeltaPartialTick(false)) / 20f;
        // None of these write any depth: foam on the water, the falls that come down in front of it, the white water heaped up before them.
        // Each heap goes with the side of its fall on which it lies.
        if (!feet.landings().isEmpty()) {
            feet.drawFoam(mc.level, event.getPoseStack(), ShaderWater.foam(buffers), eye, eye, FEET * 16, time);
            feet.drawHeaps(mc.level, event.getPoseStack(), ShaderWater.foam(buffers), eye, eye, FEET * 16, time, StreamFoot.Heaps.BEHIND);
            ShaderWater.finishFoam(buffers);
        }
        FallCurtains.draw(event, !under);
        if (!feet.landings().isEmpty()) {
            feet.drawHeaps(mc.level, event.getPoseStack(), ShaderWater.foam(buffers), eye, eye, FEET * 16, time, StreamFoot.Heaps.BEFORE);
            ShaderWater.finishFoam(buffers);
        }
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
        if (distance > 64 * 64 || !lands(level, landing)) {
            return;
        }
        float force = landing.force();
        double dx = landing.dx();
        double dz = landing.dz();
        if (distance < 32 * 32 && random.nextFloat() < .15f + .85f * force) {
            for (int i = 0; i < 1 + 5 * force; i++) {
                double angle = (random.nextDouble() - 0.5) * Math.PI * 1.1;
                double speed = (0.04 + 0.16 * random.nextDouble()) * (0.5 + 0.9 * force);
                double along = (random.nextDouble() * 2 - 1) * landing.half();
                level.addParticle(ChannelEffects.SPRAY.get(), at.x - dz * along + dx * 0.15, at.y + 0.05, at.z + dx * along + dz * 0.15,
                    (dx * Math.cos(angle) - dz * Math.sin(angle)) * speed, 0.06 + (0.1 + 0.34 * force) * Math.pow(random.nextDouble(), 1.4),
                    (dz * Math.cos(angle) + dx * Math.sin(angle)) * speed);
            }
        }
        if (force > .35f) {
            ChannelEffects.billow(level, at, dx, dz, landing.half(), force, random);
        }
    }

    /** The colour at a place of the river, blended with the water around it. A Ponder scene is a level of its own and shows plain water. */
    static int color(BlockAndTintGetter level, BlockPos pos) {
        boolean scene = level instanceof Level other && other != Minecraft.getInstance().level;
        if (scene) {
            return lighten(HSFluids.HOT_SPRING_WATER.color(), RUNNING_LIGHT);
        }
        int tint = blended(pos);
        var water = column(pos.getX(), pos.getZ());
        if (water == null || water.surface() != pos.getY()) {
            return tint;
        }
        // Search only on the surface, stopping at the first ring touching open water.
        var sample = new BlockPos.MutableBlockPos();
        for (int radius = 1; radius <= BLEND; radius++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) {
                        continue;
                    }
                    sample.setWithOffset(pos, dx, 0, dz);
                    if (level.getBlockState(sample).is(net.minecraft.world.level.block.Blocks.WATER)
                            && level.getFluidState(sample).isSource() && level.getBlockState(sample.above()).isAir()) {
                        int local = net.minecraft.client.renderer.BiomeColors.getAverageWaterColor(level, sample);
                        float share = (BLEND + 1 - radius) / (float) BLEND;
                        return FastColor.ARGB32.lerp(share * .9f, tint, local | 0xFF000000);
                    }
                }
            }
        }
        return tint;
    }

    private static int lighten(int color, float share) {
        return FastColor.ARGB32.color(FastColor.ARGB32.alpha(color), FastColor.ARGB32.lerp(share, color, LIGHT));
    }

    private static int blended(BlockPos pos) {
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
                int spilled = column != null || spill == null ? -1 : spill.water().index(x, z);
                if (column == null && (spilled < 0 || spilled >= spill.colors().length)) {
                    continue;
                }
                int color = column != null ? chunk.colors()[column.reach()] : spill.colors()[spilled];
                alpha += FastColor.ARGB32.alpha(color);
                red += FastColor.ARGB32.red(color);
                green += FastColor.ARGB32.green(color);
                blue += FastColor.ARGB32.blue(color);
                count++;
            }
        }
        if (count == 0) {
            return lighten(HSFluids.HOT_SPRING_WATER.color(), RUNNING_LIGHT);
        }
        return FastColor.ARGB32.color(alpha / count, red / count, green / count, blue / count);
    }

    static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) {
            return;
        }
        long now = mc.level.getGameTime();
        if (now % 2 == 0 && OrdinaryFalls.tick(mc.level, mc.gameRenderer.getMainCamera().getBlockPosition().getY())) {
            changed = true;
            WaterfallSounds.regroup();
        }
        var eye = mc.gameRenderer.getMainCamera().getPosition();
        var at = BlockPos.containing(eye);
        var centre = new ChunkPos(at);
        if (mc.level.getBlockState(at).is(HSBlocks.HOT_STREAM.get()) && eye.y < at.getY() + mc.level.getFluidState(at).getHeight(mc.level, at)) {
            PoolMist.submerge(color(mc.level, at));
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
                    effects(mc.level, new ChunkPos(x, z), chunk.water(), eye, now);
                }
            }
        }
    }

    private static void effects(ClientLevel level, ChunkPos chunk, StreamChunk water, Vec3 eye, long now) {
        var random = level.random;
        for (var column : water.columns()) {
            double distance = eye.distanceToSqr(chunk.getMinBlockX() + column.x() + .5, column.surface() + .5, chunk.getMinBlockZ() + column.z() + .5);
            int drop = column.top() - column.surface();
            if (distance > 40 * 40 && (drop < 6 || distance > 64 * 64)) {
                continue;
            }
            boolean steams = random.nextInt(24) == 0;
            // The falls are heard by WaterfallSounds. Here it is only the river that runs on.
            boolean sounds = now % 4 == 0 && drop == 0
                && eye.distanceToSqr(chunk.getMinBlockX() + column.x() + .5, column.surface() + .5, chunk.getMinBlockZ() + column.z() + .5) < 400;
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
