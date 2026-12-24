package net.createhotsprings.gametest;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.Bathing;
import net.createhotsprings.bath.Chill;
import net.createhotsprings.block.TowelBlock;
import net.createhotsprings.block.WetTowelBlock;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.registry.HSMobEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class ChillGameTests {
    @GameTest(template = "empty", batch = "chill")
    public static void leavingABathMakesYouWetAndATowelWipesItAway(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        long now = h.getLevel().getGameTime();
        Bathing.soak(player, Bathing.Conditions.NONE, Bathing.FULL_SOAK, now);
        h.assertTrue(!player.hasEffect(HSMobEffects.WET), "Still in the bath, not yet wet");
        Bathing.soak(player, Bathing.Conditions.NONE, 20, now + 1000);
        h.assertTrue(player.hasEffect(HSMobEffects.WET), "Leaving the bath leaves the body wet");

        var dry = new ItemStack(HSItems.TOWEL.get(), 2);
        player.setItemInHand(InteractionHand.MAIN_HAND, dry);
        h.assertTrue(dry.getItem().use(h.getLevel(), player, InteractionHand.MAIN_HAND).getResult().consumesAction(), "The towel wipes");
        h.assertTrue(!player.hasEffect(HSMobEffects.WET), "Wiping ends the wet effect");
        h.assertTrue(player.getInventory().contains(new ItemStack(HSItems.WET_TOWEL.get())) || player.getMainHandItem().is(HSItems.WET_TOWEL.get()), "The used towel is wet");
        h.assertTrue(player.getMainHandItem().is(HSItems.TOWEL.get()), "One dry towel is left");
        // With a free head it would go there (ClothingGameTests).
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(net.minecraft.world.item.Items.LEATHER_HELMET));
        var again = player.getMainHandItem().getItem().use(h.getLevel(), player, InteractionHand.MAIN_HAND);
        h.assertTrue(!again.getResult().consumesAction() && player.getMainHandItem().getCount() == 1, "A dry body needs no towel");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "chill")
    public static void dryingOnItsOwnLeavesAboutOneInTenWithACold(GameTestHelper h) {
        var random = RandomSource.create(42);
        int colds = 0;
        for (int i = 0; i < 2000; i++) {
            var player = h.makeMockPlayer(GameType.SURVIVAL);
            if (Chill.catchCold(player, random)) {
                colds++;
                h.assertTrue(player.hasEffect(HSMobEffects.CHILL), "A cold is an effect");
            }
        }
        h.assertTrue(colds > 140 && colds < 260, "About 10 % catch a cold, got " + colds + " of 2000");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "chill")
    public static void aColdTurnsTheBathAgainstYou(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        long now = h.getLevel().getGameTime();
        player.addEffect(new MobEffectInstance(HSMobEffects.CHILL, 1000, 0));
        Bathing.soak(player, Bathing.Conditions.NONE, 20, now);
        var cold = player.getEffect(HSMobEffects.CHILL);
        h.assertTrue(cold != null, "The bath does not wash a cold away");
        h.assertTrue(cold.getDuration() > 1000 + Chill.BATH_EXTRA_TICKS - 100, "The cold lasts longer after a bath");
        h.assertTrue(player.hasEffect(net.minecraft.world.effect.MobEffects.WEAKNESS), "The bather is weakened");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "chill")
    public static void aWetTowelDriesInTheSunAndFasterByAFire(GameTestHelper h) {
        var towel = Chill.wetTowel();
        for (int i = 0; i < 29; i++) {
            towel = Chill.dryOneSecond(towel, 20);
        }
        h.assertTrue(towel.is(HSItems.WET_TOWEL.get()) && Chill.damp(towel) == 580, "Not dry after 29 seconds of sun");
        towel = Chill.dryOneSecond(towel, 20);
        towel = Chill.dryOneSecond(towel, 20);
        h.assertTrue(towel.is(HSItems.WET_TOWEL.get()), "Still damp after 31 seconds");
        for (int i = 0; i < 30; i++) {
            towel = Chill.dryOneSecond(towel, 20);
        }
        h.assertTrue(towel.is(HSItems.TOWEL.get()), "A minute of sun dries it");
        var byFire = Chill.wetTowel();
        for (int i = 0; i < 30; i++) {
            byFire = Chill.dryOneSecond(byFire, 40);
        }
        h.assertTrue(byFire.is(HSItems.TOWEL.get()), "Half a minute by a fire dries it");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "chill")
    public static void aTowelTakenIntoTheBathGetsWet(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(HSItems.TOWEL.get(), 3));
        player.setItemInHand(InteractionHand.OFF_HAND, Chill.wetTowel(400));
        Chill.dipTowel(player);
        h.assertTrue(player.getMainHandItem().is(HSItems.WET_TOWEL.get()), "The held towel is wet");
        h.assertTrue(player.getInventory().countItem(HSItems.TOWEL.get()) == 0 && player.getInventory().countItem(HSItems.WET_TOWEL.get()) == 4,
            "The whole held stack got wet, and none was lost");
        h.assertTrue(Chill.damp(player.getOffhandItem()) == 0, "A drying towel is wet through again");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "chill")
    public static void aLaidTowelKeepsItsDampAndDriesWhereItLies(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var floor = new BlockPos(2, 1, 2);
        var at = floor.above();
        player.setItemInHand(InteractionHand.MAIN_HAND, Chill.wetTowel(400));
        var hit = new BlockHitResult(Vec3.atCenterOf(h.absolutePos(floor)).add(0, .5, 0), Direction.UP, h.absolutePos(floor), false);
        var placed = player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        h.assertTrue(placed.consumesAction(), "The wet towel is set down");
        h.assertTrue(h.getBlockState(at).is(HSBlocks.WET_TOWEL.get()) && h.getBlockState(at).getValue(WetTowelBlock.DAMP) == 20, "as dry as it was");
        var drops = Block.getDrops(h.getBlockState(at), h.getLevel(), h.absolutePos(at), null);
        h.assertTrue(drops.size() == 1 && drops.getFirst().is(HSItems.WET_TOWEL.get()) && Chill.damp(drops.getFirst()) == 400,
            "and is picked up as dry as it was");
        WetTowelBlock.dry(h.getLevel(), h.absolutePos(at), h.getBlockState(at), 40);
        h.assertTrue(h.getBlockState(at).getValue(WetTowelBlock.DAMP) == 22, "A second by a fire dries it two steps");
        var facing = h.getBlockState(at).getValue(TowelBlock.FACING);
        WetTowelBlock.dry(h.getLevel(), h.absolutePos(at), h.getBlockState(at), Chill.DRY_TICKS);
        h.assertTrue(h.getBlockState(at).is(HSBlocks.TOWEL.get()) && h.getBlockState(at).getValue(TowelBlock.FACING) == facing,
            "Dried through, it is a towel lying as before");
        h.setBlock(floor, Blocks.AIR);
        h.assertTrue(h.getBlockState(at).isAir(), "A towel falls when its support goes");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "chill")
    public static void aWetBodyWipesBeforeItSetsTheTowelDown(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var floor = new BlockPos(2, 1, 2);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(HSItems.TOWEL.get()));
        Chill.wet(player);
        var hit = new BlockHitResult(Vec3.atCenterOf(h.absolutePos(floor)).add(0, .5, 0), Direction.UP, h.absolutePos(floor), false);
        var used = player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        h.assertTrue(used == InteractionResult.PASS && h.getBlockState(floor.above()).isAir(), "A wet body does not set the towel down");
        player.setShiftKeyDown(true);
        used = player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        h.assertTrue(used.consumesAction() && h.getBlockState(floor.above()).is(HSBlocks.TOWEL.get()), "Sneaking does");
        h.succeed();
    }
}
