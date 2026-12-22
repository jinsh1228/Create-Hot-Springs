package net.createhotsprings.worldgen;

import net.createhotsprings.flow.ChannelEntity;
import net.createhotsprings.flow.ChannelEffects;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.registry.HSMobEffects;
import net.createhotsprings.spring.WaterTemperature;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.fluids.FluidStack;

/** A silica throat. Narrow fissures release steam continuously instead of building up pressure. */
public final class GeyserBlock extends Block {
    public static final BooleanProperty FUMAROLE = BooleanProperty.create("fumarole");
    public static final int BURST = 120;
    public static final int WARNING = 80;

    public GeyserBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FUMAROLE, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FUMAROLE);
    }

    public static int period(BlockPos pos) {
        return 800 + 20 * Math.floorMod(pos.hashCode(), 31);
    }

    public static int phase(BlockPos pos, long time) {
        return Math.floorMod(time + pos.hashCode() * 317L, period(pos));
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        if (!level.isClientSide) {
            level.scheduleTick(pos, this, 1);
        }
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        int t = phase(pos, level.getGameTime());
        boolean steam = state.getValue(FUMAROLE);
        boolean active = !steam && t < BURST;
        boolean warning = !steam && t >= period(pos) - WARNING;
        level.scheduleTick(pos, this, active ? 4 : warning ? 8 : steam ? 15 : 20);
        if (!level.getBlockState(pos.above()).isAir()) {
            return;
        }
        double x = pos.getX() + .5;
        double y = pos.getY() + 1.05;
        double z = pos.getZ() + .5;
        if (!active) {
            level.sendParticles(steam ? ChannelEffects.PLUME.get() : ChannelEffects.STEAM.get(),
                    x, y, z, 0, .012, steam ? .065 : .03, .006, 1);
            if (warning) {
                for (int i = 0; i < 5; i++) {
                    level.sendParticles(ChannelEffects.SPRAY.get(), x, y, z, 0, random.nextGaussian() * .05, .1 + .1 * random.nextDouble(),
                        random.nextGaussian() * .05, 1);
                }
                level.playSound(null, pos, SoundEvents.BUBBLE_COLUMN_WHIRLPOOL_AMBIENT, SoundSource.BLOCKS, .7f, .8f);
                if (t < period(pos) - WARNING + 20) {
                    level.playSound(null, pos, SoundEvents.LAVA_AMBIENT, SoundSource.BLOCKS, 2, .55f);
                }
            }
            return;
        }
        int peak = 10 + Math.floorMod(pos.hashCode(), 9);
        int height = 1 + (int) (peak * Math.min(1, Math.min(t, BURST - t) / 22.0));
        for (int i = 1; i < height; i++) {
            if (!level.getBlockState(pos.above(i + 1)).isAir()) {
                height = i;
                break;
            }
        }
        for (int i = 0; i < height; i += 2) {
            double width = .13 + .035 * i;
            level.sendParticles(ChannelEffects.STEAM.get(), x, y + i, z, 0, 0, .1, 0, 1);
            for (int drop = 0; drop < 3; drop++) {
                level.sendParticles(ChannelEffects.SPRAY.get(), x + random.nextGaussian() * width * .5, y + i, z + random.nextGaussian() * width * .5,
                    0, random.nextGaussian() * .05, .32 + .2 * random.nextDouble(), random.nextGaussian() * .05, 1);
            }
        }
        level.sendParticles(ChannelEffects.PLUME.get(), x, y + height - .5, z, 0, .015, .07, .01, 1);
        for (int drop = 0; drop < 10; drop++) {
            level.sendParticles(ChannelEffects.SPRAY.get(), x, y + height - .5, z, 0, random.nextGaussian() * .12, .15 * random.nextDouble(),
                random.nextGaussian() * .12, 1);
        }
        if (t % 16 < 4) {
            level.playSound(null, pos, SoundEvents.GENERIC_SPLASH, SoundSource.BLOCKS, 1.6f, .65f);
            var type = level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(HSMobEffects.SCALD);
            var area = new AABB(pos.above()).expandTowards(0, height - 1, 0).inflate(1.5, 0, 1.5);
            for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area, e -> e.isAlive() && !e.isSpectator())) {
                double distance = Math.hypot(target.getX() - x, target.getZ() - z);
                if (distance < 2 && level.clip(new net.minecraft.world.level.ClipContext(
                        new net.minecraft.world.phys.Vec3(x, y, z), target.getEyePosition(),
                        net.minecraft.world.level.ClipContext.Block.COLLIDER,
                        net.minecraft.world.level.ClipContext.Fluid.NONE, target)).getType() == net.minecraft.world.phys.HitResult.Type.MISS) {
                    if (target.hurt(new DamageSource(type), distance < 1 ? 5 : 2)) {
                        target.push(0, distance < 1 ? .6 : .15, 0);
                        if (target instanceof net.minecraft.world.entity.player.Player player) {
                            net.createhotsprings.registry.HSAdvancements.grant(player, "geyser");
                        }
                    }
                }
            }
        }
        for (var side : Direction.Plane.HORIZONTAL) {
            var inlet = pos.relative(side);
            if (level.hasChunkAt(inlet) && level.getBlockEntity(inlet) instanceof ChannelEntity channel
                    && !channel.gate() && channel.facing() == side) {
                var spring = HellValleys.source(level, pos);
                var water = new FluidStack(spring.fluid().source().get(), 40);
                water.set(HSComponents.SPRING.get(), spring.data());
                channel.fill(WaterTemperature.with(water, spring.data().sourceKelvin()), 0, false);
            }
        }
    }
}
