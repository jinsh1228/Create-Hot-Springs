package net.createhotsprings.client;

import com.mojang.blaze3d.vertex.PoseStack;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.bath.PaneSketch;
import net.createhotsprings.bath.RoomClimate;
import net.createhotsprings.bath.SteamRoom;
import net.createhotsprings.flow.ChannelEffects;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
/** Steam that gathers in closed bathrooms, and what condenses out of it. */
final class IndoorSteam {
    private static final Map<BlockPos, Cloud> CLOUDS = new HashMap<>();
    private static final Map<BlockPos, Surveyed> SURVEYS = new HashMap<>();
    private static ClientLevel world;
    private static float fog;
    private static int ticks;

    private static final class Surveyed {
        net.createhotsprings.bath.BathShape shape;
        BlockPos start;
        SteamRoom room;
        int stamp = -1;
        int minX;
        int minY;
        int minZ;
        int maxX;
        int maxY;
        int maxZ;
        int seen;
    }

    private static final class Cloud {
        SteamRoom room;
        float density;
        boolean updated;
        double celsius;

        RoomClimate air(Level level, BlockPos pos) {
            return RoomClimate.of(RoomClimate.outside(level, pos), RoomClimate.outsideHumidity(level, pos), celsius, density);
        }
    }

    /** The fog on the windows and the drops of the ceilings around the player. */
    private static final RoomDew DEW = new RoomDew();
    /** The chunks looked at a second ago. The baths of a new one were steaming before the player came. */
    private static LongOpenHashSet known = new LongOpenHashSet();

    static {
        RoomClimate.sensed = IndoorSteam::climate;
    }

    /** The air of the bathroom around a position, or null where no bath steams. */
    private static RoomClimate climate(BlockPos pos) {
        for (var cloud : CLOUDS.values()) {
            if (cloud.room.contains(pos)) {
                return cloud.air(world, pos);
            }
        }
        return null;
    }

    private static void sample(BathSpoutBlockEntity bath, boolean settled) {
        if (!bath.shape().whole() || bath.water().isEmpty() || bath.water().kelvin() <= 298.15) {
            return;
        }
        var columns = bath.shape().columns();
        if (columns.isEmpty()) {
            return;
        }
        for (int i = 0; i < Math.min(columns.size(), 256); i++) {
            var column = columns.get((i + columns.size() / 2) % columns.size());
            if (bath.covered(column) || !world.hasChunkAt(column)
                    || !world.getBlockState(column.above()).getCollisionShape(world, column.above()).isEmpty()) {
                continue;
            }
            var start = column.above();
            var room = cachedSurvey(bath, start);
            if (room.cells().length == 0) {
                return;
            }
            var cloud = CLOUDS.computeIfAbsent(bath.getBlockPos(), key -> new Cloud());
            cloud.room = room;
            cloud.updated = true;
            cloud.celsius = bath.water().kelvin() - 273.15;
            cloud.density = settled ? SteamRoom.settled(cloud.celsius) : SteamRoom.advance(cloud.density, cloud.celsius, false);
            DEW.add(world, room, bath.getBlockPos(), cloud.air(world, bath.getBlockPos()), settled);
            return;
        }
    }

    private static SteamRoom cachedSurvey(BathSpoutBlockEntity bath, BlockPos start) {
        var key = bath.getBlockPos();
        var cached = SURVEYS.get(key);
        if (cached != null && cached.shape == bath.shape() && start.equals(cached.start)) {
            int current = ClientBlocks.areaStamp(cached.minX, cached.minY, cached.minZ, cached.maxX, cached.maxY, cached.maxZ);
            if (current == cached.stamp) {
                cached.seen = ticks;
                return cached.room;
            }
        }
        var room = SteamRoom.survey(world, start);
        if (cached == null) {
            cached = new Surveyed();
            SURVEYS.put(key.immutable(), cached);
        }
        cached.shape = bath.shape();
        cached.start = start.immutable();
        cached.room = room;
        cached.seen = ticks;
        long[] cells = room.cells();
        if (cells.length == 0) {
            cached.minX = start.getX() - 33;
            cached.maxX = start.getX() + 33;
            cached.minY = start.getY() - 1;
            cached.maxY = start.getY() + 17;
            cached.minZ = start.getZ() - 33;
            cached.maxZ = start.getZ() + 33;
        } else {
            int minX = start.getX();
            int maxX = start.getX();
            int minY = start.getY();
            int maxY = start.getY();
            int minZ = start.getZ();
            int maxZ = start.getZ();
            for (long cell : cells) {
                int cx = BlockPos.getX(cell);
                int cy = BlockPos.getY(cell);
                int cz = BlockPos.getZ(cell);
                if (cx < minX) {
                    minX = cx;
                }
                if (cx > maxX) {
                    maxX = cx;
                }
                if (cy < minY) {
                    minY = cy;
                }
                if (cy > maxY) {
                    maxY = cy;
                }
                if (cz < minZ) {
                    minZ = cz;
                }
                if (cz > maxZ) {
                    maxZ = cz;
                }
            }
            cached.minX = minX - 1;
            cached.maxX = maxX + 1;
            cached.minY = minY - 1;
            cached.maxY = maxY + 1;
            cached.minZ = minZ - 1;
            cached.maxZ = maxZ + 1;
        }
        cached.stamp = ClientBlocks.areaStamp(cached.minX, cached.minY, cached.minZ, cached.maxX, cached.maxY, cached.maxZ);
        return room;
    }

    static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (world != mc.level) {
            CLOUDS.clear();
            SURVEYS.clear();
            DEW.clear();
            known.clear();
            world = mc.level;
            fog = 0;
            ticks = 0;
        }
        if (world == null || mc.player == null || mc.isPaused()) {
            return;
        }
        if (ticks++ % 20 == 0) {
            CLOUDS.values().forEach(cloud -> cloud.updated = false);
            DEW.begin();
            var around = new LongOpenHashSet();
            var pos = mc.player.chunkPosition();
            for (int x = pos.x - 2; x <= pos.x + 2; x++) {
                for (int z = pos.z - 2; z <= pos.z + 2; z++) {
                    var chunk = world.getChunkSource().getChunkNow(x, z);
                    if (chunk == null) {
                        continue;
                    }
                    around.add(chunk.getPos().toLong());
                    boolean settled = !known.contains(chunk.getPos().toLong());
                    for (var entity : chunk.getBlockEntities().values()) {
                        if (entity instanceof BathSpoutBlockEntity bath && bath.underground()) {
                            CavernSteam.sample(bath);
                        } else if (entity instanceof BathSpoutBlockEntity bath) {
                            sample(bath, settled);
                        }
                    }
                }
            }
            CLOUDS.values().removeIf(cloud -> {
                if (!world.hasChunkAt(BlockPos.of(cloud.room.cells()[0]))) {
                    return true;
                }
                if (!cloud.updated) {
                    cloud.density = SteamRoom.advance(cloud.density, 0, true);
                }
                return cloud.density <= 0;
            });
            SURVEYS.values().removeIf(survey -> ticks - survey.seen > 100);
            known = around;
            DEW.finish(world, mc.player.position());
        }
        var camera = mc.gameRenderer.getMainCamera();
        var eye = camera.getBlockPosition();
        DEW.tick(world, camera.getPosition());
        DEW.windows.tick(world, camera.getPosition(), 1);
        var random = world.random;
        float steamShare = SteamLook.particleShare(world);
        float target = 0;
        int budget = 4;
        for (var cloud : CLOUDS.values()) {
            var cells = cloud.room.cells();
            float bottom = cloud.room.ceiling() + .75f - cloud.density * 7;
            if (cloud.room.contains(eye)) {
                target = Math.max(target, cloud.density * Mth.clamp((float) camera.getPosition().y - bottom + 1, 0, 1));
            }
            if (steamShare <= 0f) {
                continue;
            }
            int count = Math.min(budget, 1 + (int) (cloud.density * cells.length / 38));
            budget -= count;
            for (int i = 0; i < count; i++) {
                var p = BlockPos.of(cells[random.nextInt(cells.length)]);
                if (p.getY() + 1 < bottom || random.nextFloat() > cloud.density * steamShare || !world.isEmptyBlock(p)) {
                    continue;
                }
                world.addParticle(ChannelEffects.STEAM.get(), p.getX() + random.nextDouble(), p.getY() + .45,
                    p.getZ() + random.nextDouble(), random.nextGaussian() * .01, .001, random.nextGaussian() * .01);
            }
        }
        fog = Mth.approach(fog, target, .025f);
    }

    /** Whether a finger would leave a mark on this side of a block. */
    static boolean fogged(BlockPos pos, Direction side) {
        return DEW.windows.fogged(pos, side);
    }

    /** Wipes a square of a fogged pane. False where nothing changes. */
    static boolean wipe(SteamRoom.Pane pane, int square) {
        return DEW.windows.wipe(pane, square);
    }

    static float opacity() {
        return fog;
    }

    static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || DEW.windows.dry() || ShaderPacks.shadows()) {
            return;
        }
        var eye = event.getCamera().getPosition();
        var origin = DEW.windows.origin();
        var stack = event.getPoseStack();
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        stack.pushPose();
        stack.translate(origin.getX() - eye.x, origin.getY() - eye.y, origin.getZ() - eye.z);
        DEW.windows.draw(stack.last(), ShaderWater.foam(buffers), event.getPartialTick().getGameTimeDeltaPartialTick(false));
        stack.popPose();
        ShaderWater.finishFoam(buffers);
    }

    // ---------------------------------------------------------------- Ponder scenes

    /** The air of a bathroom in a scene: a winter's day, and five times as fast as in the world. */
    private static final class Scene {
        final RoomDew dew = new RoomDew();
        float density;
        /** When its last four ticks were run, in milliseconds: they are shown one after the other. */
        long moved;
    }

    private static final Map<BathSpoutBlockEntity, Scene> SCENES = new WeakHashMap<>();
    private static final double SCENE_CELSIUS = -5;
    private static final double SCENE_HUMIDITY = .6;

    /** Four ticks of a bath in a level other than the player's. */
    static void scene(BathSpoutBlockEntity bath) {
        var level = bath.getLevel();
        var columns = bath.shape().columns();
        if (level == null || columns.isEmpty() || columns.size() > 256) {
            return;
        }
        var room = SteamRoom.survey(level, columns.get(columns.size() / 2).above());
        boolean closed = room.cells().length > 0 && bath.water().kelvin() > 298.15;
        var scene = SCENES.get(bath);
        if (scene == null) {
            if (!closed) {
                return;
            }
            scene = new Scene();
            SCENES.put(bath, scene);
        }
        double celsius = bath.water().kelvin() - 273.15;
        scene.density = SteamRoom.advance(scene.density, celsius, !closed);
        scene.dew.begin();
        if (closed) {
            scene.dew.add(level, room, bath.getBlockPos(), RoomClimate.of(SCENE_CELSIUS, SCENE_HUMIDITY, celsius, scene.density), false);
        }
        scene.dew.finish(level, null);
        for (int i = 0; i < 4; i++) {
            scene.dew.tick(level, null);
        }
        scene.dew.windows.tick(level, null, 4);
        scene.moved = Util.getMillis();
    }

    /** A finger moves over the windows of a scene, along a line between two points on them. */
    static void sketch(BathSpoutBlockEntity bath, Direction side, Vec3 from, Vec3 to) {
        var scene = SCENES.get(bath);
        if (scene == null) {
            return;
        }
        var glass = BlockPos.containing(from);
        PaneSketch.stroke(PaneSketch.across(side, from), PaneSketch.up(side, from), PaneSketch.across(side, to), PaneSketch.up(side, to),
            (across, up) -> scene.dew.windows.wipe(new SteamRoom.Pane(PaneSketch.pane(glass, side, across, up), side), PaneSketch.square(across, up)));
    }

    /** Draws the windows of the bath's room in a scene; the pose stands at the spout. */
    static void drawScene(BathSpoutBlockEntity bath, PoseStack stack, MultiBufferSource buffers) {
        var scene = SCENES.get(bath);
        if (scene == null || scene.dew.windows.dry()) {
            return;
        }
        var offset = scene.dew.windows.origin().subtract(bath.getBlockPos());
        stack.pushPose();
        stack.translate(offset.getX(), offset.getY(), offset.getZ());
        scene.dew.windows.draw(stack.last(), BathSpoutRenderer.translucent(buffers), Math.min(1, (Util.getMillis() - scene.moved) / 200f));
        stack.popPose();
    }
}
