package net.createhotsprings.client;

import java.util.Locale;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

import net.createhotsprings.item.SpringWaterReading;
import net.createhotsprings.spring.Constituent;
import net.createhotsprings.spring.SpringClassification;
import net.createhotsprings.spring.SpringType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.network.chat.Component;

/** Measured and wrapped only when a sample or the client language changes. */
final class SpringReportLayout {
    static final int W = 760, H = 420;
    private static final int RED = 0xff8a3527;
    private static final int RULE = 0xff88603b, GOLD = 0xffc99b52;
    record Rule(int x, float y, int endX, float endY, int color) { }
    record Line(FormattedCharSequence value, int x, float y, float scaleX, float scaleY) { }
    final List<Rule> rules = new ArrayList<>();
    final List<Line> lines = new ArrayList<>();
    private final SpringWaterReading reading;
    private final SpringClassification classification;
    private final Font font;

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

    private void fill(int x, int top, int endX, int bottom, int color) {
        rules.add(new Rule(x, top, endX, bottom, color));
    }

    private void text(Component line, int x, int top, int max, float scale) {
        float s = Math.min(scale, max / (float) Math.max(1, font.width(line)));
        lines.add(new Line(line.getVisualOrderText(), x, top, s, Math.max(1.1f, scale * 1.10f)));
    }

    private void centered(Component line, int x, int top, int width, float scale) {
        int span = Math.min(width, Math.round(font.width(line) * scale));
        text(line, x + (width - span) / 2, top, width, scale);
    }

    private void box(int x, int y, int right, int bottom, int color) {
        fill(x, y, right, y + 1, color);
        fill(x, bottom, right, bottom + 1, color);
        fill(x, y, x + 1, bottom, color);
        fill(right, y, right + 1, bottom + 1, color);
    }

    private void layout() {
        var spring = reading.spring();
        box(9, 9, 750, 410, GOLD);
        for (int x : new int[]{12, 739}) {
            for (int y : new int[]{12, 399}) {
                box(x, y, x + 8, y + 8, GOLD);
                fill(x + 3, y + 3, x + 6, y + 6, GOLD);
            }
        }
        centered(label("title").copy().withStyle(net.minecraft.ChatFormatting.BOLD), 27, 23, 478, 2.85f);
        box(524, 16, 735, 58, RULE);
        fill(626, 16, 627, 58, RULE);
        summary(16, "sample", Component.translatable("item.create_hot_springs.spring_analyzer"));
        summary(30, "class", classification.temperature().displayName());
        summary(44, "measured", Component.literal(number(reading.kelvin() - 273.15) + " °C"));
        fill(21, 62, 739, 63, RULE);
        fill(348, 62, 349, 401, RULE);
        fill(351, 62, 352, 401, RULE);

        field(23, 76, 319, "source", classification.name());
        field(23, 94, 319, "origin", Component.literal(spring.chunkX() + " / " + spring.chunkZ()));
        field(23, 112, 319, "quality", classification.fullName());
        text(label("sampleData"), 23, 132, 318, 1.13f);
        field(27, 150, 148, "temp", Component.literal(number(spring.sourceKelvin() - 273.15) + " °C"));
        field(182, 150, 160, "ph", Component.literal(number(spring.ph())));
        field(27, 167, 148, "liquid", classification.liquid().displayName());
        field(182, 167, 160, "tonicity", classification.tonicity().displayName());
        text(label("composition"), 23, 189, 318, 1.13f);
        field(27, 206, 315, "solids", Component.literal(number(classification.dissolvedSolids()) + " mg/kg"));
        minerals();
        text(label("foot"), 23, 369, 316, 1);
        text(label("instrument"), 23, 388, 310, 1);
        guide();
    }

    private void summary(int y, String key, Component value) {
        fill(524, y, 735, y + 1, RULE);
        centered(label(key), 526, y + 3, 98, 1);
        centered(value, 629, y + 3, 104, 1);
    }

    private void field(int x, int y, int width, String key, Component value) {
        int start = x + Math.min(width / 2, Math.round(font.width(label(key)) * 1.12f) + 8);
        text(label(key), x, y, start - x - 4, 1.12f);
        text(value, start + 2, y, x + width - start - 4, 1.13f);
        fill(start, y + 11, x + width, y + 12, RULE);
    }

    private void minerals() {
        box(23, 223, 341, 361, RULE);
        fill(129, 223, 130, 348, RULE);
        fill(235, 223, 236, 361, RULE);
        fill(23, 237, 341, 238, RULE);
        fill(23, 348, 341, 349, RULE);
        ions(23, Constituent.Kind.CATION, "positive");
        ions(129, Constituent.Kind.ANION, "negative");
        centered(label("free"), 236, 226, 104, 1);
        int top = 241;
        for (var kind : List.of(Constituent.Kind.UNDISSOCIATED, Constituent.Kind.GAS)) {
            centered(kindName(kind), 237, top, 102, .92f);
            int y = top + 14;
            for (var c : Constituent.values()) {
                if (c.kind() == kind) {
                    row(235, y, c);
                    y += 15;
                }
            }
            top += 52;
        }
        text(label("units"), 26, 351, 205, .94f);
        row(235, 351, Constituent.RADON);
    }

    private Component kindName(Constituent.Kind kind) {
        return Component.translatable("create_hot_springs.analysis.kind." + kind.name().toLowerCase(Locale.ROOT));
    }

    private void ions(int x, Constituent.Kind kind, String total) {
        centered(kindName(kind), x + 2, 226, 102, 1);
        int y = 240;
        double sum = 0;
        for (var c : Constituent.values()) {
            if (c.kind() == kind) {
                row(x, y, c);
                sum += reading.spring().amount(c);
                y += kind == Constituent.Kind.CATION ? 12 : 16;
            }
        }
        text(label(total), x + 3, 337, 60, .94f);
        amount(x, 337, number(sum));
    }

    private void row(int x, int y, Constituent c) {
        float value = reading.spring().amount(c);
        var name = label("mineral." + c.getSerializedName());
        text(name, x + 3, y, 64, 1.02f);
        amount(x, y, value == 0 ? "–" : value < .01 ? "<0.01" : number(value));
    }

    private void amount(int x, int y, String value) {
        centered(Component.literal(value), x + 68, y, 36, .96f);
        fill(x + 68, y + 9, x + 104, y + 10, RULE);
    }

    private void guide() {
        centered(label("contra"), 354, 67, 153, 1.32f);
        centered(label("benefits"), 514, 67, 221, 1.32f);
        fill(510, 62, 511, 158, RULE);
        fill(352, 81, 739, 82, RULE);
        var risks = new ArrayList<Component>();
        risks.add(label("risk"));
        risks.add(label("spoiled"));
        risks.add(label("overheat"));
        if (reading.kelvin() >= 317.15) {
            risks.add(label("hot"));
        }
        column(risks, 358, 86, 146, 69);
        var effects = new ArrayList<Component>();
        effects.add(label(classification.therapeutic() ? "general" : "none"));
        for (var type : SpringType.values()) {
            if (classification.types().contains(type)) {
                effects.add(label("effect." + type.id()));
            }
        }
        if (classification.hydrogenSulfideType()) {
            effects.add(label("sulfide"));
        }
        column(effects, 517, 86, 214, 69);
        band("care", 158);
        column(List.of(label("advice"), label("soak"), label("exit")), 358, 182, 181, 92);
        column(List.of(label("heat"), label("clean"), label("check")), 551, 182, 182, 92);
        text(label("notice"), 358, 279, 374, 1);
        band("factors", 294);
        fill(497, 313, 498, 383, RULE);
        int y = 316;
        for (String key : List.of("dilute", "warm", "filter", "herbs", "chlorine")) {
            text(label(key), 358, y, 136, 1.11f);
            text(label(key + "Info"), 504, y, 229, 1.1f);
            fill(352, y + 11, 739, y + 12, RULE);
            y += 14;
        }
        centered(label("issuer"), 360, 390, 320, 1.18f);
        box(687, 386, 718, 403, RED);
        centered(label("seal"), 689, 390, 27, 1.1f);
    }

    private void band(String key, int y) {
        fill(352, y, 739, y + 1, RULE);
        centered(label(key), 354, y + 4, 381, 1.36f);
        fill(352, y + 19, 739, y + 20, RULE);
    }

    // Fit translated text and mixed springs without spilling into the next section.
    private void column(List<Component> entries, int x, int top, int width, int height) {
        var wrapped = new ArrayList<List<FormattedCharSequence>>();
        int count = 0;
        for (var entry : entries) {
            var parts = font.split(entry, (int) (width / 1.09f));
            count += parts.size();
            wrapped.add(parts);
        }
        float spacing = Math.min(14, (float) height / (count + .25f * (entries.size() - 1)));
        float y = top;
        for (var parts : wrapped) {
            for (var line : parts) {
                lines.add(new Line(line, x, y, 1.09f, Math.min(1.35f, spacing / 9.5f)));
                y += spacing;
            }
            y += spacing * .25f;
        }
    }
}
