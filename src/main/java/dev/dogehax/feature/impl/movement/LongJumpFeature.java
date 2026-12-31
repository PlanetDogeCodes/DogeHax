package dev.dogehax.feature.impl.movement;

import dev.dogehax.Category;
import dev.dogehax.event.Event;
import dev.dogehax.event.impl.EventReceivePacket;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.play.server.SPacketPlayerPosLook;

public class LongJumpFeature extends Feature {

    public static DoubleSetting boostFactor = new DoubleSetting("BoostFactor", 1.261, 0.0, 5.0, 0.01);
    public static BooleanSetting autoDisable = new BooleanSetting("AutoDisable", true);
    public static BooleanSetting disableOnRubberband = new BooleanSetting("DisableOnRubberband", true);

    private boolean wasOnGround = true;

    public LongJumpFeature() {
        super("LongJump", Category.Movement, "Makes you jump further than normal");
        settings.add(boostFactor);
        settings.add(autoDisable);
        settings.add(disableOnRubberband);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) return;
        if (mc.currentScreen != null) return;

        boolean onGround = mc.player.onGround;

        // upper bound 0.62 also covers Jump Boost (0.42 + 0.1 per amplifier level)
        if (wasOnGround && !onGround && mc.player.isSprinting()
                && mc.player.motionY > 0.30D && mc.player.motionY <= 0.62D) {

            double factor = boostFactor.getSettingValue();
            if (factor > 0.0) {
                double yaw = getMoveDirection(mc);
                double yawRad = Math.toRadians(yaw);
                mc.player.motionX = -Math.sin(yawRad) * factor;
                mc.player.motionZ = Math.cos(yawRad) * factor;

                if (autoDisable.getSettingValue()) {
                    toggle();
                    wasOnGround = true;
                    return;
                }
            }
        }

        wasOnGround = onGround;
    }

    private static double getMoveDirection(Minecraft mc) {
        float forward = mc.player.movementInput.field_192832_b;
        float strafe = mc.player.movementInput.moveStrafe;
        double dir = mc.player.rotationYaw;

        if (forward < 0) dir += 180.0;
        if (strafe > 0) {
            dir += -90.0 * (forward < 0 ? -0.5 : (forward > 0 ? 0.5 : 1.0));
        } else if (strafe < 0) {
            dir += 90.0 * (forward < 0 ? -0.5 : (forward > 0 ? 0.5 : 1.0));
        }
        return dir;
    }

    @Override
    public void onEvent(Event e) {
        if (disableOnRubberband.getSettingValue()
                && e instanceof EventReceivePacket
                && ((EventReceivePacket) e).getPacket() instanceof SPacketPlayerPosLook) {
            toggle();
        }
    }

    @Override
    public void onDisable() {
        super.onDisable();
        wasOnGround = true;
    }
}
