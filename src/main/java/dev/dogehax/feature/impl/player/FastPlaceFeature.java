package dev.dogehax.feature.impl.player;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.DoubleSetting;
import net.minecraft.client.Minecraft;

public class FastPlaceFeature extends Feature {

    public static DoubleSetting delay = new DoubleSetting("Delay", 0, 0, 4, 1);

    public FastPlaceFeature() {
        super("FastPlace", Category.Player, "Removes the block placement delay");
        settings.add(delay);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) return;
        if (mc.currentScreen != null) return;
        int d = delay.getSettingValue().intValue();
        if (mc.rightClickDelayTimer > d) {
            mc.rightClickDelayTimer = d;
        }
    }
}
