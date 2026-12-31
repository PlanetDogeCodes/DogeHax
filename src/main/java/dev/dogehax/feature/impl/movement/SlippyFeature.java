package dev.dogehax.feature.impl.movement;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.DoubleSetting;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.util.math.BlockPos;

public class SlippyFeature extends Feature {

    public static DoubleSetting multiplier = new DoubleSetting("Multiplier", 1.06, 1.0, 1.12, 0.01);

    public SlippyFeature() {
        super("Slippy", Category.Movement, "Keep more of your momentum while crossing ice");
        settings.add(multiplier);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) return;
        if (mc.currentScreen != null) return;
        if (!mc.player.onGround) return;

        Material below = mc.world
                .getBlockState(new BlockPos(mc.player.posX, mc.player.posY - 1.0D, mc.player.posZ)).getMaterial();
        if (below != Material.ICE && below != Material.PACKED_ICE) return;

        // ice keeps ~0.8918 of ground motion per tick; above 1/0.8918 (~1.121) the scale diverges, so cap below it
        double m = Math.min(1.12D, multiplier.getSettingValue());
        mc.player.motionX *= m;
        mc.player.motionZ *= m;
    }
}
