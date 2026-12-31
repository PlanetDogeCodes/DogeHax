package dev.dogehax.feature.impl.render;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import net.minecraft.client.Minecraft;

public class ZoomFeature extends Feature {

    public static DoubleSetting factor = new DoubleSetting("Factor", 0.3, 0.1, 1.0, 0.05);
    public static DoubleSetting scrollSensitivity = new DoubleSetting("ScrollSensitivity", 1, 0, 10, 0.5);
    public static BooleanSetting smooth = new BooleanSetting("Smooth", false);
    public static BooleanSetting cinematic = new BooleanSetting("Cinematic", false);
    public static BooleanSetting hideHud = new BooleanSetting("HideHud", false);
    public static BooleanSetting showHands = new BooleanSetting("ShowHands", true);

    // transient: the persisted fovSetting is never touched, so options.txt cannot save a zoomed FOV
    public static volatile float fovMul = 1.0F;

    public static volatile float sensMul = 1.0F;

    private static volatile boolean zoomActive = false;

    // <= 0 means not scrolled yet, so the Factor slider applies
    private static volatile float wheelFactor = -1.0F;

    private boolean prevSmoothCamera;

    private long lastFrameTime = net.minecraft.client.Minecraft.getSystemTime();

    private static final float EASE_PER_60MS = 0.25F; // fraction closed per 60 ms of frame time

    public ZoomFeature() {
        super("Zoom", Category.Render, "Zooms the camera while enabled");
        settings.add(factor);
        settings.add(scrollSensitivity);
        settings.add(smooth);
        settings.add(cinematic);
        settings.add(hideHud);
        settings.add(showHands);
    }

    @Override
    public void onEnable() {
        super.onEnable();
        if (!smooth.getSettingValue()) {
            fovMul = clampFactor();
        }
        sensMul = fovMul;
        zoomActive = true;
        wheelFactor = -1.0F;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc != null && mc.gameSettings != null) {
            prevSmoothCamera = mc.gameSettings.smoothCamera;
        }
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc != null && mc.gameSettings != null) {
            mc.gameSettings.smoothCamera = cinematic.getSettingValue();
        }
        if (!smooth.getSettingValue()) {
            fovMul = zoomTarget();
        }
        sensMul = fovMul;
    }

    @Override
    public void onRender3D(float partialTicks) {
        if (smooth.getSettingValue()) {
            // time-based easing so the speed is the same at any frame rate
            long now = net.minecraft.client.Minecraft.getSystemTime();
            float dt = Math.min(250L, now - lastFrameTime);
            lastFrameTime = now;
            float target = zoomTarget();
            float k = (float) Math.pow(1.0D - EASE_PER_60MS, dt / 60.0D);
            fovMul = target + (fovMul - target) * k;
            if (Math.abs(fovMul - target) < 0.005F) fovMul = target;
        }
        sensMul = fovMul;
    }

    @Override
    public void onDisable() {
        super.onDisable();
        fovMul = 1.0F;
        sensMul = 1.0F;
        zoomActive = false;
        wheelFactor = -1.0F;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc != null && mc.gameSettings != null) {
            mc.gameSettings.smoothCamera = prevSmoothCamera;
        }
    }

    private static float clampFactor() {
        double v = factor.getSettingValue();
        if (v < 0.05D) v = 0.05D;
        return (float) v;
    }

    private static float zoomTarget() {
        return wheelFactor > 0.0F ? wheelFactor : clampFactor();
    }

    public static boolean hidingHud() {
        return zoomActive && hideHud.getSettingValue();
    }

    public static boolean showingHands() {
        return !zoomActive || showHands.getSettingValue();
    }

    // called from the vanilla mouse handler; true means the wheel event was consumed
    public static boolean onWheelHook(int direction) {
        if (!zoomActive || direction == 0) return false;
        if (scrollSensitivity.getSettingValue() <= 0.0D) return false;
        onMouseWheel(direction);
        return true;
    }

    public static void onMouseWheel(int direction) {
        if (!zoomActive || direction == 0) return;
        if (scrollSensitivity.getSettingValue() <= 0.0D) return;
        // one notch at sensitivity 1 is a 5% step
        float step = (float) Math.pow(0.95D, Math.max(1.0D, scrollSensitivity.getSettingValue()));
        float base = zoomTarget();
        float next = direction > 0 ? base * step : base / step;
        if (next < 0.05F) next = 0.05F;
        if (next > 1.0F) next = 1.0F;
        wheelFactor = next;
        if (!smooth.getSettingValue()) {
            fovMul = next;
            sensMul = next;
        }
    }
}
