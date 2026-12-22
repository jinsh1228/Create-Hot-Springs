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

    final boolean portrait;

    int width() {
        return portrait ? 470 : W;
    }

    int height() {
        return portrait ? 658 : H;
    }

    SpringReportLayout(Font font, SpringWaterReading reading, boolean portrait) {
        this.portrait = portrait;
        this.font = font;
        this.reading = reading;
        classification = SpringClassification.of(reading.spring());
        if (portrait) {
            analysisSheet();
        } else {
            layout();
        }
    }

    private static Component label(String key, Object... args) {
        return Component.translatable("japanese_hot_springs.report." + key, args);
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
        summary(16, "sample", Component.translatable("item.japanese_hot_springs.spring_analyzer"));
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
        return Component.translatable("japanese_hot_springs.analysis.kind." + kind.name().toLowerCase(Locale.ROOT));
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

    private static Component sheet(String key) {
        return Component.translatable("japanese_hot_springs.portrait." + key);
    }

    private void entry(int y, String key, Component value) {
        text(sheet(key), 30, y, 132, 1.28f);
        text(Component.literal(":"), 165, y, 5, 1);
        text(value, 176, y, 267, 1.28f);
    }

    private void analysisSheet() {
        var spring = reading.spring();
        centered(sheet("title"), 20, 23, 430, 1.96f);
        centered(sheet("subtitle"), 20, 44, 430, 1.23f);
        entry(62, "instrument", Component.translatable("item.japanese_hot_springs.spring_analyzer"));
        entry(78, "source", classification.name());
        entry(94, "location", Component.literal(spring.dimension().location() + "   [ " + spring.chunkX() + ", " + spring.chunkZ() + " ]"));
        text(sheet("site"), 23, 114, 420, 1.31f);
        entry(130, "temperature", Component.literal(number(spring.sourceKelvin() - 273.15) + " °C"));
        entry(145, "measured", Component.literal(number(reading.kelvin() - 273.15) + " °C"));
        entry(160, "ph", Component.literal(number(spring.ph())));
        entry(175, "liquid", classification.liquid().displayName());
        entry(190, "class", classification.temperature().displayName());
        text(sheet("analysis"), 23, 208, 420, 1.31f);
        entry(224, "tonicity", classification.tonicity().displayName());
        entry(239, "solids", Component.literal(number(classification.dissolvedSolids()) + " mg/kg"));

        text(sheet("components"), 23, 258, 421, 1.31f);
        analysisTable(22, 287, Constituent.Kind.CATION, "cations");
        analysisTable(241, 287, Constituent.Kind.ANION, "anions");
        text(sheet("free"), 23, 422, 420, 1.07f);
        analysisTable(22, 451, Constituent.Kind.UNDISSOCIATED, "undissociated");
        double gases = analysisTable(241, 451, Constituent.Kind.GAS, "gas");
        entry(515, "dry", grams(classification.dissolvedSolids()));
        entry(530, "total", grams(classification.dissolvedSolids() + gases));
        entry(545, "radon", Component.literal(number(spring.amount(Constituent.RADON)) + " Bq/kg"));
        text(sheet("quality"), 23, 566, 54, 1.13f);
        text(classification.fullName(), 78, 566, 370, 1.23f);
        text(sheet("notes"), 23, 586, 421, 1.16f);
        text(label("foot"), 23, 603, 421, 1.16f);
        text(sheet("record"), 23, 625, 358, 1.03f);
        box(392, 608, 431, 644, RED);
        box(394, 610, 429, 642, RED);
        centered(sheet("stamp"), 396, 615, 32, 1.08f);
        centered(label("seal"), 396, 629, 32, 1.08f);
    }

    private static Component grams(double mg) {
        return Component.literal(String.format(Locale.ROOT, "%.3f g/kg", mg / 1000));
    }

    // Ion shares are relative to the total charge of the same sign. Neutral
    // substances use mmol, and radioactive activity is reported separately.
    private double analysisTable(int x, int top, Constituent.Kind kind, String heading) {
        boolean ionic = kind == Constituent.Kind.CATION || kind == Constituent.Kind.ANION;
        int rows = ionic ? 8 : 2;
        int end = top + 18 + 12 * (rows + 1);
        int first = ionic ? 91 : 129;
        int second = ionic ? 131 : 169;
        text(sheet(heading), x + 2, top - 13, 204, 1.1f);
        box(x, top, x + 207, end, RULE);
        fill(x + first, top, x + first + 1, end, RULE);
        fill(x + second, top, x + second + 1, end, RULE);
        if (ionic) {
            fill(x + 169, top, x + 170, end, RULE);
            centered(Component.literal("mval%"), x + 171, top + 5, 35, .94f);
        }
        centered(sheet("name"), x + 2, top + 5, first - 4, 1);
        centered(Component.literal("mg"), x + first + 1, top + 5, 38, 1);
        centered(Component.literal(ionic ? "mval" : "mmol"), x + second + 1, top + 5, 36, .97f);
        for (int i = 0; i <= rows; i++) {
            fill(x, top + 18 + i * 12, x + 207, top + 19 + i * 12, RULE);
        }
        double mass = 0;
        double total = 0;
        for (var c : Constituent.values()) {
            if (c.kind() == kind) {
                double mg = reading.spring().amount(c);
                mass += mg;
                total += ionic ? c.milliEquivalents(mg) : mg / c.molarMass();
            }
        }
        int y = top + 20;
        for (var c : Constituent.values()) {
            if (c.kind() != kind) {
                continue;
            }
            double mg = reading.spring().amount(c);
            double amount = ionic ? c.milliEquivalents(mg) : mg / c.molarMass();
            var name = Component.translatable("spring.japanese_hot_springs.constituent." + c.getSerializedName());
            if (font.width(name) > first - 6) {
                name = Component.translatable("japanese_hot_springs.report.mineral." + c.getSerializedName());
            }
            text(name, x + 3, y, first - 6, 1.06f);
            cell(x + second, y, mg);
            cell(x + second + 38, y, amount);
            if (ionic) {
                cell(x + 207, y, total > 0 ? 100 * amount / total : 0);
            }
            y += 12;
        }
        text(sheet("sum"), x + 3, end - 10, first - 6, 1.02f);
        cell(x + second, end - 10, mass);
        cell(x + second + 38, end - 10, total);
        if (ionic) {
            cell(x + 207, end - 10, total > 0 ? 100 : 0);
        }
        return mass;
    }

    private void cell(int right, int top, double value) {
        String digits = value == 0 ? "–" : value < .01 ? "<0.01" : number(value);
        int width = Math.min(33, font.width(digits));
        text(Component.literal(digits), right - 2 - width, top, width, 1);
    }
}
