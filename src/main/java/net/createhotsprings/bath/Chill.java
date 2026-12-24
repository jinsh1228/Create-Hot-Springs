package net.createhotsprings.bath;

import net.createhotsprings.item.TowelItem;
import net.createhotsprings.registry.HSAdvancements;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.registry.HSMobEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * After a bath the body is wet ({@link HSMobEffects#WET}). Wiping it with a towel ends it safely; left to dry on its own, the bather is chilled
 * and catches a cold ({@link HSMobEffects#CHILL}) with a chance of {@link #CHANCE}. A cold turns a bath against the bather. A used towel is wet and
 * must be dried outdoors in the daytime or beside a fire before it wipes again. A towel taken into a bath gets wet too.
 */
public final class Chill {
    public static final int WET_TICKS = 2400;
    public static final double CHANCE = 0.1;
    public static final int CHILL_TICKS = 6000;
    /** What getting into a bath with a cold adds, and the longest a cold lasts. */
    public static final int BATH_EXTRA_TICKS = 3000;
    public static final int MAX_CHILL_TICKS = 12000;
    /** Ticks of drying a wet towel needs, counted at 20 a second outdoors in the daytime and 40 beside a fire. */
    public static final int DRY_TICKS = 1200;
    public static final int FIRE_RADIUS = 3;
    private static final String DAMP = "damp";

    private Chill() { }

    public static void wet(Player player) {
        player.addEffect(new MobEffectInstance(HSMobEffects.WET, WET_TICKS, 0));
    }

    /** The wet effect ran out without a towel: a cold with a chance of {@link #CHANCE}. */
    public static void onExpired(MobEffectEvent.Expired event) {
        var instance = event.getEffectInstance();
        if (instance == null || !instance.getEffect().equals(HSMobEffects.WET) || event.getEntity().level().isClientSide
                || !(event.getEntity() instanceof Player player)) {
            return;
        }
        catchCold(player, player.getRandom());
    }

    public static boolean catchCold(Player player, RandomSource random) {
        if (random.nextDouble() >= CHANCE) {
            return false;
        }
        player.addEffect(new MobEffectInstance(HSMobEffects.CHILL, CHILL_TICKS, 0));
        player.displayClientMessage(Component.translatable("japanese_hot_springs.chill.caught"), true);
        return true;
    }

    public static boolean hasCold(Player player) {
        return player.hasEffect(HSMobEffects.CHILL);
    }

    /** Getting into a bath with a cold makes it worse: it lasts longer and the bather is weakened. */
    public static void bathed(Player player) {
        var cold = player.getEffect(HSMobEffects.CHILL);
        if (cold == null) {
            return;
        }
        player.addEffect(new MobEffectInstance(HSMobEffects.CHILL, Math.min(MAX_CHILL_TICKS, cold.getDuration() + BATH_EXTRA_TICKS), 0));
        player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 600, 0));
        player.displayClientMessage(Component.translatable("japanese_hot_springs.chill.worse"), true);
    }

    /** Wipes {@code player} with the towel: the wet effect ends and no cold follows. */
    public static boolean wipe(Player player) {
        if (!player.hasEffect(HSMobEffects.WET)) {
            return false;
        }
        player.removeEffect(HSMobEffects.WET);
        return true;
    }

    /**
     * A towel taken into a bath in the hand gets wet through, which is bad manners. A whole held stack is in the water: one wet towel stays in
     * the hand and the others go to the inventory. One worn on the head stays out of the water, as it should.
     */
    public static void dipTowel(Player player) {
        if (player.getItemBySlot(EquipmentSlot.HEAD).getItem() instanceof TowelItem) {
            HSAdvancements.grant(player, "towel_on_head");
        }
        boolean dipped = false;
        for (var hand : InteractionHand.values()) {
            var held = player.getItemInHand(hand);
            if (held.is(HSItems.WET_TOWEL.get())) {
                if (damp(held) > 0) {
                    CustomData.update(DataComponents.CUSTOM_DATA, held, tag -> tag.remove(DAMP));
                }
            } else if (held.is(HSItems.TOWEL.get())) {
                int count = held.getCount();
                player.setItemInHand(hand, wetTowel());
                for (int i = 1; i < count; i++) {
                    var more = wetTowel();
                    if (!player.getInventory().add(more)) {
                        player.drop(more, false);
                    }
                }
                player.displayClientMessage(Component.translatable("japanese_hot_springs.towel.dipped"), true);
            } else {
                continue;
            }
            dipped = true;
        }
        if (dipped) {
            HSAdvancements.grant(player, "bad_manners");
        }
    }

    public static int damp(ItemStack towel) {
        return towel.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getInt(DAMP);
    }

    public static ItemStack wetTowel() {
        return new ItemStack(HSItems.WET_TOWEL.get());
    }

    /** A wet towel that has already dried by {@code damp} ticks. */
    public static ItemStack wetTowel(int damp) {
        var towel = wetTowel();
        if (damp > 0) {
            CustomData.update(DataComponents.CUSTOM_DATA, towel, tag -> tag.putInt(DAMP, damp));
        }
        return towel;
    }

    /** One second of drying for a wet towel, in the sun or by a fire; the dry towel replaces it when done. */
    public static ItemStack dryOneSecond(ItemStack towel, int rate) {
        int damp = damp(towel) + rate;
        if (damp >= DRY_TICKS) {
            return new ItemStack(HSItems.TOWEL.get());
        }
        int value = damp;
        CustomData.update(DataComponents.CUSTOM_DATA, towel, tag -> tag.putInt(DAMP, value));
        return towel;
    }

    /** 20 ticks of drying: 20 outdoors by day, 40 within {@link #FIRE_RADIUS} blocks of a fire, nothing elsewhere. */
    public static int dryingRate(Player player) {
        return dryingRate(player.level(), player.blockPosition());
    }

    public static int dryingRate(Level level, BlockPos pos) {
        for (var near : BlockPos.betweenClosed(pos.offset(-FIRE_RADIUS, -1, -FIRE_RADIUS), pos.offset(FIRE_RADIUS, 2, FIRE_RADIUS))) {
            var state = level.getBlockState(near);
            if (state.hasProperty(BlockStateProperties.LIT) && state.getValue(BlockStateProperties.LIT)
                    && (state.getBlock() instanceof net.minecraft.world.level.block.CampfireBlock
                        || state.getBlock() instanceof net.minecraft.world.level.block.AbstractFurnaceBlock
                        || state.getBlock() instanceof net.createhotsprings.sauna.SaunaStoveBlock)) {
                return 40;
            }
        }
        if (level.canSeeSky(pos.above()) && level.isDay() && !level.isRainingAt(pos)) {
            return 20;
        }
        return 0;
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        var player = event.getEntity();
        if (player.level().isClientSide || player.tickCount % 20 != 0) {
            return;
        }
        var inventory = player.getInventory();
        int rate = -1;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            var stack = inventory.getItem(slot);
            if (!stack.is(HSItems.WET_TOWEL.get())) {
                continue;
            }
            if (rate < 0) {
                rate = dryingRate(player);
            }
            if (rate > 0) {
                inventory.setItem(slot, dryOneSecond(stack, rate));
            }
        }
    }
}
