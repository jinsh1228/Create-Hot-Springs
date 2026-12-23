package net.createhotsprings.item;

import net.createhotsprings.registry.HSMobEffects;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** The sweet bottles of the bathhouse, bottled milk, Maiji フルーツ and Maiji コーヒー. Any of them after a bath makes happy. */
public final class BottledMilkItem extends BottledDrinkItem {
    public BottledMilkItem(Properties properties) {
        super(properties);
    }

    @Override
    protected void drink(ItemStack stack, Player player) {
        if (player.hasEffect(HSMobEffects.AFTERGLOW)) {
            player.addEffect(new MobEffectInstance(HSMobEffects.HAPPINESS, 5 * 60 * 20));
        }
    }
}
