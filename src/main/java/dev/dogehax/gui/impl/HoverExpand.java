package dev.dogehax.gui.impl;

import dev.dogehax.feature.impl.core.ClickGuiFeature;
import dev.dogehax.gui.api.Component;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;

public final class HoverExpand {

    private static final long HOVER_DELAY_MS = 500L;

    private static final class Offer {
        final int x, y, w, trimBudget;
        final String label;
        final String value;
        final int textWidth;

        Offer(int x, int y, int w, int trimBudget, String label, String value) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.trimBudget = trimBudget;
            this.label = label;
            this.value = value;
            FontRenderer font = Minecraft.getMinecraft().fontRendererObj;
            int width = font.getStringWidth(label);
            if (value != null && !value.isEmpty()) {
                width += 4 + font.getStringWidth(value);
            }
            this.textWidth = width;
        }
    }

    private static Object current;
    private static long since;
    private static Object offeredThisFrame;
    private static Offer offer;
    private static int designWidth = 1280, designHeight = 720;

    private HoverExpand() {
    }

    public static void beginFrame() {
        offeredThisFrame = null;
    }

    public static void setBounds(int width, int height) {
        designWidth = Math.max(1, width);
        designHeight = Math.max(1, height);
    }

    public static void reset() {
        current = null;
        since = 0L;
        offeredThisFrame = null;
        offer = null;
    }

    // trimBudget is the width the row's own renderer trims to; the expansion only fires when the text is wider
    public static void offer(Object row, int x, int y, int w, int trimBudget,
            String label, String value) {
        if (row == null || label == null) return;
        long now = Minecraft.getSystemTime();
        if (current != row) {
            current = row;
            since = now;
        }
        offeredThisFrame = row;
        offer = new Offer(x, y, w, trimBudget, label, value);
    }

    // called last in ClickGuiScreen.drawScreen, outside every clip, so nothing draws over it
    public static void renderOverlay() {
        if (current == null || offer == null || offeredThisFrame != current) {
            current = null;
            offer = null;
            return;
        }
        if (Minecraft.getSystemTime() - since < HOVER_DELAY_MS) return;

        Minecraft mc = Minecraft.getMinecraft();
        FontRenderer font = mc.fontRendererObj;
        if (font == null) return;

        if (offer.textWidth <= offer.trimBudget) return;

        int needed = offer.textWidth + 11; // left pad 5, right pad 5, border slack
        int expW = Math.min(needed, designWidth - 2 - offer.x);
        if (expW <= offer.w) return;
        int x = Math.max(2, offer.x);
        if (x + expW > designWidth - 2) {
            x = Math.max(2, designWidth - 2 - expW);
        }
        int y = offer.y;

        int bg = (ClickGuiFeature.backgroundColor.getSettingValue() & 0x00FFFFFF) | 0xF2000000;
        int border = ClickGuiFeature.enabledColor.getSettingValue();
        int h = Component.Height;

        Rounded.rect(x, y, x + expW, y + h, Rounded.PANEL, border);
        Rounded.rect(x + 1, y + 1, x + expW - 1, y + h - 1, Rounded.PANEL - 1, bg);

        String label = font.trimStringToWidth(offer.label, expW - 10);
        font.drawStringWithShadow(label, x + 5, y + 2,
                ClickGuiFeature.textColor.getSettingValue());
        if (offer.value != null && !offer.value.isEmpty()) {
            int room = expW - 10 - font.getStringWidth(label) - 4;
            if (room > 8) {
                String value = font.trimStringToWidth(offer.value, room);
                font.drawStringWithShadow(value, x + 5 + font.getStringWidth(label) + 4,
                        y + 2, ClickGuiFeature.secondTextColor.getSettingValue());
            }
        }
    }
}
