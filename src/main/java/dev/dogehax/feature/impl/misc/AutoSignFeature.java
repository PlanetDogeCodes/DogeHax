package dev.dogehax.feature.impl.misc;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.TextSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.inventory.GuiEditSign;
import net.minecraft.util.text.TextComponentString;

public class AutoSignFeature extends Feature {

    public static TextSetting line1 = new TextSetting("Line1", "DogeHax", 20);
    public static TextSetting line2 = new TextSetting("Line2", "", 20);
    public static TextSetting line3 = new TextSetting("Line3", "", 20);
    public static TextSetting line4 = new TextSetting("Line4", "", 20);
    public static BooleanSetting sneakOnly = new BooleanSetting("SneakOnly", false);

    public AutoSignFeature() {
        super("AutoSign", Category.Miscellaneous,
                "Fills signs with your text when they open");
        settings.add(line1);
        settings.add(line2);
        settings.add(line3);
        settings.add(line4);
        settings.add(sneakOnly);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) return;
        if (!(mc.currentScreen instanceof GuiEditSign)) return;

        if (sneakOnly.getSettingValue()
                && !dev.dogehax.util.UseKeyManager.physicallyDown(mc.gameSettings.keyBindSneak.getKeyCode())) {
            return; // KeyBinding state is frozen in a GUI, so isSneaking is stale in a sign screen
        }

        GuiEditSign screen = (GuiEditSign) mc.currentScreen;
        net.minecraft.tileentity.TileEntitySign sign = screen.dogehaxGetSign();
        if (sign == null) return;

        String[] lines = {
                line1.getSettingValue(), line2.getSettingValue(),
                line3.getSettingValue(), line4.getSettingValue(),
        };
        try {
            for (int i = 0; i < 4; i++) {
                String text = lines[i] == null ? "" : lines[i];
                if (mc.fontRendererObj.getStringWidth(text) > 90) {
                    text = mc.fontRendererObj.trimStringToWidth(text, 90); // the sign editor's width limit
                }
                sign.signText[i] = new TextComponentString(text);
            }
        } catch (Throwable ignored) {
            return;
        }
        sign.markDirty();
        // closing the screen sends the CPacketUpdateSign, same as Done
        mc.displayGuiScreen(null);
    }
}
