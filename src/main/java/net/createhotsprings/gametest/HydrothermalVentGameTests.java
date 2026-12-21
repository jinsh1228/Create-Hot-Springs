package net.createhotsprings.gametest;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.worldgen.HydrothermalVentBlock;
import net.createhotsprings.worldgen.HydrothermalVentFeature;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class HydrothermalVentGameTests {
    @GameTest(template = "vent_seabed")
    public static void submergedChimneys(GameTestHelper h) {
        var level = h.getLevel();
        var center = h.absolutePos(new BlockPos(15, 3, 15));
        var base = new ChunkPos(center).getBlockAt(8, center.getY(), 8);
        var random = RandomSource.create(101);
        h.assertTrue(level.registryAccess().registryOrThrow(Registries.PLACED_FEATURE)
            .containsKey(CreateHotSprings.id("hydrothermal_vent")), "Missing ocean feature");
        for (var pos : BlockPos.betweenClosed(base.offset(-5,-1,-5), base.offset(5,13,5))) {
            level.setBlock(pos, (pos.getY() < base.getY() ? Blocks.STONE : Blocks.WATER).defaultBlockState(), 18);
        }
        level.setBlock(base.above(13), Blocks.AIR.defaultBlockState(), 18);
        h.assertTrue(!HydrothermalVentFeature.placeGroup(level, base, random), "Shallow site accepted");
        level.setBlock(base.above(13), Blocks.WATER.defaultBlockState(), 18);
        h.assertTrue(HydrothermalVentFeature.placeGroup(level, base, random), "Deep site refused");
        var vent = HSBlocks.HYDROTHERMAL_VENT.get();
        for (int i = 5; i <= 7; i++) {
            var tip = base.above(i);
            if (level.getBlockState(tip).is(vent)) {
                h.assertTrue(level.getBlockTicks().hasScheduledTick(tip, vent), "Inactive chimney");
                h.succeed();
                return;
            }
        }
        h.fail("Missing chimney");
    }

    @GameTest(template = "empty")
    public static void scaldInOpenWater(GameTestHelper h) {
        var pos = new BlockPos(7, 2, 2);
        for (int x = -2; x <= 2; x++) {
            for (int y = 1; y <= 2; y++) {
                h.setBlock(pos.offset(x,y,0), x == -1 ? Blocks.STONE : Blocks.WATER);
            }
        }
        h.setBlock(pos, HSBlocks.HYDROTHERMAL_VENT.get());
        var near = h.spawn(EntityType.COW, pos.above());
        var far = h.spawn(EntityType.COW, pos.above().east(2));
        var safe = h.spawn(EntityType.COW, pos.above().west(2));
        for (var cow : java.util.List.of(near, far, safe)) {
            cow.setNoAi(true);
            cow.setNoGravity(true);
        }
        h.runAfterDelay(4, () -> {
            h.assertTrue(near.getHealth() < far.getHealth() && far.getHealth() < safe.getHealth(), "Wrong heat gradient");
            h.assertTrue(safe.getHealth() == safe.getMaxHealth(), "Heat penetrated stone");
            h.assertTrue(HydrothermalVentBlock.temperature(350, 2, 0, 0) >
                HydrothermalVentBlock.temperature(100, 2, 0, 0), "Source temperature ignored");
            h.succeed();
        });
    }

    @GameTest(template = "vent_seabed")
    public static void tallPlume(GameTestHelper h) {
        var vent = HSBlocks.HYDROTHERMAL_VENT.get().defaultBlockState();
        var pos = new BlockPos(15, 2, 15);
        for (int y = 1; y < 39; y++) {
            h.setBlock(pos.above(y), Blocks.WATER);
        }
        h.setBlock(pos, vent.setValue(HydrothermalVentBlock.HEAT, 6));
        var inside = h.spawn(EntityType.COW, pos.above(29));
        var outside = h.spawn(EntityType.COW, pos.above(36));
        for (var cow : java.util.List.of(inside, outside)) {
            cow.setNoAi(true);
            cow.setNoGravity(true);
        }
        h.runAfterDelay(4, () -> {
            h.assertTrue(inside.getHealth() < inside.getMaxHealth(), "No heat at 28 blocks above outlet");
            h.assertTrue(outside.getHealth() == outside.getMaxHealth(), "Heat beyond plume");
            h.assertTrue(HydrothermalVentBlock.temperature(100, 0, 20, 0) >= 44 &&
                HydrothermalVentBlock.temperature(100, 0, 25, 0) < 44, "Low heat plume length");
            h.succeed();
        });
    }
}
