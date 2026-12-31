package dev.dogehax.feature.impl.movement;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.settings.impl.ModeSetting;
import net.minecraft.client.Minecraft;

public class SpeedFeature extends Feature {

    public enum Mode { Vanilla, Bhop }

    public static DoubleSetting multiplier = new DoubleSetting("Multiplier", 1.25, 1.0, 1.8, 0.05); // max 1.8: above ~1.83 motion diverges (ground friction is 0.546)
    public static ModeSetting<Mode> mode = new ModeSetting<>("Mode", Mode.Vanilla);
    public static BooleanSetting inLiquids = new BooleanSetting("InLiquids", false);
    public static BooleanSetting whenSneaking = new BooleanSetting("WhenSneaking", true);

    public SpeedFeature() {
        super("Speed", Category.Movement, "Moves faster on the ground");
        settings.add(mode);
        settings.add(multiplier);
        settings.add(inLiquids);
        settings.add(whenSneaking);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) return;
        if (!mc.player.onGround) return;
        if (mc.player.isRiding()) return;
        if (mc.player.isOnLadder()) return;

        boolean liquid = mc.player.isInWater() || mc.player.isInLava();
        if (liquid && !inLiquids.getSettingValue()) return;
        if (mc.player.isSneaking() && !whenSneaking.getSettingValue()) return;

        double mx = mc.player.motionX, mz = mc.player.motionZ;
        double moving = mx * mx + mz * mz;
        if (moving < 1.0E-4) return;

        if (mode.getSettingValue() == Mode.Bhop && mc.currentScreen == null) {
            // onGround is deliberately left alone: vanilla recomputes it from the motion
            mc.player.motionY = 0.42D;
        }

        double m = Math.min(1.8, multiplier.getSettingValue());
        mc.player.motionX *= m;
        mc.player.motionZ *= m;
    }
}
