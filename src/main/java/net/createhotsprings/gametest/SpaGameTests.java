package net.createhotsprings.gametest;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.effect.Hygiene;
import net.createhotsprings.effect.SpaTrades;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.registry.HSMobEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class SpaGameTests {
    @GameTest(template = "empty")
    public static void odorBuildsUntilWashed(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        for (int i = 0; i < 4; i++) {
            Hygiene.advance(p, Hygiene.DAY);
            var odor = p.getEffect(HSMobEffects.BODY_ODOR);
            h.assertTrue(odor != null && odor.getAmplifier() == Math.min(2, i) && odor.isInfiniteDuration(), "Three odor stages");
        }
        for (int t = 0; t < 90; t += 10) {
            Hygiene.bathe(p, t, 10, true);
        }
        Hygiene.bathe(p, 150, 10, false);
        h.assertTrue(p.hasEffect(HSMobEffects.BODY_ODOR), "Interrupted washing must restart");
        for (int t = 160; t <= 240; t += 10) {
            Hygiene.bathe(p, t, 10, false);
        }
        h.assertTrue(!p.hasEffect(HSMobEffects.BODY_ODOR) && !p.hasEffect(HSMobEffects.FRAGRANCE), "Ordinary bath removes odor");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void herbBagPreservesBathCapacity(GameTestHelper h) {
        BathGameTests.buildBath(h);
        h.setBlock(new BlockPos(2, 2, 1), HSBlocks.HERB_BAG.get());
        h.runAfterDelay(5, () -> {
            var spout = BathGameTests.spout(h);
            var spring = BathGameTests.hotSpringWater(BathGameTests.chloride(h, 40), 9000, 313.15);
            BathGameTests.inlet(h, Direction.WEST).fill(spring, IFluidHandler.FluidAction.EXECUTE);
            h.assertTrue(spout.shape().whole() && spout.water().amount() == 9000, "Sachet leaves every bath cell open");
            h.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void spaDiscountsExpireAndReset(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var villager = h.spawn(EntityType.VILLAGER, new BlockPos(3, 1, 2));
        p.setPos(villager.position());
        var offer = new MerchantOffer(new ItemCost(Items.EMERALD, 30), new ItemStack(Items.APPLE), 5, 1, 0);
        villager.getOffers().add(offer);
        offer.addToSpecialPriceDiff(-1);
        for (int t = 0; t < 100; t += 10) {
            Hygiene.bathe(p, t, 10, true);
        }
        h.assertTrue(p.getEffect(HSMobEffects.FRAGRANCE).getDuration() == 12000, "Fragrance lasts ten minutes");
        villager.setTradingPlayer(p);
        var menu = new MerchantMenu(1, p.getInventory(), villager);
        p.containerMenu = menu;
        SpaTrades.opened(new PlayerContainerEvent.Open(p, menu));
        h.assertTrue(offer.getCostA().getCount() == 26, "Fragrance stacks with reputation");
        var paste = new ItemStack(HSItems.YUNOHANA_PASTE.get(), 2);
        p.setItemInHand(InteractionHand.MAIN_HAND, paste);
        paste.use(h.getLevel(), p, InteractionHand.MAIN_HAND);
        h.assertTrue(paste.getCount() == 1 && p.getEffect(HSMobEffects.BEAUTY).getDuration() == 12000, "Consume one application");
        SpaTrades.refresh(p);
        SpaTrades.refresh(p);
        h.assertTrue(offer.getCostA().getCount() == 23, "Two discounts, applied once");
        p.removeEffect(HSMobEffects.FRAGRANCE);
        SpaTrades.refresh(p);
        h.assertTrue(offer.getCostA().getCount() == 26, "One discount left");
        p.removeEffect(HSMobEffects.BEAUTY);
        SpaTrades.refresh(p);
        h.assertTrue(offer.getCostA().getCount() == 29, "Only reputation remains");
        villager.setTradingPlayer(null);
        h.assertTrue(offer.getCostA().getCount() == 30, "No discount leaks into the next trade");
        h.succeed();
    }
}
