package dev.dogehax.feature.impl.movement;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.DoubleSetting;
import net.minecraft.client.Minecraft;

public class AntiVoidFeature extends Feature {

    public static DoubleSetting threshold = new DoubleSetting("Void Y", -5.0, -64.0, 0.0, 1.0);

    private double safeX;
    private double safeY;
    private double safeZ;
    private boolean hasSafe = false;
    private Object lastWorld = null;

    public AntiVoidFeature() {
        super("AntiVoid", Category.Movement, "Teleports you back before the void eats you");
        settings.add(threshold);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) return;
        if (lastWorld != mc.world) {
            lastWorld = mc.world;
            hasSafe = false;
        }
        // while riding, updateRidden snaps the player back onto the mount every tick
        if (mc.player.isRiding()) return;

        if (mc.player.onGround) {
            safeX = mc.player.posX;
            safeY = mc.player.posY;
            safeZ = mc.player.posZ;
            hasSafe = true;
            return;
        }

        if (!hasSafe) return;

        if (mc.player.posY < threshold.getSettingValue()) {
            mc.player.setPosition(safeX, safeY, safeZ);
            mc.player.motionY = 0.0D;
            mc.player.motionX = 0.0D;
            mc.player.motionZ = 0.0D;
            mc.player.fallDistance = 0.0F;
        }
    }

    @Override
    public void onDisable() {
        super.onDisable();
        hasSafe = false;
    }

    @Override
    public void onWorldUnload() {
        lastWorld = null;
    }
}
