package net.createhotsprings.decor;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A paper lantern (提灯): hung under a ceiling, on an arm from a wall, or stood on a small base, by the face it is put on. */
public class ChochinBlock extends DecorBlock {
    public enum Mount implements StringRepresentable {
        CEILING, FLOOR, WALL;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final EnumProperty<Mount> MOUNT = EnumProperty.create("mount", Mount.class);
    private static final VoxelShape BODY = Shapes.or(box(3, 1, 3, 13, 14, 13), box(7, 14, 7, 9, 16, 9));
    private static final VoxelShape STANDING = box(3, 0, 3, 13, 15, 13);

    public ChochinBlock(Properties properties) {
        super(properties, BODY);
        registerDefaultState(defaultBlockState().setValue(MOUNT, Mount.CEILING));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(MOUNT);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var side = context.getClickedFace();
        return super.getStateForPlacement(context)
            .setValue(MOUNT, side == Direction.DOWN ? Mount.CEILING : side == Direction.UP ? Mount.FLOOR : Mount.WALL);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(MOUNT) == Mount.FLOOR ? STANDING : BODY;
    }
}
