package dev.dogehax.feature.impl.movement;

import java.util.concurrent.atomic.AtomicBoolean;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.ModeSetting;

public class SneakFeature extends Feature {

    public enum SneakMode { Vanilla, Packet }

    public static final AtomicBoolean sneaking = new AtomicBoolean(false);

    public static ModeSetting<SneakMode> mode = new ModeSetting<>("Mode", SneakMode.Vanilla);

    public SneakFeature() {
        super("Sneak", Category.Movement, "Sneaks for you without holding shift");
        INSTANCE = this;
        settings.add(mode);
    }

    @Override
    public void onUpdate() {
        if (mode.getSettingValue() == SneakMode.Vanilla) {
            sneaking.set(true);
        } else {
            sneaking.set(false);
        }
    }

    @Override
    public void onEnable() {
        super.onEnable();
        if (mode.getSettingValue() == SneakMode.Vanilla) {
            sneaking.set(true);
        } else {
            sneaking.set(false);
        }
        // Packet mode sends nothing here: the EntityPlayerSP hook owns the sneak packets
    }

    @Override
    public void onDisable() {
        super.onDisable();
        sneaking.set(false);
    }

    public static boolean serverSneakWanted() {
        try {
            return INSTANCE != null && INSTANCE.isEnabled()
                    && mode.getSettingValue() == SneakMode.Packet;
        } catch (Throwable t) {
            return false;
        }
    }

    private static SneakFeature INSTANCE;
}
