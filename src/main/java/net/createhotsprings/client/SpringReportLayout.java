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
    static final int W = 552, H = 314;
    private static final int INK = 0xff332b23, RED = 0xff8a3527;
    private static final int RULE = 0xffa58a5b, PALE = 0xffead7ab;
    record Rule(int x, float y, int endX, float endY, int color) {
        boolean isPaperFill() {
            return color == 0xffdfc99b || (color == PALE && endY - y > 1);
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
        return 48 + (value - 48) * vertical;
    }

    private void fill(int x, int top, int endX, int bottom, int color) {
        rules.add(new Rule(x, y(top), endX, y(bottom), color));
    }

    private void text(Component line, int x, int top, int max, float scale) {
        float s = Math.min(scale, max / (float) Math.max(1, font.width(line)));
        lines.add(new Line(line.getVisualOrderText(), x, y(top), s, s * vertical));
    }

    private void layout() {
        steam(22, 16, 2, RED);
        text(label("title"), 55, 20, 317, 1.6f);
        var spring = reading.spring();
        text(label("origin", spring.chunkX(), spring.chunkZ()), 380, 14, 150, 1);
        text(label("measured", number(reading.kelvin() - 273.15)), 380, 27, 150, 1);
        fill(16, 41, W-16, 43, INK);
        fill(308, 48, 309, 289, RULE);
        heading("source", 16, 48, 286);
        text(classification.fullName(), 19, 66, 279, 1.1f);
        text(label("temp", number(spring.sourceKelvin() - 273.15)), 19, 82, 123, 1);
        text(Component.literal("pH  " + number(spring.ph())), 164, 82, 128, 1);
        text(label("solids", number(classification.dissolvedSolids())), 19, 96, 278, 1);
        heading("composition", 16, 110, 286);
        group(Constituent.Kind.CATION, 16, 127);
        group(Constituent.Kind.ANION, 160, 127);
        group(Constituent.Kind.UNDISSOCIATED, 16, 239);
        group(Constituent.Kind.GAS, 160, 239);
        row(Constituent.RADON, 16, 276, " Bq");
        fill(158, 127, 159, 288, RULE);
        vertical = Math.min(1f, 238f / (guide(false) - 48));
        guide(true);
        vertical = 1;
        fill(17, 290, W-17, 291, RULE);
        text(label("foot"), 22, 294, 473, 1);
        fill(501, 287, 529, 288, RED);
        fill(501, 302, 529, 303, RED);
        fill(501, 288, 502, 302, RED);
        fill(528, 288, 529, 302, RED);
        text(label("seal"), 505, 291, 21, 1);
    }

    private int guide(boolean draw) {
        if (draw) {
            heading("benefits", 315, 48, 221);
        }
        int y = paragraph(draw, label(classification.therapeutic() ? "general" : "none"), 66);
        for (var type : SpringType.values()) {
            if (classification.types().contains(type)) {
                y = paragraph(draw, label("effect." + type.id()), y);
            }
        }
        if (classification.hydrogenSulfideType()) {
            y = paragraph(draw, label("sulfide"), y);
        }
        y = Math.max(123, y + 4);
        if (draw) {
            heading("contra", 315, y, 221);
        }
        y = paragraph(draw, label("risk"), y + 18);
        if (reading.kelvin() >= 317.15) {
            y = paragraph(draw, label("hot"), y);
        }
        if (draw) {
            heading("care", 315, y + 5, 221);
        }
        y = paragraph(draw, label("advice"), y + 23);
        return y;
    }

    private int paragraph(boolean draw, Component line, int y) {
        for (var part : font.split(line, 212)) {
            if (draw) {
                lines.add(new Line(part, 319, y(y), 1, vertical));
            }
            y += 11;
        }
        return y + 2;
    }

    private void heading(String key, int x, int y, int width) {
        fill(x, y, x + width, y + 14, PALE);
        fill(x, y, x + 3, y + 14, RED);
        text(label(key), x + 7, y + 3, width - 10, 1);
    }

    private void group(Constituent.Kind kind, int x, int y) {
        fill(x, y, x + 142, y + 11, 0xffdfc99b);
        text(Component.translatable("create_hot_springs.analysis.kind." + kind.name().toLowerCase(Locale.ROOT)),
            x + 4, y + 1, 135, 1);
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
        int left = x + 139 - font.width(amount);
        fill(x, y + 10, x + 142, y + 11, PALE);
        text(Component.translatable("spring.create_hot_springs.constituent." + c.getSerializedName()),
            x + 3, y + 1, left - x - 6, 1);
        text(Component.literal(amount), left, y + 1, 138, 1);
    }

    private void steam(int x, int y, int s, int color) {
        for (int i = 2; i <= 10; i += 4) {
            for (int j = 0; j < 6; j++) {
                int u = x + (i + (j == 0 || j == 5 ? 1 : 0)) * s;
                fill(u, y + j*s, u + s, y + (j+1)*s, color);
            }
        }
        fill(x, y+7*s, x+2*s, y+9*s, color);
        fill(x+11*s, y+7*s, x+13*s, y+9*s, color);
        fill(x+2*s, y+9*s, x+11*s, y+10*s, color);
    }
}
