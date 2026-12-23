package net.createhotsprings.effect;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.WeakHashMap;

import net.createhotsprings.registry.HSMobEffects;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.trading.MerchantOffer;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;

/** Apply after vanilla reputation, before the initial offers packet. Vanilla clears special prices on close. */
public final class SpaTrades {
    private static final Map<MerchantMenu, SpaTrades> SESSIONS = new WeakHashMap<>();
    private final Map<MerchantOffer, Integer> adjustments = new IdentityHashMap<>();
    private int active;

    public static void opened(PlayerContainerEvent.Open event) {
        var player = event.getEntity();
        if (player.level().isClientSide || !(event.getContainer() instanceof MerchantMenu menu)) {
            return;
        }
        for (var villager : player.level().getEntitiesOfClass(Villager.class, player.getBoundingBox().inflate(16))) {
            if (villager.getTradingPlayer() == player && villager.getOffers() == menu.getOffers()) {
                net.createhotsprings.town.BantoTrades.stockDrinks(villager);
                var session = new SpaTrades();
                session.level = villager.getVillagerData().getLevel();
                SESSIONS.put(menu, session);
                session.apply(menu, player);
                return;
            }
        }
    }

    public static void refresh(Player player) {
        if (player.containerMenu instanceof MerchantMenu menu) {
            var session = SESSIONS.get(menu);
            if (session != null && session.apply(menu, player)) {
                menu.slotsChanged(menu.getSlot(0).container);
                player.sendMerchantOffers(menu.containerId, menu.getOffers(), session.level, menu.getTraderXp(), true, true);
            }
        }
    }

    private int level;

    public boolean apply(MerchantMenu menu, Player player) {
        int count = (player.hasEffect(HSMobEffects.FRAGRANCE) ? 1 : 0) + (player.hasEffect(HSMobEffects.BEAUTY) ? 1 : 0);
        if (active == count) {
            return false;
        }
        active = count;
        for (var offer : menu.getOffers()) {
            int discount = count * Math.max(1, offer.getBaseCostA().getCount() / 10);
            offer.addToSpecialPriceDiff(adjustments.getOrDefault(offer, 0) - discount);
            adjustments.put(offer, discount);
        }
        return true;
    }
}
