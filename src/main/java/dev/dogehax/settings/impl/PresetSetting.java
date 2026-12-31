package dev.dogehax.settings.impl;

public class PresetSetting<E extends Enum<E>> extends ModeSetting<E> {

    public interface Applier<E2> {
        void apply(E2 preset);
    }

    private final Applier<E> applier;

    public PresetSetting(String name, E defaultMode, Applier<E> applier) {
        super(name, defaultMode);
        this.applier = applier;
    }

    @Override
    public void setSettingValue(E value) {
        super.setSettingValue(value);
        if (value == null) return;
        // config restore goes through this setter too; it must not re-apply the preset
        if (dev.dogehax.config.ConfigManager.isRestoring()) return;
        if (applier != null) {
            try {
                applier.apply(value);
            } catch (Throwable t) {
                System.err.println("[DogeHax] preset '" + getSettingName() + "' -> " + value + " failed: " + t);
            }
        }
    }
}
