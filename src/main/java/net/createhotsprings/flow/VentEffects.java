package net.createhotsprings.flow;

import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.bath.UpwardVentBlock;
import net.createhotsprings.bath.VentRock;
import net.createhotsprings.flow.ChannelEffects.WaterSound;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** What shows, on the client, that hot water comes out of the vents of a natural pool: bubbles, drops, steam and sound. */
public final class VentEffects {
    /** Blocks within which there are any, and those within which there are many. */
    private static final int RANGE = 32;
    private static final int NEAR = 14;

    private VentEffects() { }

    /** Where the water of a vent reaches the surface. */
    public static Vec3 strike(BlockPos vent, Direction facing, double surface) {
        double ahead = facing == Direction.UP ? 0 : .5 + .38;
        return new Vec3(vent.getX() + .5 + facing.getStepX() * ahead, surface, vent.getZ() + .5 + facing.getStepZ() * ahead);
    }

    /** How strongly it troubles the surface there: less the more water stands over it. */
    public static float force(BlockPos vent, Direction facing, double surface) {
        double over = surface - vent.getY() - (facing == Direction.UP ? 1 : .5);
        return (float) (.3 / (1 + .09 * Math.max(0, over - .5)));
    }

    /** Called every four ticks for a bath with vents and water in it. */
    public static void tick(Level level, BathSpoutBlockEntity spout, double surface) {
        boolean spouting = spout.getBlockState().getBlock() instanceof UpwardVentBlock;
        if (spout.vent()) {
            well(level, spout, spout.getBlockPos(), spout.facing(), surface, spouting);
        }
        for (var mouth : spout.shape().mouths()) {
            var facing = VentRock.mouth(level.getBlockState(mouth));
            if (facing != null) {
                well(level, spout, mouth, facing, surface, false);
            }
        }
    }

    private static void well(Level level, BathSpoutBlockEntity spout, BlockPos vent, Direction facing, double surface, boolean spouting) {
        double distance = ChannelEffects.distanceSquared.applyAsDouble(vent);
        var open = vent.relative(facing);
        if (distance > RANGE * RANGE || !spout.shape().contains(open.getX(), open.getZ()) || surface <= spout.shape().bottomY(open) || spout.covered(open)) {
            return;
        }
        var random = level.random;
        var strike = strike(vent, facing, surface);
        boolean near = distance < NEAR * NEAR;
        if (distance < 256) {
            ChannelEffects.audio.emit(level, strike, WaterSound.OUTLET, spouting ? 9 : 1.5f, 0, vent.asLong());
            if (spouting) {
                ChannelEffects.audio.emit(level, strike, WaterSound.FALL, 7, 2, vent.asLong());
            }
        }
        bubble(level, vent, facing, surface, spouting, near);
        if (spout.ventKelvin() > 0) {
            // In a cave it does not blow away: what the lake itself gives off is nearly enough.
            double share = spouting ? 2.6 : level.canSeeSky(open.above()) ? 3 : .4;
            ChannelEffects.mist(level, BlockPos.containing(strike), surface, spout.ventKelvin(), share, random, true);
            if (spouting && random.nextInt(2) == 0) {
                ChannelEffects.mist(level, BlockPos.containing(strike), surface + UpwardVentBlock.HEIGHT * .7, spout.ventKelvin(), 1.6, random, true);
            }
        }
    }

    /** The bubbles and drops of a moment. Ponder scenes, in which no bath ticks, call it themselves. */
    public static void bubble(Level level, BlockPos vent, Direction facing, double surface, boolean spouting, boolean near) {
        var random = level.random;
        var strike = strike(vent, facing, surface);
        boolean up = facing == Direction.UP;
        int bubbles = near ? 12 : 4;
        double rise = up ? Math.max(0, surface - vent.getY() - 1.5) : 0;
        for (int i = 0; i < bubbles; i++) {
            double across = (random.nextDouble() - .5) * .36;
            double other = (random.nextDouble() - .5) * .36;
            double x = vent.getX() + .5 + (up ? across : facing.getStepX() * .54 + facing.getStepZ() * across);
            double z = vent.getZ() + .5 + (up ? other : facing.getStepZ() * .54 + facing.getStepX() * across);
            // A bubble does not last to the surface of a deep bed: they set out all along the column.
            double y = up ? vent.getY() + 1.02 + rise * random.nextDouble() * random.nextDouble() : vent.getY() + .45 + other * .8;
            double speed = up ? 0 : .025 + random.nextDouble() * .045;
            level.addParticle(ChannelEffects.JET_BUBBLE.get(), x, y, z, facing.getStepX() * speed + (random.nextDouble() - .5) * .02, surface,
                facing.getStepZ() * speed + (random.nextDouble() - .5) * .02);
        }
        if (spouting) {
            spout(level, strike, near);
        } else if (near && surface - vent.getY() < 2.2 && random.nextInt(3) == 0) {
            drop(level, strike, .05 + .04 * random.nextDouble(), .06 + .05 * random.nextDouble());
        }
    }

    /** The drops that go up with the water of an upward vent. */
    private static void spout(Level level, Vec3 strike, boolean near) {
        var random = level.random;
        for (int i = near ? 9 : 3; i > 0; i--) {
            // From the top of the fountain, where the strands come apart, and from the surface they fall on.
            boolean top = random.nextBoolean();
            var from = top ? strike.add(0, UpwardVentBlock.HEIGHT * (.55 + .35 * random.nextDouble()), 0) : strike;
            drop(level, from, .05 + .07 * random.nextDouble(), top ? .06 + .1 * random.nextDouble() : .1 + .16 * random.nextDouble());
        }
    }

    private static void drop(Level level, Vec3 at, double speed, double lift) {
        float angle = level.random.nextFloat() * Mth.TWO_PI;
        double dx = Mth.cos(angle);
        double dz = Mth.sin(angle);
        double away = .05 + .2 * level.random.nextDouble();
        level.addParticle(ChannelEffects.SPRAY.get(), at.x + dx * away, at.y + .04, at.z + dz * away, dx * speed, lift, dz * speed);
    }
}
