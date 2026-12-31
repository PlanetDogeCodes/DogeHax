package dev.dogehax.feature.impl.movement;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import net.minecraft.client.Minecraft;

public class AirJumpFeature extends Feature {

    public static BooleanSetting maintainLevel = new BooleanSetting("MaintainLevel", false);

    private int cooldown = 0;
    private boolean keyWasDown = false;
    private double jumpY = 0.0D;

    public AirJumpFeature() {
        super("AirJump", Category.Movement, "Lets you jump in mid air");
        settings.add(maintainLevel);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) return;
        if (mc.currentScreen != null) return;

        if (mc.player.onGround) {
            cooldown = 0;
            jumpY = 0.0D;
            keyWasDown = mc.gameSettings.keyBindJump.isKeyDown();
            return;
        }

        boolean down = mc.gameSettings.keyBindJump.isKeyDown();
        boolean pressed = down && !keyWasDown;
        keyWasDown = down;

        boolean trigger;
        if (maintainLevel.getSettingValue()) {
            if (jumpY == 0.0D) jumpY = mc.player.posY;
            trigger = down && mc.player.posY <= jumpY && mc.player.motionY <= 0.1D;
        } else {
            trigger = pressed && mc.player.motionY <= 0.1D;
        }

        if (cooldown > 0) {
            cooldown--;
            return;
        }

        if (trigger) {
            mc.player.motionY = 0.42D; // vanilla 1.12 jump velocity
            cooldown = 5;
        }
    }

    @Override
    public void onDisable() {
        super.onDisable();
        cooldown = 0;
    }
}
