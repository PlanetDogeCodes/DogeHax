package dev.dogehax.feature.impl.render;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.ModeSetting;
import net.minecraft.client.Minecraft;

public class NameProtectFeature extends Feature {

    public enum Style { You, Stars, Blank }

    public static ModeSetting<Style> style = new ModeSetting<>("Style", Style.You);

    // called from every patched render path
    public static String filter(String text) {
        if (text == null) return null;
        if (INSTANCE == null || !INSTANCE.isEnabled()) return text;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) return text;
        String name = mc.player.getName();
        if (name == null || name.isEmpty()) return text;
        String replacement;
        switch (style.getSettingValue()) {
            case Stars:
                replacement = "***";
                break;
            case Blank:
                replacement = "";
                break;
            case You:
            default:
                replacement = "You";
                break;
        }
        if (!text.contains(name)) return text;
        return text.replace(name, replacement);
    }

    private static NameProtectFeature INSTANCE;

    public NameProtectFeature() {
        super("NameProtect", Category.Render, "Hides your name in chat, the tab list and the scoreboard");
        INSTANCE = this;
        settings.add(style);
    }
}
