package net.createhotsprings.client;

import java.util.ArrayList;
import java.util.List;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.bath.RoomClimate;
import net.createhotsprings.bath.SteamRoom;
import net.createhotsprings.flow.ChannelEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * What condenses out of the damp air of bathrooms: fog on the inside of the window panes ({@link WindowFog}) and drops under the ceiling.
 * Both follow the air of their room once a second and outlast its steam, so that they fade slowly once the room is aired.
 */
final class RoomDew {
    /** Drops that begin to hang each tick under a ceiling block that drips fully. */
    private static final float DROPS = .006f;
    /** One in this many of them grows until it falls. The others stay and dry. */
    private static final int FALLS = 36;
    private static final int NEAR = 14;
    private static final int LONGEST_FALL = 24;

    private static final class Ceiling {
        SteamRoom room;
        final List<BlockPos> baths = new ArrayList<>();
        float dew;
        float target;
        boolean seen;
    }

    final WindowFog windows = new WindowFog();
    private final List<Ceiling> ceilings = new ArrayList<>();

    void clear() {
        windows.clear();
        ceilings.clear();
    }

    /** Before the baths of a second are added: whatever is not named again dries. */
    void begin() {
        windows.begin();
        for (var ceiling : ceilings) {
            ceiling.target = 0;
            ceiling.seen = false;
            ceiling.baths.clear();
        }
    }

    /** The room of a bath with its air now. In a room that was like this before anyone came, all is {@code settled}. */
    void add(Level level, SteamRoom room, BlockPos bath, RoomClimate air, boolean settled) {
        for (var face : room.panes()) {
            windows.add(level, face, air.window(air.beyond(level, room, face.pos(), face.side())), settled);
        }
        float target = air.ceiling();
        var ceiling = ceiling(room);
        if (ceiling == null) {
            if (target == 0) {
                return;
            }
            ceiling = new Ceiling();
            ceilings.add(ceiling);
        }
        ceiling.room = room;
        ceiling.seen = true;
        ceiling.target = Math.max(ceiling.target, target);
        ceiling.baths.add(bath);
        if (settled) {
            ceiling.dew = Math.max(ceiling.dew, target);
        }
    }

    /** Baths that share a room share its ceiling, and it is the same one when a block of the room changes. */
    private Ceiling ceiling(SteamRoom room) {
        for (var ceiling : ceilings) {
            for (int i = 0; i < room.cells().length; i += 1 + room.cells().length / 16) {
                if (ceiling.room.contains(BlockPos.of(room.cells()[i]))) {
                    return ceiling;
                }
            }
        }
        return null;
    }

    /** After the baths of a second: one second of condensing and drying. */
    void finish(Level level, @Nullable Vec3 eye) {
        windows.finish(level, eye);
        ceilings.removeIf(ceiling -> {
            ceiling.dew = RoomClimate.drip(ceiling.dew, ceiling.target);
            return ceiling.dew == 0 && ceiling.target == 0 || !level.hasChunkAt(BlockPos.of(ceiling.room.cells()[0]));
        });
    }

    void tick(Level level, Vec3 eye) {
        var random = level.random;
        for (var ceiling : ceilings) {
            long[] cells = ceiling.room.roofed();
            if (ceiling.dew == 0 || cells.length == 0) {
                continue;
            }
            float expected = ceiling.dew * cells.length * DROPS;
            int count = (int) expected + (random.nextFloat() < expected - (int) expected ? 1 : 0);
            for (int i = 0; i < count; i++) {
                var cell = BlockPos.of(cells[random.nextInt(cells.length)]);
                if (eye == null || cell.closerToCenterThan(eye, NEAR)) {
                    drop(level, ceiling, cell);
                }
            }
        }
    }

    private static void drop(Level level, Ceiling ceiling, BlockPos cell) {
        var random = level.random;
        double x = cell.getX() + .06 + random.nextDouble() * .88;
        double z = cell.getZ() + .06 + random.nextDouble() * .88;
        double y = underside(level, cell.above(), x, z);
        if (Double.isNaN(y)) {
            return;
        }
        boolean falls = random.nextInt(FALLS) == 0;
        double drop = 0;
        boolean water = false;
        if (falls) {
            double floor = Double.NEGATIVE_INFINITY;
            for (var pos : ceiling.baths) {
                if (level.getBlockEntity(pos) instanceof BathSpoutBlockEntity bath && bath.shape().whole() && !bath.water().isEmpty()
                        && bath.shape().contains(cell.getX(), cell.getZ()) && !bath.covered(new BlockPos(cell.getX(), pos.getY(), cell.getZ()))) {
                    floor = Math.max(floor, bath.shape().surface(bath.water().amount()));
                }
            }
            water = floor > Double.NEGATIVE_INFINITY && floor < y;
            double ground = ground(level, cell, x, z, water ? floor : level.getMinBuildHeight());
            water &= ground <= floor;
            drop = y - (water ? floor : ground);
            if (drop <= .3 || drop > LONGEST_FALL) {
                return;
            }
        }
        double hang = 90 + random.nextInt(260);
        level.addParticle(ChannelEffects.DEW.get(), x, y, z, drop, water ? DewDrop.WATER : DewDrop.FLOOR, falls ? hang : -hang);
    }

    /** The height of the ceiling block's underside at a point, or NaN where there is none. */
    private static double underside(Level level, BlockPos pos, double x, double z) {
        double found = Double.NaN;
        for (var box : level.getBlockState(pos).getCollisionShape(level, pos).toAabbs()) {
            if (over(box, x - pos.getX(), z - pos.getZ()) && !(found <= pos.getY() + box.minY)) {
                found = pos.getY() + box.minY;
            }
        }
        return found;
    }

    private static boolean over(AABB box, double x, double z) {
        return box.minX <= x && x <= box.maxX && box.minZ <= z && z <= box.maxZ;
    }

    /** What a drop that falls through {@code cell} lands on, not looking below {@code lowest}. */
    private static double ground(Level level, BlockPos cell, double x, double z, double lowest) {
        var pos = cell.mutable();
        for (int i = 0; i <= LONGEST_FALL && pos.getY() + 1 > lowest; i++) {
            var state = level.getBlockState(pos);
            double top = state.getFluidState().isEmpty() ? Double.NEGATIVE_INFINITY : state.getFluidState().getHeight(level, pos);
            for (var box : state.getCollisionShape(level, pos).toAabbs()) {
                if (over(box, x - pos.getX(), z - pos.getZ())) {
                    top = Math.max(top, box.maxY);
                }
            }
            if (top > 0) {
                return pos.getY() + top;
            }
            pos.move(Direction.DOWN);
        }
        return lowest;
    }
}
