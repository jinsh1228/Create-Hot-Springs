package net.createhotsprings.gametest;

import java.util.ArrayList;
import java.util.List;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathShape;
import net.createhotsprings.bath.BathSpoutBlock;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.bath.Bathing;
import net.createhotsprings.registry.HSBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class HinokiGameTests {
    @GameTest(template = "empty", batch = "timber")
    public static void timberBathAndSaplings(GameTestHelper h) {
        build(h, 1);
        var spout = BathGameTests.spout(h);
        for (String species : List.of("sugi", "hinoki")) {
            var blocks = BuiltInRegistries.BLOCK;
            for (String part : List.of(species + "_log", species + "_wood", "stripped_" + species + "_log",
                    "stripped_" + species + "_wood", species + "_planks")) {
                var block = blocks.get(CreateHotSprings.id(part));
                h.setBlock(new BlockPos(5, 2, 3), block);
                h.setBlock(new BlockPos(2, 1, 2), block);
                spout.refreshShape();
                h.assertTrue(spout.shape().whole() && spout.shape().hinoki(), part + " qualifies as floor and wall");
            }
            // Leave room for the crown above the test structure.
            var pos = h.absolutePos(new BlockPos(species.equals("sugi") ? 3 : 12, 10, 2));
            var level = h.getLevel();
            level.setBlockAndUpdate(pos.below(), Blocks.DIRT.defaultBlockState());
            var sapling = (SaplingBlock) blocks.get(CreateHotSprings.id(species + "_sapling"));
            var ready = sapling.defaultBlockState().setValue(SaplingBlock.STAGE, 1);
            level.setBlockAndUpdate(pos, ready);
            sapling.advanceTree(level, pos, ready, net.minecraft.util.RandomSource.create(43));
            h.assertTrue(level.getBlockState(pos).is(blocks.get(CreateHotSprings.id(species + "_log"))),
                species + " grows its own trunk");
        }
        h.succeed();
    }

    private static void build(GameTestHelper h, int depth) {
        for (int x = 1; x <= 5; x++) {
            for (int z = 0; z <= 4; z++) {
                h.setBlock(new BlockPos(x, 1, z), Blocks.BIRCH_PLANKS);
                boolean rim = x == 1 || x == 5 || z == 0 || z == 4;
                for (int y = 2; y <= depth + 1; y++) {
                    h.setBlock(new BlockPos(x, y, z), rim ? Blocks.STRIPPED_OAK_LOG : Blocks.AIR);
                }
            }
        }
        h.setBlock(BathGameTests.SPOUT.above(depth - 1),
            HSBlocks.BATH_SPOUT.get().defaultBlockState().setValue(BathSpoutBlock.FACING, Direction.EAST));
        h.setBlock(BathGameTests.DRAIN, HSBlocks.BATH_DRAIN.get());
        h.setBlock(new BlockPos(5, depth + 1, 2), HSBlocks.SLUICE_GATE.get());
    }

    private static boolean inspectionShowsHinoki(BathSpoutBlockEntity spout) {
        List<Component> lines = new ArrayList<>();
        spout.addToGoggleTooltip(lines, false);
        return lines.stream().flatMap(line -> line.getSiblings().stream())
            .anyMatch(text -> text.getContents() instanceof TranslatableContents translated
                && translated.getKey().equals(CreateHotSprings.MOD_ID + ".bath.hinoki"));
    }

    @GameTest(template = "empty", batch = "hinoki_shape")
    public static void hinokiChecksEveryInteriorFaceAndSyncs(GameTestHelper h) {
        build(h, 2);
        var spoutPos = BathGameTests.SPOUT.above();
        var spout = (BathSpoutBlockEntity) h.getBlockEntity(spoutPos);
        h.setBlock(new BlockPos(1, 3, 0), Blocks.STONE); // An exterior corner touches no water cell.
        h.startSequence()
            .thenIdle(2)
            .thenExecute(() -> {
                h.assertTrue(spout.shape().whole() && spout.shape().depth() == 2 && spout.shape().hinoki(),
                    "Planks, stripped logs and functional parts form a deep hinoki bath");
                h.assertTrue(inspectionShowsHinoki(spout), "The inspection identifies the hinoki bath");
                var synced = BathShape.load(spout.getUpdateTag(h.getLevel().registryAccess()).getCompound("shape"));
                h.assertTrue(synced.equals(spout.shape()), "The classification travels with the synced shape");
                h.setBlock(new BlockPos(5, 2, 3), Blocks.STONE);
            })
            .thenIdle(BathSpoutBlockEntity.CHECK_INTERVAL + 2)
            .thenExecute(() -> {
                h.assertTrue(spout.shape().whole() && !spout.shape().hinoki(), "Stone on a lower wall disqualifies the bath");
                h.assertTrue(!inspectionShowsHinoki(spout), "Inspection drops the classification");
                var synced = BathShape.load(spout.getUpdateTag(h.getLevel().registryAccess()).getCompound("shape"));
                h.assertTrue(!synced.hinoki(), "The updated classification is also sent to clients");
                h.setBlock(new BlockPos(5, 2, 3), Blocks.OAK_LOG);
                h.setBlock(new BlockPos(4, 1, 3), Blocks.STONE);
                spout.refreshShape();
                h.assertTrue(spout.shape().whole() && !spout.shape().hinoki(), "Stone on the floor disqualifies the bath");
                h.setBlock(new BlockPos(4, 1, 3), Blocks.OAK_PLANKS);
                spout.refreshShape();
                h.assertTrue(spout.shape().hinoki(), "Replacing stone restores the classification");
                h.setBlock(new BlockPos(5, 3, 3), Blocks.AIR);
                spout.refreshShape();
                h.assertTrue(!spout.shape().whole() && !spout.shape().hinoki(), "A broken bath does not qualify");
            })
            .thenSucceed();
    }

    @GameTest(template = "empty", batch = "hinoki_natural")
    public static void naturalPoolsAndMixedRimsDoNotQualify(GameTestHelper h) {
        build(h, 1);
        var spout = BathGameTests.spout(h);
        spout.refreshShape();
        h.assertTrue(spout.shape().hinoki(), "A shallow wooden bath qualifies too");
        h.setBlock(new BlockPos(5, 2, 3), Blocks.STONE_BRICKS);
        spout.refreshShape();
        h.assertTrue(spout.shape().whole() && !spout.shape().hinoki(), "A single stone rim block disqualifies the bath");
        h.setBlock(new BlockPos(5, 2, 3), Blocks.STRIPPED_BIRCH_WOOD);
        h.setBlock(BathGameTests.SPOUT, HSBlocks.SPRING_VENT.get().defaultBlockState().setValue(BathSpoutBlock.FACING, Direction.EAST));
        var natural = BathShape.find(h.getLevel(), h.absolutePos(BathGameTests.SPOUT), Direction.EAST);
        h.assertTrue(natural.whole() && !natural.hinoki(), "Even a wooden natural pool does not qualify");
        h.setBlock(BathGameTests.SPOUT, Blocks.OAK_PLANKS);
        var catchment = BathShape.depression(h.getLevel(), h.absolutePos(new BlockPos(3, 2, 2)));
        h.assertTrue(catchment.whole() && !catchment.hinoki(), "A waterfall catchment does not qualify");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "hinoki_luck")
    public static void hinokiLuckRefreshesOnlyForFullBathsInNonRottenWater(GameTestHelper h) {
        build(h, 1);
        var spout = BathGameTests.spout(h);
        spout.refreshShape();
        BathGameTests.inlet(h, Direction.WEST).fill(BathGameTests.water(spout.capacity(), 313.15), IFluidHandler.FluidAction.EXECUTE);
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        long now = h.getLevel().getGameTime();
        Bathing.soak(player, spout.conditions(), 10, now, false, spout.shape().hinoki());
        var luck = player.getEffect(MobEffects.LUCK);
        h.assertTrue(luck != null && luck.getAmplifier() == 0 && luck.getDuration() == Bathing.HINOKI_LUCK_TICKS,
            "A full hinoki bath gives five minutes of Luck I even in plain water");
        player.removeEffect(MobEffects.LUCK);
        player.addEffect(new MobEffectInstance(MobEffects.LUCK, 100, 0));
        Bathing.soak(player, spout.conditions(), 10, now + 10, false, spout.shape().hinoki());
        h.assertTrue(player.getEffect(MobEffects.LUCK).getDuration() == Bathing.HINOKI_LUCK_TICKS, "Luck I is refreshed");
        player.removeEffect(MobEffects.LUCK);
        player.addEffect(new MobEffectInstance(MobEffects.LUCK, 100, 1));
        Bathing.soak(player, spout.conditions(), 10, now + 20, false, spout.shape().hinoki());
        h.assertTrue(player.getEffect(MobEffects.LUCK).getAmplifier() == 1 && player.getEffect(MobEffects.LUCK).getDuration() == 100,
            "A stronger, shorter effect is preserved");
        player.removeEffect(MobEffects.LUCK);
        player.addEffect(new MobEffectInstance(MobEffects.LUCK, 8000, 0));
        Bathing.soak(player, spout.conditions(), 10, now + 30, false, spout.shape().hinoki());
        h.assertTrue(player.getEffect(MobEffects.LUCK).getDuration() == 8000, "A longer effect is preserved");
        player.removeEffect(MobEffects.LUCK);
        player.addEffect(new MobEffectInstance(MobEffects.LUCK, -1, 0));
        Bathing.soak(player, spout.conditions(), 10, now + 40, false, spout.shape().hinoki());
        h.assertTrue(player.getEffect(MobEffects.LUCK).isInfiniteDuration(), "Infinite Luck is preserved");

        player.removeEffect(MobEffects.LUCK);
        Bathing.soak(player, spout.conditions(), 10, now + 50, true, spout.shape().hinoki());
        h.assertTrue(!player.hasEffect(MobEffects.LUCK), "Feet-only soaking gives no Luck");
        h.setBlock(new BlockPos(5, 2, 3), Blocks.STONE);
        spout.refreshShape();
        Bathing.soak(player, spout.conditions(), 10, now + 60, false, spout.shape().hinoki());
        h.assertTrue(!player.hasEffect(MobEffects.LUCK), "A mixed-material bath gives no Luck");
        h.setBlock(new BlockPos(5, 2, 3), Blocks.OAK_LOG);
        spout.refreshShape();
        spout.soil(80, 80);
        Bathing.soak(player, spout.conditions(), 10, now + 70, false, spout.shape().hinoki());
        h.assertTrue(!player.hasEffect(MobEffects.LUCK), "Rotten water gives no Luck");
        spout.soil(40, 40);
        Bathing.soak(player, spout.conditions(), 10, now + 80, false, spout.shape().hinoki());
        h.assertTrue(player.hasEffect(MobEffects.LUCK), "Murky but non-rotten water gives Luck");
        Bathing.getOut(player);
        h.assertTrue(player.getEffect(MobEffects.LUCK).getDuration() == Bathing.HINOKI_LUCK_TICKS,
            "Luck remains after getting out");
        h.succeed();
    }
}
