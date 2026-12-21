package net.createhotsprings.client;

import java.util.Locale;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

import net.createhotsprings.item.SpringWaterReading;
import net.createhotsprings.spring.Constituent;
import net.createhotsprings.spring.SpringClassification;
import net.createhotsprings.spring.SpringType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.util.FormattedCharSequence;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;

/** Measured and wrapped only when a sample or the client language changes. */
final class SpringReportLayout {
    static final int W = 576, H = 320;
    private static final int RED = 0xff8a3527;
    private static final int RULE = 0xffa58a5b;
    record Rule(int x, float y, int endX, float endY, int color) {
        boolean isPaperFill() {
            return color == 0xffdfc99b;
        }
    }
    record Line(FormattedCharSequence value, int x, float y, float scaleX, float scaleY) { }
    final List<Rule> rules = new ArrayList<>();
    final List<Line> lines = new ArrayList<>();
    private final SpringWaterReading reading;
    private final SpringClassification classification;
    private final Font font;
    private float vertical = 1;

    SpringReportLayout(Font font, SpringWaterReading reading) {
        this.font = font;
        this.reading = reading;
        classification = SpringClassification.of(reading.spring());
        layout();
    }

    private static Component label(String key, Object... args) {
        return Component.translatable("create_hot_springs.report." + key, args);
    }

    static TextureAtlasSprite sprite(BlockState pattern) {
        return Minecraft.getInstance().getBlockRenderer().getBlockModelShaper().getParticleIcon(pattern);
    }

    private static String number(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    private float y(int value) {
        return 44 + (value - 44) * vertical;
    }

    private void fill(int x, int top, int endX, int bottom, int color) {
        rules.add(new Rule(x, y(top), endX, y(bottom), color));
    }

    private void text(Component line, int x, int top, int max, float scale) {
        float s = Math.min(scale, max / (float) Math.max(1, font.width(line)));
        lines.add(new Line(line.getVisualOrderText(), x, y(top), s, s * vertical));
    }

    private void centered(Component line, int x, int top, int width, float scale) {
        int span = Math.min(width, Math.round(font.width(line) * scale));
        text(line, x + (width - span) / 2, top, width, scale);
    }

    private void layout() {
        var spring = reading.spring();
        centered(label("title"), 16, 13, W - 32, 2.15f);
        fill(14, 36, W - 14, 38, RULE);
        fill(14, 39, W - 14, 40, RULE);
        fill(317, 44, 318, 287, RULE);

        heading("source", 16, 44, 294);
        text(classification.fullName(), 19, 61, 288, 1.1f);
        text(label("origin", spring.chunkX(), spring.chunkZ()), 19, 75, 162, 1);
        text(Component.literal("pH  " + number(spring.ph())), 192, 75, 110, 1);
        text(label("temp", number(spring.sourceKelvin() - 273.15)), 19, 88, 136, 1);
        text(label("measured", number(reading.kelvin() - 273.15)), 165, 88, 141, 1);
        heading("composition", 16, 101, 294);

        // The two halves share a baseline even when one ion group has fewer rows.
        group(Constituent.Kind.CATION, 16, 118, 8);
        group(Constituent.Kind.ANION, 163, 118, 8);
        group(Constituent.Kind.UNDISSOCIATED, 16, 226, 2);
        group(Constituent.Kind.GAS, 163, 226, 2);
        row(Constituent.RADON, 16, 262, " Bq");
        fill(16, 262, 17, 274, RULE);
        fill(117, 262, 118, 274, RULE);
        fill(163, 262, 164, 274, RULE);
        fill(310, 262, 311, 274, RULE);
        fill(16, 274, 311, 275, RULE);
        text(label("solids", number(classification.dissolvedSolids())), 167, 264, 141, 1);

        vertical = Math.min(1f, 243f / (guide(false) - 44));
        guide(true);
        vertical = 1;
        fill(14, 288, W - 14, 289, RULE);
        text(label("foot"), 19, 296, 493, 1);
        fill(526, 292, 557, 293, RED);
        fill(526, 307, 557, 308, RED);
        fill(526, 293, 527, 307, RED);
        fill(556, 293, 557, 307, RED);
        centered(label("seal"), 527, 296, 29, 1);
    }

    private int guide(boolean draw) {
        if (draw) {
            heading("contra", 325, 44, 235);
        }
        int y = paragraph(draw, label("risk"), 62);
        if (reading.kelvin() >= 317.15) {
            y = paragraph(draw, label("hot"), y);
        }
        y = Math.max(110, y + 7);
        if (draw) {
            heading("benefits", 325, y, 235);
        }
        y = paragraph(draw, label(classification.therapeutic() ? "general" : "none"), y + 18);
        for (var type : SpringType.values()) {
            if (classification.types().contains(type)) {
                y = paragraph(draw, label("effect." + type.id()), y);
            }
        }
        if (classification.hydrogenSulfideType()) {
            y = paragraph(draw, label("sulfide"), y);
        }
        y = Math.max(185, y + 7);
        if (draw) {
            heading("care", 325, y, 235);
        }
        y = paragraph(draw, label("advice"), y + 18);
        y = paragraph(draw, label("overheat"), y);
        return paragraph(draw, label("exit"), y);
    }

    private int paragraph(boolean draw, Component line, int y) {
        for (var part : font.split(line, 224)) {
            if (draw) {
                lines.add(new Line(part, 330, y(y), 1, vertical));
            }
            y += 12;
        }
        return y + 2;
    }

    private void heading(String key, int x, int y, int width) {
        text(label(key), x + 2, y + 1, width - 4, 1.14f);
        fill(x, y + 13, x + width, y + 14, RULE);
    }

    private void group(Constituent.Kind kind, int x, int top, int rows) {
        int end = top + 12 * (rows + 1);
        fill(x, top, x + 147, top + 12, 0xffdfc99b);
        fill(x, top, x + 1, end, RULE);
        fill(x + 147, top, x + 148, end, RULE);
        fill(x + 101, top, x + 102, end, RULE);
        for (int y = top; y <= end; y += 12) {
            fill(x, y, x + 147, y + 1, RULE);
        }
        centered(Component.translatable("create_hot_springs.analysis.kind." + kind.name().toLowerCase(Locale.ROOT)),
            x + 2, top + 2, 97, 1);
        centered(Component.literal("mg/kg"), x + 102, top + 2, 45, 1);
        int y = top;
        for (var c : Constituent.values()) {
            if (c.kind() == kind) {
                y += 12;
                row(c, x, y, "");
            }
        }
    }

    private void row(Constituent c, int x, int y, String unit) {
        float value = reading.spring().amount(c);
        String amount = value == 0 ? "–" : (value < .01 ? "<0.01" : number(value)) + unit;
        text(Component.translatable("spring.create_hot_springs.constituent." + c.getSerializedName()),
            x + 3, y + 2, 96, 1);
        int left = x + 144 - Math.min(40, font.width(amount));
        text(Component.literal(amount), left, y + 2, 40, 1);
    }
}
