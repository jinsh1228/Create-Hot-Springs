package net.createhotsprings.client;

import java.util.Locale;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

import net.createhotsprings.item.SpringWaterReading;
import net.createhotsprings.spring.Constituent;
import net.createhotsprings.spring.SpringClassification;
import net.createhotsprings.spring.SpringType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Enlarged copy of the framed report. All numbers come from the stored sample. */
public final class SpringReportScreen extends Screen {
    private static final int W = 552, H = 314;
    private static final int PAPER = 0xfff6e8c4, INK = 0xff332b23, RED = 0xff8a3527;
    private static final int RULE = 0xffa58a5b, PALE = 0xffead7ab;
    private final BlockState pattern;
    private final SpringWaterReading reading;
    private final SpringClassification classification;

    private SpringReportScreen(SpringWaterReading reading, BlockState pattern) {
        super(label("title"));
        this.reading = reading;
        this.pattern = pattern;
        classification = SpringClassification.of(reading.spring());
    }

    public static void open(SpringWaterReading reading, BlockState pattern) {
        Minecraft.getInstance().setScreen(new SpringReportScreen(reading, pattern));
    }

    static Component label(String key, Object... args) {
        return Component.translatable("create_hot_springs.report." + key, args);
    }

    static TextureAtlasSprite sprite(BlockState pattern) {
        return Minecraft.getInstance().getBlockRenderer().getBlockModelShaper().getParticleIcon(pattern);
    }

    static String number(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        var pose = g.pose();
        pose.pushPose();
        float scale = Math.min((width - 12f) / W, (height - 12f) / H);
        pose.translate((width - W * scale) / 2, (height - H * scale) / 2, 0);
        pose.scale(scale, scale, 1);
        g.fill(3, 4, W + 3, H + 4, 0x77000000);
        g.fill(0, 0, W, H, 0xff603b22);
        g.fill(2, 2, W - 2, H - 2, 0xffc1975a);
        if (pattern.isAir()) {
            g.fill(4, 4, W - 4, H - 4, PAPER);
        } else {
            var tile = sprite(pattern);
            g.blit(4, 4, 0, W / 2 - 4, H - 8, tile);
            g.blit(W / 2, 4, 0, W / 2 - 4, H - 8, tile);
            g.fill(10, 10, W - 10, H - 10, 0xb8fff4d9);
        }
        g.renderOutline(8, 8, W - 16, H - 16, RULE);
        for (int x : new int[]{10, W - 17}) {
            for (int y : new int[]{10, H - 17}) {
                g.renderOutline(x, y, 7, 7, RULE);
                g.fill(x+2, y+2, x+5, y+5, RULE);
            }
        }
        steam(g, 22, 16, 2, RED);
        text(g, title, 55, 20, 317, 1.6f, INK);
        var spring = reading.spring();
        text(g, label("origin", spring.chunkX(), spring.chunkZ()), 380, 14, 150, 1, INK);
        text(g, label("measured", number(reading.kelvin() - 273.15)), 380, 27, 150, 1, RED);
        g.fill(16, 41, W-16, 43, INK);
        g.fill(308, 48, 309, 289, RULE);
        heading(g, "source", 16, 48, 286);
        text(g, classification.fullName(), 19, 66, 279, 1.1f, INK);
        text(g, label("temp", number(spring.sourceKelvin() - 273.15)), 19, 82, 123, 1, INK);
        text(g, Component.literal("pH  " + number(spring.ph())), 164, 82, 128, 1, INK);
        text(g, label("solids", number(classification.dissolvedSolids())), 19, 96, 278, 1, INK);
        heading(g, "composition", 16, 110, 286);
        group(g, Constituent.Kind.CATION, 16, 127);
        group(g, Constituent.Kind.ANION, 160, 127);
        group(g, Constituent.Kind.UNDISSOCIATED, 16, 239);
        group(g, Constituent.Kind.GAS, 160, 239);
        row(g, Constituent.RADON, 16, 276, " Bq");
        g.fill(158, 127, 159, 288, RULE);
        pose.pushPose();
        pose.translate(0, 48, 0);
        pose.scale(1, guideScale, 1);
        pose.translate(0, -48, 0);
        guide(g);
        pose.popPose();
        g.fill(17, 290, W-17, 291, RULE);
        text(g, label("foot"), 22, 294, 473, 1, INK);
        g.renderOutline(501, 287, 28, 16, RED);
        g.fill(502, 288, 528, 302, PAPER);
        text(g, label("seal"), 505, 291, 21, 1, RED);
        pose.popPose();
    }

    private float guideScale;

    @Override
    protected void init() {
        // Measure translated lines once so even mixed springs fit above the footer.
        guideScale = Math.min(1f, 238f / (guide(null) - 48));
    }

    private int guide(GuiGraphics g) {
        if (g != null) heading(g, "benefits", 315, 48, 221);
        int y = paragraph(g, label(classification.therapeutic() ? "general" : "none"), 66);
        for (var type : SpringType.values()) {
            if (classification.types().contains(type)) {
                y = paragraph(g, label("effect." + type.id()), y);
            }
        }
        if (classification.hydrogenSulfideType()) {
            y = paragraph(g, label("sulfide"), y);
        }
        y = Math.max(123, y + 4);
        if (g != null) heading(g, "contra", 315, y, 221);
        y = paragraph(g, label("risk"), y + 18);
        if (reading.kelvin() >= 317.15) {
            y = paragraph(g, label("hot"), y);
        }
        if (g != null) heading(g, "care", 315, y + 5, 221);
        y = paragraph(g, label("advice"), y + 23);
        return y;
    }

    private int paragraph(GuiGraphics g, Component line, int y) {
        for (var part : font.split(line, 212)) {
            if (g != null) g.drawString(font, part, 319, y, INK, false);
            y += 11;
        }
        return y + 2;
    }

    private void heading(GuiGraphics g, String key, int x, int y, int width) {
        g.fill(x, y, x + width, y + 14, PALE);
        g.fill(x, y, x + 3, y + 14, RED);
        text(g, label(key), x + 7, y + 3, width - 10, 1, RED);
    }

    private void group(GuiGraphics g, Constituent.Kind kind, int x, int y) {
        g.fill(x, y, x + 142, y + 11, 0xffdfc99b);
        text(g, Component.translatable("create_hot_springs.analysis.kind." + kind.name().toLowerCase(Locale.ROOT)),
            x + 4, y + 1, 135, 1, INK);
        for (var c : Constituent.values()) {
            if (c.kind() == kind) {
                y += 12;
                row(g, c, x, y, "");
            }
        }
    }

    private void row(GuiGraphics g, Constituent c, int x, int y, String unit) {
        float value = reading.spring().amount(c);
        String amount = value == 0 ? "–" : (value < .01 ? "<0.01" : number(value)) + unit;
        int left = x + 139 - font.width(amount);
        g.fill(x, y + 10, x + 142, y + 11, PALE);
        text(g, Component.translatable("spring.create_hot_springs.constituent." + c.getSerializedName()),
            x + 3, y + 1, left - x - 6, 1, INK);
        g.drawString(font, amount, left, y + 1, INK, false);
    }

    private void text(GuiGraphics g, Component line, int x, int y, int max, float scale, int color) {
        float s = Math.min(scale, max / (float) Math.max(1, font.width(line)));
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(s, s, 1);
        g.drawString(font, line, 0, 0, color, false);
        g.pose().popPose();
    }

    private static void steam(GuiGraphics g, int x, int y, int s, int color) {
        for (int i = 2; i <= 10; i += 4) {
            for (int j = 0; j < 6; j++) {
                int u = x + (i + (j == 0 || j == 5 ? 1 : 0)) * s;
                g.fill(u, y + j*s, u + s, y + (j+1)*s, color);
            }
        }
        g.fill(x, y+7*s, x+2*s, y+9*s, color);
        g.fill(x+11*s, y+7*s, x+13*s, y+9*s, color);
        g.fill(x+2*s, y+9*s, x+11*s, y+10*s, color);
    }
}
