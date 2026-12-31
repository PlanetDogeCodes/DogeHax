package dev.dogehax.feature.impl.core;

import dev.dogehax.Category;
import dev.dogehax.config.ConfigManager;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.ActionSetting;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.CycleSetting;
import dev.dogehax.settings.impl.TextSetting;

public class ConfigFeature extends Feature {

    public static CycleSetting slot;
    public static TextSetting name;
    public static BooleanSetting autoLoad;

    public ConfigFeature() {
        super("Config", Category.Core, "Save, load and share .dogex configs");
        slot = new CycleSetting("Slot", "", ConfigManager::listSlots);
        name = new TextSetting("Name", "", 32);
        autoLoad = new BooleanSetting("AutoLoad", false);
        settings.add(slot);
        settings.add(name);
        settings.add(new ActionSetting("Save", "", this::save));
        settings.add(new ActionSetting("Load", "", this::load));
        settings.add(new ActionSetting("Delete", "", this::delete));
        settings.add(new ActionSetting("Export", ".dogex", this::export));
        settings.add(new ActionSetting("Import", ".dogex", this::importFile));
        settings.add(autoLoad);
        ConfigManager.autoLoadHook = () -> {
            if (!autoLoad.getSettingValue()) return;
            String picked = ConfigManager.cleanName(slot.getSettingValue());
            if (picked == null) return;
            if (ConfigManager.hasSlot(picked)) {
                ConfigManager.loadSlot(picked);
            } else {
                slot.setSettingValue("");
                ConfigManager.chat("Config " + picked + " is gone, AutoLoad has nothing to load");
            }
        };
    }

    @Override
    public boolean alwaysOn() {
        return true;
    }

    @Override
    public int sortPriority() {
        return 5;
    }

    private String target() {
        String n = ConfigManager.cleanName(name.getSettingValue());
        if (n == null) n = ConfigManager.cleanName(slot.getSettingValue());
        return n;
    }

    private void save() {
        String n = target();
        if (n == null) {
            ConfigManager.chat("Type a config name first");
            return;
        }
        if (!ConfigManager.saveSlot(n)) return;
        name.setSettingValue("");
        slot.setSettingValue(n);
        ConfigManager.chat("Saved config " + n);
    }

    private void load() {
        String n = target();
        if (n == null || !ConfigManager.hasSlot(n)) {
            ConfigManager.chat("No config with that name");
            return;
        }
        int modules = ConfigManager.loadSlot(n);
        if (modules > 0) {
            slot.setSettingValue(n);
            ConfigManager.chat("Loaded config " + n + " (" + modules + " modules)");
        } else {
            ConfigManager.chat("Config " + n + " has nothing usable in it");
        }
    }

    private void delete() {
        String n = target();
        if (n == null || !ConfigManager.hasSlot(n)) {
            ConfigManager.chat("No config with that name");
            return;
        }
        ConfigManager.deleteSlot(n);
        if (n.equals(slot.getSettingValue())) slot.setSettingValue("");
        name.setSettingValue("");
        ConfigManager.chat("Deleted config " + n);
    }

    private void export() {
        String n = target();
        ConfigManager.exportAs((n == null ? "dogehax" : n) + ".dogex");
    }

    private void importFile() {
        ConfigManager.beginImport((fileName, modules) -> {
            String base = fileName == null ? null : fileName;
            if (base != null && base.toLowerCase(java.util.Locale.ROOT).endsWith(".dogex")) {
                base = base.substring(0, base.length() - 6);
            }
            String n = ConfigManager.cleanName(base);
            if (n == null) n = ConfigManager.cleanName(name.getSettingValue());
            if (modules > 0 && n != null && ConfigManager.saveSlot(n)) {
                slot.setSettingValue(n);
            }
        });
    }
}
