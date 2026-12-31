package dev.dogehax.feature.impl.movement;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.DoubleSetting;
import net.minecraft.client.Minecraft;

public class FastClimbFeature extends Feature {

    public static DoubleSetting speed = new DoubleSetting("Climb Speed", 0.287, 0.1, 1.0, 0.01);

    public FastClimbFeature() {
        super("FastClimb", Category.Movement, "Climbs ladders and vines faster");
        settings.add(speed);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) return;
        if (mc.currentScreen != null) return;
        if (!mc.player.isOnLadder()) return;

        boolean pushingUp = mc.player.movementInput.field_192832_b > 0.0F || mc.player.movementInput.jump;
        if (!pushingUp) return;

        mc.player.motionY = speed.getSettingValue();
    }
}
