package dev.dogehax.feature.impl.render;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;

public class KeystrokesFeature extends Feature {

    public static DoubleSetting posX = new DoubleSetting("X", 2, 0, 2000, 1);
    public static DoubleSetting posY = new DoubleSetting("Y", 232, 0, 2000, 1);
    public static BooleanSetting showMouse = new BooleanSetting("ShowMouse", true);
    public static BooleanSetting showSpace = new BooleanSetting("ShowSpace", true);
    public static BooleanSetting showSneak = new BooleanSetting("ShowSneak", true);

    private static final int KEY = 22;

    public KeystrokesFeature() {
        super("Keystrokes", Category.Render, "Shows which keys you are pressing, live on your screen");
        settings.add(posX);
        settings.add(posY);
        settings.add(showMouse);
        settings.add(showSpace);
        settings.add(showSneak);
    }

    @Override
    public void onRender2D() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.fontRendererObj == null) return;
        if (mc.currentScreen != null) return;

        int x = posX.getSettingValue().intValue();
        int y = posY.getSettingValue().intValue();

        key(mc, x + KEY + 1, y, "W", mc.gameSettings.keyBindForward.isKeyDown());
        key(mc, x, y + KEY + 1, "A", mc.gameSettings.keyBindLeft.isKeyDown());
        key(mc, x + KEY + 1, y + KEY + 1, "S", mc.gameSettings.keyBindBack.isKeyDown());
        key(mc, x + (KEY + 1) * 2, y + KEY + 1, "D", mc.gameSettings.keyBindRight.isKeyDown());
        int rowY = y + (KEY + 1) * 2;

        if (showSpace.getSettingValue()) {
            wide(mc, x, rowY, (KEY + 1) * 3 - 1, 12, "Space",
                    mc.gameSettings.keyBindJump.isKeyDown());
            rowY += 13;
        }
        if (showSneak.getSettingValue()) {
            wide(mc, x, rowY, (KEY + 1) * 3 - 1, 12, "Sneak",
                    mc.gameSettings.keyBindSneak.isKeyDown());
            rowY += 13;
        }
        if (showMouse.getSettingValue()) {
            int halfW = ((KEY + 1) * 3 - 2) / 2;
            wide(mc, x, rowY, halfW, 14, "LMB", mc.gameSettings.keyBindAttack.isKeyDown());
            wide(mc, x + halfW + 1, rowY, halfW, 14, "RMB", mc.gameSettings.keyBindUseItem.isKeyDown());
        }
    }

    private static void key(Minecraft mc, int x, int y, String label, boolean down) {
        box(x, y, x + KEY, y + KEY, down);
        label(mc, label, x + KEY / 2 + 1, y + (KEY - 8) / 2, down);
    }

    private static void wide(Minecraft mc, int x, int y, int w, int h, String label, boolean down) {
        box(x, y, x + w, y + h, down);
        label(mc, label, x + w / 2, y + (h - 8) / 2, down);
    }

    private static void box(int x1, int y1, int x2, int y2, boolean down) {
        Gui.drawRect(x1, y1, x2, y2, down
                ? (0x66FFFFFF & dev.dogehax.feature.impl.core.ClickGuiFeature.enabledColor.getSettingValue())
                : 0x90101418);
        Gui.drawRect(x1, y2, x2, y2 + 1, 0x50000000);
    }

    private static void label(Minecraft mc, String text, int cx, int cy, boolean down) {
        int w = mc.fontRendererObj.getStringWidth(text);
        mc.fontRendererObj.drawStringWithShadow(text, cx - w / 2F, cy, down ? 0xFFFFFFFF : 0xFFC8C8C8);
    }
}
