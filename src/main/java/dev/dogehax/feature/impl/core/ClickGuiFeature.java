package dev.dogehax.feature.impl.core;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.gui.ClickGuiScreen;
import dev.dogehax.settings.impl.ColorSetting;
import net.lax1dude.eaglercraft.Keyboard;
import net.minecraft.client.Minecraft;

public class ClickGuiFeature extends Feature {

    public static final int DOGE_YELLOW = 0xFFF2C64F;

    public static ColorSetting enabledColor = new ColorSetting("Main", DOGE_YELLOW);
    public static ColorSetting backgroundColor = new ColorSetting("Background", 0x90000000);
    public static ColorSetting textColor = new ColorSetting("Text", -1);
    public static ColorSetting secondTextColor = new ColorSetting("SecondText", 0xFF999999);

    @Override
    public boolean visible() {
        return false;
    }

    public ClickGuiFeature() {
        super("ClickGui", Category.Core, "GUI to interact with the client's features");
        bind.setKeyCode(Keyboard.KEY_RSHIFT);
        settings.add(enabledColor);
    }

    @Override
    public void onEnable() {
        super.onEnable();
        Minecraft.getMinecraft().displayGuiScreen(new ClickGuiScreen());
    }

    @Override
    public void onDisable() {
        super.onDisable();
        Minecraft.getMinecraft().displayGuiScreen(null);
    }

    // set by ";gui" while the chat screen is still open; consumed on a later tick, once chat has closed
    private static volatile boolean pendingOpen;

    public static void requestOpen() {
        pendingOpen = true;
    }

    public static void consumePendingOpen() {
        if (!pendingOpen) {
            return;
        }
        pendingOpen = false;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc != null && mc.currentScreen == null && mc.player != null) {
            ClickGuiFeature gui = dev.dogehax.DogeHax.featureManager == null
                            ? null : dev.dogehax.DogeHax.featureManager.getFeature(ClickGuiFeature.class);
            if (gui != null && !gui.isEnabled()) {
                gui.toggle();
            }
        }
    }

    // no onDisable here: it would close whatever screen replaced the gui
    public static void syncClosed() {
        try {
            ClickGuiFeature feature = (ClickGuiFeature) dev.dogehax.DogeHax.featureManager
                            .getFeature(ClickGuiFeature.class);
            if (feature != null && feature.isEnabled()) {
                feature.silentlyDisable();
            }
        } catch (Throwable ignored) {
        }
    }
}
