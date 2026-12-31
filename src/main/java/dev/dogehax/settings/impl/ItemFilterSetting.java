package dev.dogehax.settings.impl;

import dev.dogehax.settings.Setting;
import dev.dogehax.util.TargetFilter;
import net.minecraft.item.ItemStack;

public class ItemFilterSetting extends Setting<String> {

    private transient int version;
    private transient int cachedVersion = -1;
    private transient TargetFilter cachedFilter = new TargetFilter() {};

    public ItemFilterSetting(String name) {
        this(name, "");
    }

    public ItemFilterSetting(String name, String value) {
        super(name, value);
    }

    public int version() {
        return version;
    }

    @Override
    public void setSettingValue(String value) {
        super.setSettingValue(value);
        version++;
    }

    public TargetFilter filter() {
        if (cachedVersion != version) {
            try {
                cachedFilter = TargetFilter.parse(getSettingValue());
            } catch (Throwable t) {
                cachedFilter = new TargetFilter() {};
            }
            cachedVersion = version;
        }
        return cachedFilter;
    }

    public boolean passes(ItemStack stack) {
        return filter().test(stack);
    }
}
