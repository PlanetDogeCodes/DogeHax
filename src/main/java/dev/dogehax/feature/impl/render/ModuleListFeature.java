package dev.dogehax.feature.impl.render;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.ColorSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.settings.impl.ModeSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;

import java.util.ArrayList;
import java.util.Comparator;

public class ModuleListFeature extends Feature {

    public static ColorSetting textColor = new ColorSetting("Text", 0xFFFFFFFF);
    public static BooleanSetting rainbow = new BooleanSetting("Rainbow", false);
    public static BooleanSetting background = new BooleanSetting("Background", true);
    public static ColorSetting backgroundColor = new ColorSetting("BackgroundColor", 0x90000000);
    public static DoubleSetting rainbowSpeed = new DoubleSetting("RainbowSpeed", 3.0, 0.5, 10.0, 0.5);

    public enum Sort { Length, Alphabetical }
    public static ModeSetting<Sort> sort = new ModeSetting<>("Sort", Sort.Length);

    public ModuleListFeature() {
        super("ModuleList", Category.Render, "HUD list of enabled features");
        settings.add(textColor);
        settings.add(rainbow);
        settings.add(background);
        settings.add(backgroundColor);
        settings.add(rainbowSpeed);
        settings.add(sort);
    }

    private static ArrayList<dev.dogehax.feature.Feature> cachedList;
    private static int cachedVersion = -1;
    private static Sort cachedSort;

    @Override
    public void onRender2D() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.fontRendererObj == null) return;
        if (dev.dogehax.DogeHax.featureManager == null) return;

        // cached across frames; rebuilt only when a module toggles or the sort changes
        if (cachedList == null || cachedVersion != Feature.STATE_VERSION
                || cachedSort != sort.getSettingValue()) {
            cachedVersion = Feature.STATE_VERSION;
            cachedSort = sort.getSettingValue();
            if (cachedList == null) cachedList = new ArrayList<>();
            cachedList.clear();
            for (dev.dogehax.feature.Feature f : dev.dogehax.DogeHax.featureManager.getFeatures()) {
                if (f.isEnabled() && f.visible() && !f.alwaysOn()) {
                    cachedList.add(f);
                }
            }
            if (cachedSort == Sort.Alphabetical) {
                cachedList.sort((a, b) -> a.getFeatureName().compareToIgnoreCase(b.getFeatureName()));
            } else {
                cachedList.sort(Comparator.comparingInt(f -> -f.getFeatureName().length()));
            }
        }
        ArrayList<dev.dogehax.feature.Feature> enabled = cachedList;
        if (enabled.isEmpty()) return;

        int x = dev.dogehax.util.ProjectionUtil.scaledWidth() - 2;
        int y = 2;
        // vanilla potion icons sit in the top-right: 26px for one row, 52px for two
        boolean anyEffect = false, anyBad = false;
        for (net.minecraft.potion.PotionEffect pe : mc.player.getActivePotionEffects()) {
            if (!pe.getPotion().hasStatusIcon() || !pe.doesShowParticles()) continue; // same predicate as the vanilla HUD
            anyEffect = true;
            if (!pe.getPotion().isBeneficial()) anyBad = true;
        }
        if (anyBad) {
            y = 52;
        } else if (anyEffect) {
            y = 26;
        }
        long cycleMs = (long) (1000.0 * (10.0 / Math.max(0.5, rainbowSpeed.getSettingValue())));
        long now = System.currentTimeMillis() % cycleMs;
        float baseHue = now / (float) cycleMs;

        int line = 0;
        for (dev.dogehax.feature.Feature f : enabled) {
            String name = f.getFeatureName();
            int width = mc.fontRendererObj.getStringWidth(name);
            int color;
            if (rainbow.getSettingValue()) {
                // each line sits a little further along the rainbow
                color = 0xFF000000 | ColorSetting.hsbToRGB((baseHue + line * 0.03F) % 1.0F, 0.7F, 1.0F);
            } else {
                color = textColor.getSettingValue();
            }
            if (background.getSettingValue()) {
                Gui.drawRect(x - width - 3, y - 1, x + 1, y + mc.fontRendererObj.FONT_HEIGHT + 1,
                        backgroundColor.getSettingValue());
            }
            mc.fontRendererObj.drawStringWithShadow(name, x - width, y, color);
            y += mc.fontRendererObj.FONT_HEIGHT + 1;
            line++;
        }
    }
}
