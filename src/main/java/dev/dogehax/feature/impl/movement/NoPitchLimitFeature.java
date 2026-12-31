package dev.dogehax.feature.impl.movement;

import dev.dogehax.Category;
import net.minecraft.client.Minecraft;
import dev.dogehax.feature.Feature;

public class NoPitchLimitFeature extends Feature {

    // Entity.setAngles skips its +-90 pitch clamp while this is on
    public static volatile boolean on = false;

    public NoPitchLimitFeature() {
        super("NoPitchLimit", Category.Movement, "Lets you look further up and down than the camera normally allows");
    }

    @Override
    public void onEnable() {
        super.onEnable();
        on = true;
    }

    @Override
    public void onDisable() {
        super.onDisable();
        on = false;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player != null) {
            // bring the view back into the range the normal camera allows
            mc.player.rotationPitch = net.minecraft.util.math.MathHelper.clamp(mc.player.rotationPitch, -90.0F, 90.0F);
        }
    }
}
