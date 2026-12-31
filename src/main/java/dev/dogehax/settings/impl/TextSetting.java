package dev.dogehax.settings.impl;

import dev.dogehax.settings.Setting;

public class TextSetting extends Setting<String> {
    private final int maxLength;

    public TextSetting(String name, String value) {
        this(name, value, 64);
    }

    public TextSetting(String name, String value, int maxLength) {
        super(name, value == null ? "" : value);
        this.maxLength = maxLength;
    }

    @Override
    public void setSettingValue(String value) {
        String v = value == null ? "" : value;
        if (v.length() > maxLength) v = v.substring(0, maxLength);
        super.setSettingValue(v);
    }
}
