package net.createhotsprings.gametest;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.flow.ChannelBlock;
import net.createhotsprings.flow.ChannelEntity;
import net.createhotsprings.flow.FlumeWood;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.worldgen.GeyserBlock;
import net.createhotsprings.spring.SpringClassification;
import net.createhotsprings.spring.SpringGenerator;
import net.createhotsprings.spring.SpringType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GeyserGameTests {
    @GameTest(template = "empty")
    public static void valleyMinerals(GameTestHelper h) {
        for (int x = -12; x <= 12; x++) {
            var chunk = new ChunkPos(x, 0);
            var spring = SpringGenerator.valleySource(42, Level.OVERWORLD, chunk);
            h.assertTrue(spring.equals(SpringGenerator.valleySource(42, Level.OVERWORLD, chunk)), "Source changed on reload");
            var chemistry = SpringClassification.of(spring.data());
            h.assertTrue(x % 3 == 0 ? chemistry.specials().contains(SpringClassification.Special.FERRIC_IRON)
                : chemistry.types().contains(SpringType.SULFUR), "Pool chemistry mismatched the mineral bed");
            h.assertTrue(spring.data().sourceKelvin() >= 358.14 && spring.data().sourceKelvin() <= 371.16, "Source temperature");
        }
        h.succeed();
    }

    @GameTest(template = "vent_seabed")
    public static void eruption(GameTestHelper h) {
        var level = h.getLevel();
        for (int x = 3; x < 27; x++) {
            for (int z = 3; z < 27; z++) {
                var rel = new BlockPos(x, 2, z);
                var pos = h.absolutePos(rel);
                int phase = GeyserBlock.phase(pos, level.getGameTime());
                if (phase < 25 || phase >= 90 || phase % 16 >= 4) {
                    continue;
                }
                h.assertTrue(GeyserBlock.phase(pos, level.getGameTime() + GeyserBlock.period(pos)) == phase,
                        "Geyser clock changed across cycles");
                h.setBlock(rel, HSBlocks.GEYSER.get());
                h.setBlock(rel.east(), HSBlocks.FLUMES.get(FlumeWood.SPRUCE).get().defaultBlockState()
                        .setValue(ChannelBlock.FACING, Direction.EAST));
                var channel = (ChannelEntity) level.getBlockEntity(pos.east());
                var cow = h.spawn(EntityType.COW, rel.above());
                var state = level.getBlockState(pos);
                h.setBlock(rel.above(), Blocks.STONE);
                state.tick(level, pos, level.random);
                h.assertTrue(channel.amount() == 0 && cow.getHealth() == cow.getMaxHealth(), "Blocked nozzle leaked");
                h.setBlock(rel.above(), Blocks.AIR);
                state.tick(level, pos, level.random);
                h.assertTrue(channel.amount() == 40 && channel.kelvin() > 350, "Flume did not receive a hot pulse");
                h.assertTrue(cow.getHealth() < cow.getMaxHealth() && cow.getDeltaMovement().y > 0, "Jet did not scald and lift");
                h.succeed();
                return;
            }
        }
        // Which places are erupting depends on the time and on where the test was put: look again a little later.
        h.assertTrue(h.getTick() < 80, "No active throat in test volume");
        h.runAfterDelay(4, () -> eruption(h));
    }
}
