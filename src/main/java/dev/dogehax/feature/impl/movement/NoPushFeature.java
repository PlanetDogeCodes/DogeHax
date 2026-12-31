package dev.dogehax.feature.impl.movement;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;

public class NoPushFeature extends Feature {

    // Entity.applyEntityCollision skips the local player while this is on
    public static volatile boolean on = false;

    public NoPushFeature() {
        super("NoPush", Category.Movement, "Other entities can no longer push you around");
    }

    @Override
    public void onEnable() {
        super.onEnable();
        on = true;
    }

    @Override
    public void onDisable() {
        super.onDisable();
        on = false;
    }
}
