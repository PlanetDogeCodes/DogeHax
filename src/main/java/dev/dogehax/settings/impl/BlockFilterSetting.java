package dev.dogehax.settings.impl;

import dev.dogehax.settings.Setting;
import dev.dogehax.util.TargetFilter;
import net.minecraft.block.Block;

public class BlockFilterSetting extends Setting<String> {

    private transient int version;
    private transient int cachedVersion = -1;
    private transient TargetFilter cachedFilter = new TargetFilter() {};

    public BlockFilterSetting(String name) {
        this(name, "");
    }

    public BlockFilterSetting(String name, String value) {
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

    public boolean passes(Block block) {
        return filter().test(block);
    }
}
