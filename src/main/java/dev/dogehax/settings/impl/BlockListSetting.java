package dev.dogehax.settings.impl;

import dev.dogehax.settings.Setting;
import net.minecraft.block.Block;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

public class BlockListSetting extends Setting<String> {

    private transient int version;
    private transient int cachedVersion = -1;
    private transient Set<Block> cachedBlocks = Collections.emptySet();

    public BlockListSetting(String name, String value) {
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

    public Set<Block> getBlocks() {
        if (cachedVersion != version) {
            cachedBlocks = parse(getSettingValue());
            cachedVersion = version;
        }
        return cachedBlocks;
    }

    private static Set<Block> parse(String raw) {
        Set<Block> out = new LinkedHashSet<>();
        if (raw == null) return out;
        for (String token : raw.split("[,\\s]+")) {
            if (token.isEmpty()) continue;
            try {
                Block b = Block.getBlockFromName(token.toLowerCase());
                if (b != null && b != net.minecraft.init.Blocks.AIR) out.add(b);
            } catch (Exception ignored) {
            }
        }
        return out;
    }
}
