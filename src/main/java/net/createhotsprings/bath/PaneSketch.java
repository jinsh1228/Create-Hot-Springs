package net.createhotsprings.bath;

import net.createhotsprings.network.PaneSketchPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Drawing with a finger on a fogged pane: the squares of the glass, 32 each way, that a stroke passes. Every client keeps
 * the drawings it sees; the server only hands new strokes on to the players around.
 */
public final class PaneSketch {
    public static final int SQUARES = 32;
    /** The finger is this many squares wide and high: a spot of the glass's own texture. */
    public static final int FINGER = 2;
    /** Players farther from a pane do not hear of what is drawn on it. */
    private static final double SEEN = 64;

    private PaneSketch() {
    }

    /** One square of the plane that holds the glass, counted in squares from the origin of the world. */
    @FunctionalInterface
    public interface Square {
        void at(int across, int up);
    }

    public static int across(Direction side, Vec3 at) {
        return (int) Math.floor((side.getAxis() == Direction.Axis.X ? at.z : at.x) * SQUARES);
    }

    public static int up(Direction side, Vec3 at) {
        return (int) Math.floor((side.getAxis().isVertical() ? at.z : at.y) * SQUARES);
    }

    /** The block of a square in the plane of {@code pane}. */
    public static BlockPos pane(BlockPos pane, Direction side, int across, int up) {
        int a = Math.floorDiv(across, SQUARES);
        int b = Math.floorDiv(up, SQUARES);
        return switch (side.getAxis()) {
            case X -> new BlockPos(pane.getX(), b, a);
            case Y -> new BlockPos(a, pane.getY(), b);
            case Z -> new BlockPos(a, b, pane.getZ());
        };
    }

    /** The number of a square within its block, counted in rows from the bottom. */
    public static int square(int across, int up) {
        return Math.floorMod(up, SQUARES) * SQUARES + Math.floorMod(across, SQUARES);
    }

    /** Every square from one to another. Each shares an edge with the next, so that a slanting line has no gaps. */
    public static void line(int fromAcross, int fromUp, int toAcross, int toUp, Square visit) {
        int across = fromAcross;
        int up = fromUp;
        int wide = Math.abs(toAcross - fromAcross);
        int high = Math.abs(toUp - fromUp);
        visit.at(across, up);
        for (int right = 0, risen = 0; right < wide || risen < high;) {
            if (risen == high || right < wide && (2L * right + 1) * high <= (2L * risen + 1) * wide) {
                across += Integer.signum(toAcross - fromAcross);
                right++;
            } else {
                up += Integer.signum(toUp - fromUp);
                risen++;
            }
            visit.at(across, up);
        }
    }

    /** Every square that a finger wipes on the way from one to another. Some are named more than once. */
    public static void stroke(int fromAcross, int fromUp, int toAcross, int toUp, Square visit) {
        line(fromAcross, fromUp, toAcross, toUp, (across, up) -> {
            for (int i = 0; i < FINGER * FINGER; i++) {
                visit.at(across - i % FINGER, up - i / FINGER);
            }
        });
    }

    /** Whether a player may draw here: on glass within reach. */
    public static boolean allowed(ServerPlayer player, PaneSketchPayload stroke) {
        return !player.isSpectator() && !stroke.squares().isEmpty() && stroke.valid() && player.canInteractWithBlock(stroke.pane(), 2)
            && player.level().isLoaded(stroke.pane()) && player.level().getBlockState(stroke.pane()).is(SteamRoom.FOGGING_GLASS);
    }

    /** On the server: shows a stroke to the others. */
    public static void share(ServerPlayer player, PaneSketchPayload stroke) {
        if (!allowed(player, stroke)) {
            return;
        }
        for (var other : player.serverLevel().getChunkSource().chunkMap.getPlayers(new ChunkPos(stroke.pane()), false)) {
            if (other != player && stroke.pane().closerToCenterThan(other.position(), SEEN)) {
                PacketDistributor.sendToPlayer(other, stroke);
            }
        }
    }
}
