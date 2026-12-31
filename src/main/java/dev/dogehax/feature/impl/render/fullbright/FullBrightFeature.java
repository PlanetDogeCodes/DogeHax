package dev.dogehax.feature.impl.render.fullbright;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.ModeSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.init.MobEffects;
import net.minecraft.potion.PotionEffect;

public class FullBrightFeature extends Feature {

    public static ModeSetting<FullBrightMode> mode = new ModeSetting<>("Mode", FullBrightMode.Normal);
    public static dev.dogehax.settings.impl.DoubleSetting level =
            new dev.dogehax.settings.impl.DoubleSetting("Level", 100, 1, 100, 1);

    private float prevGamma = 1.0F;
    private static final float GAMMA_EASE_PER_60MS = 0.30F;
    private long lastEaseMs = 0L;
    // the mode actually applied, so undo matches even if Mode is flipped mid-run
    private FullBrightMode appliedMode = null;
    // only true while we raised gamma, so a Potion-only run never restores gamma
    private boolean gammaApplied = false;

    public FullBrightFeature() {
        super("FullBright", Category.Render, "Brightens the darkness of the world");
        settings.add(level);
        settings.add(mode);
    }

    @Override
    public void onEnable() {
        super.onEnable();
        Minecraft mc = Minecraft.getMinecraft();
        prevGamma = mc.gameSettings.gammaSetting;
        appliedMode = mode.getSettingValue();
        if (appliedMode == FullBrightMode.Normal) {
            lastEaseMs = Minecraft.getSystemTime();
            gammaApplied = true;
        } else if (mc.player != null) {
            mc.player.addPotionEffect(new PotionEffect(
                    MobEffects.NIGHT_VISION, Integer.MAX_VALUE, 0, false, false));
        }
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();

        // Mode flipped mid-run: undo the old mode, then apply the new one
        if (appliedMode != null && appliedMode != mode.getSettingValue()) {
            if (appliedMode == FullBrightMode.Normal) {
                if (gammaApplied) {
                    mc.gameSettings.gammaSetting = prevGamma;
                    gammaApplied = false;
                }
            } else if (mc.player != null) {
                removeOurNightVision(mc);
            }
            appliedMode = mode.getSettingValue();
            if (appliedMode == FullBrightMode.Normal) {
                prevGamma = mc.gameSettings.gammaSetting;
                lastEaseMs = Minecraft.getSystemTime();
                gammaApplied = true;
            } else if (mc.player != null) {
                mc.player.addPotionEffect(new PotionEffect(
                        MobEffects.NIGHT_VISION, Integer.MAX_VALUE, 0, false, false));
            }
        }

        if (appliedMode != FullBrightMode.Potion) return;
        // a new player after a world change starts without the effect, so re-apply it
        if (mc.player != null && !mc.player.isPotionActive(MobEffects.NIGHT_VISION)) {
            mc.player.addPotionEffect(new PotionEffect(
                    MobEffects.NIGHT_VISION, Integer.MAX_VALUE, 0, false, false));
        }
    }

    @Override
    public void onRender3D(float partialTicks) {
        if (!gammaApplied || appliedMode != FullBrightMode.Normal) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.gameSettings == null) return;
        long now = Minecraft.getSystemTime();
        float dt = Math.max(0L, Math.min(200L, now - lastEaseMs));
        lastEaseMs = now;
        float target = Math.max(1.0F, level.getSettingValue().floatValue());
        float g = mc.gameSettings.gammaSetting;
        if (g < target) {
            float k = (float) Math.pow(1.0D - GAMMA_EASE_PER_60MS, dt / 60.0D);
            g = target + (g - target) * k;
            if (target - g < 0.5F) g = target;
            mc.gameSettings.gammaSetting = g;
        } else if (g > target) {
            mc.gameSettings.gammaSetting = target;
        }
    }

    @Override
    public void onDisable() {
        super.onDisable();
        Minecraft mc = Minecraft.getMinecraft();
        if (gammaApplied) {
            mc.gameSettings.gammaSetting = prevGamma;
            gammaApplied = false;
        }
        if (appliedMode == FullBrightMode.Potion && mc.player != null) {
            removeOurNightVision(mc);
        }
        appliedMode = null;
    }

    // removes only our infinite-duration effect; server-given night vision stays
    private static void removeOurNightVision(Minecraft mc) {
        PotionEffect active = mc.player.getActivePotionEffect(MobEffects.NIGHT_VISION);
        if (active != null && active.getDuration() >= 8639999) {
            mc.player.removePotionEffect(MobEffects.NIGHT_VISION);
        }
    }
}
