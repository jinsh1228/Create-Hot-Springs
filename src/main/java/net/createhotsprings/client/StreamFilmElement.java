package net.createhotsprings.client;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BiFunction;

import net.createhotsprings.bath.MineralDeposit;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.river.HotStreamBlock;
import net.createhotsprings.river.FallFan;
import net.createhotsprings.river.StreamChunk;
import net.createhotsprings.well.ArtesianWellBlock;
import net.createmod.catnip.animation.AnimationTickHolder;
import net.createmod.catnip.render.SuperRenderTypeBuffer;
import net.createmod.ponder.api.level.PonderLevel;
import net.createmod.ponder.foundation.element.AnimatedSceneElementBase;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** The falls or the mineral crust of a hot river in a Ponder scene, whose blocks do not go through the meshes of a chunk. Loaded only with Create. */
public final class StreamFilmElement extends AnimatedSceneElementBase {
    /** Blocks beyond the falls over which their foam may spread. */
    private static final int SPREAD = 8;

    private final BoundingBox box;
    /** The part of the scene on which foam may lie. */
    private final BoundingBox pool;
    /** What the water has left at a place, or null for an element that draws only falls. */
    private final BiFunction<Integer, Integer, MineralDeposit> deposits;
    private Map<Long, StreamChunk.Water> columns;
    private final FallFan.Falls falls = new FallFan.Falls(this::column);
    private final StreamFoot feet = new StreamFoot();

    private StreamFilmElement(BoundingBox box, BoundingBox pool, BiFunction<Integer, Integer, MineralDeposit> deposits) {
        this.box = box;
        this.pool = pool;
        this.deposits = deposits;
    }

    public static StreamFilmElement falls(BoundingBox box) {
        return falls(box, box.inflatedBy(SPREAD));
    }

    /** Falls of which some of the water around is not shown yet, where no foam may float. */
    public static StreamFilmElement falls(BoundingBox box, BoundingBox pool) {
        return new StreamFilmElement(box, pool, null);
    }

    public static StreamFilmElement crust(BoundingBox box, BiFunction<Integer, Integer, MineralDeposit> deposits) {
        return new StreamFilmElement(box, box, deposits);
    }

    private void survey(PonderLevel level) {
        columns = new HashMap<>();
        for (int x = box.minX() - SPREAD; x <= box.maxX() + SPREAD; x++) {
            for (int z = box.minZ() - SPREAD; z <= box.maxZ() + SPREAD; z++) {
                int floor = Integer.MAX_VALUE;
                int surface = Integer.MIN_VALUE;
                int top = Integer.MIN_VALUE;
                for (int y = box.minY(); y <= box.maxY(); y++) {
                    var state = level.getBlockState(new BlockPos(x, y, z));
                    boolean head = state.is(HSBlocks.ARTESIAN_WELL.get()) && state.getValue(ArtesianWellBlock.FLOWING);
                    if (head || state.is(HSBlocks.HOT_STREAM.get())) {
                        floor = Math.min(floor, y - 1);
                        surface = !head && state.getValue(HotStreamBlock.FALLING) ? surface : y;
                        top = y;
                    }
                }
                if (surface > Integer.MIN_VALUE) {
                    columns.put(BlockPos.asLong(x, 0, z), new StreamChunk.Water(x & 15, z & 15, floor, surface, top, 0, 8, 0));
                }
            }
        }
        for (int x = box.minX(); x <= box.maxX(); x++) {
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                feet.add(falls, x, z, 8, (cx, cz) -> cx >= pool.minX() && cx <= pool.maxX() && cz >= pool.minZ() && cz <= pool.maxZ());
            }
        }
    }

    private StreamChunk.Water column(int x, int z) {
        return columns.get(BlockPos.asLong(x, 0, z));
    }

    @Override
    protected void renderLayer(PonderLevel level, MultiBufferSource buffer, RenderType type, GuiGraphics graphics, float fade, float pt) {
        // Collected before the water of the scene, which then covers it.
        if (columns == null) {
            survey(level);
        }
        if (type == RenderType.translucent() && deposits == null && buffer instanceof SuperRenderTypeBuffer buffers) {
            // After all the water, and without any depth of its own: among the water it would cut holes into what is drawn after it. All of it goes
            // into one layer, which keeps the order in which it is drawn here.
            var pose = graphics.pose();
            var out = buffers.getLateBuffer(StreamFoot.LAYER);
            float time = (AnimationTickHolder.getTicks() + pt) / 20f;
            // A scene is seen from very far away.
            var way = new Matrix4f(pose.last().pose()).invertAffine().transformDirection(new Vector3f(0, 0, 1)).normalize(1000);
            var eye = new Vec3(way.x, way.y, way.z);
            feet.drawFoam(level, pose, out, Vec3.ZERO, Vec3.ZERO, 64, time);
            feet.drawHeaps(level, pose, out, Vec3.ZERO, eye, Double.MAX_VALUE, time, StreamFoot.Heaps.BEHIND);
            for (int x = box.minX(); x <= box.maxX(); x++) {
                for (int z = box.minZ(); z <= box.maxZ(); z++) {
                    var column = column(x, z);
                    if (column != null) {
                        StreamFall.draw(level, pose, out, BlockPos.ZERO, this::column, x, z, column,
                            HotStreamClient.color(level, new BlockPos(x, column.surface(), z)), box.minY(), box.maxY() + 1);
                    }
                }
            }
            feet.drawHeaps(level, pose, out, Vec3.ZERO, eye, Double.MAX_VALUE, time, StreamFoot.Heaps.BEFORE);
        }
        if (type != RenderType.cutout()) {
            return;
        }
        var out = buffer.getBuffer(RenderType.translucent());
        var film = deposits == null ? null : new StreamFilm(level, graphics.pose().last(), out, BlockPos.ZERO, (x, z) -> {
            var column = column(x, z);
            return column == null ? null : new StreamFilm.Source(column, deposits.apply(x, z));
        }, box::isInside);
        for (int x = box.minX(); x <= box.maxX(); x++) {
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                var column = column(x, z);
                if (film != null) {
                    film.column(x, z, box.minY(), box.maxY() + 1);
                } else if (column != null && column.falls()) {
                    StreamFall.pool(level, graphics.pose().last(), out, BlockPos.ZERO, x, z, column,
                        HotStreamClient.color(level, new BlockPos(x, column.surface(), z)), true);
                }
            }
        }
    }
}
