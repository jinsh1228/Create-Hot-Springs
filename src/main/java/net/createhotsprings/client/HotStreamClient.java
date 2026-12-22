package net.createhotsprings.client;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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
import net.neoforged.neoforge.event.level.ChunkEvent;

/** How a hot river looks and sounds: the colour of its water by stretch, steam over it, spray and the roar under its falls. */
final class HotStreamClient {
    /** Water clearer than this could hardly be seen running over pale rock. */
    private static final int LEAST_ALPHA = 0xA0;
    /** Shallow running water catches the sky; falling water is white with air. */
    private static final int LIGHT = 0xFFE4F6FA;
    private static final float RUNNING_LIGHT = 0.35f;
    private static final float FALLING_LIGHT = 0.7f;
    /** Colours blend across this many blocks where waters meet. */
    private static final int BLEND = 3;

    /** A chunk's water with the colour of each stretch and what it leaves on the rock. Read by the threads that build chunk meshes. */
    private record Tinted(StreamChunk water, int[] colors, List<MineralDeposit> deposits, int low, int high) { }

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
    }

    /** Draws the mineral film of the river into the mesh of a chunk section. */
    static void onSectionGeometry(AddSectionGeometryEvent event) {
        var origin = event.getSectionOrigin().immutable();
        var chunk = CHUNKS.get(ChunkPos.asLong(origin.getX() >> 4, origin.getZ() >> 4));
        if (chunk == null || event.getLevel() != Minecraft.getInstance().level || chunk.high() < origin.getY() || chunk.low() >= origin.getY() + 16) {
            return;
        }
        event.addRenderer(context -> {
            var film = new StreamFilm(context.getRegion(), context.getPoseStack().last(), context.getOrCreateChunkBuffer(RenderType.translucent()),
                origin);
            for (var column : chunk.water().columns()) {
                var deposit = Optional.of(chunk.deposits().get(column.reach()));
                int top = Math.min(column.top(), origin.getY() + 15);
                for (int y = Math.max(column.floor() + 1, origin.getY()); y <= top; y++) {
                    film.water(new BlockPos(origin.getX() + column.x(), y, origin.getZ() + column.z()), pos -> deposit);
                }
            }
        });
    }

    /** The colour at a place of the river, blended with the water around it. A Ponder scene is a level of its own and shows plain water. */
    static int color(BlockAndTintGetter level, BlockPos pos, boolean falling) {
        boolean scene = level instanceof Level other && other != Minecraft.getInstance().level;
        int color = scene ? lighten(HSFluids.HOT_SPRING_WATER.color(), RUNNING_LIGHT) : blended(pos);
        return falling ? lighten(FastColor.ARGB32.color(Math.max(0xC8, FastColor.ARGB32.alpha(color)), color), FALLING_LIGHT) : color;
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
            boolean splashes = drop > 0 && random.nextInt(drop >= 3 ? 3 : 8) == 0;
            boolean sounds = now % 4 == 0 && distance < 256;
            if (!steams && !splashes && !sounds || !level.getBlockState(pos).is(HSBlocks.HOT_STREAM.get())) {
                continue;
            }
            double surface = pos.getY() + 0.9;
            if (steams) {
                ChannelEffects.mist(level, pos, surface, reach.kelvin(), 0.7, random, true);
            }
            if (splashes) {
                double energy = Math.min(1, Math.sqrt(drop / 7.0));
                int spray = drop >= 3 ? 3 + Math.min(4, drop / 4) : 1;
                for (int i = 0; i < spray; i++) {
                    double angle = random.nextDouble() * Math.PI * 2;
                    double speed = (0.05 + 0.13 * random.nextDouble()) * (0.55 + 0.55 * energy);
                    level.addParticle(ChannelEffects.SPRAY.get(), pos.getX() + random.nextDouble(), surface + 0.05, pos.getZ() + random.nextDouble(),
                        Mth.cos((float) angle) * speed, 0.05 + (0.12 + 0.22 * energy) * Math.pow(random.nextDouble(), 1.6),
                        Mth.sin((float) angle) * speed);
                }
                if (drop >= 3 && random.nextInt(3) == 0) {
                    // The air at the foot of a fall is full of fine water, hot or not.
                    level.addParticle(ChannelEffects.STEAM.get(), pos.getX() + 0.5, surface + 0.2, pos.getZ() + 0.5,
                        random.nextGaussian() * 0.05, 0.015 + 0.03 * random.nextDouble(), random.nextGaussian() * 0.05);
                }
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
