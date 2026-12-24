package net.createhotsprings.gametest;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.Bathing;
import net.createhotsprings.block.YuokeBlock;
import net.createhotsprings.item.YuokeItem;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.registry.HSMobEffects;
import net.createhotsprings.sauna.LadleBlock;
import net.createhotsprings.sauna.Sauna;
import net.createhotsprings.sauna.SaunaLadleItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The sweat of a sauna, and the shower, the bath pail and the ladle that go with it. */
@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class SweatGameTests {
    /** A player standing at {@code feet} and looking straight down. */
    private static Player lookingDown(GameTestHelper h, BlockPos feet) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var at = h.absoluteVec(Vec3.atBottomCenterOf(feet));
        player.moveTo(at.x, at.y, at.z, 0, 90);
        return player;
    }

    private static BlockHitResult top(GameTestHelper h, BlockPos pos) {
        return new BlockHitResult(Vec3.atCenterOf(h.absolutePos(pos)).add(0, .5, 0), Direction.UP, h.absolutePos(pos), false);
    }

    private static InteractionResult useOn(Player player, BlockHitResult hit) {
        return player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
    }

    private static void touch(GameTestHelper h, BlockPos pos, Player player) {
        h.getBlockState(pos).useWithoutItem(h.getLevel(), player, top(h, pos));
    }

    @GameTest(template = "empty", batch = "sweat")
    public static void aSaunaLeavesSweatUntilAPailWashesItOff(GameTestHelper h) {
        var level = h.getLevel();
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        Sauna.heat(player, 40, 1, false, 100, level.getGameTime(), BlockPos.ZERO);
        h.assertTrue(!player.hasEffect(HSMobEffects.SWEATY), "A warm room is no sauna");
        Sauna.heat(player, 80, 1, false, 100, level.getGameTime(), BlockPos.ZERO);
        h.assertTrue(player.hasEffect(HSMobEffects.SWEATY) && player.getEffect(HSMobEffects.SWEATY).isInfiniteDuration(), "A sauna leaves one sweaty");
        player.setItemInHand(InteractionHand.MAIN_HAND, YuokeItem.holding(YuokeBlock.Water.HOT));
        HSItems.YUOKE.get().use(level, player, InteractionHand.MAIN_HAND);
        h.assertTrue(!player.hasEffect(HSMobEffects.SWEATY), "Kakeyu washes the sweat off");
        h.assertTrue(YuokeItem.water(player.getMainHandItem()) == YuokeBlock.Water.NONE, "and empties the pail");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "sweat")
    public static void aPailScoopsWaterAndTheWaterOfABath(GameTestHelper h) {
        var level = h.getLevel();
        var pool = new BlockPos(10, 2, 2);
        h.setBlock(pool, Blocks.WATER);
        var player = lookingDown(h, pool.above());
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(HSItems.YUOKE.get()));
        HSItems.YUOKE.get().use(level, player, InteractionHand.MAIN_HAND);
        h.assertTrue(YuokeItem.water(player.getMainHandItem()) == YuokeBlock.Water.COLD, "Water is scooped from a water block");

        BathGameTests.buildBath(h);
        var bath = BathGameTests.spout(h);
        bath.refreshShape();
        BathGameTests.inlet(h, Direction.WEST).fill(BathGameTests.water(bath.capacity(), 315.15), IFluidHandler.FluidAction.EXECUTE);
        int held = bath.water().amount();
        var bather = lookingDown(h, new BlockPos(3, 3, 2));
        bather.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(HSItems.YUOKE.get()));
        HSItems.YUOKE.get().use(level, bather, InteractionHand.MAIN_HAND);
        h.assertTrue(YuokeItem.water(bather.getMainHandItem()) == YuokeBlock.Water.HOT, "Hot water is scooped from a bath");
        h.assertTrue(bath.water().amount() == held, "A pail takes nothing that counts from the bath");

        var atSpout = lookingDown(h, new BlockPos(3, 3, 2));
        atSpout.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(HSItems.YUOKE.get()));
        h.getBlockState(BathGameTests.SPOUT).useItemOn(atSpout.getMainHandItem(), level, atSpout, InteractionHand.MAIN_HAND, top(h, BathGameTests.SPOUT));
        h.assertTrue(YuokeItem.water(atSpout.getMainHandItem()) == YuokeBlock.Water.HOT, "and at its spout");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "sweat")
    public static void aPailAndALadleAreSetDownAndPickedUp(GameTestHelper h) {
        var floor = new BlockPos(2, 1, 2);
        var at = floor.above();
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, YuokeItem.holding(YuokeBlock.Water.COLD));
        h.assertTrue(useOn(player, top(h, floor)) == InteractionResult.PASS && h.getBlockState(at).isAir(), "A full pail is poured, not set down");
        player.setShiftKeyDown(true);
        h.assertTrue(useOn(player, top(h, floor)).consumesAction(), "Sneaking sets it down");
        player.setShiftKeyDown(false);
        h.assertTrue(h.getBlockState(at).is(HSBlocks.YUOKE.get()) && h.getBlockState(at).getValue(YuokeBlock.WATER) == YuokeBlock.Water.COLD,
            "with its water");
        player.addEffect(new MobEffectInstance(HSMobEffects.SWEATY, -1));
        touch(h, at, player);
        h.assertTrue(h.getBlockState(at).getValue(YuokeBlock.WATER) == YuokeBlock.Water.NONE && !player.hasEffect(HSMobEffects.SWEATY),
            "An empty hand pours it over oneself");
        touch(h, at, player);
        h.assertTrue(h.getBlockState(at).isAir() && player.getMainHandItem().is(HSItems.YUOKE.get()), "and picks an empty one up");

        var second = new BlockPos(4, 1, 2);
        player.setItemInHand(InteractionHand.MAIN_HAND, SaunaLadleItem.holding(3));
        h.assertTrue(useOn(player, top(h, second)).consumesAction(), "A ladle is set down");
        h.assertTrue(h.getBlockState(second.above()).is(HSBlocks.SAUNA_LADLE.get()) && h.getBlockState(second.above()).getValue(LadleBlock.WATER) == 3,
            "with its water");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        touch(h, second.above(), player);
        h.assertTrue(h.getBlockState(second.above()).isAir() && player.getMainHandItem().is(HSItems.SAUNA_LADLE.get())
            && SaunaLadleItem.ladles(player.getMainHandItem()) == 3, "and picked up as full as it was");

        var under = new BlockPos(13, 2, 2);
        h.setBlock(under, HSBlocks.YUOKE.get());
        h.setBlock(under.above(), net.createhotsprings.registry.HSDecor.get("wash_faucet"));
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        touch(h, under.above(), player);
        h.assertTrue(h.getBlockState(under).getValue(YuokeBlock.WATER) == YuokeBlock.Water.COLD, "A running faucet fills the pail under it");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "sweat")
    public static void aShowerWashesSweatOff(GameTestHelper h) {
        var head = new BlockPos(3, 4, 2);
        h.setBlock(head, HSBlocks.SHOWER.get());
        var pig = h.spawn(EntityType.PIG, head.below(2));
        pig.setNoAi(true);
        pig.addEffect(new MobEffectInstance(HSMobEffects.SWEATY, -1));
        touch(h, head, h.makeMockPlayer(GameType.SURVIVAL));
        h.succeedWhen(() -> h.assertTrue(!pig.hasEffect(HSMobEffects.SWEATY), "The shower rinses the sweat"));
    }

    @GameTest(template = "empty", batch = "sweat")
    public static void gettingInStillSweatyIsBadManners(GameTestHelper h) {
        if (net.neoforged.fml.ModList.get().isLoaded("create")) {
            // Create's packets cannot be sent to a mock server player, so -Pstandalone covers this.
            h.succeed();
            return;
        }
        var level = h.getLevel();
        var player = h.makeMockServerPlayerInLevel();
        var advancement = level.getServer().getAdvancements().get(CreateHotSprings.id("unwashed_plunge"));
        try {
            player.addEffect(new MobEffectInstance(HSMobEffects.SWEATY, -1));
            Bathing.soak(player, Bathing.Conditions.NONE, 10, level.getGameTime(), true);
            h.assertTrue(!player.getAdvancements().getOrStartProgress(advancement).isDone(), "A foot bath is no harm");
            Bathing.soak(player, Bathing.Conditions.NONE, 10, level.getGameTime(), false);
            h.assertTrue(player.getAdvancements().getOrStartProgress(advancement).isDone(), "Getting in unrinsed is");
            h.assertTrue(player.hasEffect(HSMobEffects.SWEATY), "The bath is not the rinse");
        } finally {
            level.getServer().getPlayerList().remove(player);
        }
        h.succeed();
    }
}
