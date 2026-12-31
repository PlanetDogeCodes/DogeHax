package dev.dogehax.feature.impl.player;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.settings.impl.ModeSetting;
import dev.dogehax.util.StopWatch;
import dev.dogehax.util.UseKeyManager;
import net.minecraft.client.Minecraft;

enum AntiAfkMode {
    Rotate, Sneak
}

public class AntiAFKFeature extends Feature {

    public static ModeSetting<AntiAfkMode> mode = new ModeSetting<>("Mode", AntiAfkMode.Rotate);
    public static DoubleSetting interval = new DoubleSetting("Interval", 10, 5, 60, 5);
    public static BooleanSetting jump = new BooleanSetting("Jump", false);
    public static BooleanSetting swing = new BooleanSetting("Swing", false);
    public static DoubleSetting turnAmount = new DoubleSetting("TurnAmount", 1.5, 1.1, 5.0, 0.1); // must exceed 1.0 so a rotation packet is actually sent

    private final StopWatch timer = new StopWatch();
    private int sneakTicksLeft = 0;
    private boolean flipped = false;

    public AntiAFKFeature() {
        super("AntiAFK", Category.Player, "Wiggles so you never idle out");
        settings.add(mode);
        settings.add(interval);
        settings.add(jump);
        settings.add(swing);
        settings.add(turnAmount);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) return;
        if (mc.currentScreen != null) {
            stopSneaking();
            return;
        }

        if (sneakTicksLeft > 0) {
            sneakTicksLeft--;
            if (sneakTicksLeft > 0) {
                UseKeyManager.hold(mc.gameSettings.keyBindSneak.getKeyCode());
            }
            return;
        }

        if (!timer.passed((long) (interval.getSettingValue() * 1000.0))) return;
        timer.reset();

        if (jump.getSettingValue() && mc.player.onGround && Math.random() < 0.25) {
            mc.player.jump();
            mc.player.dogehaxHoldJump(); // no double jump when the key is held
            return;
        }

        if (mode.getSettingValue() == AntiAfkMode.Rotate) {
            flipped = !flipped;
            mc.player.rotationYaw += flipped ? turnAmount.getSettingValue().floatValue()
                    : -turnAmount.getSettingValue().floatValue();
            if (swing.getSettingValue()) {
                mc.player.swingArm(net.minecraft.util.EnumHand.MAIN_HAND);
            }
        } else {
            UseKeyManager.hold(mc.gameSettings.keyBindSneak.getKeyCode());
            sneakTicksLeft = 10;
        }
    }

    private void stopSneaking() {
        sneakTicksLeft = 0;
        // key release handled by UseKeyManager.endTick()
    }

    @Override
    public void onDisable() {
        super.onDisable();
        stopSneaking();
    }
}
