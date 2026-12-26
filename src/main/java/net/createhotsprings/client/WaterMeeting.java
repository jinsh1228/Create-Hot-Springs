package net.createhotsprings.client;

import com.mojang.blaze3d.vertex.VertexConsumer;

import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSFluids;
import net.createhotsprings.river.HotStreamBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;

/**
 * Where the water of a hot river meets the sea, an ordinary river or a lake. The game takes them for two fluids: each shows its side to the other,
 * their surfaces do not meet at the corners and the colour changes from one block to the next. Here each is drawn as if the other were of its kind, and
 * over the last blocks on both sides the colour goes over from one to the other. Ordinary water is not touched anywhere else.
 */
public final class WaterMeeting {
    /** Over how many blocks on each side of the line the colours mix. */
    static final int REACH = 5;
    private static final int SIDE = 2 * REACH + 1;
    private static final int NEITHER = 0;
    private static final int HOT = 1;
    private static final int ORDINARY = 2;


    private WaterMeeting() { }

    /**
     * How much of the ordinary water there is at each corner of a block at the surface, and what colour it has there.
     *
     * @param ordinary from 0, the hot river alone, over a half, the line at which they meet, to 1, ordinary water alone
     */
    record Mix(float[] ordinary, BlockPos[] hot, BlockPos[] cold) {
        /** How much of the cloudiness of the river is left at a corner. The ordinary water has none, so nothing is left at the line. */
        float cloud(int corner) {
            return Math.max(0, 1 - 2 * ordinary[corner]);
        }
    }

    /** What the surface at a place is made of, or null where only one kind of water is near. For the threads that build the chunks. */
    static Mix mix(BlockPos pos) {
        var level = Minecraft.getInstance().level;
        if (level == null || !HotStreamClient.within(pos.getX(), pos.getZ(), REACH)) {
            return null;
        }
        byte[] kinds = new byte[SIDE * SIDE];
        int seen = 0;
        var at = new BlockPos.MutableBlockPos();
        for (int i = 0; i < kinds.length; i++) {
            at.setWithOffset(pos, i % SIDE - REACH, 0, i / SIDE - REACH);
            int kind = kind(level.getFluidState(at));
            if (kind != NEITHER && kind(level.getFluidState(at.move(Direction.UP))) == NEITHER) {
                kinds[i] = (byte) kind;
                seen |= kind;
            }
        }
        if (seen != (HOT | ORDINARY)) {
            return null;
        }
        var mix = new Mix(new float[4], new BlockPos[4], new BlockPos[4]);
        boolean mixed = false;
        boolean river = kinds[kinds.length / 2] == HOT;
        for (int corner = 0; corner < 4; corner++) {
            float hot = Float.MAX_VALUE;
            float cold = Float.MAX_VALUE;
            for (int i = 0; i < kinds.length; i++) {
                if (kinds[i] == NEITHER) {
                    continue;
                }
                float dx = away(i % SIDE - REACH, corner >> 1);
                float dz = away(i / SIDE - REACH, corner == 1 || corner == 2 ? 1 : 0);
                float distance = dx * dx + dz * dz;
                if (kinds[i] == HOT && distance < hot) {
                    hot = distance;
                    mix.hot()[corner] = pos.offset(i % SIDE - REACH, 0, i / SIDE - REACH);
                } else if (kinds[i] == ORDINARY && distance < cold) {
                    cold = distance;
                    mix.cold()[corner] = pos.offset(i % SIDE - REACH, 0, i / SIDE - REACH);
                }
            }
            mix.ordinary()[corner] = river ? .5f - .5f * eased(cold) : .5f + .5f * eased(hot);
            mixed |= river ? mix.ordinary()[corner] > 0 : mix.ordinary()[corner] < 1;
        }
        return mixed ? mix : null;
    }

    /** From 0 at the line to 1 where the other water is no longer felt, given the square of the distance. */
    private static float eased(float square) {
        float share = Math.min(1, Mth.sqrt(square) / REACH);
        return share * share * (3 - 2 * share);
    }

    private static float away(int cell, int corner) {
        return Math.max(0, Math.max(cell - corner, corner - cell - 1));
    }

    private static int kind(FluidState fluid) {
        return fluid.isEmpty() ? NEITHER : HSFluids.spring(fluid.getType()) ? HOT : fluid.is(FluidTags.WATER) ? ORDINARY : NEITHER;
    }

    /** Draws a block of ordinary water near a hot river. Returns false where the game is to draw it as ever. */
    public static boolean ordinary(FluidState fluid, BlockAndTintGetter level, BlockPos pos, VertexConsumer out) {
        if (level instanceof Level || level instanceof Joined || !HotStreamClient.within(pos.getX(), pos.getZ(), REACH) || kind(fluid) != ORDINARY) {
            return false;
        }
        return draw(fluid, level, pos, out, false);
    }

    /** The same for a block of the river. */
    static boolean river(FluidState fluid, BlockAndTintGetter level, BlockPos pos, VertexConsumer out) {
        return !(level instanceof Level) && !(level instanceof Joined) && draw(fluid, level, pos, out, true);
    }

    private static boolean draw(FluidState fluid, BlockAndTintGetter level, BlockPos pos, VertexConsumer out, boolean river) {
        var mix = kind(level.getFluidState(pos.above())) == NEITHER ? mix(pos) : null;
        if (mix == null && !(river && RiverMouth.beside(pos)) && !touches(level, pos, river ? ORDINARY : HOT)) {
            return false;
        }
        int own = river ? HotStreamClient.color(level, pos) : 0xFF000000 | BiomeColors.getAverageWaterColor(level, pos);
        int[] colors = { own, own, own, own };
        if (mix != null) {
            boolean tint = ShaderPacks.springTint();
            var world = Minecraft.getInstance().level;
            for (int corner = 0; corner < 4; corner++) {
                int before = corner == 0 ? 0 : corner - 1;
                if (corner > 0 && mix.ordinary()[corner] == mix.ordinary()[before] && mix.hot()[corner].equals(mix.hot()[before])
                        && mix.cold()[corner].equals(mix.cold()[before])) {
                    colors[corner] = colors[before];
                    continue;
                }
                float share = mix.ordinary()[corner];
                int hot = share >= 1 ? 0 : HotStreamClient.color(level, mix.hot()[corner]);
                if (tint) {
                    colors[corner] = FastColor.ARGB32.color(Math.round((1 - share) * (hot >>> 24)), share >= 1 ? own : hot);
                    continue;
                }
                int cold = share <= 0 ? 0 : 0xFF000000 | BiomeColors.getAverageWaterColor(world, mix.cold()[corner]);
                colors[corner] = share >= 1 ? cold : share <= 0 ? hot : FastColor.ARGB32.lerp(share, hot, cold);
            }
        }
        var block = level.getBlockState(pos);
        var joined = new Joined(level, river);
        ShaderPacks.asWater(out, block, pos);
        try {
            Minecraft.getInstance().getBlockRenderer().renderLiquid(pos, joined, new Tinted(out, (pos.getX() & 15) + .5f, (pos.getZ() & 15) + .5f, colors),
                river ? block : joined.getBlockState(pos), fluid);
        } finally {
            ShaderPacks.asBefore(out);
        }
        return true;
    }

    /** Whether water of the other kind stands beside, over or under a block. */
    private static boolean touches(BlockAndTintGetter level, BlockPos pos, int kind) {
        for (var side : Direction.values()) {
            if (kind(level.getFluidState(pos.relative(side))) == kind) {
                return true;
            }
        }
        return false;
    }

    /** Lays the colours of the corners over what the game draws in white. */
    private static final class Tinted implements VertexConsumer {
        private final VertexConsumer out;
        private final float middleX;
        private final float middleZ;
        private final int[] colors;
        private int color;

        Tinted(VertexConsumer out, float middleX, float middleZ, int[] colors) {
            this.out = out;
            this.middleX = middleX;
            this.middleZ = middleZ;
            this.colors = colors;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            color = colors[x < middleX ? z < middleZ ? 0 : 1 : z < middleZ ? 3 : 2];
            out.addVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            out.setColor(FastColor.ARGB32.multiply(FastColor.ARGB32.color(alpha, red, green, blue), color));
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            out.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            out.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            out.setUv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            out.setNormal(x, y, z);
            return this;
        }
    }

    /**
     * The level as the renderer of the game is to see it: with one kind of water, uncoloured, and with river water in the cells of the pools.
     *
     * @param river whether all water is that of the river, or all is ordinary
     */
    record Joined(BlockAndTintGetter level, boolean river) implements BlockAndTintGetter {
        @Override
        public BlockState getBlockState(BlockPos pos) {
            if (RiverMouth.pool(pos.getX(), pos.getY(), pos.getZ())) {
                return river ? HSBlocks.HOT_STREAM.get().defaultBlockState() : Blocks.WATER.defaultBlockState();
            }
            var state = level.getBlockState(pos);
            var fluid = state.getFluidState();
            int kind = kind(fluid);
            if (river && kind == ORDINARY) {
                return HSBlocks.HOT_STREAM.get().defaultBlockState().setValue(HotStreamBlock.SPILLED, true)
                    .setValue(HotStreamBlock.FALLING, falls(fluid)).setValue(HotStreamBlock.AMOUNT, fluid.getAmount());
            }
            if (!river && kind == HOT) {
                return Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, falls(fluid) ? 8 : 8 - fluid.getAmount());
            }
            return state;
        }

        private static boolean falls(FluidState fluid) {
            return !fluid.isSource() && fluid.hasProperty(FlowingFluid.FALLING) && fluid.getValue(FlowingFluid.FALLING);
        }

        @Override
        public FluidState getFluidState(BlockPos pos) {
            return getBlockState(pos).getFluidState();
        }

        @Override
        public BlockEntity getBlockEntity(BlockPos pos) {
            return level.getBlockEntity(pos);
        }

        @Override
        public float getShade(Direction direction, boolean shade) {
            return level.getShade(direction, shade);
        }

        @Override
        public LevelLightEngine getLightEngine() {
            return level.getLightEngine();
        }

        @Override
        public int getBrightness(net.minecraft.world.level.LightLayer layer, BlockPos pos) {
            return level.getBrightness(layer, pos);
        }

        @Override
        public int getBlockTint(BlockPos pos, ColorResolver resolver) {
            return 0xFFFFFF;
        }

        @Override
        public int getHeight() {
            return level.getHeight();
        }

        @Override
        public int getMinBuildHeight() {
            return level.getMinBuildHeight();
        }
    }
}
