package dev.dogehax.settings.impl;

import dev.dogehax.settings.Setting;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

public class EntityListSetting extends Setting<String> {

    private transient int version;
    private transient int cachedVersion = -1;
    private transient Set<Class<? extends Entity>> cachedClasses = Collections.emptySet();

    public EntityListSetting(String name, String value) {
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

    public Set<Class<? extends Entity>> getClasses() {
        if (cachedVersion != version) {
            cachedClasses = parse(getSettingValue());
            cachedVersion = version;
        }
        return cachedClasses;
    }

    private static Set<Class<? extends Entity>> parse(String raw) {
        Set<Class<? extends Entity>> out = new LinkedHashSet<>();
        if (raw == null) return out;
        for (String token : raw.split("[,\\s]+")) {
            if (token.isEmpty()) continue;
            try {
                String name = token.toLowerCase();
                int colon = name.indexOf(':');
                if (colon >= 0) name = name.substring(colon + 1);
                // func_192839_a is this client's (obfuscated) name for EntityList.getClassFromString(name)
                Class<? extends Entity> cls = EntityList.func_192839_a(name);
                if (cls != null) out.add(cls);
            } catch (Exception ignored) {
            }
        }
        return out;
    }
}
