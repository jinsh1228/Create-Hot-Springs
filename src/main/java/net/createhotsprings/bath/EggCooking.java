package net.createhotsprings.bath;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.registry.HSItems;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Eggs dropped into a bath cook (DESIGN.md 14): a minute in water of {@link #ONSEN_MIN_KELVIN} to {@link #HARD_KELVIN} makes onsen eggs, whose
 * yolk sets before the white; a minute in hotter water makes boiled eggs, and onsen eggs left in it boil too. The time each stack has spent
 * is kept on its item entity, so it carries on while the stack lies in the water and starts again in another bath.
 */
public final class EggCooking {
    /** 65 °C: below this eggs do not cook. */
    public static final double ONSEN_MIN_KELVIN = 338.15;
    /** 70 °C: from here the white sets too and eggs boil hard. */
    public static final double HARD_KELVIN = 343.15;
    /** Ticks of cooking an egg takes. */
    public static final int COOK_TICKS = 1200;
    private static final String SOFT = CreateHotSprings.MOD_ID + ":soft_ticks";
    private static final String HARD = CreateHotSprings.MOD_ID + ":hard_ticks";

    private EggCooking() { }

    /** {@code ticks} of the eggs under the water of {@code shape}, whose surface is at {@code surface}, at {@code kelvin}. */
    public static void cook(ServerLevel level, BathShape shape, double surface, double kelvin, int ticks) {
        if (kelvin < ONSEN_MIN_KELVIN) {
            return;
        }
        boolean hard = kelvin >= HARD_KELVIN;
        for (var item : level.getEntitiesOfClass(ItemEntity.class, shape.bounds())) {
            var stack = item.getItem();
            boolean egg = stack.is(Items.EGG);
            boolean onsen = stack.is(HSItems.ONSEN_EGG.get());
            if (!egg && !onsen || !inWater(item, shape, surface)) {
                continue;
            }
            var data = item.getPersistentData();
            int soft = data.getInt(SOFT) + (hard ? 0 : ticks);
            int hardTicks = data.getInt(HARD) + (hard ? ticks : 0);
            data.putInt(SOFT, soft);
            data.putInt(HARD, hardTicks);
            if (hardTicks >= COOK_TICKS) {
                replace(item, new ItemStack(HSItems.BOILED_EGG.get(), stack.getCount()));
            } else if (egg && soft + hardTicks >= COOK_TICKS) {
                // Cooked for its time, most of it below 70 °C: the yolk set and the white did not.
                replace(item, new ItemStack(HSItems.ONSEN_EGG.get(), stack.getCount()));
                data.putInt(SOFT, 0);
            }
        }
    }

    /** Whether the item lies under the surface, inside the bath. */
    public static boolean inWater(ItemEntity item, BathShape shape, double surface) {
        var pos = item.blockPosition();
        return shape.contains(pos.getX(), pos.getZ()) && item.getY() >= shape.bottomY() - 0.01 && item.getY() < surface;
    }

    private static void replace(ItemEntity item, ItemStack cooked) {
        item.setItem(cooked);
    }
}
