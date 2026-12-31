package dev.dogehax.feature.impl.movement;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import net.minecraft.client.Minecraft;

public class NoJumpDelayFeature extends Feature {

    private boolean wasOnGround = true;

    public NoJumpDelayFeature() {
        super("NoJumpDelay", Category.Movement, "Re-jumps instantly while holding jump");
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) return;
        if (mc.currentScreen != null) return;

        boolean onGround = mc.player.onGround;

        if (onGround && !wasOnGround) {
            // vanilla jumps on its own on the landing tick
            wasOnGround = true;
            return;
        }

        if (onGround) {
            if (mc.player.isInWater() || mc.player.isRiding()) {
                return;
            }
            if (mc.gameSettings.keyBindJump.isKeyDown()) {
                // another module already jumped this tick
                if (mc.player.motionY > 0.1D) {
                    wasOnGround = onGround;
                    return;
                }
                mc.player.jump();
            }
        }

        wasOnGround = onGround;
    }

    @Override
    public void onDisable() {
        super.onDisable();
        wasOnGround = true;
    }
}
