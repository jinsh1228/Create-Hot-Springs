package net.createhotsprings.client;

import net.createhotsprings.block.YunohanaClusterBlock;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.river.HotStreamBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.util.FastColor;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.BaseCoralPlantTypeBlock;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.BigDripleafBlock;
import net.minecraft.world.level.block.BigDripleafStemBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.ChainBlock;
import net.minecraft.world.level.block.HangingRootsBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.MangrovePropaguleBlock;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.SeaPickleBlock;
import net.minecraft.world.level.block.SmallDripleafBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

/**
 * Water that the game stops where real water would run on. No running water enters a block that can be waterlogged, so it stands in the air over
 * glow lichen and like a wall beside a stalactite. The water itself is left as it is; only what is seen of it goes on: {@link OrdinaryFalls} draws a
 * fall from there to the ground, and here it runs out over the ground on which such a block stands.
 *
 * <p>Signs, ladders, doors, fences and the like keep water out as well, but people build with that, so nothing is seen to run into them.
 */
final class StoppedWater {
    private static final int THIN = 90;

    private StoppedWater() { }

    /** Whether a block stops running water though it hardly fills its place. */
    static boolean thin(BlockState state) {
        return state.getBlock() instanceof LiquidBlockContainer && state.getFluidState().isEmpty() && slight(state.getBlock());
    }

    private static boolean slight(Block block) {
        return block instanceof MultifaceBlock || block instanceof HangingRootsBlock || block instanceof PointedDripstoneBlock
            || block instanceof AmethystClusterBlock || block instanceof YunohanaClusterBlock || block instanceof SmallDripleafBlock
            || block instanceof BigDripleafBlock || block instanceof BigDripleafStemBlock || block instanceof MangrovePropaguleBlock
            || block instanceof BaseCoralPlantTypeBlock || block instanceof SeaPickleBlock || block instanceof BaseRailBlock
            || block instanceof CandleBlock || block instanceof ChainBlock || block instanceof LanternBlock;
    }

    /** Whether real water would fall on through a block. */
    static boolean open(BlockState state) {
        return state.isAir() || state.getFluidState().isEmpty() && (state.canBeReplaced() || thin(state));
    }

    /** Whether there is a thin block in a section, by the short list of the blocks in it. */
    static boolean any(ClientLevel level, BlockPos origin) {
        var chunk = level.getChunk(SectionPos.blockToSectionCoord(origin.getX()), SectionPos.blockToSectionCoord(origin.getZ()));
        int section = level.getSectionIndex(origin.getY());
        return section >= 0 && section < chunk.getSectionsCount() && chunk.getSection(section).maybeHas(StoppedWater::thin);
    }

    /** Looks a section with thin blocks over: finds where a fall may go on, and draws the water that runs out over the ground. */
    static void draw(BlockAndTintGetter level, PoseStack.Pose pose, VertexConsumer out, BlockPos origin) {
        boolean packs = ShaderPacks.active();
        for (var pos : BlockPos.betweenClosed(origin, origin.offset(15, 15, 15))) {
            var state = level.getBlockState(pos);
            if (!thin(state)) {
                continue;
            }
            var over = level.getBlockState(pos.above());
            if (OrdinaryFalls.water(over)) {
                OrdinaryFalls.candidate(pos.above());
                continue;
            }
            var from = beside(level, pos);
            if (from == null) {
                continue;
            }
            var below = level.getBlockState(pos.below());
            if (open(below) || !below.getFluidState().isEmpty()) {
                OrdinaryFalls.candidate(pos.immutable());
            } else {
                var at = pos.immutable();
                var last = last(from);
                var running = new Running(level, at, last);
                if (packs) {
                    film(running, pose, ShaderWater.faint(out), origin, at);
                } else {
                    Minecraft.getInstance().getBlockRenderer().renderLiquid(at, running, out, last, last.getFluidState());
                }
            }
        }
    }

    /** The surface of it alone, for shader packs: they do not know this for water and would draw it like coloured glass. */
    private static void film(BlockAndTintGetter level, PoseStack.Pose pose, VertexConsumer out, BlockPos origin, BlockPos pos) {
        var sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(ChannelRenderer.FOAM);
        var heights = StreamFoot.surface(level, pos);
        int light = LevelRenderer.getLightColor(level, pos);
        int color = FastColor.ARGB32.color(THIN, OrdinaryFalls.color(level, pos));
        for (int i = 0; i < 4; i++) {
            int dx = i >> 1;
            int dz = i == 1 || i == 2 ? 1 : 0;
            out.addVertex(pose, pos.getX() - origin.getX() + dx, pos.getY() - origin.getY() + heights[dx + 2 * dz], pos.getZ() - origin.getZ() + dz)
                .setColor(color).setUv(sprite.getU(dx), sprite.getV(dz)).setLight(light).setNormal(pose, 0, 1, 0);
        }
    }

    /** The highest water beside a place that would run into it, or null. */
    static BlockState beside(BlockAndTintGetter level, BlockPos pos) {
        BlockState highest = null;
        for (var side : Direction.Plane.HORIZONTAL) {
            var edge = pos.relative(side);
            var state = level.getBlockState(edge);
            if (runs(level, edge) && (highest == null || state.getFluidState().getAmount() > highest.getFluidState().getAmount())) {
                highest = state;
            }
        }
        return highest;
    }

    /** Whether water has enough left to run on to the side, and does not fall instead. */
    static boolean runs(BlockAndTintGetter level, BlockPos pos) {
        var state = level.getBlockState(pos);
        if (!OrdinaryFalls.shaped(state) || state.getFluidState().getAmount() <= 1) {
            return false;
        }
        var below = level.getBlockState(pos.below());
        return state.getFluidState().isSource() || below.getFluidState().isEmpty() && !open(below);
    }

    /** The last of the water: from the height of what it comes from it slopes down to almost nothing. */
    private static BlockState last(BlockState from) {
        return from.is(HSBlocks.HOT_STREAM.get())
            ? HSBlocks.HOT_STREAM.get().defaultBlockState().setValue(HotStreamBlock.SPILLED, true).setValue(HotStreamBlock.AMOUNT, 1)
            : Fluids.FLOWING_WATER.getFlowing(1, false).createLegacyBlock();
    }

    /** The world as it would look if the water had run on into one more place. */
    private record Running(BlockAndTintGetter level, BlockPos place, BlockState water) implements BlockAndTintGetter {
        @Override
        public BlockState getBlockState(BlockPos pos) {
            return pos.equals(place) ? water : level.getBlockState(pos);
        }

        @Override
        public FluidState getFluidState(BlockPos pos) {
            return pos.equals(place) ? water.getFluidState() : level.getFluidState(pos);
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

        // Sodium has no light engine to give, only the light itself.
        @Override
        public int getBrightness(LightLayer layer, BlockPos pos) {
            return level.getBrightness(layer, pos);
        }

        @Override
        public int getRawBrightness(BlockPos pos, int darker) {
            return level.getRawBrightness(pos, darker);
        }

        @Override
        public int getBlockTint(BlockPos pos, ColorResolver resolver) {
            return level.getBlockTint(pos, resolver);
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
