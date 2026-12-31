package dev.dogehax.settings.impl;

import dev.dogehax.settings.Setting;

public class BooleanSetting extends Setting<Boolean> {
    public BooleanSetting(String name, Boolean value) {
        super(name, value);
    }

    public void toggle() {
        setSettingValue(!getSettingValue());
    }   
}