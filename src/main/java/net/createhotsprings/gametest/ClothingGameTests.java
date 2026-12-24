package net.createhotsprings.gametest;

import java.util.List;
import java.util.Map;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.Chill;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.registry.HSMobEffects;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The yukata, the geta and the towel on the head. */
@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class ClothingGameTests {
    private static void use(GameTestHelper h, Player player, ItemStack stack) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var result = stack.use(h.getLevel(), player, InteractionHand.MAIN_HAND);
        player.setItemInHand(InteractionHand.MAIN_HAND, result.getObject());
    }

    @GameTest(template = "empty")
    public static void yukataAndGetaAreWornAndGuardAgainstNothing(GameTestHelper h) {
        for (var yukata : HSItems.YUKATA.values()) {
            var player = h.makeMockPlayer(GameType.SURVIVAL);
            use(h, player, new ItemStack(yukata.get()));
            use(h, player, new ItemStack(HSItems.GETA.get()));
            h.assertTrue(player.getItemBySlot(EquipmentSlot.CHEST).is(yukata.get()), yukata.getId() + " is worn in the chest slot");
            h.assertTrue(player.getItemBySlot(EquipmentSlot.FEET).is(HSItems.GETA.get()), "The geta are worn on the feet");
            h.assertTrue(player.getMainHandItem().isEmpty(), "Nothing is left in the hand");
            h.assertTrue(player.getArmorValue() == 0, "Clothes are no armour");
            for (var slot : List.of(EquipmentSlot.CHEST, EquipmentSlot.FEET)) {
                var worn = player.getItemBySlot(slot);
                h.assertTrue(!worn.isDamageableItem() && !worn.isEnchantable(), "Clothes do not wear out");
                h.assertTrue(worn.getAttributeModifiers().modifiers().isEmpty(), "and list no attributes");
            }
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void yukataAndGetaAreCrafted(GameTestHelper h) {
        Map<String, List<Item>> cloth = Map.of(
            "striped_yukata", List.of(Items.WHITE_CARPET, Items.BLUE_DYE), "indigo_yukata", List.of(Items.BLUE_CARPET, Items.WHITE_DYE),
            "sakura_yukata", List.of(Items.PINK_CARPET, Items.RED_DYE), "matsuba_yukata", List.of(Items.GREEN_CARPET, Items.YELLOW_DYE));
        h.assertTrue(cloth.keySet().equals(HSItems.YUKATA.keySet()), "Every pattern has its recipe");
        cloth.forEach((name, from) -> {
            var c = from.get(0);
            craft(h, CraftingInput.of(3, 3, stacks(c, Items.AIR, c, c, from.get(1), c, c, c, c)), HSItems.YUKATA.get(name).get());
        });
        craft(h, CraftingInput.of(3, 2, stacks(Items.STRING, Items.AIR, Items.STRING, Items.SPRUCE_SLAB, Items.AIR, Items.CHERRY_SLAB)),
            HSItems.GETA.get());
        h.succeed();
    }

    private static List<ItemStack> stacks(Item... items) {
        return java.util.Arrays.stream(items).map(ItemStack::new).toList();
    }

    private static void craft(GameTestHelper h, CraftingInput input, Item expected) {
        var result = h.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, h.getLevel())
            .map(recipe -> recipe.value().assemble(input, h.getLevel().registryAccess())).orElse(ItemStack.EMPTY);
        h.assertTrue(result.is(expected) && result.getCount() == 1, "Crafts " + expected + ", got " + result);
    }

    @GameTest(template = "empty", batch = "chill")
    public static void aDryBodyLaysTheTowelOnTheHead(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        player.addEffect(new net.minecraft.world.effect.MobEffectInstance(HSMobEffects.WET, 200));
        use(h, player, new ItemStack(HSItems.TOWEL.get(), 3));
        h.assertTrue(player.getItemBySlot(EquipmentSlot.HEAD).isEmpty(), "A wet body is wiped first");
        use(h, player, player.getMainHandItem());
        var worn = player.getItemBySlot(EquipmentSlot.HEAD);
        h.assertTrue(worn.is(HSItems.TOWEL.get()) && worn.getCount() == 1, "One towel lies on the head");
        h.assertTrue(player.getMainHandItem().is(HSItems.TOWEL.get()) && player.getMainHandItem().getCount() == 1, "and one is left in the hand");
        use(h, player, player.getMainHandItem());
        h.assertTrue(player.getMainHandItem().getCount() == 1 && player.getItemBySlot(EquipmentSlot.HEAD).getCount() == 1, "There is room for one");
        h.assertTrue(player.getEquipmentSlotForItem(Chill.wetTowel()) == EquipmentSlot.HEAD, "A wet one goes there too");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "chill")
    @SuppressWarnings("removal")
    public static void aTowelOnTheHeadStaysDryInTheBath(GameTestHelper h) {
        // The packets of Create and Cold Sweat cannot be sent to a mock player, so -Pstandalone covers this.
        if (CreateHotSprings.hasCreate() || net.createhotsprings.compat.ColdSweat.isLoaded()) {
            h.succeed();
            return;
        }
        var player = h.makeMockServerPlayerInLevel();
        var advancement = h.getLevel().getServer().getAdvancements().get(CreateHotSprings.id("towel_on_head"));
        h.assertTrue(advancement.value().display().orElseThrow().isHidden(), "The advancement is hidden");
        Chill.dipTowel(player);
        h.assertTrue(!player.getAdvancements().getOrStartProgress(advancement).isDone(), "Nothing without a towel");
        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(HSItems.TOWEL.get()));
        Chill.dipTowel(player);
        h.assertTrue(player.getItemBySlot(EquipmentSlot.HEAD).is(HSItems.TOWEL.get()), "The towel stays dry");
        h.assertTrue(player.getAdvancements().getOrStartProgress(advancement).isDone(), "Soaking with it on the head earns the advancement");
        h.getLevel().getServer().getPlayerList().remove(player);
        h.succeed();
    }
}
