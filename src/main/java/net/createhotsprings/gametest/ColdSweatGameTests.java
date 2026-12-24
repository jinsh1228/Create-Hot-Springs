package net.createhotsprings.gametest;

import java.util.Map;
import java.util.Set;

import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.common.capability.handler.EntityTempManager;
import com.momosoftworks.coldsweat.core.init.ModAttributes;
import com.momosoftworks.coldsweat.core.init.ModEffects;
import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathHygiene;
import net.createhotsprings.bath.Bathing;
import net.createhotsprings.compat.ColdSweat;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.registry.HSMobEffects;
import net.createhotsprings.spring.SpringType;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Warmth with Cold Sweat, registered only when it is installed ({@code -PcoldSweat}). */
@PrefixGameTestTemplate(false)
public final class ColdSweatGameTests {
    private ColdSweatGameTests() { }

    private static Bathing.Conditions water(double celsius, boolean chloride) {
        return new Bathing.Conditions(celsius + 273.15, chloride, chloride ? Set.of(SpringType.CHLORIDE) : Set.of(), Map.of(), false, false,
            BathHygiene.Quality.FRESH, 0, false);
    }

    private static int warmth(Player player) {
        var effect = player.getEffect(HSMobEffects.WARMTH);
        return effect == null ? 0 : effect.getDuration();
    }

    /** Soaks in steps of 10 ticks. The mock player's effects do not run down between them. */
    private static Player soaked(GameTestHelper h, Bathing.Conditions conditions, int ticks, boolean foot) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        long now = h.getLevel().getGameTime();
        for (int t = 0; t < ticks; t += 10) {
            Bathing.soak(player, conditions, 10, now + t, foot);
        }
        return player;
    }

    @GameTest(templateNamespace = CreateHotSprings.MOD_ID, template = "empty", batch = "cold_sweat")
    public static void aLongerSoakLeavesLongerWarmthUpToTenMinutes(GameTestHelper h) {
        int brief = warmth(soaked(h, water(40, false), 100, false));
        int longer = warmth(soaked(h, water(40, false), 1000, false));
        h.assertTrue(brief == 600 && longer == 6000, "Plain warm water leaves warmth that grows with the soak: " + brief + ", " + longer);
        h.assertTrue(warmth(soaked(h, water(40, false), 1000, true)) == 3500, "A foot bath warms at half the pace");
        h.assertTrue(warmth(soaked(h, water(30, false), 1000, false)) == 0, "Cool water does not warm");
        var chloride = soaked(h, water(40, true), 3000, false);
        h.assertTrue(warmth(chloride) == ColdSweat.MAX_TICKS, "At most ten minutes: " + warmth(chloride));
        Bathing.getOut(chloride);
        h.assertTrue(warmth(chloride) == ColdSweat.MAX_TICKS, "also out of a chloride spring: " + warmth(chloride));
        h.assertTrue(chloride.getEffect(HSMobEffects.AFTERGLOW).getDuration() == 18000, "The afterglow keeps its own length");
        h.succeed();
    }

    /** Puts {@code player} in deadly cold with a body already freezing and runs Cold Sweat for {@code ticks}. */
    private static double freeze(GameTestHelper h, Player player, double body, int ticks) {
        player.removeEffect(ModEffects.GRACE);
        player.getAttribute(ModAttributes.WORLD_TEMPERATURE).setBaseValue(-5);
        var temperature = EntityTempManager.getTemperatureCap(player).orElseThrow();
        temperature.setTrait(Temperature.Trait.CORE, body);
        for (int i = 0; i < ticks; i++) {
            player.tickCount++;
            player.invulnerableTime = 0;
            temperature.tick(player);
        }
        return temperature.getTrait(Temperature.Trait.CORE);
    }

    @GameTest(templateNamespace = CreateHotSprings.MOD_ID, template = "empty", batch = "cold_sweat")
    public static void warmthKeepsABatherFromFreezing(GameTestHelper h) {
        var server = h.getLevel().getServer();
        var difficulty = h.getLevel().getDifficulty();
        server.setDifficulty(Difficulty.NORMAL, true);
        try {
            var dry = h.makeMockPlayer(GameType.SURVIVAL);
            h.assertTrue(freeze(h, dry, 0, 200) < -1, "The cold lowers the body temperature without a bath");
            freeze(h, dry, -120, 200);
            h.assertTrue(dry.getHealth() < dry.getMaxHealth(), "and a frozen body is hurt");

            var bather = soaked(h, water(40, false), 100, false);
            double body = freeze(h, bather, 0, 200);
            h.assertTrue(body == 0, "Warmth stops the cold: " + body);
            body = freeze(h, bather, -120, 200);
            h.assertTrue(body > -120 && bather.getHealth() == bather.getMaxHealth(), "A frozen body recovers unhurt: " + body + ", " + bather.getHealth());

            bather.removeEffect(HSMobEffects.WARMTH);
            h.assertTrue(freeze(h, bather, 0, 200) < -1, "and the cold is back once warmth ends");

            var hot = h.makeMockPlayer(GameType.SURVIVAL);
            hot.addEffect(new MobEffectInstance(HSMobEffects.WARMTH, 1200));
            hot.removeEffect(ModEffects.GRACE);
            hot.getAttribute(ModAttributes.WORLD_TEMPERATURE).setBaseValue(5);
            var temperature = EntityTempManager.getTemperatureCap(hot).orElseThrow();
            for (int i = 0; i < 200; i++) {
                temperature.tick(hot);
            }
            h.assertTrue(temperature.getTrait(Temperature.Trait.CORE) > 1, "Warmth does nothing against heat");
        } finally {
            server.setDifficulty(difficulty, true);
        }
        h.succeed();
    }

    /** Puts {@code player} in deadly heat and runs Cold Sweat for {@code ticks}. */
    private static double heat(Player player, double body, int ticks) {
        player.removeEffect(ModEffects.GRACE);
        player.getAttribute(ModAttributes.WORLD_TEMPERATURE).setBaseValue(5);
        var temperature = EntityTempManager.getTemperatureCap(player).orElseThrow();
        temperature.setTrait(Temperature.Trait.CORE, body);
        for (int i = 0; i < ticks; i++) {
            player.tickCount++;
            player.invulnerableTime = 0;
            temperature.tick(player);
        }
        return temperature.getTrait(Temperature.Trait.CORE);
    }

    @GameTest(templateNamespace = CreateHotSprings.MOD_ID, template = "empty", batch = "cold_sweat")
    public static void coldDrinksKeepTheHeatOff(GameTestHelper h) {
        var server = h.getLevel().getServer();
        var difficulty = h.getLevel().getDifficulty();
        server.setDifficulty(Difficulty.NORMAL, true);
        try {
            var thirsty = h.makeMockPlayer(GameType.SURVIVAL);
            h.assertTrue(heat(thirsty, 0, 200) > 1, "The heat raises the body temperature");
            heat(thirsty, 120, 200);
            h.assertTrue(thirsty.getHealth() < thirsty.getMaxHealth(), "and an overheated body is hurt");

            for (var drink : java.util.List.of(HSItems.MINERAL_WATER, HSItems.YOTSUYA_CIDER)) {
                var player = h.makeMockPlayer(GameType.SURVIVAL);
                new net.minecraft.world.item.ItemStack(drink.get()).finishUsingItem(h.getLevel(), player);
                int ticks = player.getEffect(HSMobEffects.REFRESHED).getDuration();
                h.assertTrue(ticks == (drink == HSItems.YOTSUYA_CIDER ? 6000 : 2400), drink.getId() + " lasts " + ticks);
                double body = heat(player, 120, 200);
                h.assertTrue(body < 110 && player.getHealth() == player.getMaxHealth(), "An overheated body cools down unhurt: " + body);
                body = heat(player, body, 1500);
                h.assertTrue(body == 0, "all the way, in the same heat: " + body);
                player.removeEffect(HSMobEffects.REFRESHED);
                h.assertTrue(heat(player, 0, 200) > 1, "and the heat is back once the drink wears off");
            }

            var cold = h.makeMockPlayer(GameType.SURVIVAL);
            new net.minecraft.world.item.ItemStack(HSItems.YOTSUYA_CIDER.get()).finishUsingItem(h.getLevel(), cold);
            h.assertTrue(freeze(h, cold, 0, 200) < -1, "A cold drink does nothing against cold");
        } finally {
            server.setDifficulty(difficulty, true);
        }
        h.succeed();
    }
}
