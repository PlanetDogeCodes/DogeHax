package dev.dogehax.feature.impl.movement;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.settings.impl.ModeSetting;
import net.minecraft.client.Minecraft;

public class AutoJumpFeature extends Feature {

    public enum AutoJumpMode { Vanilla, Always, LowHop }
    public enum JumpIf { Always, Walking, Sprinting }

    public static ModeSetting<AutoJumpMode> mode = new ModeSetting<>("Mode", AutoJumpMode.Vanilla);
    public static ModeSetting<JumpIf> jumpIf = new ModeSetting<>("JumpIf", JumpIf.Always);
    public static DoubleSetting velocityHeight = new DoubleSetting("VelocityHeight", 0.25, 0.0, 2.0, 0.05);

    public AutoJumpFeature() {
        super("AutoJump", Category.Movement, "Jumps for you while walking");
        settings.add(mode);
        settings.add(jumpIf);
        settings.add(velocityHeight);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) return;
        if (mc.currentScreen != null) return;
        if (!mc.player.onGround) return;
        if (mc.player.isInWater() || mc.player.isRiding()) return;

        boolean wants;
        switch (jumpIf.getSettingValue()) {
            case Walking:
                wants = mc.gameSettings.keyBindForward.isKeyDown();
                break;
            case Sprinting:
                wants = mc.player.isSprinting();
                break;
            default:
                wants = mc.gameSettings.keyBindForward.isKeyDown()
                        || mc.gameSettings.keyBindBack.isKeyDown()
                        || mc.gameSettings.keyBindLeft.isKeyDown()
                        || mc.gameSettings.keyBindRight.isKeyDown();
        }
        if (!wants) return;

        if (mode.getSettingValue() == AutoJumpMode.Vanilla) {
            if (mc.player.isCollidedHorizontally) {
                mc.player.jump();
                mc.player.dogehaxHoldJump(); // no double jump when the key is held
            }
            return;
        }

        if (mode.getSettingValue() == AutoJumpMode.LowHop) {
            mc.player.motionY = velocityHeight.getSettingValue();
        } else {
            mc.player.jump();
            mc.player.dogehaxHoldJump();
        }
    }
}
