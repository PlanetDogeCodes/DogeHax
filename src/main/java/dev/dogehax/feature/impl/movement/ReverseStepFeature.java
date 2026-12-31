package dev.dogehax.feature.impl.movement;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.DoubleSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.util.math.BlockPos;

public class ReverseStepFeature extends Feature {

    public static DoubleSetting height = new DoubleSetting("Height", 2.5, 0.5, 2.5, 0.25);
    public static DoubleSetting fallSpeed = new DoubleSetting("FallSpeed", 3.0, 0.5, 10.0, 0.5);

    public ReverseStepFeature() {
        super("ReverseStep", Category.Movement, "Steps down drops instantly");
        settings.add(height);
        settings.add(fallSpeed);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) return;
        if (mc.currentScreen != null) return;
        if (!mc.player.onGround) return;
        if (mc.player.isSneaking()) return;
        if (mc.gameSettings.keyBindJump.isKeyDown()) return;
        if (mc.player.isInWater() || mc.player.isOnLadder() || mc.player.isRiding()) return;
        if (mc.player.motionY < -0.5D) return;

        BlockPos below = new BlockPos(mc.player.posX, mc.player.posY - 1.0D, mc.player.posZ);
        if (mc.world.getBlockState(below).getMaterial().isSolid()) return;

        // floor with a minimum of 1: 2.5 must stay 2 so a 3-block drop is never snapped
        int maxDrop = Math.max(1, (int) Math.floor(height.getSettingValue().doubleValue()));
        for (int i = 2; i <= maxDrop + 1; i++) {
            BlockPos ground = new BlockPos(mc.player.posX, mc.player.posY - i, mc.player.posZ);
            if (mc.world.getBlockState(ground).getMaterial().isSolid()) {
                // FallSpeed is blocks per tick
                mc.player.motionY = -fallSpeed.getSettingValue();
                return;
            }
        }
    }
}
