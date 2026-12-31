package dev.dogehax.feature.impl.render;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;

public class CameraNoClipFeature extends Feature {

    // EntityRenderer.orientCamera skips its block raytrace while this is on
    public static volatile boolean on = false;

    public CameraNoClipFeature() {
        super("CameraNoClip", Category.Render, "Third person camera goes straight through walls instead of stopping at them");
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
