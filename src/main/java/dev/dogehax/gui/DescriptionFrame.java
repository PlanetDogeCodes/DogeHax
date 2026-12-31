package dev.dogehax.gui;

import dev.dogehax.feature.Feature;
import dev.dogehax.feature.impl.core.ClickGuiFeature;
import dev.dogehax.gui.api.Component;
import net.minecraft.client.Minecraft;
import dev.dogehax.gui.impl.Rounded;
import net.minecraft.client.gui.FontRenderer;

import java.util.Collections;
import java.util.List;

public class DescriptionFrame {

    public static Feature hovered;

    private int x, y, dragX, dragY;
    private final int width;
    private boolean dragging;

    private List<String> wrappedLines = Collections.emptyList();
    private dev.dogehax.feature.Feature wrappedFor;
    private float horizontal;
    private long last;

    public DescriptionFrame(int x, int y, int width) {
        this.x = x;
        this.y = y;
        this.width = width;
    }

    public void reposition(int newX, int newY) {
        if (!dragging) {
            this.x = newX;
            this.y = newY;
        }
    }

    public int bottom() {
        return y + Component.Height + Math.round(horizontal);
    }

    public void render(int mouseX, int mouseY) {
        if (!dev.dogehax.feature.impl.misc.ColorConfigFeature.tooltips.getSettingValue()) {
            return;
        }
        if (dragging) {
            x = mouseX - dragX;
            y = mouseY - dragY;
            try {
                net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
                if (mc != null && mc.currentScreen != null) {
                    float sc = dev.dogehax.gui.api.Component.uiScale;
                    if (!(sc > 0f) || Float.isNaN(sc)) sc = 1f;
                    int designW = (int) Math.ceil(mc.currentScreen.width / sc);
                    if (x < 12 - width) x = 12 - width;
                    if (x > designW - 12) x = designW - 12;
                    if (y < 0) y = 0;
                }
            } catch (Throwable ignored) {
            }
        }

        FontRenderer font = Minecraft.getMinecraft().fontRendererObj;
        int textColor = ClickGuiFeature.textColor.getSettingValue();
        int target = 0;

        if (hovered != null && hovered.description != null && !hovered.description.isEmpty()) {
            if (wrappedFor != hovered) {
                wrappedFor = hovered;
                wrappedLines = font.listFormattedStringToWidth(hovered.description, width - 6);
            }
            target = wrappedLines.size() * font.FONT_HEIGHT + 4;
        } else if (wrappedFor != null) {
            wrappedFor = null;
            wrappedLines = Collections.emptyList();
        }

        long now = System.currentTimeMillis();
        horizontal += (target - horizontal) * Math.min(1f, (now - last) / 50f);
        last = now;
        int top = y + Component.Height;
        int h = Math.round(horizontal);
        if (h > 0) {
            Rounded.bottomRect(x, top, x + width, top + h, Rounded.PANEL,
                    ClickGuiFeature.backgroundColor.getSettingValue());
        }
        if (h > 0) {
            Rounded.topRect(x, y, x + width, top, Rounded.PANEL,
                    dev.dogehax.feature.impl.misc.ColorConfigFeature.headerColor.getSettingValue());
        } else {
            Rounded.rect(x, y, x + width, top, Rounded.PANEL,
                    dev.dogehax.feature.impl.misc.ColorConfigFeature.headerColor.getSettingValue());
        }
        font.drawStringWithShadow("Description", x + 2, y + 2, textColor);
        Component.pushClip(x, top, width, h);
        try {
            for (int i = 0; i < wrappedLines.size(); i++) {
                font.drawStringWithShadow(wrappedLines.get(i), x + 2, top + 1 + i * font.FONT_HEIGHT, textColor);
            }
        } finally {
            Component.popClip();
        }
    }

    public boolean mouseClicked(int mouseX, int mouseY, int button) {
        dragging = button == 0 && mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + Component.Height;
        if (dragging) {
            dragX = mouseX - x;
            dragY = mouseY - y;
        }
        return dragging;
    }

    public void mouseReleased(int button) {
        if (button == 0) dragging = false;
    }
}
