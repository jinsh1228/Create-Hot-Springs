package net.createhotsprings.client;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.registry.HSAttachments;
import net.createhotsprings.sauna.SaunaGauge;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;

/** The gauge at the left edge of the screen during a round of sauna, cold bath and rest. */
final class SaunaHud {
    private static final int LEFT = 6;
    private static final int PAD = 5;
    private static final int BAR = 92;
    private static final int THICK = 7;
    private static final int PLATE = 0xB0241A14;
    private static final int EDGE = 0xFFB98A58;
    private static final int GROOVE = 0xFF17100C;
    private static final int TEXT = 0xFFF6EAD8;
    private static final int FAINT = 0xFFCDB79A;

    private SaunaHud() { }

    static void register(RegisterGuiLayersEvent event) {
        event.registerAboveAll(CreateHotSprings.id("sauna_gauge"), SaunaHud::draw);
    }

    private static void draw(GuiGraphics graphics, DeltaTracker delta) {
        var minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.options.hideGui || minecraft.player.isSpectator()) {
            return;
        }
        var gauge = minecraft.player.getExistingData(HSAttachments.SAUNA_GAUGE).orElse(SaunaGauge.NONE);
        if (gauge.phase() == SaunaGauge.Phase.NONE) {
            return;
        }
        String key = CreateHotSprings.MOD_ID + ".sauna.gauge." + gauge.phase().name().toLowerCase(java.util.Locale.ROOT);
        var font = minecraft.font;
        var title = Component.translatable(key);
        var set = Component.translatable(CreateHotSprings.MOD_ID + ".sauna.gauge.set", gauge.set());
        boolean sauna = gauge.phase() == SaunaGauge.Phase.SAUNA;
        var note = sauna ? Component.translatable(CreateHotSprings.MOD_ID + ".sauna.gauge.air", gauge.celsius(), gauge.humidity()) : Component.translatable(key + ".hint");
        int width = Math.max(BAR, Math.max(font.width(title) + 8 + font.width(set), font.width(note)));
        int height = 2 * PAD + 2 * font.lineHeight + THICK + 5;
        int x = LEFT + PAD;
        int y = (graphics.guiHeight() - height) / 2 + PAD;
        graphics.fill(LEFT, y - PAD, x + width + PAD, y - PAD + height, PLATE);
        graphics.renderOutline(LEFT, y - PAD, width + 2 * PAD, height, EDGE);
        graphics.drawString(font, title, x, y, TEXT);
        graphics.drawString(font, set, x + width - font.width(set), y, FAINT);
        int top = y + font.lineHeight + 2;
        graphics.fill(x, top, x + width, top + THICK, GROOVE);
        int inner = width - 2;
        int filled = inner * gauge.percent() / 100;
        int[] colours = colours(gauge);
        graphics.fillGradient(x + 1, top + 1, x + 1 + filled, top + THICK - 1, colours[0], colours[1]);
        if (sauna) {
            // From the first mark on it is time for the cold bath, from the second on it is too long.
            for (int mark : new int[] {SaunaGauge.ENOUGH, SaunaGauge.WARNING}) {
                int at = x + 1 + inner * mark / 100;
                graphics.fill(at, top - 1, at + 1, top + THICK + 1, mark == SaunaGauge.ENOUGH ? 0xFFF4E2A0 : 0xFFFF6A4A);
            }
        }
        graphics.drawString(font, note, x, top + THICK + 3, FAINT);
    }

    private static int[] colours(SaunaGauge gauge) {
        return switch (gauge.phase()) {
            case COLD -> new int[] {0xFF9ADCF2, 0xFF3F8FC4};
            case REST -> new int[] {0xFFC4EFC0, 0xFF5FA874};
            default -> gauge.percent() < SaunaGauge.ENOUGH ? new int[] {0xFFE8C48A, 0xFFB98442}
                : gauge.percent() < SaunaGauge.WARNING ? new int[] {0xFFFFB35C, 0xFFD9682A} : new int[] {0xFFFF7A5A, 0xFFB8281C};
        };
    }
}
