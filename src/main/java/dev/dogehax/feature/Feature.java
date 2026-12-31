package dev.dogehax.feature;

import dev.dogehax.Category;
import dev.dogehax.config.ConfigManager;
import dev.dogehax.event.Event;
import dev.dogehax.settings.Setting;
import dev.dogehax.settings.impl.BindSetting;
import net.lax1dude.eaglercraft.Keyboard;

import java.util.ArrayList;

public abstract class Feature {
    private final String name;
    private final Category category;
    public final String description;

    public static volatile int STATE_VERSION = 0;

    private boolean enabled;
    public boolean opened = false;

    public final BindSetting bind;

    public ArrayList<Setting<? extends Object>> settings = new ArrayList<>();

    public Feature(String name, Category category, String description) {
        this.name = name;
        this.category = category;
        this.description = description;
        this.bind = new BindSetting("Bind", Keyboard.KEY_NONE);
        this.settings.add(bind); // first row in the settings
    }

    public boolean visible() {
        return true;
    }

    public boolean alwaysOn() {
        return false;
    }

    // higher sorts first; 0 sorts by name
    public int sortPriority() {
        return 0;
    }

    public void forceEnable() {
        if (enabled) return;
        enabled = true;
        STATE_VERSION++;
        safeLifecycle("forceEnable", this::onEnable);
    }

    public String getFeatureName() {
        return name;
    }

    public Category getFeatureCategory() {
        return category;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void silentlyDisable() {
        enabled = false;
        STATE_VERSION++;
        ConfigManager.markDirty();
    }

    public void toggle() {
        if (alwaysOn() && enabled) return;

        enabled = !enabled;
        STATE_VERSION++;
        ConfigManager.markDirty();

        if (enabled) {
            safeLifecycle("onEnable", this::onEnable);
        } else {
            safeLifecycle("onDisable", this::onDisable);
        }
    }

    // hooks run from the keybind dispatcher and the render loop; a throwing hook must not crash the client
    private void safeLifecycle(String hook, Runnable call) {
        try {
            call.run();
        } catch (Throwable t) {
            System.err.println("[DogeHax] module error in " + hook + " of " + name + ": " + t);
        }
    }

    public void onEnable() {}
    public void onDisable() {}
    public void onUpdate() {}
    public void onRender2D() {}
    public void onRender3D(float partialTicks) {}
    public void onEvent(Event e) {}
    // called when the world is unloaded: drop anything that points at the old world
    public void onWorldUnload() {}
}