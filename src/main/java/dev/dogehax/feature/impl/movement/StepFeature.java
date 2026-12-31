package dev.dogehax.feature.impl.movement;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.settings.impl.ModeSetting;
import net.minecraft.client.Minecraft;

public class StepFeature extends Feature {

    public enum ActiveWhen { Always, Sneaking, NotSneaking }

    public static DoubleSetting height = new DoubleSetting("Height", 1.25, 0.5, 4.0, 0.25);
    public static ModeSetting<ActiveWhen> activeWhen = new ModeSetting<>("ActiveWhen", ActiveWhen.Always);

    public StepFeature() {
        super("Step", Category.Movement, "Walk up blocks instead of jumping them");
        settings.add(height);
        settings.add(activeWhen);
    }

    @Override
    public void onEnable() {
        super.onEnable();
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player != null) {
            mc.player.stepHeight = effectiveHeight(mc);
        }
    }

    private float effectiveHeight(Minecraft mc) {
        ActiveWhen when = activeWhen.getSettingValue();
        boolean active = when == ActiveWhen.Always
                || (when == ActiveWhen.Sneaking && mc.player.isSneaking())
                || (when == ActiveWhen.NotSneaking && !mc.player.isSneaking());
        return active ? height.getSettingValue().floatValue() : 0.6F;
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) return;
        float want = effectiveHeight(mc);
        if (mc.player.stepHeight != want) {
            mc.player.stepHeight = want;
        }
    }

    @Override
    public void onDisable() {
        super.onDisable();
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player != null) {
            mc.player.stepHeight = 0.6F;
        }
    }
}
