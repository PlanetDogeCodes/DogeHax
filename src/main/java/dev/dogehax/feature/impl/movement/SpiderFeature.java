package dev.dogehax.feature.impl.movement;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.DoubleSetting;
import net.minecraft.client.Minecraft;

public class SpiderFeature extends Feature {

    public static DoubleSetting speed = new DoubleSetting("Climb Speed", 0.2, 0.1, 0.5, 0.01);

    public SpiderFeature() {
        super("Spider", Category.Movement, "Climbs walls like a spider");
        settings.add(speed);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) return;
        if (mc.currentScreen != null) return;
        if (!mc.player.isCollidedHorizontally) return;

        boolean pushing = mc.player.movementInput.field_192832_b != 0.0F || mc.player.movementInput.jump;
        if (!pushing) return;

        double climb = speed.getSettingValue();
        if (mc.player.motionY < climb) {
            mc.player.motionY = climb;
        }
    }
}
