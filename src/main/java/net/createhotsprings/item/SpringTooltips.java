package net.createhotsprings.item;

import java.util.List;
import java.util.Locale;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.spring.Constituent;
import net.createhotsprings.spring.SpringClassification;
import net.createhotsprings.spring.SpringData;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

/** The lines a sample and an analysis sheet show about their spring. */
final class SpringTooltips {
    private static final String KEY = CreateHotSprings.MOD_ID + ".analysis.";

    private SpringTooltips() {
    }

    static void origin(SpringData spring, List<Component> tooltip) {
        tooltip.add(Component.translatable(KEY + "origin", spring.chunkX(), spring.chunkZ()).withStyle(ChatFormatting.GRAY));
    }

    /** The spring type, the temperature and pH, and the table of what each kilogram holds, as a real analysis sheet lists them. */
    static void analysis(SpringData spring, List<Component> tooltip) {
        summary(spring, tooltip, false);
        components(spring, tooltip);
    }

    static void summary(SpringData spring, List<Component> tooltip, boolean live) {
        var classification = SpringClassification.of(spring);
        tooltip.add(classification.fullName().copy().withStyle(ChatFormatting.GOLD));
        origin(spring, tooltip);
        tooltip.add(Component.translatable(KEY + (live ? "source_temperature_ph" : "temperature_ph"), format(spring.sourceKelvin() - 273.15), format(spring.ph()))
            .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable(KEY + "dissolved", format(classification.dissolvedSolids())).withStyle(ChatFormatting.GRAY));
    }

    static void components(SpringData spring, List<Component> tooltip) {
        for (var kind : Constituent.Kind.values()) {
            boolean header = false;
            double total = 0;
            for (var constituent : Constituent.values()) {
                if (constituent.kind() == kind) {
                    total += constituent.milliEquivalents(spring.amount(constituent));
                }
            }
            for (var constituent : Constituent.values()) {
                float amount = spring.amount(constituent);
                if (constituent.kind() != kind || amount <= 0) {
                    continue;
                }
                if (!header) {
                    tooltip.add(Component.translatable(KEY + "kind." + kind.name().toLowerCase(Locale.ROOT)).withStyle(ChatFormatting.DARK_AQUA));
                    header = true;
                }
                var name = Component.translatable("spring." + CreateHotSprings.MOD_ID + ".constituent." + constituent.getSerializedName());
                boolean ion = kind == Constituent.Kind.CATION || kind == Constituent.Kind.ANION;
                Component line = ion && total > 0
                    ? Component.translatable(KEY + "ion_line", name, format(amount), constituent.unit(),
                        format(100 * constituent.milliEquivalents(amount) / total))
                    : Component.translatable(KEY + "line", name, format(amount), constituent.unit());
                tooltip.add(Component.literal(" ").append(line).withStyle(ChatFormatting.GRAY));
            }
        }
    }

    static String format(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }
}
