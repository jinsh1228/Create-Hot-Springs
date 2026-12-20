package net.createhotsprings.compat;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.simibubi.create.content.redstone.displayLink.DisplayLinkContext;
import com.simibubi.create.content.redstone.displayLink.source.SingleLineDisplaySource;
import com.simibubi.create.content.redstone.displayLink.target.DisplayTargetStats;
import com.simibubi.create.foundation.gui.ModularGuiLineBuilder;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.bath.Bathing;
import net.createhotsprings.spring.SpringClassification;
import net.createhotsprings.well.WellheadBlockEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/** One reading of a bath or a wellhead, chosen in the Display Link's settings, on one line. */
public class HotSpringsDisplaySource extends SingleLineDisplaySource {
    private static final String KEY = CreateHotSprings.MOD_ID + ".display.";
    private static final String METRIC = "Metric";

    public enum Target {
        BATH(List.of("temperature", "type", "amount", "band", "quality", "chlorine", "labels")),
        WELLHEAD(List.of("temperature", "rate", "water_level"));

        private final List<String> metrics;

        Target(List<String> metrics) {
            this.metrics = metrics;
        }
    }

    private final Target target;

    public HotSpringsDisplaySource(Target target) {
        this.target = target;
    }

    private String metric(DisplayLinkContext context) {
        int index = context.sourceConfig().getInt(METRIC);
        return target.metrics.get(Math.floorMod(index, target.metrics.size()));
    }

    @Override
    protected MutableComponent provideLine(DisplayLinkContext context, DisplayTargetStats stats) {
        var metric = metric(context);
        if (context.getSourceBlockEntity() instanceof BathSpoutBlockEntity spout) {
            return bath(spout, metric);
        }
        if (context.getSourceBlockEntity() instanceof WellheadBlockEntity wellhead) {
            return wellhead(wellhead, metric);
        }
        return Component.literal("--");
    }

    private static MutableComponent bath(BathSpoutBlockEntity spout, String metric) {
        var water = spout.water();
        if (!spout.shape().whole() || water.isEmpty()) {
            return Component.literal("--");
        }
        return switch (metric) {
            case "temperature" -> Component.literal(format(water.kelvin() - 273.15) + " °C");
            case "type" -> water.analysis().isEmpty() ? Component.translatable(CreateHotSprings.MOD_ID + ".bath.plain_water")
                : spout.analyzed() ? SpringClassification.of(water.analysis().get()).name().copy()
                : Component.translatable(CreateHotSprings.MOD_ID + ".bath.not_analyzed");
            case "amount" -> Component.literal(water.amount() + " / " + spout.shape().capacity() + " mB");
            case "band" -> Bathing.Band.of(water.kelvin()).displayName().copy();
            case "quality" -> water.quality().displayName().copy();
            case "chlorine" -> Component.literal(String.format(Locale.ROOT, "%.2f mg/L", water.chlorine()));
            case "labels" -> labels(spout);
            default -> Component.literal("--");
        };
    }

    private static MutableComponent labels(BathSpoutBlockEntity spout) {
        var labels = spout.labels();
        if (labels.isEmpty()) {
            return Component.literal("--");
        }
        var line = Component.empty();
        for (int index = 0; index < labels.size(); index++) {
            if (index > 0) {
                line.append(Component.translatable(CreateHotSprings.MOD_ID + ".bath.label.separator"));
            }
            line.append(labels.get(index).displayName());
        }
        return line;
    }

    private static MutableComponent wellhead(WellheadBlockEntity wellhead, String metric) {
        if (!wellhead.shownSpring()) {
            return Component.literal("--");
        }
        return switch (metric) {
            case "temperature" -> Component.literal(format(wellhead.shownOutletKelvin() - 273.15) + " °C");
            case "rate" -> Component.literal(format(wellhead.shownRate()) + " mB/t");
            case "water_level" -> Component.literal(Math.round((1 - wellhead.shownDrawdown()) * 100) + "%");
            default -> Component.literal("--");
        };
    }

    private static String format(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    @Override
    protected boolean allowsLabeling(DisplayLinkContext context) {
        return true;
    }

    @Override
    public int getPassiveRefreshTicks() {
        return 20;
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void initConfigurationWidgets(DisplayLinkContext context, ModularGuiLineBuilder builder, boolean first) {
        if (first) {
            super.initConfigurationWidgets(context, builder, true);
            return;
        }
        var options = new ArrayList<Component>();
        for (var metric : target.metrics) {
            options.add(Component.translatable(KEY + target.name().toLowerCase(Locale.ROOT) + "." + metric));
        }
        builder.addSelectionScrollInput(0, 137, (input, label) -> input.forOptions(options).titled(Component.translatable(KEY + "metric")), METRIC);
    }
}
