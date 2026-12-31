package dev.dogehax.feature.impl.movement;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.DoubleSetting;
import net.lax1dude.eaglercraft.Keyboard;
import net.minecraft.client.Minecraft;

public class ElytraBoostFeature extends Feature {

    public static DoubleSetting boostPower = new DoubleSetting("BoostPower", 0.08, 0.02, 0.3, 0.01);
    public static DoubleSetting upBonus = new DoubleSetting("Up Bonus", 0.05, 0.0, 0.2, 0.01);
    public static DoubleSetting maxSpeed = new DoubleSetting("MaxSpeed", 1.2, 0.5, 3.0, 0.1);

    public ElytraBoostFeature() {
        super("ElytraBoost", Category.Movement, "Boosts your elytra glide");
        settings.add(boostPower);
        settings.add(upBonus);
        settings.add(maxSpeed);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) return;
        if (mc.currentScreen != null) return;
        if (!mc.player.isElytraFlying()) return;
        if (bind.isUnbound() || !Keyboard.isKeyDown(bind.getKeyCode())) return;
        // ElytraFly overwrites the motion in every mode except Pitch40
        try {
            dev.dogehax.feature.Feature fly = dev.dogehax.DogeHax.featureManager == null ? null
                    : dev.dogehax.DogeHax.featureManager.getFeature(dev.dogehax.feature.impl.movement.ElytraFlyFeature.class);
            if (fly != null && fly.isEnabled()
                    && dev.dogehax.feature.impl.movement.ElytraFlyFeature.mode.getSettingValue()
                            != dev.dogehax.feature.impl.movement.ElytraFlyFeature.Mode.Pitch40) {
                return;
            }
        } catch (Throwable ignored) {
        }

        double yawRad = Math.toRadians(mc.player.rotationYaw);
        double power = Math.min(0.3D, boostPower.getSettingValue());
        mc.player.motionX += -Math.sin(yawRad) * power;
        mc.player.motionZ += Math.cos(yawRad) * power;
        mc.player.motionY += upBonus.getSettingValue();

        double h2 = mc.player.motionX * mc.player.motionX + mc.player.motionZ * mc.player.motionZ;
        double cap = Math.max(0.1D, maxSpeed.getSettingValue());
        if (h2 > cap * cap) {
            double scale = cap / Math.sqrt(h2);
            mc.player.motionX *= scale;
            mc.player.motionZ *= scale;
        }
    }
}
