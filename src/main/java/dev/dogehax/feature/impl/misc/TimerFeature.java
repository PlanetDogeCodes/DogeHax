package dev.dogehax.feature.impl.misc;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.DoubleSetting;
import net.minecraft.client.Minecraft;

public class TimerFeature extends Feature {

    public static DoubleSetting speed = new DoubleSetting("Speed", 1.0, 0.1, 3.0, 0.1);

    public TimerFeature() {
        super("Timer", Category.Miscellaneous, "Changes the game tick speed");
        settings.add(speed);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.timer == null) return;
        mc.timer.timerSpeed = speed.getSettingValue().floatValue();
    }

    @Override
    public void onDisable() {
        super.onDisable();
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.timer == null) return;
        mc.timer.timerSpeed = 1.0F;
    }
}
