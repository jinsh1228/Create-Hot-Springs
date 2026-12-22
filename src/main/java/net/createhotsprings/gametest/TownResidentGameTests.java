package net.createhotsprings.gametest;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.Bathing;
import net.createhotsprings.town.TownResident;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class TownResidentGameTests {
    private static final BlockPos BATH = new BlockPos(3, 2, 2);
    private static final BlockPos BED = new BlockPos(11, 2, 2);
    private static final BlockPos START = new BlockPos(8, 2, 2);

    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void residentBathesAndSleepsAfterReload(GameTestHelper h) {
        BathGameTests.buildBath(h);
        for (int x = 6; x <= 14; x++) {
            for (int z = 0; z <= 4; z++) {
                h.setBlock(new BlockPos(x, 1, z), Blocks.SMOOTH_STONE);
            }
        }
        var bed = net.createhotsprings.registry.HSDecor.get("futon").defaultBlockState().setValue(BedBlock.FACING, Direction.EAST);
        h.setBlock(BED.west(), bed.setValue(BedBlock.PART, BedPart.FOOT));
        h.setBlock(BED, bed.setValue(BedBlock.PART, BedPart.HEAD));

        var resident = new Villager[1];
        h.startSequence()
            .thenIdle(2)
            .thenExecute(() -> {
                var spring = BathGameTests.chloride(h, 41);
                var water = BathGameTests.hotSpringWater(spring, 9000, 314.15);
                h.assertTrue(BathGameTests.inlet(h, Direction.WEST).fill(water, IFluidHandler.FluidAction.EXECUTE) == 9000,
                    "Fill the resident's bath with hot spring water");
                h.assertTrue(BathGameTests.spout(h).conditions().band() == Bathing.Band.COMFORTABLE,
                    "The water is at a comfortable bathing temperature");

                var villager = h.spawn(EntityType.VILLAGER, START);
                TownResident.assign(villager, h.absolutePos(BED), h.absolutePos(BATH));
                var saved = villager.saveWithoutId(new CompoundTag());
                villager.discard();

                // Resume the routine from a fresh entity loaded from the resident's saved data.
                var restored = new Villager(EntityType.VILLAGER, h.getLevel());
                restored.load(saved);
                h.assertTrue(h.getLevel().addFreshEntity(restored), "Restore the assigned resident");
                h.assertTrue(!restored.hasEffect(MobEffects.REGENERATION), "The resident starts outside the bath");
                resident[0] = restored;
                TownResident.setDayTimeForTest(restored, 6000L);
            })
            .thenWaitUntil(() -> {
                var villager = resident[0];
                h.assertTrue(villager.blockPosition().equals(h.absolutePos(BATH)), "Walk to the assigned bathing position");
                h.assertTrue(villager.hasEffect(MobEffects.REGENERATION), "Receive regeneration from immersion in the real bath");
            })
            .thenExecute(() -> TownResident.setDayTimeForTest(resident[0], 13000L))
            .thenWaitUntil(() -> {
                var villager = resident[0];
                h.assertTrue(villager.isSleeping(), "The resident goes to sleep after bathing");
                h.assertTrue(villager.getSleepingPos().filter(h.absolutePos(BED)::equals).isPresent(),
                    "Sleep at the saved bed's pillow");
                h.assertTrue(h.getBlockState(BED).getValue(BedBlock.OCCUPIED), "Occupy the actual assigned bed");
            })
            .thenIdle(80)
            .thenExecute(() -> {
                var v = resident[0];
                h.assertTrue(v.isSleeping() && v.blockPosition().equals(h.absolutePos(BED)),
                    "Stay on the futon throughout the night");
                TownResident.setDayTimeForTest(v, 0L);
            })
            .thenWaitUntil(() -> h.assertTrue(!resident[0].isSleeping() && !h.getBlockState(BED).getValue(BedBlock.OCCUPIED),
                "Wake up and release the futon in the morning"))
            .thenSucceed();
    }
}
