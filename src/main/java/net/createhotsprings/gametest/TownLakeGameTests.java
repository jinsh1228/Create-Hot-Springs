package net.createhotsprings.gametest;

import java.util.Map;
import java.util.Optional;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathSpoutBlock;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSFluids;
import net.createhotsprings.spring.SpringArchetype;
import net.createhotsprings.spring.SpringData;
import net.createhotsprings.spring.SpringRegion;
import net.createhotsprings.spring.SpringSource;
import net.createhotsprings.spring.SpringSources;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class TownLakeGameTests {
    private static final BlockPos LAKE = new BlockPos(0, 2, 2);
    private static final BlockPos HEAD = new BlockPos(10, 2, 2);

    @GameTest(template = "empty", batch = "town_lake", timeoutTicks = 160)
    public static void firstLaneDrawsFromLakeAndFallsBack(GameTestHelper h) {
        checkLane(h, -1);
    }

    @GameTest(template = "empty", batch = "town_lake_other", timeoutTicks = 160)
    public static void otherLaneKeepsItsUndergroundSpring(GameTestHelper h) {
        checkLane(h, -2);
    }

    private static void checkLane(GameTestHelper h, int lane) {
        var level = h.getLevel();
        basin(h, 0, 9, 4, LAKE);
        NaturalPoolGameTests.placeSpring(h, LAKE, 70, 6);
        var fallback = new ChunkPos(h.absolutePos(HEAD).offset(-160, 0, 0));
        var data = new SpringData(level.dimension(), fallback.x, fallback.z, 310.15f, 7f, Map.of());
        SpringSources.get(level).place(fallback, Optional.of(new SpringSource(data, 6, false,
            SpringRegion.PEAKS, SpringArchetype.SIMPLE)));

        h.runAfterDelay(30, () -> {
            var lake = (BathSpoutBlockEntity) h.getBlockEntity(LAKE);
            h.assertTrue(lake.shape().whole() && lake.shape().columns().size() == 24 && !lake.water().isEmpty(),
                "The natural lake must hold water");
            basin(h, 10, 13, 3, HEAD);
            var head = (BathSpoutBlockEntity) h.getBlockEntity(HEAD);
            var tag = head.saveWithoutMetadata(level.registryAccess());
            tag.putInt("town_intake", lane);
            tag.putLong("town_supply", fallback.toLong());
            tag.putLong("town_offset", h.absolutePos(new BlockPos(8, 2, 1)).subtract(h.absolutePos(HEAD)).asLong());
            head.loadWithComponents(tag, level.registryAccess());

            h.runAfterDelay(30, () -> {
                h.assertTrue(head.shape().whole() && head.water().amount() == head.capacity(), "Town head is filled");
                if (lane == -1) {
                    h.assertTrue(lake.ledger().drained() >= head.capacity(), "Lake water was actually withdrawn");
                    h.assertTrue(head.water().stack(1).getFluid().isSame(HSFluids.ACIDIC_HOT_SPRING_WATER.source().get()),
                        "The lane carries the lake's acidic water");
                    BathGameTests.near(h, head.water().kelvin(), lake.water().kelvin(), 0.1, "Lake temperature at the head");
                    h.setBlock(LAKE, Blocks.STONE_BRICKS);
                    head.drain(1000, IFluidHandler.FluidAction.EXECUTE);
                    h.assertTrue(head.water().amount() == head.capacity(), "An unavailable lake falls back immediately");
                    h.assertTrue(head.water().springs().stream().anyMatch(share -> share.spring().chunkX() == fallback.x
                        && share.spring().chunkZ() == fallback.z), "The fallback spring replenished the head");
                } else {
                    h.assertTrue(lake.ledger().drained() == 0, "The other lane leaves the lake alone");
                    h.assertTrue(head.water().mainSpring().orElseThrow().equals(data), "The planned spring supplies the other lane");
                }
                h.succeed();
            });
        });
    }

    private static void basin(GameTestHelper h, int minX, int maxX, int maxZ, BlockPos vent) {
        for (int x = minX; x <= maxX; x++) {
            for (int z = 0; z <= maxZ; z++) {
                h.setBlock(new BlockPos(x, 1, z), Blocks.STONE_BRICKS);
                boolean rim = x == minX || x == maxX || z == 0 || z == maxZ;
                h.setBlock(new BlockPos(x, 2, z), rim ? Blocks.STONE_BRICKS : Blocks.AIR);
            }
        }
        h.setBlock(vent, HSBlocks.SPRING_VENT.get().defaultBlockState().setValue(BathSpoutBlock.FACING, Direction.EAST));
    }
}
