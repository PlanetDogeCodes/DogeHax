package dev.dogehax.feature.impl.movement;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.DoubleSetting;
import net.minecraft.client.Minecraft;

public class HighJumpFeature extends Feature {

    public static DoubleSetting multiplier = new DoubleSetting("Jump Multiplier", 1.0, 1.0, 5.0, 0.25);

    private boolean wasOnGround = true;

    public HighJumpFeature() {
        super("HighJump", Category.Movement, "Makes you jump higher than normal");
        settings.add(multiplier);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) return;
        if (mc.currentScreen != null) return;

        boolean onGround = mc.player.onGround;

        // fresh jump: 0.42 minus a tick of gravity, upper bound covers Jump Boost
        if (wasOnGround && !onGround && mc.player.motionY > 0.30D && mc.player.motionY <= 0.62D) {
            mc.player.motionY *= multiplier.getSettingValue();
        }

        wasOnGround = onGround;
    }

    @Override
    public void onDisable() {
        super.onDisable();
        wasOnGround = true;
    }
}
