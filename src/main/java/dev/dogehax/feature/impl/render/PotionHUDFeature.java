package dev.dogehax.feature.impl.render;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.potion.PotionEffect;

public class PotionHUDFeature extends Feature {

    public static DoubleSetting posX = new DoubleSetting("X", 4, 0, 2000, 1);
    public static DoubleSetting posY = new DoubleSetting("Y", 330, 0, 2000, 1);
    public static BooleanSetting showAmplifier = new BooleanSetting("Amplifier", true);
    public static BooleanSetting showDuration = new BooleanSetting("Duration", true);

    public PotionHUDFeature() {
        super("PotionHUD", Category.Render, "Lists your active potion effects with a live countdown");
        settings.add(posX);
        settings.add(posY);
        settings.add(showAmplifier);
        settings.add(showDuration);
    }

    @Override
    public void onRender2D() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.fontRendererObj == null) return;
        if (mc.currentScreen != null) return;
        if (mc.player.getActivePotionEffects().isEmpty()) return;

        int x = posX.getSettingValue().intValue();
        int y = posY.getSettingValue().intValue();

        for (PotionEffect effect : mc.player.getActivePotionEffects()) {
            try {
                drawEffect(mc, effect, x, y);
            } catch (Throwable ignored) {
            }
            y += 14;
        }
    }

    private static void drawEffect(Minecraft mc, PotionEffect effect, int x, int y) {
        String name = effectName(effect);

        if (showAmplifier.getSettingValue() && effect.getAmplifier() > 0) {
            name = name + " " + roman(effect.getAmplifier() + 1);
        }

        String duration = "";
        if (showDuration.getSettingValue()) {
            duration = effect.getIsPotionDurationMax() ? "inf" : clock(effect.getDuration());
        }

        int accent = 0xFF << 24 | (0x00FFFFFF & dev.dogehax.feature.impl.core.ClickGuiFeature
                .enabledColor.getSettingValue());
        int textW = mc.fontRendererObj.getStringWidth(name);
        int durW = duration.isEmpty() ? 0 : mc.fontRendererObj.getStringWidth(duration) + 4;
        int w = 3 + textW + durW + 3;

        Gui.drawRect(x, y, x + w, y + 12, 0x90101418);
        Gui.drawRect(x, y, x + 2, y + 12, accent);
        mc.fontRendererObj.drawStringWithShadow(name, x + 4, y + 2, 0xFFE8E8E8);
        if (!duration.isEmpty()) {
            // red for the last 10 seconds (200 ticks)
            boolean critical = !effect.getIsPotionDurationMax() && effect.getDuration() < 200;
            mc.fontRendererObj.drawStringWithShadow(duration, x + 4 + textW + 4, y + 2,
                    critical ? 0xFFFF6666 : 0xFFF2C64F);
        }
    }

    // I18n.format is a full resource lookup, so names are cached per potion key
    private static final java.util.HashMap<String, String> NAME_CACHE = new java.util.HashMap<>();

    private static String cachedLang = "";

    private static String effectName(PotionEffect effect) {
        // names are cached per language, so a switch in the options menu shows up right away
        String lang;
        try {
            lang = Minecraft.getMinecraft().getLanguageManager().getCurrentLanguage().getLanguageCode();
        } catch (Throwable t) {
            lang = "";
        }
        if (!lang.equals(cachedLang)) {
            cachedLang = lang;
            NAME_CACHE.clear();
        }
        String key = effect.getPotion().getName();
        String hit = NAME_CACHE.get(key);
        if (hit != null) return hit;
        String name = null;
        try {
            String localized = net.minecraft.client.resources.I18n.format(key);
            if (localized != null && !localized.equals(key)) name = localized;
        } catch (Throwable ignored) {
        }
        if (name == null) {
            name = key != null && key.startsWith("effect.") ? key.substring(7)
                    : key == null ? "Effect" : key;
        }
        if (NAME_CACHE.size() < 64) NAME_CACHE.put(key, name);
        return name;
    }

    private static String clock(int ticks) {
        int seconds = ticks / 20;
        int m = seconds / 60;
        int s = seconds % 60;
        return m + ":" + (s < 10 ? "0" : "") + s;
    }

    private static final String[] ROMAN =
            {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};

    private static String roman(int n) {
        return n >= 0 && n < ROMAN.length ? ROMAN[n] : String.valueOf(n);
    }
}
