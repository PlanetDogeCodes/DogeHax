package dev.dogehax.feature.impl.movement;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;

public class EntityControlFeature extends Feature {

    public static DoubleSetting speed = new DoubleSetting("Speed", 1.0, 0.1, 5.0, 0.1);
    public static BooleanSetting fly = new BooleanSetting("Fly", false);
    public static DoubleSetting verticalSpeed = new DoubleSetting("VerticalSpeed", 0.5, 0.1, 2.0, 0.1);

    public EntityControlFeature() {
        super("EntityControl", Category.Movement, "Lets you steer your mount freely");
        settings.add(speed);
        settings.add(fly);
        settings.add(verticalSpeed);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) return;
        if (mc.currentScreen != null) return;
        if (!mc.player.isRiding()) return;

        Entity mount = mc.player.getRidingEntity();
        if (mount == null) return;

        mount.rotationYaw = mc.player.rotationYaw;

        float forward = mc.player.movementInput.field_192832_b; // forward axis of MovementInput
        float strafe = mc.player.movementInput.moveStrafe;

        if (forward != 0.0F || strafe != 0.0F) {
            double yawRad = Math.toRadians(mc.player.rotationYaw);
            double sin = -Math.sin(yawRad), cos = Math.cos(yawRad);
            double v = forward * speed.getSettingValue() * 0.5D; // 0.5 => 10 blocks/s at speed 1.0
            double s = strafe * speed.getSettingValue() * 0.5D;
            mount.motionX = sin * v + cos * s;
            mount.motionZ = cos * v - sin * s;
        }

        if (fly.getSettingValue()) {
            // the mount's travel() moves first and applies gravity after, so 0 here is a true hover
            if (mc.gameSettings.keyBindJump.isKeyDown()) {
                mount.motionY = verticalSpeed.getSettingValue() * 0.5D;
            } else if (mc.gameSettings.keyBindSneak.isKeyDown()) {
                mount.motionY = -verticalSpeed.getSettingValue() * 0.5D;
            } else {
                mount.motionY = 0.0D;
            }
        }
    }
}
