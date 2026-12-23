package net.createhotsprings.worldgen;

import net.createhotsprings.block.YunohanaClusterBlock;
import net.createhotsprings.registry.HSBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.state.properties.DripstoneThickness;

/** What hot springs let grow in caves, block by block. */
public final class CaveGrowth {
    private CaveGrowth() { }

    /** Pointed dripstone from {@code first}, growing the way {@code tip} points, as far as there is air. */
    public static void hang(WorldGenLevel level, BlockPos first, int length, Direction tip) {
        for (int i = 0; i < length; i++) {
            if (!level.getBlockState(first.relative(tip, i)).isAir()) {
                length = i;
            }
        }
        for (int i = 0; i < length; i++) {
            var thickness = i == length - 1 ? DripstoneThickness.TIP : i == length - 2 ? DripstoneThickness.FRUSTUM
                : i == 0 ? DripstoneThickness.BASE : DripstoneThickness.MIDDLE;
            level.setBlock(first.relative(tip, i), Blocks.POINTED_DRIPSTONE.defaultBlockState()
                .setValue(PointedDripstoneBlock.TIP_DIRECTION, tip).setValue(PointedDripstoneBlock.THICKNESS, thickness), Block.UPDATE_CLIENTS);
        }
    }

    /** A sulfur crystal of any size on the full block behind {@code face}. */
    public static void crystal(WorldGenLevel level, RandomSource random, BlockPos pos, Direction face) {
        if (level.getBlockState(pos).isAir() && level.getBlockState(pos.relative(face.getOpposite())).isCollisionShapeFullBlock(level, pos)) {
            level.setBlock(pos, HSBlocks.SULFUR_CRYSTAL.get().defaultBlockState().setValue(YunohanaClusterBlock.AGE, random.nextInt(4))
                .setValue(YunohanaClusterBlock.FACING, face), Block.UPDATE_CLIENTS);
        }
    }

    public static void lichen(WorldGenLevel level, BlockPos pos, Direction side) {
        level.setBlock(pos, Blocks.GLOW_LICHEN.defaultBlockState().setValue(MultifaceBlock.getFaceProperty(side), true), Block.UPDATE_CLIENTS);
    }
}
