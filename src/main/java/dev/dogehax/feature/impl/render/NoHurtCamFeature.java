package dev.dogehax.feature.impl.render;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;

public class NoHurtCamFeature extends Feature {

    public static BooleanSetting noDeathTilt = new BooleanSetting("NoDeathTilt", false);

    public static volatile boolean on = false;

    public NoHurtCamFeature() {
        super("NoHurtCam", Category.Render, "Removes the camera shake when you take damage");
        settings.add(noDeathTilt);
    }

    @Override
    public void onEnable() {
        on = true;
    }

    @Override
    public void onDisable() {
        on = false;
    }

    // called from EntityRenderer.hurtCameraEffect
    public static boolean cancelHurtTilt() {
        try {
            return on;
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean cancelDeathTilt() {
        try {
            return on && noDeathTilt.getSettingValue();
        } catch (Throwable t) {
            return false;
        }
    }
}
