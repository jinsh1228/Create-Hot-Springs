package net.createhotsprings.client;

import java.util.Optional;
import java.util.function.Function;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.createhotsprings.bath.MineralDeposit;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.river.HotStreamBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.FastColor;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.BlockAndTintGetter;

/**
 * What the minerals of a hot river have left on the rock it runs over: along the edge of its banks, in patches on its bed and down the wall
 * behind its falls. Drawn once into the mesh of the chunk, with the masks and colours of {@link MineralFilm}.
 */
final class StreamFilm {
    /** Clear of the face of the rock; a chunk is seen from much further away than a flume. */
    private static final float GAP = 0.006f;

    private final BlockAndTintGetter level;
    private final PoseStack.Pose pose;
    private final VertexConsumer out;
    private final BlockPos origin;

    StreamFilm(BlockAndTintGetter level, PoseStack.Pose pose, VertexConsumer out, BlockPos origin) {
        this.level = level;
        this.pose = pose;
        this.out = out;
        this.origin = origin;
    }

    /** The marks of one block of river water on the rock around it. */
    void water(BlockPos pos, Function<BlockPos, Optional<MineralDeposit>> deposits) {
        var state = level.getBlockState(pos);
        if (!state.is(HSBlocks.HOT_STREAM.get())) {
            return;
        }
        var deposit = deposits.apply(pos).filter(found -> found.stage() > 0);
        if (deposit.isEmpty()) {
            return;
        }
        var sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(MineralFilm.mask(deposit.get().stage()));
        int color = MineralFilm.tint(deposit.get());
        int light = LevelRenderer.getLightColor(level, pos);
        boolean falling = state.getValue(HotStreamBlock.FALLING);
        int seed = pos.hashCode() * 0x9e3779b9;
        if (!falling && MineralDeposit.holds(level.getBlockState(pos.below())) && patched(pos)) {
            var along = (seed & 2) == 0 ? Direction.NORTH : Direction.EAST;
            flat(sprite, color, light, pos, along, 0, 1, seed < 0);
            flat(sprite, color, light, pos, along.getOpposite(), 0, 1, seed >= 0);
        }
        for (var side : Direction.Plane.HORIZONTAL) {
            var rock = pos.relative(side);
            if (!MineralDeposit.holds(level.getBlockState(rock))) {
                continue;
            }
            int turned = (seed ^ side.get2DDataValue() * 0x5bd1e995) * 0x9e3779b9;
            boolean mirrored = turned < 0;
            float reach = (10 + (turned >>> 16 & 3)) / 16f;
            var above = level.getBlockState(rock.above());
            boolean edge = !above.canOcclude() && above.getFluidState().isEmpty();
            if (falling) {
                // Streaks down the whole wall behind the fall.
                wall(sprite, color, light, pos, side, 1, 0, mirrored);
                wall(sprite, color, light, pos, side, 0, 1, !mirrored);
            } else {
                wall(sprite, color, light, pos, side, 1, 0.3f, mirrored);
                if (MineralDeposit.holds(above) && level.getBlockState(pos.above()).isAir()) {
                    // Splashed up a higher bank.
                    wall(sprite, color, LevelRenderer.getLightColor(level, pos.above()), pos.above(), side, 0, reach, mirrored);
                }
            }
            if (edge) {
                flat(sprite, color, LevelRenderer.getLightColor(level, rock.above()), rock.above(), side, 0, reach, mirrored);
            }
        }
    }

    /** Even over a few blocks, so that the bed is stained in patches. */
    private static boolean patched(BlockPos pos) {
        double wave = Math.sin(pos.getX() * 0.71 + pos.getZ() * 0.32) + Math.sin(pos.getZ() * 0.83 - pos.getX() * 0.27 + 2.1);
        return wave > -0.35;
    }

    /** On the ground under pos, growing from the edge it is entered by when going toward side. */
    private void flat(TextureAtlasSprite sprite, int color, int light, BlockPos pos, Direction side, float from, float to, boolean mirrored) {
        var across = side.getClockWise();
        int tint = shaded(color, Direction.UP);
        float[][] corners = { { from, 0 }, { from, 1 }, { to, 1 }, { to, 0 } };
        for (float[] corner : corners) {
            float along = corner[0] - 0.5f;
            float over = corner[1] - 0.5f;
            vertex(tint, light, pos, 0.5f + side.getStepX() * along + across.getStepX() * over, GAP,
                0.5f + side.getStepZ() * along + across.getStepZ() * over, sprite, mirrored ? 1 - corner[1] : corner[1],
                (corner[0] - from) / (to - from), Direction.UP);
        }
    }

    /** On the rock beside pos, growing from one height to another. */
    private void wall(TextureAtlasSprite sprite, int color, int light, BlockPos pos, Direction side, float from, float to, boolean mirrored) {
        var across = side.getClockWise();
        var normal = side.getOpposite();
        int tint = shaded(color, normal);
        float out = 0.5f - GAP;
        // Counterclockwise as seen from the water, whichever way it grows.
        float[][] corners = from > to ? new float[][] { { from, 0 }, { to, 0 }, { to, 1 }, { from, 1 } }
            : new float[][] { { from, 0 }, { from, 1 }, { to, 1 }, { to, 0 } };
        for (float[] corner : corners) {
            float over = corner[1] - 0.5f;
            vertex(tint, light, pos, 0.5f + side.getStepX() * out + across.getStepX() * over, corner[0],
                0.5f + side.getStepZ() * out + across.getStepZ() * over, sprite, mirrored ? 1 - corner[1] : corner[1],
                Math.abs(corner[0] - from) / Math.abs(to - from), normal);
        }
    }

    private int shaded(int color, Direction normal) {
        float shade = level.getShade(normal, true);
        return FastColor.ARGB32.color(FastColor.ARGB32.alpha(color), Math.round(FastColor.ARGB32.red(color) * shade),
            Math.round(FastColor.ARGB32.green(color) * shade), Math.round(FastColor.ARGB32.blue(color) * shade));
    }

    private void vertex(int color, int light, BlockPos pos, float x, float y, float z, TextureAtlasSprite sprite, float u, float v,
            Direction normal) {
        out.addVertex(pose, pos.getX() - origin.getX() + x, pos.getY() - origin.getY() + y, pos.getZ() - origin.getZ() + z).setColor(color)
            .setUv(sprite.getU(u), sprite.getV(v)).setLight(light).setNormal(pose, normal.getStepX(), normal.getStepY(), normal.getStepZ());
    }
}
