package net.createhotsprings.spa;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.flow.ChannelEntity;
import net.createhotsprings.registry.HSAdvancements;
import net.createhotsprings.registry.HSAttachments;
import net.createhotsprings.registry.HSBlockEntities;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSMobEffects;
import net.createhotsprings.sauna.SaunaRoom;
import net.createhotsprings.sauna.SeatEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;

/**
 * The warmth of a stone bath and what it does to whoever lies on it. Hot spring water in a flume under the floor, or a fire there, warms the stone to
 * {@link #MAX_CELSIUS} at most; in a closed room the air warms with it and the bather sweats twice as fast.
 */
public class StoneBathEntity extends BlockEntity {
    public static final double AMBIENT = 20;
    /** The stone is kept at 50 °C, which is what stone baths heat theirs to; from 40 °C it is warm enough to sweat on. */
    public static final double MAX_CELSIUS = 50;
    public static final double WARM_CELSIUS = 40;
    /** The air of a closed room at full heat. */
    public static final double ROOM_CELSIUS = 40;
    public static final int INTERVAL = 20;
    /** Degrees each {@link #INTERVAL}: a minute from cold to hot, two back. */
    private static final double WARMING = .5;
    private static final double COOLING = .25;
    /** Sweat grows by one a tick in a closed room, by half of that in the open. */
    public static final double OPEN_ROOM = .5;
    /** Enough for the full effect: a minute in a closed room. */
    public static final int ENOUGH = 1200;
    /** Three minutes without water or a rest: too much. */
    public static final int TOO_MUCH = 3600;
    /** A drink takes this much of the strain away. */
    public static final int DRINK = 1800;
    /** Every tick on the stone leaves this many ticks of warmth. */
    private static final int WARMTH_PER_TICK = 8;
    public static final int WARMTH_TICKS = 9600;
    public static final int LIGHTNESS_TICKS = 3600;
    private static final int ROOM_INTERVAL = 100;

    private double celsius = AMBIENT;
    private boolean closed;
    private long nextRoom;

    public StoneBathEntity(BlockPos pos, BlockState state) {
        super(HSBlockEntities.STONE_BATH.get(), pos, state);
    }

    public double celsius() {
        return celsius;
    }

    public double roomCelsius() {
        return closed ? AMBIENT + (celsius - AMBIENT) * (ROOM_CELSIUS - AMBIENT) / (MAX_CELSIUS - AMBIENT) : AMBIENT;
    }

    public Component status() {
        return Component.translatable("japanese_hot_springs.stone_bath.status" + (closed ? "" : "_open"), Math.round(celsius), Math.round(roomCelsius()));
    }

    /** For scenes and pictures, whose worlds do not wait for the stone to warm. */
    public void preview(double temperature) {
        celsius = temperature;
    }

    private BlockPos head() {
        return worldPosition.relative(getBlockState().getValue(StoneBathBlock.FACING));
    }

    public void serverTick(ServerLevel level) {
        if (level.getGameTime() % INTERVAL == Math.floorMod(worldPosition.asLong(), INTERVAL)) {
            step(level);
        }
    }

    /** {@link #INTERVAL} ticks of warming and of lying on the stone. */
    public void step(ServerLevel level) {
        double target = Math.max(AMBIENT, Math.min(MAX_CELSIUS, Math.max(source(level, worldPosition), source(level, head()))));
        double before = celsius;
        celsius = celsius < target ? Math.min(target, celsius + WARMING) : Math.max(target, celsius - COOLING);
        if (celsius != before) {
            setChanged();
        }
        boolean warm = celsius >= WARM_CELSIUS;
        if (getBlockState().getValue(StoneBathBlock.WARM) != warm) {
            for (var half : new BlockPos[] {worldPosition, head()}) {
                var state = level.getBlockState(half);
                if (state.is(getBlockState().getBlock())) {
                    level.setBlock(half, state.setValue(StoneBathBlock.WARM, warm), 2);
                }
            }
        }
        for (var seat : level.getEntitiesOfClass(SeatEntity.class, new AABB(worldPosition))) {
            if (seat.getFirstPassenger() instanceof Player player) {
                if (level.getGameTime() >= nextRoom) {
                    nextRoom = level.getGameTime() + ROOM_INTERVAL;
                    var room = SaunaRoom.survey(level, head().above());
                    closed = !room.leaky() && !room.cells().isEmpty();
                }
                if (warm) {
                    lie(player, closed, INTERVAL, level.getGameTime());
                }
            }
        }
    }

    /** {@code player} lay on warm stone for {@code ticks}. */
    public static void lie(Player player, boolean closedRoom, int ticks, long now) {
        var state = player.getData(HSAttachments.SPA);
        // Off the stone the strain goes away twice as fast as it came.
        state.sweat = Math.max(0, state.sweat - 2.0 * Math.max(0, now - state.lastStone - ticks));
        state.lastStone = now;
        double before = state.sweat;
        double gained = ticks * (closedRoom ? 1 : OPEN_ROOM);
        state.sweat += gained;
        var warmth = player.getEffect(HSMobEffects.WARMTH);
        int left = warmth == null ? 0 : warmth.getDuration();
        player.addEffect(new MobEffectInstance(HSMobEffects.WARMTH, Math.max(left, (int) Math.min(WARMTH_TICKS, left + ticks + gained * WARMTH_PER_TICK)), 0));
        if (before < ENOUGH && state.sweat >= ENOUGH) {
            player.addEffect(new MobEffectInstance(HSMobEffects.LIGHTNESS, LIGHTNESS_TICKS, 0));
            player.displayClientMessage(Component.translatable("japanese_hot_springs.stone_bath.sweating"), true);
            HSAdvancements.grant(player, HSAdvancements.STONE_BATH);
        }
        if (state.sweat >= TOO_MUCH) {
            player.addEffect(new MobEffectInstance(HSMobEffects.OVERHEATED, 600, 0));
            if (before < TOO_MUCH) {
                player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 200, 0));
                player.displayClientMessage(Component.translatable("japanese_hot_springs.stone_bath.too_long"), true);
            }
        }
    }

    /** Water, milk or any other drink makes up for the sweat. */
    public static void onDrink(LivingEntityUseItemEvent.Finish event) {
        if (event.getEntity() instanceof Player player && !player.level().isClientSide && event.getItem().getUseAnimation() == UseAnim.DRINK
            && player.hasData(HSAttachments.SPA)) {
            var state = player.getData(HSAttachments.SPA);
            state.sweat = Math.max(0, state.sweat - DRINK);
        }
    }

    /** How warm what lies under this half would make the stone: right below it, or below one block of floor. */
    private static double source(ServerLevel level, BlockPos half) {
        double best = 0;
        for (int down = 1; down <= 2; down++) {
            var pos = half.below(down);
            if (!level.hasChunkAt(pos)) {
                break;
            }
            best = Math.max(best, heat(level, pos));
        }
        return best;
    }

    private static double heat(ServerLevel level, BlockPos pos) {
        var state = level.getBlockState(pos);
        if (level.getBlockEntity(pos) instanceof ChannelEntity flume) {
            return flume.amount() > 0 || flume.flow() > 0 ? flume.kelvin() - 273.15 : 0;
        }
        if (state.is(Blocks.MAGMA_BLOCK) || CampfireBlock.isLitCampfire(state) || state.getFluidState().is(FluidTags.LAVA)
            || state.getBlock() instanceof AbstractFurnaceBlock && state.getValue(AbstractFurnaceBlock.LIT)
            || state.is(HSBlocks.STEAM_VENT.get()) || state.is(HSBlocks.GEYSER.get()) || state.is(HSBlocks.HYDROTHERMAL_VENT.get())) {
            return MAX_CELSIUS;
        }
        if (CreateHotSprings.hasCreate() && net.createhotsprings.compat.CreateHeat.perTick(level, pos) > 0) {
            return MAX_CELSIUS;
        }
        return 0;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("celsius", celsius);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        celsius = tag.contains("celsius") ? Math.clamp(tag.getDouble("celsius"), 0, 100) : AMBIENT;
    }
}
