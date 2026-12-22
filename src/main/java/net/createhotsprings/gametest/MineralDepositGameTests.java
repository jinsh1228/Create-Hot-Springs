package net.createhotsprings.gametest;

import java.util.Map;
import java.util.Optional;
import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathWater;
import net.createhotsprings.bath.MineralDeposit;
import net.createhotsprings.spring.Constituent;
import net.createhotsprings.spring.SpringData;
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
}
