package dev.dogehax.settings.impl;

import dev.dogehax.settings.Setting;

public class ActionSetting extends Setting<Boolean> {

    private final Runnable action;
    private final String valueHint;

    public ActionSetting(String name, String valueHint, Runnable action) {
        super(name, Boolean.FALSE);
        this.valueHint = valueHint;
        this.action = action;
    }

    public String getValueHint() {
        return valueHint;
    }

    public void run() {
        try {
            action.run();
        } catch (Throwable t) {
            System.err.println("[DogeHax] action '" + getSettingName() + "' failed: " + t);
        }
    }
}
