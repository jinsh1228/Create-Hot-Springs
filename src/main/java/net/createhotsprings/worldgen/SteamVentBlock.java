package net.createhotsprings.worldgen;

import net.createhotsprings.flow.ChannelEffects;
import net.createhotsprings.registry.HSMobEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * A crack in a cave floor. It breathes thin vapour, hisses for two seconds, then blows a column of scalding steam. No water comes up, so
 * unlike a geyser it feeds no flume.
 */
public final class SteamVentBlock extends Block {
    /** Ticks a burst lasts, and the hiss before it. */
    public static final int BURST = 80;
    public static final int WARNING = 40;
    /** Blocks the scalding column reaches above the vent. */
    public static final int HEIGHT = 6;

    public SteamVentBlock(Properties properties) {
        super(properties);
    }

    /** 15 to 30 seconds, fixed for each vent. */
    public static int period(BlockPos pos) {
        return 300 + 20 * Math.floorMod(pos.hashCode(), 16);
    }

    public static int phase(BlockPos pos, long time) {
        return Math.floorMod(time + pos.hashCode() * 211L, period(pos));
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        if (!level.isClientSide) {
            level.scheduleTick(pos, this, 1);
        }
    }

    /** Open cells above the vent, up to {@link #HEIGHT}: steam stops at whatever covers it. */
    public static int reach(Level level, BlockPos pos) {
        for (int i = 1; i <= HEIGHT; i++) {
            if (!level.getBlockState(pos.above(i)).getCollisionShape(level, pos.above(i)).isEmpty()
                || !level.getFluidState(pos.above(i)).isEmpty()) {
                return i - 1;
            }
        }
        return HEIGHT;
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        int t = phase(pos, level.getGameTime());
        boolean active = t < BURST;
        boolean warning = t >= period(pos) - WARNING;
        level.scheduleTick(pos, this, active ? 2 : warning ? 5 : 20);
        int reach = reach(level, pos);
        if (reach == 0) {
            return;
        }
        double x = pos.getX() + .5;
        double y = pos.getY() + 1.05;
        double z = pos.getZ() + .5;
        if (!active) {
            level.sendParticles(ChannelEffects.STEAM.get(), x, y, z, 0, random.nextGaussian() * .01, warning ? .09 : .035,
                random.nextGaussian() * .01, 1);
            if (warning) {
                level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, .25f, .5f);
            }
            return;
        }
        level.sendParticles(ChannelEffects.PLUME.get(), x, y, z, 0, random.nextGaussian() * .02, .16 + .035 * reach,
            random.nextGaussian() * .02, 1);
        for (int i = 0; i < 2; i++) {
            level.sendParticles(ChannelEffects.STEAM.get(), x, y + random.nextDouble(), z, 0, random.nextGaussian() * .03, .3,
                random.nextGaussian() * .03, 1);
        }
        if (t % 16 < 2) {
            level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, .9f, .55f + random.nextFloat() * .1f);
        }
        if (t % 10 < 2) {
            var type = level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(HSMobEffects.SCALD);
            var column = new AABB(pos.above()).expandTowards(0, reach - 1, 0).inflate(.25, 0, .25);
            for (var target : level.getEntitiesOfClass(LivingEntity.class, column, e -> e.isAlive() && !e.isSpectator())) {
                if (target.hurt(new DamageSource(type), 2)) {
                    target.push(0, .35, 0);
                    if (target instanceof net.minecraft.world.entity.player.Player player) {
                        net.createhotsprings.registry.HSAdvancements.grant(player, "steam_vent");
                    }
                }
            }
        }
    }
}
