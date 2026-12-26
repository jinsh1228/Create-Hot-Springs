package net.createhotsprings.worldgen;

import net.createhotsprings.flow.ChannelEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Mineral-stained ceiling rock. Hot spring water drips off its underside, or off the tip of the stalactite that hangs from it. */
public final class DrippingSinterBlock extends Block {
    private static final int LONGEST = 12;

    public DrippingSinterBlock(Properties properties) {
        super(properties);
    }

    /** Where the drops let go: the tip of the stalactite below, or the block's own underside. Null when it is covered. */
    public static Vec3 outlet(BlockGetter level, BlockPos pos) {
        var below = pos.below();
        var tip = pos;
        for (int i = 0; i < LONGEST; i++) {
            var state = level.getBlockState(below);
            if (!state.is(Blocks.POINTED_DRIPSTONE) || state.getValue(PointedDripstoneBlock.TIP_DIRECTION) != Direction.DOWN) {
                break;
            }
            tip = below;
            below = below.below();
        }
        if (!level.getBlockState(below).isAir()) {
            return null;
        }
        if (tip.equals(pos)) {
            return Vec3.atBottomCenterOf(pos);
        }
        var offset = level.getBlockState(tip).getOffset(level, tip);
        // A stalactite's tip ends 5 px above the bottom of its cell.
        return Vec3.atBottomCenterOf(tip).add(offset.x, .3125, offset.z);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        var outlet = outlet(level, pos);
        if (outlet == null) {
            return;
        }
        boolean bare = outlet.y == pos.getY();
        double x = outlet.x + (bare ? random.nextDouble() * .8 - .4 : 0);
        double z = outlet.z + (bare ? random.nextDouble() * .8 - .4 : 0);
        level.addParticle(ParticleTypes.DRIPPING_DRIPSTONE_WATER, x, outlet.y - .05, z, 0, 0, 0);
        double steamShare = ChannelEffects.steamShare.applyAsDouble(level);
        if (random.nextInt(4) == 0 && (steamShare >= 1 || steamShare > 0 && random.nextDouble() < steamShare)) {
            level.addParticle(ChannelEffects.STEAM.get(), x, outlet.y - .2, z, 0, -.004, 0);
        }
    }
}
