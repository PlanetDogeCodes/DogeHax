package dev.dogehax.feature.impl.misc;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.feature.impl.core.ClickGuiFeature;
import dev.dogehax.gui.impl.Rounded;
import dev.dogehax.settings.impl.ActionSetting;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.ColorSetting;
import dev.dogehax.settings.impl.DoubleSetting;

public class ColorConfigFeature extends Feature {

    public static BooleanSetting rainbow = new BooleanSetting("Rainbow", false);
    public static DoubleSetting rainbowSpeed = new DoubleSetting("RainbowSpeed", 2.0, 0.5, 6.0, 0.5);

    public static BooleanSetting roundedCorners = new BooleanSetting("RoundedCorners", false);
    public static DoubleSetting cornerRadius = new DoubleSetting("CornerRadius", 3.0, 1.0, 6.0, 1.0);
    public static ColorSetting headerColor = new ColorSetting("HeaderColor", ClickGuiFeature.DOGE_YELLOW);
    public static ColorSetting disabledColor = new ColorSetting("DisabledColor", 0xFF999999);
    public static ColorSetting hoverColor = new ColorSetting("HoverColor", 0x14F2C64F);
    public static BooleanSetting tooltips = new BooleanSetting("Tooltips", true);
    public static DoubleSetting scrollSpeed = new DoubleSetting("ScrollSpeed", 20.0, 4.0, 60.0, 4.0);

    public static ActionSetting exportConfig = new ActionSetting("ExportConfig", ".dogex",
            dev.dogehax.config.ConfigManager::exportFile);
    public static ActionSetting importConfig = new ActionSetting("ImportConfig", ".dogex",
            dev.dogehax.config.ConfigManager::beginImport);

    // hasSaved is needed because every opaque ARGB color is a negative int, so no sentinel value works
    private int savedAccent;
    private boolean hasSaved = false;
    private boolean wasRainbow = false;
    private boolean wasRounded = false;
    private int appliedRadius = 0;

    public ColorConfigFeature() {
        super("ClickGUI", Category.Miscellaneous,
                "The client's own looks: colors, corners, scrolling and the GUI key. Every panel follows live. Always on.");
        // the inherited Bind row would collide with the ClickGui Bind key in the config
        settings.remove(bind);
        settings.add(ClickGuiFeature.enabledColor);
        settings.add(headerColor);
        settings.add(ClickGuiFeature.backgroundColor);
        settings.add(ClickGuiFeature.textColor);
        settings.add(ClickGuiFeature.secondTextColor);
        settings.add(disabledColor);
        settings.add(hoverColor);
        settings.add(roundedCorners);
        settings.add(cornerRadius);
        settings.add(tooltips);
        settings.add(scrollSpeed);
        Feature clickGui = dev.dogehax.DogeHax.featureManager == null ? null
                : dev.dogehax.DogeHax.featureManager.getFeature(ClickGuiFeature.class);
        if (clickGui != null) {
            settings.add(clickGui.bind);
        }
        settings.add(rainbow);
        settings.add(rainbowSpeed);
        settings.add(exportConfig);
        settings.add(importConfig);
    }

    @Override
    public boolean alwaysOn() {
        return true;
    }

    @Override
    public int sortPriority() {
        return 1;
    }

    @Override
    public void onUpdate() {
        applyTheme();
    }

    @Override
    public void onRender2D() {
        applyTheme();
    }

    private void applyTheme() {
        ColorSetting accent = ClickGuiFeature.enabledColor;

        boolean wantRound = roundedCorners.getSettingValue();
        int radius = wantRound ? (int) Math.round(cornerRadius.getSettingValue()) : 0;
        if (radius < 0) radius = 0;
        if (radius > 6) radius = 6; // the arc tables top out at 6
        if (radius != appliedRadius || wasRounded != wantRound) {
            wasRounded = wantRound;
            appliedRadius = radius;
            Rounded.setRadius(radius);
        }

        if (rainbow.getSettingValue()) {
            if (!wasRainbow && !hasSaved) {
                savedAccent = accent.getSettingValue();
                hasSaved = true;
            }
            wasRainbow = true;
            // one full hue cycle at speed 1 takes 10 s
            double cycleMs = 10000.0 / Math.max(0.5, rainbowSpeed.getSettingValue());
            float hue = (float) ((System.currentTimeMillis() % (long) cycleMs) / cycleMs);
            // derived color, not a config edit: it must not be autosaved
            accent.setSettingValueSilently(0xFF000000 | ColorSetting.hsbToRGB(hue, 0.55F, 1.0F));
        } else {
            if (wasRainbow && hasSaved) {
                accent.setSettingValue(savedAccent);
            }
            wasRainbow = false;
            savedAccent = accent.getSettingValue();
            hasSaved = true;
        }
    }
}
