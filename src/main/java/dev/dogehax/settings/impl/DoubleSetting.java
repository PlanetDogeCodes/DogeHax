package dev.dogehax.settings.impl;

import dev.dogehax.settings.Setting;

public class DoubleSetting extends Setting<Double> {
    private final double min;
    private final double max;
    private final double increment;

    public DoubleSetting(String name, double value, double min, double max, double increment) {
        super(name, value);
        this.min = min;
        this.max = max;
        this.increment = increment;
    }

    public double getMin() {return min; }
    public double getMax() {return max; }
    public double getIncrement() {return increment; }

    @Override
    public void setSettingValue(Double value) {
        if (value == null || value.isNaN()) return;
        if (value < min) value = min;
        if (value > max) value = max;
        super.setSettingValue(value);
    }
}