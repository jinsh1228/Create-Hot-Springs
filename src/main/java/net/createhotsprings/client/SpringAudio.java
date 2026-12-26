package net.createhotsprings.client;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.config.HSClientConfig;
import net.createhotsprings.flow.AcousticTrace;
import net.createhotsprings.flow.AcousticTrace.Path;
import net.createhotsprings.flow.WaterSurface;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;

public final class SpringAudio {
    private static final int JUMP_TICKS = 12;
    private static final List<Voice> voices = new ArrayList<>();
    private static final Map<Vec3, Route> routes = new LinkedHashMap<>();
    private static final Map<WaterSurface, WaterSurface.Sound> surfaces = new IdentityHashMap<>();
    private static final LongOpenHashSet changed = new LongOpenHashSet();
    private static final SpringEffects effects = new SpringEffects();
    private static ChannelAccess access;
    private static ClientLevel level;
    private static AcousticTrace trace;
    private static SpringRoom room;
    private static SpringRoom.Response last;
    private static Entity listener;
    private static Vec3 ear = Vec3.ZERO;
    private static Vec3 offset = Vec3.ZERO;
    private static double ground;
    private static int airborne;
    private static int tick;
    private static int fade;
    private static int cursor;
    private static boolean enabled;

    public interface ChannelControl {
        void hotSprings$scale(float scale);
        void hotSprings$offset(Vec3 offset, Vec3 position);
    }

    private SpringAudio() { }

    static SpringRoom.Response response() {
        return room.response();
    }

    static boolean enabled() {
        return enabled;
    }

    public static void changed(ClientLevel world, BlockPos pos) {
        if (enabled && level == world) {
            changed.add(SectionPos.asLong(pos));
        }
    }

    static void loaded(ChunkEvent.Load event) {
        chunk(event);
    }

    static void unloaded(ChunkEvent.Unload event) {
        chunk(event);
    }

    private static void chunk(ChunkEvent event) {
        if (enabled && event.getLevel() == level) {
            var at = event.getChunk().getPos();
            for (int y = level.getMinSection(); y < level.getMaxSection(); y++) {
                changed.add(SectionPos.asLong(at.x, y, at.z));
            }
        }
    }

    static boolean intersects(LongOpenHashSet sections, LongOpenHashSet dirty) {
        for (var it = sections.iterator(); it.hasNext();) {
            if (dirty.contains(it.nextLong())) {
                return true;
            }
        }
        return false;
    }

    static Vec3 ear() {
        return enabled ? ear : Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
    }

    private static boolean jumping(Entity entity) {
        return airborne <= JUMP_TICKS && !entity.onGround() && entity.getY() >= ground && entity.getY() - ground <= 1.35
            && !entity.isInWaterOrBubble() && !entity.isPassenger() && !entity.isSpectator()
            && !(entity instanceof Player player && player.getAbilities().flying);
    }

    private static Vec3 listen(Minecraft mc, boolean use) {
        var entity = mc.getCameraEntity();
        if (!use || entity == null) {
            listener = null;
            return Vec3.ZERO;
        }
        if (listener != entity || level != mc.level || entity.position().distanceToSqr(ear) > 32 * 32) {
            listener = entity;
            airborne = JUMP_TICKS + 1;
        }
        if (entity.onGround()) {
            ground = entity.getY();
            airborne = 0;
        } else if (airborne <= JUMP_TICKS && !mc.isPaused()) {
            airborne++;
            if (!jumping(entity)) {
                airborne = JUMP_TICKS + 1;
            }
        }
        return jumping(entity) ? new Vec3(entity.getX(), ground + entity.getEyeHeight(), entity.getZ()) : entity.getEyePosition();
    }

    // Minecraft moves the OpenAL listener with the camera. Translate only our channels by the same offset.
    public static void align(Camera camera) {
        if (!enabled || listener == null || !camera.isInitialized() || camera.getEntity() != listener) {
            return;
        }
        Vec3 shift = Vec3.ZERO;
        boolean hold = jumping(listener);
        if (camera.isDetached() || hold) {
            var eye = listener.getEyePosition(camera.getPartialTickTime());
            shift = camera.getPosition().subtract(eye.x, hold ? ground + listener.getEyeHeight() : eye.y, eye.z);
        }
        if (!offset.equals(shift)) {
            offset = shift;
            for (var voice : voices) {
                voice.align(shift);
            }
        }
    }

    static void begin(ClientTickEvent.Pre event) {
        var mc = Minecraft.getInstance();
        boolean use = mc.level != null && !LoopSound.PHYSICS && HSClientConfig.ACOUSTICS.get();
        Vec3 now = listen(mc, use);
        surfaces.clear();
        if (level != mc.level || enabled != use || enabled && ear.distanceToSqr(now) > 32 * 32) {
            if (LoopSound.PHYSICS && level == null && mc.level != null) {
                LogUtils.getLogger().info("Deferring hot spring acoustics to Sound Physics Remastered");
            }
            if (access != null) {
                for (var voice : voices) {
                    voice.detach();
                }
                access.executeOnChannels(channels -> effects.close());
            }
            if (level != mc.level) {
                voices.clear();
                access = null;
            }
            level = mc.level;
            offset = Vec3.ZERO;
            ear = now;
            enabled = use;
            routes.clear();
            changed.clear();
            room = use ? new SpringRoom() : null;
            trace = use ? new AcousticTrace(level) : null;
            last = null;
            fade = 0;
        }
        if (!enabled || mc.isPaused()) {
            return;
        }
        tick++;
        ear = now;
        trace.reset();
        if (!changed.isEmpty()) {
            room.invalidate(changed);
            for (var route : routes.values()) {
                if (intersects(route.sections, changed)) {
                    route.dirty = true;
                }
            }
            changed.clear();
        }
        room.listen(trace, ear);
        for (int i = 0; i < voices.size() && trace.raysLeft() > 8 && trace.cellsLeft() > 256; i++) {
            var voice = voices.get((cursor + i) % voices.size());
            if (voice.at != null && !voice.handle.isStopped()) {
                if (voice.surface() == null) {
                    route(voice.at).update(false);
                } else {
                    measure(voice.surface());
                }
            }
        }
    }

    public static void prepare(SoundInstance sound, Map<SoundInstance, ChannelAccess.ChannelHandle> channels, ChannelAccess owner) {
        if (!sound.getLocation().getNamespace().equals(CreateHotSprings.MOD_ID) || sound.isRelative() || sound.getSource() == SoundSource.MUSIC
                || sound.getSource() == SoundSource.RECORDS || LoopSound.PHYSICS || !Minecraft.getInstance().isSameThread()
                || level == null || level != Minecraft.getInstance().level || SteamLayer.inPonder(Minecraft.getInstance().screen)) {
            return;
        }
        var handle = channels.get(sound);
        if (handle != null) {
            access = owner;
            var voice = new Voice(sound, handle);
            voices.add(voice);
            if (enabled) {
                voice.update(true);
            }
        }
    }

    // stopAll has joined the sound thread and destroyed all channels. The old context is still current.
    public static void release() {
        voices.clear();
        access = null;
        last = null;
        effects.close();
    }

    static float audibility(Vec3 source, WaterSurface surface) {
        if (!enabled) {
            return 1;
        }
        if (surface != null) {
            return audibility(surface);
        }
        var route = route(source);
        route.update(false);
        return route.path.gain();
    }

    static float audibility(WaterSurface surface) {
        var heard = measure(surface);
        return heard == null ? 0 : heard.gain();
    }

    private static WaterSurface.Sound measure(WaterSurface surface) {
        return surfaces.computeIfAbsent(surface, SpringAudio::sample);
    }

    private static WaterSurface.Sound sample(WaterSurface surface) {
        var points = surface.points();
        for (int i = 0; i < points.size(); i++) {
            var route = route(points.get(i).at());
            if (route.ridge == null) {
                route.ridge = new AcousticTrace.Ridge();
                route.dirty = true;
            }
            route.update(false);
            surface.receive(i, route.sample());
        }
        return surface.heard(ear);
    }

    private static Route route(Vec3 source) {
        var route = routes.computeIfAbsent(source, Route::new);
        route.used = tick;
        return route;
    }

    static void finish(ClientTickEvent.Post event) {
        voices.removeIf(voice -> voice.handle.isStopped());
        if (!enabled || Minecraft.getInstance().isPaused()) {
            return;
        }
        if (access != null) {
            var target = response();
            if (target != last) {
                last = target;
                fade = 32;
            }
            if (fade > 0) {
                access.executeOnChannels(channels -> effects.move(target));
                fade--;
            }
        }
        int count = voices.size();
        for (int i = 0; i < count; i++) {
            voices.get((cursor + i) % count).update(false);
        }
        cursor = count == 0 ? 0 : (cursor + 1) % count;
        routes.values().removeIf(route -> tick - route.used > 16);
        for (var route : routes.values()) {
            if (trace.raysLeft() <= 4 || trace.cellsLeft() < 80) {
                break;
            }
            if (tick - route.used <= 4) {
                route.update(false);
            }
        }
        for (var route : routes.values()) {
            if (trace.raysLeft() < 2 || trace.cellsLeft() < 32) {
                break;
            }
            if (route.used == tick) {
                route.over();
                route.detour();
            }
        }
    }

    private static final class Route {
        final Vec3 source;
        final LongOpenHashSet sections = new LongOpenHashSet();
        Vec3 listener;
        double distance;
        Path direct = Path.CLEAR;
        Path path = Path.CLEAR;
        Path completed;
        int completedAt;
        int used;
        int measured;
        int tried = -1;
        int attempt;
        int remaining;
        int bend = -1;
        AcousticTrace.Ridge ridge;
        boolean pending;
        boolean dirty = true;

        Route(Vec3 source) {
            this.source = source;
        }

        // Replacing just one point by silence while its detour waits for the next tick moves the whole fall.
        Path sample() {
            if (!pending && !dirty) {
                completed = path;
                completedAt = tick;
            }
            return tick - completedAt <= 20 ? completed : null;
        }

        void update(boolean urgent) {
            if (tried == tick || !dirty && (listener.distanceToSqr(ear) < .04 || tick - measured < (distance > 32 ? 10 : pending ? 4 : 2))) {
                return;
            }
            if (urgent || trace.raysLeft() > 4 && trace.cellsLeft() > 80) {
                tried = tick;
                trace.watch(sections);
                sections.clear();
                var result = trace.trace(source, ear, false, ridge);
                if (result != null) {
                    direct = path = result;
                    measured = tick;
                    listener = ear;
                    distance = source.distanceTo(listener);
                    dirty = false;
                    if (result.middle() == 0 || distance > 32) {
                        bend = -1;
                        remaining = 0;
                    } else {
                        remaining = AcousticTrace.BENDS;
                        if (bend >= 0) {
                            attempt = bend;
                            detour();
                        }
                    }
                    pending = ridge != null && result.middle() > 0;
                    if (pending && trace.raysLeft() > 6 && trace.cellsLeft() > 160) {
                        over();
                    }
                    return;
                }
            }
            if (ridge == null && tick - measured > 20) {
                direct = path = Path.CLEAR;
            }
        }

        void over() {
            if (!pending || dirty || trace.raysLeft() < 3 || trace.cellsLeft() < 32) {
                return;
            }
            trace.watch(sections);
            var result = trace.over(source, listener, direct, ridge);
            if (result != null) {
                pending = false;
                if (result.gain() > path.gain()) {
                    path = result;
                }
            }
        }

        void detour() {
            if (dirty || remaining == 0 || trace.raysLeft() < 2) {
                return;
            }
            trace.watch(sections);
            var result = trace.around(source, listener, direct, attempt);
            if (result != null) {
                if (result.gain() > direct.gain()) {
                    bend = attempt;
                    remaining = 0;
                    if (result.gain() > path.gain()) {
                        path = result;
                    }
                } else {
                    bend = -1;
                    remaining--;
                    attempt = (attempt + 1) % AcousticTrace.BENDS;
                }
            }
        }
    }

    private static final class Voice {
        final SoundInstance sound;
        final ChannelAccess.ChannelHandle handle;
        final float send;
        final boolean roar;
        Vec3 at;
        Vec3 position;
        float gain = -1;
        float high;
        float wet;
        float radius;
        Vec3 shift = Vec3.ZERO;

        Voice(SoundInstance sound, ChannelAccess.ChannelHandle handle) {
            this.sound = sound;
            this.handle = handle;
            String id = sound.getLocation().getPath();
            roar = id.equals("waterfall_roar");
            send = switch (id) {
                case "water_drip", "drip_floor", "shishi_tip", "shishi_knock" -> .9f;
                default -> sound instanceof LoopSound ? .32f : .58f;
            };
        }

        private Vec3 emission(Vec3 origin) {
            if (sound instanceof LoopSound || sound instanceof FixtureSound) {
                return origin;
            }
            var pos = BlockPos.containing(origin);
            if (!Vec3.atCenterOf(pos).equals(origin)) {
                return origin;
            }
            var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
            if (chunk == null) {
                return origin;
            }
            var state = chunk.getBlockState(pos);
            var shape = state.getCollisionShape(level, pos);
            if (shape.isEmpty()) {
                return origin;
            }
            return switch (sound.getLocation().getPath()) {
                case "shishi_knock", "shishi_tip", "loyly", "steamer_load", "steamer_done", "flume_lid_on", "flume_lid_off" ->
                    origin.add(0, shape.max(Direction.Axis.Y) - .49, 0);
                case "tap_open", "tap_close" -> origin.add(0, shape.min(Direction.Axis.Y) - .51, 0);
                default -> origin;
            };
        }

        private WaterSurface surface() {
            return sound instanceof LoopSound loop ? loop.surface() : null;
        }

        void update(boolean start) {
            if (position == null || position.x != sound.getX() || position.y != sound.getY() || position.z != sound.getZ()) {
                position = new Vec3(sound.getX(), sound.getY(), sound.getZ());
                at = emission(position);
            }
            var surface = surface();
            float target;
            float treble;
            float indirect;
            double distance;
            float width = 0;
            Vec3 direction = Vec3.ZERO;
            if (surface != null) {
                var heard = measure(surface);
                if (heard == null && gain >= 0) {
                    return;
                }
                target = heard == null ? 0 : heard.gain();
                treble = heard == null ? 1 : heard.high();
                indirect = heard == null ? 0 : heard.indirect();
                distance = at.distanceTo(ear);
                if (heard != null) {
                    width = heard.radius();
                    direction = heard.centre().subtract(at);
                }
            } else {
                var route = route(at);
                route.update(start && !(sound instanceof LoopSound));
                target = route.path.gain();
                treble = route.path.high();
                distance = route.distance;
                var turn = route.path.turn();
                indirect = turn == null ? 0 : 1;
                if (turn != null) {
                    Vec3 arrival = at.lerp(turn, .6).subtract(ear);
                    if (arrival.lengthSqr() > 1e-6) {
                        direction = arrival.normalize().scale(at.distanceTo(ear)).add(ear).subtract(at);
                    }
                }
                if (sound instanceof LoopSound) {
                    width = roar || sound.getLocation().getPath().equals("falling_water") ? 1.6f : .65f;
                }
            }
            if (roar) {
                treble = Mth.sqrt(treble);
            }
            float rate = surface == null ? .42f : .2f;
            double change = shift.distanceToSqr(direction);
            if (change > .0001 || shift != Vec3.ZERO && direction == Vec3.ZERO) {
                shift = gain < 0 || change <= .0001 ? direction : shift.lerp(direction, rate);
                align(offset);
            } else if (gain < 0 && offset != Vec3.ZERO) {
                align(offset);
            }
            if (Math.abs(radius - width) > .02f) {
                float next = gain < 0 ? width : Mth.lerp(rate, radius, width);
                radius = next;
                handle.execute(channel -> effects.radius(channel, next));
            }
            float roomGain = send * (.68f + .42f * Mth.clamp((float) (distance / 10), 0, 1));
            roomGain *= Mth.lerp(.4f * indirect, target, Mth.sqrt(target));
            if (gain >= 0 && Math.abs(gain - target) < .001f && Math.abs(high - treble) < .001f && Math.abs(wet - roomGain) < .001f) {
                return;
            }
            float g = gain < 0 ? target : Mth.lerp(rate, gain, target);
            float h = gain < 0 ? treble : Mth.lerp(rate, high, treble);
            float w = gain < 0 ? roomGain : Mth.lerp(.25f, wet, roomGain);
            wet = w;
            gain = g;
            high = h;
            var response = room.response();
            handle.execute(channel -> effects.apply(channel, response, g, h, w));
        }

        void align(Vec3 camera) {
            var at = position;
            if (at != null) {
                var delta = shift == Vec3.ZERO ? camera : camera.add(shift);
                handle.execute(channel -> ((ChannelControl) channel).hotSprings$offset(delta, at));
            }
        }

        void detach() {
            if (gain >= 0) {
                shift = Vec3.ZERO;
                radius = 0;
                align(Vec3.ZERO);
                handle.execute(effects::detach);
                gain = -1;
            }
        }
    }
}
