package net.createhotsprings.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import net.createhotsprings.flow.ChannelEffects.WaterSound;
import net.createhotsprings.flow.FallAcoustics;
import net.createhotsprings.flow.FallAcoustics.Column;
import net.createhotsprings.flow.FallAcoustics.Heard;
import net.createhotsprings.flow.WaterSurface;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;

/**
 * The waterfalls of the world, of hot rivers and, where the setting of {@link WaterLook} gives them their look, of ordinary water. They are found by
 * their blocks in all chunks that the client has, so that they are heard whether or not they have been seen, and each is heard by its size: see
 * {@link FallAcoustics}.
 */
final class WaterfallSounds {
    /** Chunks around the player that are looked through: as far as the greatest fall is heard. */
    private static final int RADIUS = SectionPos.blockToSectionCoord((int) FallAcoustics.FARTHEST);
    private static final int PER_TICK = 8;
    /** Ticks between looking through all of them again. Where blocks are seen to change, it is done at once. */
    private static final int ROUND = 100;
    /** Falls heard at once. */
    private static final int VOICES = 5;

    private static final Long2ObjectOpenHashMap<List<Column>> CHUNKS = new Long2ObjectOpenHashMap<>();
    private static final it.unimi.dsi.fastutil.longs.LongOpenHashSet SCANNED = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
    private static final LongLinkedOpenHashSet QUEUE = new LongLinkedOpenHashSet();
    /** Chunks that have come or changed, also told by the threads that build meshes. */
    private static final Set<Long> CHANGED = ConcurrentHashMap.newKeySet();
    private static final List<Group> GROUPS = new ArrayList<>();
    private static final List<Fall> PLAYING = new ArrayList<>();
    private static ClientLevel level;
    private static boolean regroup;
    private static int ticks;

    /** The columns of one fall and the space that they fill. */
    private static final class Group {
        final List<Column> columns;
        final Set<Long> keys;
        final AABB box;
        Column anchor;
        WaterSurface surface;

        Group(List<Column> columns, Set<Long> keys, AABB box) {
            this.columns = columns;
            this.keys = keys;
            this.box = box;
        }

        float audibility(Column nearest) {
            if (!SpringAudio.enabled()) {
                surface = null;
                return 1;
            }
            if (anchor != nearest || surface == null) {
                anchor = nearest;
                surface = WaterSurface.fall(nearest, columns);
            }
            return SpringAudio.audibility(surface);
        }
    }

    private WaterfallSounds() { }

    /** Whether a block is falling water that is heard: see {@link FallAcoustics#sounds}. */
    private static boolean falls(BlockState state) {
        return FallAcoustics.sounds(state, WaterLook.natural());
    }

    /** A chunk has come, or blocks of it may have changed: it is looked through before the others. */
    static void changed(long chunk) {
        SCANNED.remove(chunk);
        CHANGED.add(chunk);
    }

    static void onChunkLoad(ChunkEvent.Load event) {
        if (event.getLevel().isClientSide()) {
            changed(event.getChunk().getPos().toLong());
        }
    }

    static void unloaded(long chunk) {
        SCANNED.remove(chunk);
        CHANGED.remove(chunk);
        QUEUE.remove(chunk);
        regroup |= CHUNKS.remove(chunk) != null;
    }

    /** Looks through all chunks again at the next tick, as the setting changes which water is heard. */
    static void lookAgain() {
        SCANNED.clear();
        ticks = 0;
    }

    /** The falls that are only seen have changed. */
    static void regroup() {
        regroup = true;
    }

    static void clear() {
        var sounds = Minecraft.getInstance().getSoundManager();
        PLAYING.forEach(fall -> fall.stop(sounds));
        PLAYING.clear();
        CHUNKS.clear();
        SCANNED.clear();
        QUEUE.clear();
        CHANGED.clear();
        GROUPS.clear();
        level = null;
        ticks = 0;
    }

    static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (level != mc.level) {
            clear();
            level = mc.level;
        }
        if (level == null || mc.isPaused()) {
            return;
        }
        var eye = SpringAudio.ear();
        var centre = new ChunkPos(BlockPos.containing(eye));
        if (ticks % ROUND == 0) {
            look(centre);
        }
        for (var each = CHANGED.iterator(); each.hasNext();) {
            QUEUE.addAndMoveToFirst(each.next().longValue());
            each.remove();
        }
        for (int i = 0; i < PER_TICK && !QUEUE.isEmpty(); i++) {
            scan(QUEUE.removeFirstLong(), centre);
        }
        if (ticks++ % 4 != 0) {
            return;
        }
        if (regroup) {
            regroup = false;
            group();
        }
        play(mc.getSoundManager(), eye);
    }

    /** Queues unscanned chunks around the player, the near ones first, and forgets those that are left behind. */
    private static void look(ChunkPos centre) {
        for (var each = CHUNKS.keySet().iterator(); each.hasNext();) {
            var pos = new ChunkPos(each.nextLong());
            if (pos.getChessboardDistance(centre) > RADIUS) {
                each.remove();
                regroup = true;
            }
        }
        for (var each = SCANNED.iterator(); each.hasNext();) {
            var pos = new ChunkPos(each.nextLong());
            if (pos.getChessboardDistance(centre) > RADIUS) {
                each.remove();
            }
        }
        for (int ring = 0; ring <= RADIUS; ring++) {
            for (int x = -ring; x <= ring; x++) {
                for (int z = -ring; z <= ring; z++) {
                    if (Math.max(Math.abs(x), Math.abs(z)) == ring) {
                        long key = ChunkPos.asLong(centre.x + x, centre.z + z);
                        if (!SCANNED.contains(key)) {
                            QUEUE.add(key);
                        }
                    }
                }
            }
        }
    }

    private static void scan(long key, ChunkPos centre) {
        var pos = new ChunkPos(key);
        var chunk = pos.getChessboardDistance(centre) > RADIUS ? null
            : level.getChunkSource().getChunk(pos.x, pos.z, ChunkStatus.FULL, false);
        if (chunk instanceof LevelChunk) {
            SCANNED.add(key);
        }
        var found = chunk instanceof LevelChunk loaded ? columns(loaded) : List.<Column>of();
        var before = found.isEmpty() ? CHUNKS.remove(key) : CHUNKS.put(key, found);
        if (before == null ? !found.isEmpty() : !before.equals(found)) {
            regroup = true;
        }
    }

    /** The unbroken columns of falling water in a chunk, from the top section down. */
    private static List<Column> columns(LevelChunk chunk) {
        var found = new ArrayList<Column>();
        var tops = new int[256];
        java.util.Arrays.fill(tops, Integer.MIN_VALUE);
        int open = 0;
        var sections = chunk.getSections();
        for (int index = sections.length - 1; index >= 0; index--) {
            var section = sections[index];
            int low = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(index));
            // By the short list of the blocks in it, most sections are passed over at once.
            if (!section.maybeHas(WaterfallSounds::falls)) {
                if (open > 0) {
                    for (int i = 0; i < 256; i++) {
                        if (tops[i] != Integer.MIN_VALUE) {
                            add(found, chunk.getPos(), i, low + 16, tops[i]);
                            tops[i] = Integer.MIN_VALUE;
                        }
                    }
                    open = 0;
                }
                continue;
            }
            for (int y = 15; y >= 0; y--) {
                for (int i = 0; i < 256; i++) {
                    if (falls(section.getBlockState(i & 15, y, i >> 4))) {
                        if (tops[i] == Integer.MIN_VALUE) {
                            tops[i] = low + y;
                            open++;
                        }
                    } else if (tops[i] != Integer.MIN_VALUE) {
                        add(found, chunk.getPos(), i, low + y + 1, tops[i]);
                        tops[i] = Integer.MIN_VALUE;
                        open--;
                    }
                }
            }
        }
        for (int i = 0; i < 256; i++) {
            if (tops[i] != Integer.MIN_VALUE) {
                add(found, chunk.getPos(), i, level.getMinBuildHeight(), tops[i]);
            }
        }
        return List.copyOf(found);
    }

    private static void add(List<Column> found, ChunkPos chunk, int place, int bottom, int top) {
        int x = chunk.getMinBlockX() + (place & 15);
        int z = chunk.getMinBlockZ() + (place >> 4);
        if (!splashes(x, z, bottom, top)) {
            return;
        }
        var above = new BlockPos(x, top + 1, z);
        boolean open = level.getBrightness(LightLayer.SKY, above) > 0 || level.getBrightness(LightLayer.SKY, new BlockPos(x, bottom, z)) > 0;
        found.add(new Column(x, z, bottom, top, HotStreamClient.body(x, z), open));
    }

    /** Water that falls in the depth of other water makes no noise: there has to be air beside it. */
    private static boolean splashes(int x, int z, int bottom, int top) {
        var beside = new BlockPos.MutableBlockPos();
        for (int y : new int[] {top, (top + bottom) / 2, bottom}) {
            for (var side : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                if (level.getBlockState(beside.set(x + side.getStepX(), y, z + side.getStepZ())).isAir()) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void group() {
        var columns = new ArrayList<Column>();
        CHUNKS.values().forEach(columns::addAll);
        seen(columns);
        GROUPS.clear();
        for (var fall : FallAcoustics.falls(columns)) {
            var keys = new HashSet<Long>();
            var box = new AABB(new BlockPos(fall.getFirst().x(), fall.getFirst().bottom(), fall.getFirst().z()));
            for (var column : fall) {
                keys.add(column.key());
                box = box.minmax(new AABB(column.x(), column.bottom(), column.z(), column.x() + 1, column.top() + 1, column.z() + 1));
            }
            GROUPS.add(new Group(fall, keys, box));
        }
    }

    /** Where ordinary water looks as this mod draws it, some falls are seen to go on where the game has no water. */
    private static void seen(List<Column> columns) {
        var places = new HashMap<Long, Integer>();
        for (int i = 0; i < columns.size(); i++) {
            places.put(BlockPos.asLong(columns.get(i).x(), 0, columns.get(i).z()), i);
        }
        OrdinaryFalls.seen((x, z, bottom, top) -> {
            var same = places.get(BlockPos.asLong(x, 0, z));
            var real = same == null ? null : columns.get(same);
            if (real != null && real.bottom() <= top + 1 && bottom <= real.top() + 1) {
                // The water that is there and what goes on below it are one column.
                columns.set(same, new Column(x, z, Math.min(bottom, real.bottom()), Math.max(top, real.top()), real.body(), real.open()));
            } else {
                columns.add(new Column(x, z, bottom, top, 1, level.getBrightness(LightLayer.SKY, new BlockPos(x, top, z)) > 0));
            }
        });
    }

    /** One fall that reaches the player: where it is heard from, and how loud. */
    private record Audible(Group group, Heard heard, float volume, float reference, float range, float score, float priority) { }

    private static void play(SoundManager sounds, Vec3 eye) {
        float outside = FallAcoustics.open(level.getBrightness(LightLayer.SKY, BlockPos.containing(eye)));
        var audible = new ArrayList<Audible>();
        for (var group : GROUPS) {
            if (group.box.distanceToSqr(eye) >= FallAcoustics.FARTHEST * FallAcoustics.FARTHEST) {
                continue;
            }
            var heard = FallAcoustics.heard(group.columns, eye.x, eye.y, eye.z);
            float range = FallAcoustics.range(heard.size(), heard.open() ? outside : 0);
            float volume = FallAcoustics.volume(heard.size());
            float reference = FallAcoustics.reference(heard.size());
            float score = volume * FallAcoustics.carry(heard.distance(), reference, range);
            if (score > 0) {
                float priority = score * group.audibility(heard.column());
                audible.add(new Audible(group, heard, volume, reference, range, score, priority));
            }
        }
        // Those that play already stay where two are almost as loud.
        audible.sort(Comparator.comparingDouble((Audible each) -> -each.priority() * (playing(each.group()) == null ? 1 : 1.1f)));
        if (audible.size() > VOICES) {
            audible.subList(VOICES, audible.size()).clear();
        }
        float power = 0;
        float peak = 0;
        for (var each : audible) {
            power += each.score() * each.score();
            peak = Math.max(peak, each.score());
        }
        // Many falls side by side are louder than one, but not by all of their sum.
        float scale = audible.isEmpty() ? 1 : Math.min(1, 1.3f * peak / Mth.sqrt(power));

        var kept = new ArrayList<Fall>();
        for (var each : audible) {
            var fall = playing(each.group());
            if (fall == null) {
                fall = new Fall();
            } else {
                PLAYING.remove(fall);
            }
            fall.anchor = each.heard().column().key();
            fall.update(sounds, each, scale);
            kept.add(fall);
        }
        // The rest fade out by themselves.
        PLAYING.forEach(Fall::silence);
        PLAYING.removeIf(Fall::over);
        PLAYING.addAll(kept);
    }

    private static Fall playing(Group group) {
        for (var fall : PLAYING) {
            if (group.keys.contains(fall.anchor)) {
                return fall;
            }
        }
        return null;
    }

    /** The loops of one fall: the roar of water striking water and rock, the splashing of a small one and the deep rumble of a great one. */
    private static final class Fall {
        private static final WaterSound[] LAYERS = {WaterSound.FALL, WaterSound.TRICKLE, WaterSound.ROAR};
        private final LoopSound[] loops = new LoopSound[LAYERS.length];
        /** A column of it, by which it is known again when the columns are sorted anew. */
        private long anchor;

        void update(SoundManager sounds, Audible each, float scale) {
            var heard = each.heard();
            var at = new Vec3(heard.x(), heard.y(), heard.z());
            float size = heard.size();
            // Far off, the hiss of a fall is gone and its rumble is left.
            float far = (float) Mth.clamp(heard.distance() / each.range(), 0, 1);
            float great = smooth((size - .3f) / .45f);
            float volume = each.volume() * scale;
            aim(sounds, 0, at, volume * (1 - .5f * far * great), each, 1.12f - .24f * size);
            aim(sounds, 1, at, volume * .7f * smooth((.5f - size) / .4f) * (1 - far), each, 1);
            aim(sounds, 2, at, volume * great * (.6f + .4f * far), each, 1.08f - .16f * size);
        }

        private static float smooth(float t) {
            t = Mth.clamp(t, 0, 1);
            return t * t * (3 - 2 * t);
        }

        private void aim(SoundManager sounds, int layer, Vec3 at, float gain, Audible each, float pitch) {
            var loop = loops[layer];
            if (loop != null && (loop.isStopped() || !sounds.isActive(loop))) {
                loop = loops[layer] = null;
            }
            if (gain < .01f) {
                if (loop != null) {
                    loop.silence();
                }
                return;
            }
            if (loop == null) {
                loop = loops[layer] = new LoopSound(LAYERS[layer].event.get(), at);
                loop.aim(at, gain, each.reference(), each.range(), pitch, each.group().surface);
                sounds.play(loop);
                return;
            }
            loop.aim(at, gain, each.reference(), each.range(), pitch, each.group().surface);
            if (loop.stale()) {
                loop = loops[layer] = loop.renew(LAYERS[layer].event.get());
                sounds.play(loop);
            }
        }

        void silence() {
            for (var loop : loops) {
                if (loop != null) {
                    loop.silence();
                }
            }
        }

        boolean over() {
            for (var loop : loops) {
                if (loop != null && !loop.isStopped()) {
                    return false;
                }
            }
            return true;
        }

        void stop(SoundManager sounds) {
            for (var loop : loops) {
                if (loop != null) {
                    sounds.stop(loop);
                }
            }
        }
    }
}
