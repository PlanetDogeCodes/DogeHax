package dev.dogehax.feature.impl.player;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.ModeSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.gui.GuiScreenBook;

public class InvMoveFeature extends Feature {

    public enum Mode { Off, Containers, All }

    public static ModeSetting<Mode> mode = new ModeSetting<>("Mode", Mode.Containers);

    public static boolean movementOverride() {
        if (INSTANCE == null || !INSTANCE.isEnabled()) return false;
        Mode m = mode.getSettingValue();
        if (m == Mode.Off) return false;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.currentScreen == null) return false;
        if (mc.currentScreen instanceof GuiChat || mc.currentScreen instanceof GuiScreenBook) {
            return false;
        }
        if (m == Mode.Containers) {
            return mc.currentScreen instanceof GuiContainer;
        }
        return true;
    }

    private static InvMoveFeature INSTANCE;

    public InvMoveFeature() {
        super("InvMove", Category.Player, "Lets you move around while a GUI is open");
        INSTANCE = this;
        settings.add(mode);
    }
}
