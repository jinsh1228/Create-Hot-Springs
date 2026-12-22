package net.createhotsprings.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.createhotsprings.flow.ChannelBlock;
import net.createhotsprings.flow.ChannelEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.FastColor;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;

/**
 * Water standing against the board of a sluice gate. The gate takes a whole block but is mostly hollow, so whatever lies before or behind it,
 * a bath, a river or a hot stream, is carried on inside the gate up to its board at the same height.
 */
final class GateWater {
    /** Along the gate from its back to its front: the board stands between these. */
    private static final float BOARD_BACK = 5 / 16f;
    private static final float BOARD_FRONT = 7 / 16f;
    private static final float FLOOR = 2 / 16f;
    /** The posts stand this far in from the sides, up to the top behind the board but only half a block high before it. */
    private static final float POST = 2 / 16f;
    private static final float LOW_POST = 8 / 16f;

    private GateWater() { }

    /** River water and hot streams are fluids of the level. Baths and springs keep their water themselves and draw it with {@link #beside}. */
    static void fluids(ChannelEntity gate, PoseStack.Pose pose, MultiBufferSource buffers, int light) {
        var level = gate.getLevel();
        var state = gate.getBlockState();
        for (var side : new Direction[] {gate.facing(), gate.facing().getOpposite()}) {
            var next = gate.getBlockPos().relative(side);
            var fluid = level.getFluidState(next);
            if (fluid.isEmpty()) {
                continue;
            }
            var look = IClientFluidTypeExtensions.of(fluid);
            var sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(look.getStillTexture(fluid, level, next));
            var out = level == Minecraft.getInstance().level ? buffers.getBuffer(RenderType.translucent()) : BathSpoutRenderer.translucent(buffers);
            half(level, gate.getBlockPos(), state, side == gate.facing(), pose, out, sprite, 0, 0, 0, fluid.getHeight(level, next),
                look.getTintColor(fluid, level, next), light);
        }
    }

    /** Carries the water of a bath on into the gates beside one of its columns. {@code surface} is a height in the level. */
    static void beside(BlockAndTintGetter level, BlockPos column, Direction side, BlockPos origin, double surface, PoseStack.Pose pose,
        VertexConsumer out, TextureAtlasSprite sprite, int color) {
        var pos = column.relative(side);
        var state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof ChannelBlock.Gate) || state.getValue(ChannelBlock.FACING).getAxis() != side.getAxis()) {
            return;
        }
        half(level, pos, state, state.getValue(ChannelBlock.FACING) != side, pose, out, sprite, pos.getX() - origin.getX(),
            pos.getY() - origin.getY(), pos.getZ() - origin.getZ(), (float) (surface - pos.getY()), color, LevelRenderer.getLightColor(level, pos));
    }

    /** The water on one side of the board, {@code height} above the bottom of the block that begins at x, y and z. */
    private static void half(BlockAndTintGetter level, BlockPos pos, BlockState state, boolean front, PoseStack.Pose pose, VertexConsumer out,
        TextureAtlasSprite sprite, float x, float y, float z, float height, int color, int light) {
        if (height <= FLOOR) {
            return;
        }
        var facing = state.getValue(ChannelBlock.FACING);
        var quad = new Quad(pose, out, sprite, facing, x, y, z, light);
        float from = front ? BOARD_FRONT : 0;
        float to = front ? 1 : BOARD_BACK;
        boolean over = front && height > LOW_POST;
        float left = over ? 0 : POST;
        float right = 1 - left;
        quad.corner(left, height, to, color);
        quad.corner(left, height, from, color);
        quad.corner(right, height, from, color);
        quad.corner(right, height, to, color);
        int shaded = FastColor.ARGB32.lerp(.2f, color, color & 0xFF000000);
        if (over) {
            // Above the low posts nothing holds the water in but the blocks to the left and right.
            if (open(level, pos, facing.getClockWise())) {
                quad.wall(1, height, from, 1, LOW_POST, to, shaded);
            }
            if (open(level, pos, facing.getCounterClockWise())) {
                quad.wall(0, height, to, 0, LOW_POST, from, shaded);
            }
        }
        float gap = Math.min(height, FLOOR + state.getValue(ChannelBlock.OPENING) * 2 / 16f);
        if (!front && gap > FLOOR && level.getFluidState(pos.relative(facing)).isEmpty()) {
            quad.wall(right, gap, to, left, FLOOR, to, shaded);
        }
    }

    private static boolean open(BlockAndTintGetter level, BlockPos pos, Direction side) {
        var next = pos.relative(side);
        var state = level.getBlockState(next);
        return level.getFluidState(next).isEmpty() && !(state.getBlock() instanceof ChannelBlock.Gate)
            && !state.isFaceSturdy(level, next, side.getOpposite());
    }

    /** Corners are given across the gate from left to right, up, and along it from back to front. */
    private record Quad(PoseStack.Pose pose, VertexConsumer out, TextureAtlasSprite sprite, Direction facing, float x, float y, float z, int light) {
        void corner(float across, float up, float along, int color) {
            float px = px(across, along);
            float pz = pz(across, along);
            vertex(px, up, pz, px, pz, color);
        }

        /** An upright face from its upper left corner to its lower right corner, as seen from outside the water. */
        void wall(float across0, float top, float along0, float across1, float bottom, float along1, int color) {
            float u0 = across0 == across1 ? along0 : across0;
            float u1 = across0 == across1 ? along1 : across1;
            vertex(px(across0, along0), top, pz(across0, along0), u0, 1 - top, color);
            vertex(px(across0, along0), bottom, pz(across0, along0), u0, 1 - bottom, color);
            vertex(px(across1, along1), bottom, pz(across1, along1), u1, 1 - bottom, color);
            vertex(px(across1, along1), top, pz(across1, along1), u1, 1 - top, color);
        }

        private float px(float across, float along) {
            return .5f + (along - .5f) * facing.getStepX() + (across - .5f) * facing.getClockWise().getStepX();
        }

        private float pz(float across, float along) {
            return .5f + (along - .5f) * facing.getStepZ() + (across - .5f) * facing.getClockWise().getStepZ();
        }

        private void vertex(float px, float up, float pz, float u, float v, int color) {
            out.addVertex(pose, x + px, y + up, z + pz).setColor(color).setUv(sprite.getU(u), sprite.getV(v)).setLight(light).setNormal(pose, 0, 1, 0);
        }
    }
}
