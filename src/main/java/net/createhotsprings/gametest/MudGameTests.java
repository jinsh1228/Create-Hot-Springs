package net.createhotsprings.gametest;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.block.ShowerBlock;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSMobEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MudGameTests {
    @GameTest(template = "empty", batch = "mud")
    public static void mudAndRinse(GameTestHelper h) {
        BathGameTests.buildBath(h);
        var bath = BathGameTests.spout(h);
        bath.refreshShape();
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        for (var column : bath.shape().columns()) {
            h.getLevel().setBlockAndUpdate(column.below(), Blocks.MUD.defaultBlockState());
        }
        bath.refreshShape();
        h.assertTrue(bath.shape().muddy(), "All nine floor blocks are mud");
        bath.applyMud(player);
        h.assertTrue(!player.hasEffect(HSMobEffects.MUDDY), "No dry mud bath");
        BathGameTests.inlet(h, Direction.WEST).fill(BathGameTests.water(bath.capacity(), 295.15), IFluidHandler.FluidAction.EXECUTE);
        bath.applyMud(player);
        h.assertTrue(player.hasEffect(HSMobEffects.MUDDY) && player.getEffect(HSMobEffects.BEAUTY).getDuration() == 12000,
            "Cold mud grants Beauty");
        h.setBlock(BathGameTests.DRAIN, Blocks.STONE_BRICKS);
        bath.refreshShape();
        h.assertTrue(!bath.shape().muddy(), "Mixed floor");
        var head = new BlockPos(3, 4, 2);
        h.setBlock(head, HSBlocks.SHOWER.get());
        h.setBlock(head.below(), Blocks.STONE);
        var pig = h.spawn(EntityType.PIG, head.below(2));
        pig.setNoAi(true);
        pig.addEffect(new MobEffectInstance(HSMobEffects.MUDDY, -1));
        pig.addEffect(new MobEffectInstance(HSMobEffects.BEAUTY, 12000));
        var pos = h.absolutePos(head);
        var level = h.getLevel();
        level.getBlockState(pos).useWithoutItem(level, player, new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false));
        h.runAfterDelay(6, () -> {
            h.assertTrue(level.getBlockState(pos).getValue(ShowerBlock.OPEN) && pig.hasEffect(HSMobEffects.MUDDY), "Blocked shower");
            h.setBlock(head.below(), Blocks.AIR);
        });
        h.runAfterDelay(14, () -> {
            h.assertTrue(!pig.hasEffect(HSMobEffects.MUDDY) && pig.hasEffect(HSMobEffects.BEAUTY), "Rinse preserves Beauty");
            h.succeed();
        });
    }
}
