package net.createhotsprings.block;

import net.createhotsprings.bath.CloudyMineral;
import net.createhotsprings.registry.HSBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;

/**
 * A block of yunohana (湯の花ブロック): the crust of one mineral round a spring. While hot water is near, it grows clusters of its kind
 * on its faces, slowly, as budding amethyst does: on a random tick, one time in {@link #GROWTH_CHANCE}, it picks a face and either starts
 * a bud there or lets the cluster already on it grow one stage.
 */
public class YunohanaBlock extends Block {
    /** One random tick in this many tries to grow. A block takes a random tick about every 68 seconds, so a face reaches a full cluster in a few hours. */
    public static final int GROWTH_CHANCE = 5;
    /** How far away the water may be (blocks across, blocks up and down) for the crust to keep growing. */
    public static final int WATER_RADIUS = 4;
    public static final int WATER_HEIGHT = 2;

    private final CloudyMineral mineral;

    public YunohanaBlock(CloudyMineral mineral, Properties properties) {
        super(properties);
        this.mineral = mineral;
    }

    public CloudyMineral mineral() {
        return mineral;
    }

    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return true;
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (random.nextInt(GROWTH_CHANCE) == 0) {
            grow(level, pos, random);
        }
    }

    /** One growth attempt on a random face, if there is water near. Returns whether anything grew. */
    public static boolean grow(Level level, BlockPos pos, RandomSource random) {
        if (!(level.getBlockState(pos).getBlock() instanceof YunohanaBlock crust)) {
            return false;
        }
        var cluster = HSBlocks.YUNOHANA_CLUSTERS.get(crust.mineral).get();
        var face = Direction.getRandom(random);
        var target = pos.relative(face);
        var state = level.getBlockState(target);
        boolean water = state.getFluidState().getType() == Fluids.WATER;
        if (!(state.isAir() || water) && !(state.is(cluster) && state.getValue(YunohanaClusterBlock.FACING) == face)) {
            return false;
        }
        if (!nearWater(level, pos)) {
            return false;
        }
        if (state.is(cluster)) {
            int age = state.getValue(YunohanaClusterBlock.AGE);
            if (age >= YunohanaClusterBlock.MAX_AGE) {
                return false;
            }
            level.setBlockAndUpdate(target, state.setValue(YunohanaClusterBlock.AGE, age + 1));
        } else {
            level.setBlockAndUpdate(target, cluster.defaultBlockState().setValue(YunohanaClusterBlock.AGE, 0)
                .setValue(YunohanaClusterBlock.FACING, face).setValue(YunohanaClusterBlock.WATERLOGGED, water));
        }
        return true;
    }

    /** Water, or any hot-spring fluid, within the radius: the crust needs the spring beside it. */
    public static boolean nearWater(Level level, BlockPos pos) {
        for (var near : BlockPos.betweenClosed(pos.offset(-WATER_RADIUS, -WATER_HEIGHT, -WATER_RADIUS), pos.offset(WATER_RADIUS, WATER_HEIGHT, WATER_RADIUS))) {
            var fluid = level.getFluidState(near);
            if (!fluid.isEmpty() && !fluid.is(FluidTags.LAVA)) {
                return true;
            }
        }
        return false;
    }
}
