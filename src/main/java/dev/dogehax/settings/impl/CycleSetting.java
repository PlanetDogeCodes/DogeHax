package dev.dogehax.settings.impl;

import dev.dogehax.settings.Setting;

import java.util.Collections;
import java.util.List;

// A string row that cycles through a list the module supplies on demand.
public class CycleSetting extends Setting<String> {

    public interface Options {
        List<String> get();
    }

    private final Options options;

    public CycleSetting(String name, String value, Options options) {
        super(name, value == null ? "" : value);
        this.options = options;
    }

    public List<String> getOptions() {
        try {
            List<String> list = options.get();
            return list == null ? Collections.<String>emptyList() : list;
        } catch (Throwable t) {
            return Collections.emptyList();
        }
    }

    public int index() {
        return getOptions().indexOf(getSettingValue());
    }

    public void next() {
        step(1);
    }

    public void previous() {
        step(-1);
    }

    private void step(int dir) {
        List<String> list = getOptions();
        if (list.isEmpty()) return;
        int i = list.indexOf(getSettingValue());
        if (i < 0) i = dir > 0 ? -1 : 0;
        setSettingValue(list.get(Math.floorMod(i + dir, list.size())));
    }
}
