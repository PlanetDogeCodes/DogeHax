package dev.dogehax.settings;

public abstract class Setting<T> {
    protected T value;
    protected String name;

    public Setting(String name, T value) {
        this.name = name;
        this.value = value;
    }

    public String getSettingName() {
        return name;
    }

    public T getSettingValue() {
        return value;
    }

    public void setSettingValue(T value) {
        this.value = value;
        markConfigDirty();
    }

    public void setSettingValueSilently(T value) {
        this.value = value;
    }

    // guarded: settings can be created before the config system exists
    private static void markConfigDirty() {
        try {
            dev.dogehax.config.ConfigManager.markDirty();
        } catch (Throwable ignored) {
        }
    }
}