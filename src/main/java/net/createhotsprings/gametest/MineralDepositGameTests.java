package net.createhotsprings.gametest;

import java.util.Map;
import java.util.Optional;
import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.bath.BathWater;
import net.createhotsprings.bath.BathWaterColor;
import net.createhotsprings.bath.MineralDeposit;
import net.createhotsprings.flow.ChannelEntity;
import net.createhotsprings.flow.NozzleEntity;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.spring.Constituent;
import net.createhotsprings.spring.SpringData;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class MineralDepositGameTests {
    @GameTest(template = "empty")
    public static void mineralFilmIsVisualOnly(GameTestHelper h) {
        var source = new SpringData(h.getLevel().dimension(), 0, 0, 315.15f, 7f,
            Map.of(Constituent.FERROUS, 12f, Constituent.FERRIC, 8f));
        var water = new BathWater();
        water.add(new BathWater.Incoming(Optional.of(source), 315.15, 0, 0, false, 0, 0, 0, false, 0), 1000, 1000);
        var before = water.save();
        var film = new MineralDeposit();
        film.expose(water, 2300);
        h.assertTrue(film.stage() == 0, "No premature stain");
        var tag = new CompoundTag();
        tag.putDouble("Deposit", 160);
        film.save(tag);
        film = new MineralDeposit();
        film.load(tag);
        h.assertTrue(film.expose(water, 100) && film.color() == 0xBE6034, "Saved iron exposure");
        h.assertTrue(film.expose(water, 9600) && film.stage() == 2, "Second stage");
        h.assertTrue(film.expose(water, 24000) && film.stage() == 3, "Final stage");
        h.assertTrue(before.equals(water.save()), "Volume, chemistry and temperature unchanged");
        film.save(tag);
        h.assertTrue(tag.getDouble("Deposit") == 160, "Harvestable yunohana unchanged");
        var legacy = new CompoundTag();
        legacy.putDouble("Deposit", 160);
        film.load(legacy);
        h.assertTrue(film.stage() == 0, "Old channels start clean");
        film.expose(new SpringData(h.getLevel().dimension(), 0, 0, 315.15f, 7f,
            Map.of(Constituent.HYDROGEN_SULFIDE, 8f)), 1200);
        h.assertTrue(film.color() == 0xF1CD55, "Sulfur tint");
        film.load(legacy);
        film.expose(new SpringData(h.getLevel().dimension(), 0, 0, 315.15f, 7f,
            Map.of(Constituent.CALCIUM, 40f, Constituent.HYDROGEN_CARBONATE, 122f)), 2400);
        h.assertTrue(film.color() == 0xF8F2DD, "Carbonate tint");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void ancientScaleIsHeaviestAndNeverChanges(GameTestHelper h) {
        var dimension = h.getLevel().dimension();
        var thin = new SpringData(dimension, 0, 0, 315.15f, 7f, Map.of(Constituent.SODIUM, 40f));
        var sulfur = new SpringData(dimension, 0, 0, 315.15f, 7f, Map.of(Constituent.HYDROGEN_SULFIDE, 30f, Constituent.FERROUS, 60f));
        var film = new MineralDeposit();
        h.assertTrue(film.settle(thin) && film.color() == 0xF8F2DD, "Even thin water leaves white scale");
        film = new MineralDeposit();
        h.assertTrue(!film.settle(null) && film.settle(sulfur), "Only a spring leaves scale");
        h.assertTrue(film.stage() == 3 && film.strength() == 1 && film.color() == 0xF1CD55, "The strongest mineral gives the colour, beyond the cap");
        var tag = new CompoundTag();
        film.save(tag);
        film = new MineralDeposit();
        film.load(tag);
        h.assertTrue(film.ancient() && film.stage() == 3 && film.strength() == 1, "Saved");
        h.assertTrue(!film.settle(thin) && !film.expose(thin, 100000) && film.strength() == 1 && film.color() == 0xF1CD55, "It no longer changes");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void mineralStrengthFollowsWaterAfterMaturity(GameTestHelper h) {
        var dimension = h.getLevel().dimension();
        var minerals = Map.of(Constituent.FERROUS, 20f);
        SpringData clear = new SpringData(dimension, 0, 0, 315.15f, 7f, minerals);
        SpringData cloudy = clear;
        for (int x = 1; x < 256; x++) {
            var candidate = new SpringData(dimension, x, 0, 315.15f, 7f, minerals);
            float strength = BathWaterColor.turbidity(candidate);
            if (strength < BathWaterColor.turbidity(clear)) {
                clear = candidate;
            }
            if (strength > BathWaterColor.turbidity(cloudy)) {
                cloudy = candidate;
            }
        }
        var film = new MineralDeposit();
        h.assertTrue(BathWaterColor.turbidity(clear) < 0.1f && BathWaterColor.turbidity(cloudy) > 0.9f,
            "Sources span the existing turbidity range");
        film.expose(clear, 2400);
        film.expose(clear, 9600);
        film.expose(clear, 24000);
        h.assertTrue(film.stage() == 3 && film.strength() == BathWaterColor.turbidity(clear), "Clear mature film");
        h.assertTrue(!film.expose(clear, 100), "Same mature source needs no update");

        var water = new BathWater();
        water.add(new BathWater.Incoming(Optional.of(cloudy), 315.15, 0, 0, false, 0, 0, 0, false, 0), 1000, 1000);
        var before = water.save();
        h.assertTrue(film.expose(water, 100) && film.strength() == BathWaterColor.turbidity(cloudy), "Cloudy water darkens mature film");
        h.assertTrue(film.stage() == 3 && film.color() == 0xBE6034, "Final stage and material colour stay fixed");
        h.assertTrue(!film.expose(water, 100) && before.equals(water.save()), "Same bath does not update or change water");
        h.assertTrue(!film.expose(new BathWater(), 100) && !film.expose((SpringData) null, 100), "Dry film needs no update");
        h.assertTrue(film.strength() == BathWaterColor.turbidity(cloudy), "Dry film keeps its opacity");

        var registries = h.getLevel().registryAccess();
        var channel = new ChannelEntity(BlockPos.ZERO, HSBlocks.FLUME.get().defaultBlockState());
        var nozzle = new NozzleEntity(BlockPos.ZERO, HSBlocks.SHOWER_SPOUT.get().defaultBlockState());
        var bath = new BathSpoutBlockEntity(BlockPos.ZERO, HSBlocks.BATH_SPOUT.get().defaultBlockState());
        var tag = new CompoundTag();
        film.save(tag);
        channel.deposit().load(tag);
        nozzle.deposit().load(tag);
        bath.deposit().load(tag);
        for (var state : java.util.List.of(channel, nozzle, bath)) {
            for (var saved : java.util.List.of(state.saveWithoutMetadata(registries), state.getUpdateTag(registries))) {
                var restored = new MineralDeposit();
                restored.load(saved);
                h.assertTrue(restored.stage() == 3 && restored.strength() == film.strength(),
                    "Block entity save and update tags keep mature film opacity");
            }
        }

        var old = tag.getCompound("MineralDeposit");
        old.remove("Strength");
        film.load(tag);
        h.assertTrue(film.strength() == 0.4f && film.stage() == 3, "Legacy film keeps a medium opacity");
        h.assertTrue(film.exposeFlow(null, 100) && film.strength() == 0, "Plain flowing water is clear");
        h.assertTrue(!film.exposeFlow(null, 100), "Repeated clear water needs no update");
        h.assertTrue(film.expose(cloudy, 100) && film.expose(clear, 100), "Mature film follows spring changes in both directions");
        h.succeed();
    }
}
