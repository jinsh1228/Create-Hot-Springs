package net.createhotsprings.gametest;

import java.util.List;
import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.flow.ChannelEntity;
import net.createhotsprings.food.FoodSteamerBlock;
import net.createhotsprings.food.FoodSteamerBlockEntity;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.town.BantoTrades;
import net.createhotsprings.town.BathFurniture;
import net.createhotsprings.town.TownBuilding;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The shop of a hot spring town and the food steamed there. */
@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class ShopGameTests {
    private static final BlockPos BASKET = new BlockPos(3, 2, 2);

    private static FoodSteamerBlockEntity steamer(GameTestHelper h, BlockPos pos) {
        h.setBlock(pos, HSBlocks.FOOD_STEAMER.get());
        return h.getBlockEntity(pos);
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void steamCooksEveryFood(GameTestHelper h) {
        h.setBlock(BASKET.below(), Blocks.MAGMA_BLOCK);
        var steamer = steamer(h, BASKET);
        for (var raw : List.of(HSItems.MANJU_DOUGH.get(), Items.EGG, Items.CARROT, HSItems.CUSTARD_MIX.get())) {
            h.assertTrue(steamer.add(new ItemStack(raw)), "Room for " + raw);
        }
        h.assertTrue(!steamer.add(new ItemStack(Items.EGG)) && steamer.take(false).isEmpty(), "Four fit, and none is done yet");
        h.runAfterDelay(320, () -> {
            h.assertTrue(h.getBlockState(BASKET).getValue(FoodSteamerBlock.STEAMING), "Steam rises");
            var made = steamer.take(false).stream().map(ItemStack::getItem).toList();
            h.assertTrue(made.equals(List.<Item>of(HSItems.ONSEN_MANJU.get(), HSItems.STEAMED_EGG.get(), HSItems.STEAMED_VEGETABLES.get(),
                HSItems.STEAMED_PUDDING.get())), "Steamed into " + made);
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void aSteamerNeedsSteam(GameTestHelper h) {
        h.setBlock(BASKET.below(), Blocks.CAMPFIRE.defaultBlockState().setValue(net.minecraft.world.level.block.CampfireBlock.LIT, false));
        var cold = steamer(h, BASKET);
        cold.add(new ItemStack(Items.EGG));
        var other = BASKET.east(3);
        h.setBlock(other.below(), Blocks.CAMPFIRE);
        var warm = steamer(h, other);
        warm.add(new ItemStack(Items.EGG));
        h.runAfterDelay(230, () -> {
            h.assertTrue(cold.item(0).is(Items.EGG) && !h.getBlockState(BASKET).getValue(FoodSteamerBlock.STEAMING), "A fire that is out steams nothing");
            h.assertTrue(warm.item(0).is(HSItems.STEAMED_EGG.get()), "A fire that burns does");
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void theHeatOfTheSpringSteamsToo(GameTestHelper h) {
        var vent = steamer(h, BASKET);
        h.setBlock(BASKET.below(), HSBlocks.STEAM_VENT.get());
        var overHot = steamer(h, BASKET.east(3));
        var overWarm = steamer(h, BASKET.east(6));
        for (int x : new int[]{3, 6}) {
            h.setBlock(BASKET.east(x).below(), HSBlocks.FLUME.get());
        }
        var river = BASKET.offset(9, 0, 0);
        HotRiverGameTests.lay(h, river.below(), 1, 85);
        var overRiver = steamer(h, river);
        for (var steamer : List.of(vent, overHot, overWarm, overRiver)) {
            steamer.add(new ItemStack(Items.EGG));
        }
        h.onEachTick(() -> {
            // Water of 88 and 60 degrees keeps coming down the two troughs.
            ((ChannelEntity) h.getBlockEntity(BASKET.east(3).below())).fill(BathGameTests.water(20, 361.15), 0, false);
            ((ChannelEntity) h.getBlockEntity(BASKET.east(6).below())).fill(BathGameTests.water(20, 333.15), 0, false);
        });
        h.runAfterDelay(240, () -> {
            h.assertTrue(vent.item(0).is(HSItems.STEAMED_EGG.get()), "Over a steam vent");
            h.assertTrue(overHot.item(0).is(HSItems.STEAMED_EGG.get()), "Over a trough of nearly boiling water");
            h.assertTrue(overRiver.item(0).is(HSItems.STEAMED_EGG.get()), "Over a hot river");
            h.assertTrue(overWarm.item(0).is(Items.EGG), "Water to bathe in steams nothing");
            h.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void aSteamerKeepsWhatIsInItAndDropsItWhenBroken(GameTestHelper h) {
        var steamer = steamer(h, BASKET);
        var items = h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, h.absolutePos(BASKET), Direction.UP);
        h.assertTrue(items.insertItem(0, new ItemStack(Items.STONE), false).getCount() == 1, "No stones");
        h.assertTrue(items.insertItem(0, new ItemStack(Items.EGG, 5), false).getCount() == 4, "One egg to a place");
        h.assertTrue(items.extractItem(0, 1, false).isEmpty(), "Hoppers leave raw food in the steam");
        var saved = steamer.saveWithoutMetadata(h.getLevel().registryAccess());
        var other = steamer(h, BASKET.east(3));
        other.loadWithComponents(saved, h.getLevel().registryAccess());
        h.assertTrue(other.item(0).is(Items.EGG) && other.item(0).getCount() == 1, "Saved and loaded");
        h.getLevel().destroyBlock(h.absolutePos(BASKET), false);
        h.assertTrue(h.getEntities(EntityType.ITEM, BASKET, 2).stream().map(ItemEntity::getItem).filter(stack -> stack.is(Items.EGG)).count() == 1,
            "The egg falls out");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void puddingLeavesItsBottle(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var left = new ItemStack(HSItems.STEAMED_PUDDING.get()).finishUsingItem(h.getLevel(), player);
        h.assertTrue(left.is(Items.GLASS_BOTTLE), "An empty bottle: " + left);
        h.succeed();
    }

    private static Villager keeper(GameTestHelper h, int level) {
        var villager = h.spawn(EntityType.VILLAGER, new BlockPos(level * 2, 1, 2));
        villager.setVillagerData(villager.getVillagerData().setProfession(BantoTrades.SHOPKEEPER.get()).setLevel(level));
        return villager;
    }

    private static String text(MerchantOffer offer) {
        return offer.getBaseCostA() + " > " + offer.getResult() + " x" + offer.getMaxUses() + " xp" + offer.getXp();
    }

    @GameTest(template = "empty")
    public static void theShopSellsMilkAndFood(GameTestHelper h) {
        for (var state : HSBlocks.FURNISHINGS.get(BathFurniture.Kind.SHOP_COUNTER).get().getStateDefinition().getPossibleStates()) {
            h.assertTrue(BantoTrades.SHOPKEEPER.get().acquirableJobSite().test(PoiTypes.forState(state).orElseThrow()), "The counter is the job site");
        }
        var offers = new java.util.TreeSet<String>();
        for (int level = 1; level <= 5; level++) {
            var list = keeper(h, level).getOffers();
            h.assertTrue(list.size() == 2, "Two offers at level " + level);
            if (level <= 3) {
                list.forEach(offer -> offers.add(text(offer)));
            }
        }
        // The shopkeepers of the towns come with these offers, written into the templates.
        int keepers = 0;
        for (var building : TownBuilding.values()) {
            var file = "/data/japanese_hot_springs/structure/" + building.template().getPath() + ".nbt";
            CompoundTag tag;
            try (var in = ShopGameTests.class.getResourceAsStream(file)) {
                tag = net.minecraft.nbt.NbtIo.readCompressed(in, net.minecraft.nbt.NbtAccounter.unlimitedHeap());
            } catch (java.io.IOException e) {
                throw new AssertionError(file, e);
            }
            for (var entity : tag.getList("entities", Tag.TAG_COMPOUND)) {
                var nbt = ((CompoundTag) entity).getCompound("nbt");
                if (!nbt.getCompound("VillagerData").getString("profession").equals(CreateHotSprings.MOD_ID + ":shopkeeper")) {
                    continue;
                }
                var villager = (Villager) EntityType.create(nbt, h.getLevel()).orElseThrow();
                var own = new java.util.TreeSet<String>();
                villager.getOffers().forEach(offer -> own.add(text(offer)));
                h.assertTrue(own.equals(offers) && villager.getVillagerData().getLevel() == 3, building + " offers " + own + " instead of " + offers);
                keepers++;
            }
        }
        h.assertTrue(keepers >= 8, "Shops in the towns: " + keepers);
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void everyJobDressesVillagersAndZombieVillagers(GameTestHelper h) {
        // A profession without a texture for either of the two wears the purple and black missing one.
        int jobs = 0;
        for (var id : net.minecraft.core.registries.BuiltInRegistries.VILLAGER_PROFESSION.keySet()) {
            if (!id.getNamespace().equals(CreateHotSprings.MOD_ID)) {
                continue;
            }
            for (var wearer : List.of("villager", "zombie_villager")) {
                var file = "/assets/" + id.getNamespace() + "/textures/entity/" + wearer + "/profession/" + id.getPath() + ".png";
                h.assertTrue(ShopGameTests.class.getResource(file) != null, "Missing " + file);
            }
            jobs++;
        }
        h.assertTrue(jobs == 2, "Jobs of the mod: " + jobs);
        h.succeed();
    }
}
