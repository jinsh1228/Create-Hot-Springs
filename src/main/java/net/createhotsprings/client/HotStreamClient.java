package net.createhotsprings.client;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.createhotsprings.bath.BathHygiene;
import net.createhotsprings.bath.BathWaterColor;
import net.createhotsprings.bath.MineralDeposit;
import net.createhotsprings.flow.ChannelEffects;
import net.createhotsprings.flow.ChannelEffects.WaterSound;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSFluids;
import net.createhotsprings.river.StreamChunk;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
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

/** How a hot river looks and sounds: the colour of its water by stretch, steam over it, spray and the roar under its falls. */
final class HotStreamClient {
    /** Water clearer than this could hardly be seen running over pale rock. */
    private static final int LEAST_ALPHA = 0xA0;
    /** Shallow running water catches the sky. */
    private static final int LIGHT = 0xFFE4F6FA;
    private static final float RUNNING_LIGHT = 0.35f;
    /** Colours blend across this many blocks where waters meet. */
    private static final int BLEND = 3;

    /** A chunk's water with the colour of each stretch and what it leaves on the rock. Read by the threads that build chunk meshes. */
    private record Tinted(StreamChunk water, int[] colors, List<MineralDeposit> deposits, int low, int high) { }

    /** How many chunks away the feet of falls are drawn. */
    private static final int FEET = 5;
    private static final Map<Long, Tinted> CHUNKS = new ConcurrentHashMap<>();

    private HotStreamClient() { }

    static void receive(LevelChunk chunk, StreamChunk water) {
        int[] colors = water.reaches().stream().mapToInt(reach -> {
            int color = BathWaterColor.of(reach.water(), BathHygiene.Quality.FRESH);
            return lighten(FastColor.ARGB32.color(Math.max(LEAST_ALPHA, FastColor.ARGB32.alpha(color)), color), RUNNING_LIGHT);
        }).toArray();
        int low = water.columns().stream().mapToInt(StreamChunk.Water::floor).min().orElse(0);
        int high = water.columns().stream().mapToInt(StreamChunk.Water::top).max().orElse(-1);
        var deposits = water.reaches().stream().map(reach -> MineralDeposit.lasting(reach.water())).toList();
        CHUNKS.put(chunk.getPos().toLong(), new Tinted(water, colors, deposits, low, high));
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

    static void onChunkUnload(ChunkEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            CHUNKS.remove(event.getChunk().getPos().toLong());
        }
    }

    static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        CHUNKS.clear();
        feet = new StreamFoot();
    }

    private static StreamFilm.Source source(int x, int z) {
        var chunk = CHUNKS.get(ChunkPos.asLong(x >> 4, z >> 4));
        var column = chunk == null ? null : chunk.water().column(x, z).orElse(null);
        return column == null ? null : new StreamFilm.Source(column, chunk.deposits().get(column.reach()));
    }

    private static StreamChunk.Water column(int x, int z) {
        var chunk = CHUNKS.get(ChunkPos.asLong(x >> 4, z >> 4));
        return chunk == null ? null : chunk.water().column(x, z).orElse(null);
    }

    /** Draws the falls of the river and the crust on the rock around it into the mesh of a chunk section. */
    static void onSectionGeometry(AddSectionGeometryEvent event) {
        var origin = event.getSectionOrigin().immutable();
        if (CHUNKS.isEmpty() || event.getLevel() != Minecraft.getInstance().level || !near(origin)) {
            return;
        }
        event.addRenderer(context -> {
            var out = context.getOrCreateChunkBuffer(RenderType.translucent());
            var film = new StreamFilm(context.getRegion(), context.getPoseStack().last(), out, origin, HotStreamClient::source,
                pos -> true);
            for (int x = origin.getX(); x < origin.getX() + 16; x++) {
                for (int z = origin.getZ(); z < origin.getZ() + 16; z++) {
                    film.column(x, z, origin.getY(), origin.getY() + 16);
                    var column = column(x, z);
                    if (column != null && column.falls()) {
                        StreamFall.draw(context.getRegion(), context.getPoseStack(), out, origin, HotStreamClient::column, x, z, column,
                            blended(new BlockPos(x, column.surface(), z)), origin.getY(), origin.getY() + 16);
                    }
                }
            }
        });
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

    private static StreamFoot feet(ChunkPos centre) {
        var found = new StreamFoot();
        for (int cx = centre.x - FEET; cx <= centre.x + FEET; cx++) {
            for (int cz = centre.z - FEET; cz <= centre.z + FEET; cz++) {
                var chunk = CHUNKS.get(ChunkPos.asLong(cx, cz));
                if (chunk == null) {
                    continue;
                }
                for (var column : chunk.water().columns()) {
                    if (column.falls()) {
                        found.add(HotStreamClient::column, (cx << 4) + column.x(), (cz << 4) + column.z(),
                            chunk.water().reaches().get(column.reach()).flow());
                    }
                }
            }
        }
        return found;
    }

    /** The feet of the falls move and so are no part of a mesh. They lie on the water, which has to be drawn before them. */
    static void onRender(RenderLevelStageEvent event) {
        var mc = Minecraft.getInstance();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || mc.level == null || feet.landings().isEmpty()) {
            return;
        }
        var eye = event.getCamera().getPosition();
        var buffers = mc.renderBuffers().bufferSource();
        float time = (mc.level.getGameTime() % 24000 + event.getPartialTick().getGameTimeDeltaPartialTick(false)) / 20f;
        feet.draw(mc.level, event.getPoseStack(), buffers.getBuffer(RenderType.translucent()), eye, eye, FEET * 16, time);
        buffers.endBatch(RenderType.translucent());
    }

    /** Spray thrown from the foot of a fall and the cloud of fine water that rolls away from it, hot or not. */
    private static void spray(ClientLevel level, StreamFoot.Landing landing, Vec3 eye) {
        var random = level.random;
        double distance = eye.distanceToSqr(landing.strike());
        if (distance > 64 * 64 || !level.getBlockState(landing.pool()).is(HSBlocks.HOT_STREAM.get())) {
            return;
        }
        float force = landing.force();
        var at = landing.strike();
        var out = landing.from().getOpposite();
        if (distance < 32 * 32 && random.nextFloat() < .15f + .85f * force) {
            for (int i = 0; i < 1 + 5 * force; i++) {
                double angle = (random.nextDouble() - 0.5) * Math.PI * 1.1;
                double speed = (0.04 + 0.16 * random.nextDouble()) * (0.5 + 0.9 * force);
                double along = random.nextDouble() - 0.5;
                level.addParticle(ChannelEffects.SPRAY.get(), at.x + out.getClockWise().getStepX() * along + out.getStepX() * 0.15, at.y + 0.05,
                    at.z + out.getClockWise().getStepZ() * along + out.getStepZ() * 0.15,
                    (out.getStepX() * Math.cos(angle) + out.getClockWise().getStepX() * Math.sin(angle)) * speed,
                    0.06 + (0.1 + 0.34 * force) * Math.pow(random.nextDouble(), 1.4),
                    (out.getStepZ() * Math.cos(angle) + out.getClockWise().getStepZ() * Math.sin(angle)) * speed);
            }
        }
        if (landing.drop() >= 1.5f && random.nextFloat() < 0.7f * force * force + 0.03f) {
            double push = (0.015 + 0.05 * random.nextDouble()) * (0.4 + force);
            double sway = random.nextGaussian() * 0.02 * (0.4 + force);
            double along = random.nextDouble() - 0.5;
            level.addParticle(ChannelEffects.STEAM.get(), true, at.x + out.getClockWise().getStepX() * along + out.getStepX() * 0.3,
                at.y + 0.1 + 0.5 * force * random.nextDouble(), at.z + out.getClockWise().getStepZ() * along + out.getStepZ() * 0.3,
                out.getStepX() * push + out.getClockWise().getStepX() * sway, 0.008 + 0.03 * random.nextDouble() * (0.4 + force),
                out.getStepZ() * push + out.getClockWise().getStepZ() * sway);
        }
    }

    /** The colour at a place of the river, blended with the water around it. A Ponder scene is a level of its own and shows plain water. */
    static int color(BlockAndTintGetter level, BlockPos pos) {
        boolean scene = level instanceof Level other && other != Minecraft.getInstance().level;
        return scene ? lighten(HSFluids.HOT_SPRING_WATER.color(), RUNNING_LIGHT) : blended(pos);
    }

    private static int lighten(int color, float share) {
        return FastColor.ARGB32.color(FastColor.ARGB32.alpha(color), FastColor.ARGB32.lerp(share, color, LIGHT));
    }

    private static int blended(BlockPos pos) {
        int[] sum = new int[4];
        int count = 0;
        for (int dx = -BLEND; dx <= BLEND; dx++) {
            for (int dz = -BLEND; dz <= BLEND; dz++) {
                int x = pos.getX() + dx;
                int z = pos.getZ() + dz;
                var chunk = CHUNKS.get(ChunkPos.asLong(x >> 4, z >> 4));
                var column = chunk == null ? null : chunk.water().column(x, z).orElse(null);
                if (column == null) {
                    continue;
                }
                int color = chunk.colors()[column.reach()];
                sum[0] += FastColor.ARGB32.alpha(color);
                sum[1] += FastColor.ARGB32.red(color);
                sum[2] += FastColor.ARGB32.green(color);
                sum[3] += FastColor.ARGB32.blue(color);
                count++;
            }
        }
        if (count == 0) {
            return lighten(HSFluids.HOT_SPRING_WATER.color(), RUNNING_LIGHT);
        }
        int total = count;
        int[] mean = Arrays.stream(sum).map(value -> value / total).toArray();
        return FastColor.ARGB32.color(mean[0], mean[1], mean[2], mean[3]);
    }

    static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused() || CHUNKS.isEmpty()) {
            return;
        }
        long now = mc.level.getGameTime();
        var eye = mc.gameRenderer.getMainCamera().getPosition();
        var centre = new ChunkPos(BlockPos.containing(eye));
        if (now % 20 == 0) {
            feet = feet(centre);
        }
        for (var landing : feet.landings()) {
            spray(mc.level, landing, eye);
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
            var pos = new BlockPos(chunk.getMinBlockX() + column.x(), column.surface(), chunk.getMinBlockZ() + column.z());
            var reach = water.reaches().get(column.reach());
            double distance = eye.distanceToSqr(Vec3.atCenterOf(pos));
            int drop = column.top() - column.surface();
            if (distance > 40 * 40 && (drop < 6 || distance > 64 * 64)) {
                continue;
            }
            boolean steams = random.nextInt(24) == 0;
            boolean sounds = now % 4 == 0 && distance < 256;
            if (!steams && !sounds || !level.getBlockState(pos).is(HSBlocks.HOT_STREAM.get())) {
                continue;
            }
            double surface = pos.getY() + 0.9;
            if (steams) {
                ChannelEffects.mist(level, pos, surface, reach.kelvin(), 0.7, random, true);
            }
            if (sounds) {
                var at = Vec3.atCenterOf(pos);
                float rate = Math.min(16, reach.flow() * 0.6f);
                if (drop > 0) {
                    ChannelEffects.audio.emit(level, at, WaterSound.FALL, rate, drop);
                } else {
                    ChannelEffects.audio.emit(level, at, WaterSound.STREAM, rate * 0.5f, 0);
                }
            }
        }
    }
}
