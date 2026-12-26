package net.createhotsprings.flow;

import java.util.function.Supplier;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathHygiene;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;

import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ChannelEffects {
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, CreateHotSprings.MOD_ID);
    /** How far the falling water of a fixture is heard at most, in blocks. */
    public static final int HEARD = 48;
    public static final Supplier<SoundEvent> DRIP = SOUNDS.register("water_drip", SoundEvent::createVariableRangeEvent);
    /** A drop from the ceiling on a hard floor. */
    public static final Supplier<SoundEvent> DRIP_FLOOR = SOUNDS.register("drip_floor", SoundEvent::createVariableRangeEvent);

    public enum WaterSound {
        TRICKLE("trickle"), STREAM("running_water"), RUSH("torrent"),
        FALL("falling_water"), SHOWER("shower_jet"), BUBBLES("vibra"),
        OVERFLOW("overflow"), SPILL_IMPACT("spill_impact"), OUTLET("outlet"), ROAR("waterfall_roar");

        public final Supplier<SoundEvent> event;

        WaterSound(String id) {
            event = SOUNDS.register(id, SoundEvent::createVariableRangeEvent);
        }
    }

    static {
        WaterSound.values(); // register before the deferred registry is attached
    }

    @FunctionalInterface
    public interface Audio {
        // The audible position can move with the listener or the water level. The source block stays put.
        default void emit(Level level, Vec3 pos, WaterSound kind, float rate, float drop, long key) {
            emit(level, pos, kind, rate, drop, key, null);
        }

        void emit(Level level, Vec3 pos, WaterSound kind, float rate, float drop, long key, Vec3 end);
    }

    @FunctionalInterface
    public interface FixtureAudio {
        void play(Level level, BlockPos pos, SoundEvent sound, float volume);
    }

    public static Audio audio = (level, pos, kind, rate, drop, key, end) -> { };
    public static FixtureAudio fixtureAudio = (level, pos, sound, volume) -> { };

    public static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(Registries.PARTICLE_TYPE, CreateHotSprings.MOD_ID);
    public static final Supplier<SimpleParticleType> STEAM = PARTICLES.register("steam", () -> new SimpleParticleType(false) { });

    /**
     * The jets of a wall shower (client/ShowerStream). The "speed" carries how long a Ponder shower runs (0 for a block), the length of the
     * fall and whether it lands. Always shown: it is the water of the block, not a sprinkle on top of it.
     */
    public static final Supplier<SimpleParticleType> SHOWER_STREAM = PARTICLES.register("shower_stream", () -> new SimpleParticleType(true) { });
    /**
     * The steam of löyly (client/LoylyBurst): nothing to see itself, it gives off the puffs for some seconds. The "speed" carries the ladles of
     * water and the heat of the stones, 0 to 1. Always shown, as it answers what the player did; its puffs heed the particle setting.
     */
    public static final Supplier<SimpleParticleType> LOYLY = PARTICLES.register("loyly", () -> new SimpleParticleType(true) { });
    public static final Supplier<SimpleParticleType> SPRAY = PARTICLES.register("spray", () -> new SimpleParticleType(false) { });
    public static final Supplier<SimpleParticleType> PLUME = PARTICLES.register("plume", () -> new SimpleParticleType(false) { });
    public static final Supplier<SimpleParticleType> VIBRA = PARTICLES.register("vibra_bubble", () -> new SimpleParticleType(false) { });
    /** The bubbles a jet bath shoots into the water. The upward speed carries the height of the surface. */
    public static final Supplier<SimpleParticleType> JET_BUBBLE = PARTICLES.register("jet_bubble", () -> new SimpleParticleType(false) { });
    /** A drop of condensed water (client/DewDrop): the "speed" carries the height of its fall, what it lands on and how long it hangs. */
    public static final Supplier<SimpleParticleType> DEW = PARTICLES.register("dew", () -> new SimpleParticleType(false) { });
    public static final Supplier<SimpleParticleType> JET = PARTICLES.register("hydrothermal_jet", () -> new SimpleParticleType(false) { });

    public static java.util.function.ObjDoubleConsumer<net.createhotsprings.bath.BathSpoutBlockEntity> localMist = (pool, surface) -> { };
    public static java.util.function.ToDoubleFunction<BlockPos> distanceSquared = pos -> 0;
    private ChannelEffects() { }

    /** At the lip and the foot of the water as it is drawn. A film on a flush floor has no impact. */
    private static void spillSound(Level level, BlockPos wall, net.minecraft.core.Direction side, double rim, float drop, float rate) {
        var lip = new Vec3(wall.getX() + .5 + side.getStepX() * .48, rim,
            wall.getZ() + .5 + side.getStepZ() * .48);
        audio.emit(level, lip, WaterSound.OVERFLOW, rate, 0, wall.asLong());
        // 24 is the spill ray's no-floor sentinel.
        if (drop > .09f && drop < 24) {
            audio.emit(level, new Vec3(wall.getX() + .5 + side.getStepX() * .6, rim - drop + .05,
                wall.getZ() + .5 + side.getStepZ() * .6), WaterSound.SPILL_IMPACT, rate, drop, wall.asLong());
        }
    }

    /** Blocks from the eye within which the game makes particles at all. */
    private static final int DROPS_SEEN = 32;

    /** Droplets thrown off the wall of a brimful bath, and a splash where each sheet of surplus water lands. */
    public static void bathSpill(net.minecraft.world.level.Level level, net.createhotsprings.bath.BathSpoutBlockEntity bath) {
        int spill = bath.spillRate();
        if (spill <= 0) {
            return;
        }
        var edges = bath.spillEdges();
        float rate = spill / (float) ChannelEntity.INTERVAL / Math.max(1, edges.size());
        // Nothing of it is heard or seen from farther away, however deep it falls.
        double range = Math.max(DROPS_SEEN, 20 + (HEARD - 20) * Math.sqrt(Math.min(1, rate / 16))) + 2;
        var bounds = bath.shape().bounds();
        if (distanceSquared.applyAsDouble(bath.getBlockPos()) > net.minecraft.util.Mth.square(range + bounds.getXsize() + bounds.getZsize() + 24)) {
            return;
        }
        double rim = bath.rimY() + .05;
        var drops = bath.spillDrops(edges, .05, 1);
        for (int index = 0; index < drops.length; index++) {
            var edge = edges.get(index);
            var toward = edge.side();
            var wall = edge.wall();
            float drop = drops[index];
            droplets(level, wall, toward, rim, drop, spill / (float) Math.max(1, edges.size()) * 3);
            if (level.getGameTime() % 4 == 0) {
                spillSound(level, wall, toward, rim, drop, rate);
            }
        }
    }

    /**
     * The few drops that jump from the foot of surplus water that has run down a wall. Water that only slides over a rim onto a floor beside
     * it throws none.
     */
    private static void droplets(Level level, BlockPos wall, net.minecraft.core.Direction toward, double rim, float drop, float rate) {
        if (drop < .3f || drop >= 24) {
            return;
        }
        var rng = level.random;
        var along = toward.getClockWise();
        float force = Math.min(1, drop / 3);
        float count = (.25f + 1.6f * force) * Math.min(1, (float) Math.sqrt(rate / 50));
        for (float left = count; left > rng.nextFloat(); left--) {
            double offset = rng.nextDouble() - .5;
            double out = .56 + rng.nextDouble() * (.06 + .12 * force);
            double speed = .01 + rng.nextDouble() * (.02 + .03 * force);
            level.addParticle(SPRAY.get(), wall.getX() + .5 + along.getStepX() * offset + toward.getStepX() * out, rim - drop + .04,
                wall.getZ() + .5 + along.getStepZ() * offset + toward.getStepZ() * out,
                toward.getStepX() * speed + along.getStepX() * (rng.nextDouble() - .5) * .04, .03 + rng.nextDouble() * (.04 + .08 * force),
                toward.getStepZ() * speed + along.getStepZ() * (rng.nextDouble() - .5) * .04);
        }
    }

    public static double condensation(float biomeTemperature) {
        return 1.8 + 1.4 * Mth.clamp((.8 - biomeTemperature) / 1.2, 0, 1);
    }

    /** A boiling spring in freezing air can sustain a cloud well above the surface. */
    public static double cloudDensity(double kelvin, float climate) {
        double hot = Mth.clamp((kelvin - 309.15) / 16, 0, 1);
        double cold = Mth.clamp((.85 - climate) / .95, 0, 1);
        return hot * (.055 + .945 * cold);
    }

    /** How hard a broad fall strikes the water below it, 0 to 1. */
    public static float force(float drop, int flow) {
        return Mth.clamp(.12f + .15f * Mth.sqrt(drop) + .03f * Mth.sqrt(flow), .15f, 1);
    }

    /** The same for the water of a flume or a spout, which has less body: by half the width of the stream. Water that hardly falls only slips in. */
    public static float jetForce(float drop, int flow, float half) {
        return drop <= 0 || flow <= 0 ? 0 : Mth.clamp((.02f + .15f * Mth.sqrt(drop) + .02f * Mth.sqrt(flow)) * (.25f + 1.5f * half) * Math.min(1, .35f + .65f * drop),
            .02f, .75f);
    }

    /** The cloud of fine water that rolls away from the foot of a fall, hot or not. */
    public static void billow(Level level, Vec3 at, double dx, double dz, double half, float force, RandomSource random) {
        if (random.nextFloat() >= .7f * force * force + .03f) {
            return;
        }
        double push = (.015 + .05 * random.nextDouble()) * (.4 + force);
        double sway = random.nextGaussian() * .02 * (.4 + force);
        double along = (random.nextDouble() * 2 - 1) * half;
        level.addParticle(STEAM.get(), true, at.x - dz * along + dx * .3 * (half + .5), at.y + .1 + .5 * force * random.nextDouble(),
            at.z + dx * along + dz * .3 * (half + .5), dx * push - dz * sway, .008 + .03 * random.nextDouble() * (.4 + force), dz * push + dx * sway);
    }

    public static int sprayCount(int flow, int drop) {
        return flow <= 0 || drop <= 0 ? 0 : Math.min(38, 7 + (int) (Math.sqrt(drop) * (3 + Math.sqrt(flow))));
    }

    public static void mist(Level level, BlockPos pos, double y, double kelvin, double area, RandomSource random) {
        mist(level, pos, y, kelvin, area, random, false);
    }

    public static void mist(Level level, BlockPos pos, double y, double kelvin, double area, RandomSource random, boolean naturalSpring) {
        if (kelvin <= 282 || distanceSquared.applyAsDouble(pos) > 34 * 34) {
            return;
        }
        float climate = level.getBiome(pos).value().getBaseTemperature();
        double ambient = BathHygiene.ambientKelvin(climate);
        double warmth = Mth.clamp((kelvin - ambient - 5) / 55, 0, 1.6);
        double evaporation = Mth.clamp((kelvin - 282) / 65, 0, 1.4);
        double intensity = area * warmth * evaporation * condensation(climate);
        double density = cloudDensity(kelvin, climate);
        double time = level.getGameTime();
        double wind = time * .004 + pos.getZ() * .025;
        double billow = Math.sin(time * .046 + pos.getX() * .53 + pos.getZ() * .42);
        // Neighbouring columns rise and subside together as gusts pass over the pool.
        double strength = intensity * (1 + density * (1.5 + .7 * billow));
        if (naturalSpring) {
            // Long-lived vapour accumulates quickly, so limit both the cold-air boost and emission rate.
            strength = intensity * (.25 + density * (.10 + .05 * billow));
        }
        int count = Math.min(naturalSpring ? 2 : 10, (int) (strength + random.nextDouble()));
        for (int i = 0; i < count; i++) {
            boolean cloud = random.nextDouble() < density * (naturalSpring ? .055 : 1) && area >= .45;
            boolean rising = cloud && random.nextDouble() < .4 + .29 * billow;
            double drift = cloud ? .038 + .015 * billow : .017;
            double lift = rising ? .10 + random.nextDouble() * .105
                : cloud ? .012 + random.nextDouble() * .025 : .012 + warmth * (.014 + random.nextDouble() * .027);
            if (naturalSpring) {
                lift *= cloud ? .25 : .55;
                drift *= .65;
            }
            level.addParticle(cloud ? PLUME.get() : STEAM.get(), pos.getX() + .1 + random.nextDouble() * .8, y + .06,
                pos.getZ() + .1 + random.nextDouble() * .8,
                drift * Math.cos(wind) + random.nextGaussian() * .017, lift,
                drift * Math.sin(wind) + random.nextGaussian() * .017);
        }
    }

    /** The drops thrown up where a part of a fall strikes the edge of the flume below it. */
    private static void torn(Level level, BlockPos outlet, net.minecraft.core.Direction side, double rim, FallCatch.Spill spill, float energy) {
        var rng = level.random;
        var edge = spill.edge();
        var right = side.getClockWise();
        for (float left = (1 + 8 * spill.share()) * (.4f + .6f * energy); left > rng.nextFloat(); left--) {
            double place = rng.nextDouble();
            double across = Mth.lerp(place, edge.fromAcross(), edge.toAcross());
            double away = Mth.lerp(place, edge.fromAway(), edge.toAway());
            double off = (.02 + .08 * rng.nextDouble()) * (.5 + energy);
            double alongAcross = edge.outAcross() * off + (rng.nextDouble() - .5) * .07;
            double alongAway = edge.outAway() * off + (rng.nextDouble() - .5) * .07;
            level.addParticle(SPRAY.get(), outlet.getX() + .5 + side.getStepX() * away + right.getStepX() * across, rim + .03,
                outlet.getZ() + .5 + side.getStepZ() * away + right.getStepZ() * across, side.getStepX() * alongAway + right.getStepX() * alongAcross,
                .06 + .16 * rng.nextDouble() * (.5 + energy), side.getStepZ() * alongAway + right.getStepZ() * alongAcross);
        }
    }

    /** The spray and the mist where a stream of {@code flow} millibuckets an interval lands. */
    private static void splash(Level level, long now, Vec3 at, double ax, double az, double half, float force, int flow, double kelvin) {
        var rng = level.random;
        if (now % 2 == 0) {
            int spray = 2 + Math.min(4, flow / 12);
            for (int n = 0; n < spray; n++) {
                double angle = rng.nextDouble() * Math.PI * 2;
                double dx = Mth.cos((float) angle), dz = Mth.sin((float) angle);
                double radius = .02 + rng.nextDouble() * .1;
                double speed = .03 + .07 * rng.nextDouble();
                level.addParticle(SPRAY.get(), at.x + dx * radius, at.y + .04, at.z + dz * radius,
                    dx * speed, .05 + .1 * rng.nextDouble(), dz * speed);
            }
        }
        if (kelvin <= 0) {
            // A cold spring: a haze over its little fall would pass for steam.
            return;
        }
        billow(level, at, ax, az, half, force, rng);
        if (now % 10 == 0) {
            mist(level, BlockPos.containing(at), at.y, kelvin, .18, rng);
        }
    }

    /** The spray, mist and sound of the water that falls from the open end of a pipe. A drowned end only stirs the surface above it. */
    public static void pipe(PipeStream stream, Level level) {
        var pos = stream.pipe();
        if (stream.flow() <= 0 || distanceSquared.applyAsDouble(pos) > HEARD * HEARD) {
            return;
        }
        long now = level.getGameTime() + Math.floorMod(pos.hashCode(), 47);
        double surface = stream.bottom();
        double fall = stream.lip() - surface;
        if (stream.drowned() && !stream.heaves()) {
            return;
        }
        var at = stream.strike();
        // Further off the stream is only heard.
        if (distanceSquared.applyAsDouble(pos) <= 34 * 34) {
            splash(level, now, at, stream.runs().getStepX(), stream.runs().getStepZ(), PipeStream.HALF_WIDTH, stream.force(), stream.flow(), stream.kelvin());
        }
        if (stream.drowned()) {
            return;
        }
        if (now % 4 == 0) {
            float rate = stream.flow() / (float) PipeStream.INTERVAL;
            audio.emit(level, new Vec3(pos.getX() + .5 + stream.runs().getStepX() * .5, stream.lip(), pos.getZ() + .5 + stream.runs().getStepZ() * .5),
                WaterSound.OUTLET, rate, 0, pos.asLong());
            if (fall > .09) {
                audio.emit(level, at.add(0, .04, 0), WaterSound.SPILL_IMPACT, rate, (float) fall, pos.asLong());
            }
        }
    }

    /** The spray where a shower spout's stream lands, a little mist when it is warm, and the sound of the stream. */
    public static void nozzle(NozzleEntity nozzle, Level level) {
        if (nozzle.flow() <= 0 || nozzle.fall() < 0) {
            return;
        }
        var pos = nozzle.getBlockPos();
        double distance = distanceSquared.applyAsDouble(pos);
        if (distance > HEARD * HEARD) {
            return;
        }
        long now = level.getGameTime() + Math.floorMod(pos.hashCode(), 47);
        double surface = nozzle.bottom();
        // The arc lands a little beyond the front face, as far as a flume's stream of the same height does.
        double reach = NozzleEntity.reach(nozzle.flow(), pos.getY() + nozzle.kind().waterY() - surface);
        var front = nozzle.facing();
        double ax = front.getStepX(), az = front.getStepZ();
        double span = .5 + reach;
        if (nozzle.kind().diagonal()) {
            var cw = front.getClockWise();
            ax = (front.getStepX() + cw.getStepX()) * .7071;
            az = (front.getStepZ() + cw.getStepZ()) * .7071;
            span = .44 + reach;
        }
        double cx = pos.getX() + .5 + ax * span;
        double cz = pos.getZ() + .5 + az * span;
        // Further off the stream is only heard.
        if (distance <= 34 * 34) {
            splash(level, now, new Vec3(cx, surface, cz), ax, az, nozzle.kind().streamHalf(),
                jetForce((float) (pos.getY() + nozzle.kind().waterY() - surface), nozzle.flow(), nozzle.kind().streamHalf()), nozzle.flow(),
                nozzle.kind() == NozzleBlock.Kind.SPRING ? 0 : nozzle.kelvin());
        }
        if (now % 4 == 0) {
            float rate = nozzle.flow() / (float) NozzleEntity.INTERVAL;
            double lipY = pos.getY() + nozzle.kind().waterY();
            float drop = (float) (lipY - surface);
            var landing = new Vec3(cx, surface + .04, cz);
            if (nozzle.kind() == NozzleBlock.Kind.SHOWER) {
                audio.emit(level, landing, WaterSound.SHOWER, rate, drop, pos.asLong(),
                    new Vec3(cx - ax * reach, lipY, cz - az * reach));
            } else {
                audio.emit(level, new Vec3(cx - ax * reach, lipY, cz - az * reach), WaterSound.OUTLET, rate, 0, pos.asLong());
                if (drop > .09f) {
                    audio.emit(level, landing, WaterSound.SPILL_IMPACT, rate, drop, pos.asLong());
                }
            }
        }
    }

    public static void tick(ChannelEntity channel, Level level) {
        if (channel.flow() == 0 && channel.spillRate() == 0 && channel.amount() == 0) {
            return;
        }
        var pos = channel.getBlockPos();
        double distance = distanceSquared.applyAsDouble(pos);
        if (distance > 34 * 34 && channel.fall(0) <= 0 && channel.fall(1) <= 0 && channel.fall(2) <= 0) {
            return;
        }
        long now = level.getGameTime() + Math.floorMod(pos.hashCode(), 47);
        if (!channel.covered() && channel.kelvin() > 0 && now % 5 == 0) {
            mist(level, pos, pos.getY() + .4 + (channel.inletOffset() + channel.outletOffset()) / 2, channel.kelvin(), .38, level.random);
        }
        int spill = channel.spillRate();
        if (spill > 0 && distance <= 32 * 32 && now % 2 == 0) {
            var front = channel.facing();
            var side = front.getClockWise();
            // Over both side walls and the closed end.
            var sides = new java.util.ArrayList<net.minecraft.core.Direction>();
            if (channel.slope()) {
                sides.add(front);
            } else {
                sides.add(side);
                sides.add(side.getOpposite());
                if (!FlumePorts.open(channel.getBlockState(), 1)) {
                    sides.add(front);
                }
            }
            for (var toward : sides) {
                double rim = pos.getY() + .58 + channel.outletOffset();
                float drop = channel.spillDrop(toward, rim);
                if (now % 4 == 0) {
                    spillSound(level, pos, toward, rim, drop, spill / (float) ChannelEntity.INTERVAL / sides.size());
                }
                droplets(level, pos, toward, rim, drop, 2 * spill);
            }
        }
        if (channel.flow() == 0) {
            return;
        }
        float rate = channel.flow() / (float) ChannelEntity.INTERVAL;
        int outlets = 0;
        for (int i = 0; i < 3; i++) {
            if (FlumePorts.open(channel.getBlockState(), 1 << i) && channel.fall(i) >= 0) outlets++;
        }
        if (now % 4 == 0 && distance <= 20 * 20) {
            audio.emit(level, Vec3.atBottomCenterOf(pos).add(0, .48 + (channel.inletOffset() + channel.outletOffset()) / 2, 0), WaterSound.STREAM, rate * (channel.covered() ? .18f : 1),
                Math.abs(channel.inletOffset() - channel.outletOffset()), pos.asLong());
        }
        for (int i = 0; i < 3; i++) {
            if (!FlumePorts.open(channel.getBlockState(), 1 << i)) continue;
            if (channel.fall(i) > 0 && now % 2 == 0) {
                var dir = i == 0 ? channel.facing() : i == 1 ? channel.facing().getCounterClockWise() : channel.facing().getClockWise();
                var hit = pos.relative(dir).below(channel.fall(i));
                double range = distanceSquared.applyAsDouble(hit);
                if (range > HEARD * HEARD) {
                    continue;
                }
                double surface = hit.getY() + .32;
                if (level.getBlockState(hit).isAir()) {
                    // An open drop splashes on the ground itself.
                    var shape = level.getBlockState(hit.below()).getCollisionShape(level, hit.below());
                    surface = hit.getY() - 1 + (shape.isEmpty() ? 1 : shape.max(net.minecraft.core.Direction.Axis.Y)) + .04;
                }
                if (level.getBlockEntity(hit) instanceof net.createhotsprings.bath.BathSpoutBlockEntity bath && bath.shape().whole()) {
                    surface = bath.shape().surface(bath.water().amount());
                }
                if (!Float.isNaN(channel.surface(i))) {
                    surface = channel.surface(i);
                }
                double lip = pos.getY() + .4 + channel.outletOffset();
                float grade = channel.inletOffset() - channel.outletOffset();
                float reach = ChannelEntity.fallReach(channel.flow(), (float) (lip - surface), grade);
                var flume = channel.caught(i, dir, (float) (lip - pos.getY()));
                float away = flume == null ? .5f + reach : flume.strike(.5f + reach);
                var strike = new Vec3(pos.getX() + .5 + dir.getStepX() * away, surface, pos.getZ() + .5 + dir.getStepZ() * away);
                var rng = level.random;
                if (now % 4 == 0 && range <= HEARD * HEARD) {
                    audio.emit(level, new Vec3(hit.getX() + .5, surface + .04, hit.getZ() + .5), WaterSound.FALL,
                        rate / Math.max(1, outlets), channel.fall(i), BlockPos.asLong(hit.getX(), pos.getY(), hit.getZ()),
                        new Vec3(pos.getX() + .5 + dir.getStepX() * .5, lip, pos.getZ() + .5 + dir.getStepZ() * .5));
                }
                var spills = flume == null ? java.util.List.<FallCatch.Spill>of()
                    : flume.spills((float) (lip - pos.getY()), (float) (surface - pos.getY()), reach, .3125f);
                if (now % 4 == 0 && !spills.isEmpty()) {
                    // Of the water that misses the flume, only where most of it lands is heard.
                    var most = java.util.Collections.max(spills, java.util.Comparator.comparingDouble(FallCatch.Spill::share));
                    audio.emit(level, most.at(pos, dir).add(0, .04, 0), WaterSound.SPILL_IMPACT, rate / Math.max(1, outlets) * most.share(),
                        (float) lip - pos.getY() - most.bottom(), pos.asLong());
                }
                // Further off the fall is only heard.
                if (range > 34 * 34) {
                    continue;
                }
                int spray = sprayCount(channel.flow(), channel.fall(i));
                double energy = Math.min(1, Math.sqrt(channel.fall(i) / 7.0));
                for (int n = 0; n < spray; n++) {
                    double angle = rng.nextDouble() * Math.PI * 2;
                    double dx = Mth.cos((float) angle), dz = Mth.sin((float) angle);
                    double radius = .05 + rng.nextDouble() * .23;
                    double speed = (.06 + .16 * rng.nextDouble()) * (.55 + .55 * energy);
                    double lift = .055 + (.16 + .26 * energy) * Math.pow(rng.nextDouble(), 1.6);
                    level.addParticle(SPRAY.get(), strike.x + dx * radius, surface + .04,
                        strike.z + dz * radius, dx * speed, lift, dz * speed);
                }
                for (var beside : spills) {
                    torn(level, pos, dir, pos.getY() + flume.rim(), beside, (float) energy);
                    int part = Math.max(1, Math.round(channel.flow() * beside.share()));
                    splash(level, now, beside.at(pos, dir), dir.getStepX(), dir.getStepZ(), beside.half(),
                        jetForce((float) (lip - pos.getY() - beside.bottom()), part, beside.half()), part, channel.covered() ? 0 : channel.kelvin());
                }
                if (!channel.covered()) {
                    mist(level, hit, surface, channel.kelvin(), .23, level.random);
                    // Atomised water drifts away even when the falling water is cold.
                    float force = jetForce((float) (lip - surface), channel.flow(), .3125f);
                    for (int n = 0; n < 2; n++) {
                        billow(level, strike, dir.getStepX(), dir.getStepZ(), .3, force, rng);
                    }
                }
            }
        }
    }
}
