package net.createhotsprings.town;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;

/** Join the outer earth banks to a surveyed contour saved with the piece. */
final class HillBorder extends StructureProcessor {
    static final MapCodec<HillBorder> CODEC = Codec.INT.listOf().fieldOf("surface").xmap(HillBorder::new, b -> b.surface);

    private final List<Integer> surface;

    HillBorder(List<Integer> surface) {
        if (surface.size() != 1024) {
            throw new IllegalArgumentException("Expected a 32 by 32 height map");
        }
        this.surface = List.copyOf(surface);
    }

    // Low six bits hold the local surface height. Higher bits select paving or a stair.
    private static final int PAVING = 64;
    private static final int UPHILL = 128;
    private static final int DOWNHILL = 192;

    static int approach(int rise, int index) {
        int from = rise * index / 12;
        int to = rise * (index + 1) / 12;
        int type = from == to ? PAVING : to > from ? UPHILL : DOWNHILL;
        return type + 23 + Math.max(from, to);
    }

    @Override
    protected StructureProcessorType<?> getType() {
        return TownPlan.BORDER.get();
    }

    @Override
    public StructureBlockInfo processBlock(LevelReader level, BlockPos origin, BlockPos pivot, StructureBlockInfo original,
            StructureBlockInfo current, StructurePlaceSettings settings) {
        var p = original.pos();
        int top = surface.get(p.getX() * 32 + p.getZ());
        if (top < 0) {
            return current;
        }
        int depth = (top & 63) - p.getY();
        if (top >= PAVING) {
            var state = (depth < 0 ? Blocks.AIR : Blocks.STONE_BRICKS).defaultBlockState();
            if (depth == 0 && top >= UPHILL) {
                // StructureTemplate rotates the processed state during placement.
                state = Blocks.STONE_BRICK_STAIRS.defaultBlockState()
                    .setValue(StairBlock.FACING, top >= DOWNHILL ? Direction.NORTH : Direction.SOUTH);
            }
            return new StructureBlockInfo(current.pos(), state, null);
        }
        var block = depth < 0 ? Blocks.AIR : depth == 0 ? Blocks.GRASS_BLOCK : depth < 4 ? Blocks.DIRT : Blocks.STONE;
        return new StructureBlockInfo(current.pos(), block.defaultBlockState(), null);
    }
}
