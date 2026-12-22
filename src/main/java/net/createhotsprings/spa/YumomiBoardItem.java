package net.createhotsprings.spa;

import net.createhotsprings.flow.ChannelEffects;
import net.createhotsprings.item.SpringWaterReading;
import net.createhotsprings.registry.HSAdvancements;
import net.createhotsprings.registry.HSAttachments;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The long board of yumomi (湯もみ), with which the people of Kusatsu stir water that is too hot to bathe in, so that it cools without being thinned.
 * A stroke takes only a little heat out, and none below {@link #ENOUGH_KELVIN}. The water's amount and make-up do not change.
 */
public class YumomiBoardItem extends Item {
    /** What one stroke cools a full bath of nine cells by. A larger bath cools less, a smaller one no more. */
    public static final double STROKE_KELVIN = .1;
    public static final int STROKE_MILLIBUCKETS = 9000;
    /** 42 °C, at which the timed baths of Kusatsu are taken today: strokes do not cool the water below it. */
    public static final double ENOUGH_KELVIN = 315.15;
    /** Ticks between two strokes. */
    public static final int STROKE_TICKS = 16;

    public YumomiBoardItem(Properties properties) {
        super(properties);
    }

    /** Before the block that is looked at through the water, so that a fitting on the floor of the bath is not switched by a stroke. */
    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        var player = context.getPlayer();
        if (player == null) {
            return InteractionResult.PASS;
        }
        return stroke(context.getLevel(), player) ? InteractionResult.SUCCESS : InteractionResult.PASS;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        return stroke(level, player) ? InteractionResultHolder.success(stack) : InteractionResultHolder.pass(stack);
    }

    private boolean stroke(Level level, Player player) {
        if (!(level instanceof ServerLevel server)) {
            return false;
        }
        var target = SpringWaterReading.bath(server, player).orElse(null);
        if (target == null) {
            return false;
        }
        stir(server, player, target);
        return true;
    }

    public void stir(ServerLevel level, Player player, SpringWaterReading.Surface target) {
        var bath = target.bath();
        double before = bath.water().kelvin();
        double cooled = bath.stir(STROKE_KELVIN, STROKE_MILLIBUCKETS, ENOUGH_KELVIN);
        String now = String.format(java.util.Locale.ROOT, "%.1f", bath.water().kelvin() - 273.15);
        player.getCooldowns().addCooldown(this, STROKE_TICKS);
        player.swing(player.getUsedItemHand() == null ? InteractionHand.MAIN_HAND : player.getMainHandItem().is(this) ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND, true);
        player.displayClientMessage(cooled > 0 ? Component.translatable("japanese_hot_springs.yumomi.stirred", now)
            : bath.vent() ? Component.translatable("japanese_hot_springs.yumomi.source", now)
            : before > ENOUGH_KELVIN ? Component.translatable("japanese_hot_springs.yumomi.stirred", now)
            : Component.translatable("japanese_hot_springs.yumomi.enough", now), true);
        splash(level, player, target.point());
        var state = player.getData(HSAttachments.SPA);
        // The song goes with it: a note on every fourth stroke.
        if (++state.strokes % 4 == 0) {
            level.sendParticles(ParticleTypes.NOTE, player.getX(), player.getY() + 2.2, player.getZ(), 0, state.strokes / 4 % 24 / 24.0, 0, 0, 1);
        }
        if (cooled > 0) {
            HSAdvancements.grant(player, HSAdvancements.YUMOMI);
        }
    }

    private static void splash(ServerLevel level, Player player, Vec3 point) {
        var look = player.getViewVector(1);
        double turn = Math.atan2(look.z, look.x) + Math.PI / 2;
        // Along the edge of the board, thrown to alternate sides.
        int side = player.getData(HSAttachments.SPA).strokes % 2 == 0 ? 1 : -1;
        for (int i = -5; i <= 5; i++) {
            level.sendParticles(ChannelEffects.SPRAY.get(), point.x + look.x * i * .1, point.y + .04, point.z + look.z * i * .1, 0,
                Math.cos(turn) * .07 * side, .13, Math.sin(turn) * .07 * side, 1);
        }
        level.playSound(null, point.x, point.y, point.z, SoundEvents.BOAT_PADDLE_WATER, SoundSource.PLAYERS, .8f, .8f + level.random.nextFloat() * .2f);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, java.util.List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("japanese_hot_springs.yumomi.tooltip").withStyle(ChatFormatting.GRAY));
    }
}
