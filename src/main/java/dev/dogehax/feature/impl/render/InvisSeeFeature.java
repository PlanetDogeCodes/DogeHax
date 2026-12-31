package dev.dogehax.feature.impl.render;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityArmorStand;
import net.minecraft.entity.player.EntityPlayer;

public class InvisSeeFeature extends Feature {

    public static BooleanSetting players = new BooleanSetting("Players", true);

    public static dev.dogehax.settings.impl.EntityFilterSetting filter =
            new dev.dogehax.settings.impl.EntityFilterSetting("Filter");

    public static BooleanSetting nametags = new BooleanSetting("Nametags", true);

    public static BooleanSetting mobs = new BooleanSetting("Mobs", false);

    // spectator players render like everyone else
    public static BooleanSetting spectators = new BooleanSetting("Spectators", true);

    private static InvisSeeFeature INSTANCE;

    public InvisSeeFeature() {
        super("InvisSee", Category.Render, "Shows invisible players with their skin and nametag");
        INSTANCE = this;
        settings.add(players);
        settings.add(filter);
        settings.add(nametags);
        settings.add(mobs);
        settings.add(spectators);
    }

    @Override
    public void onEnable() {
        super.onEnable();
        INSTANCE = this;
    }

    // onDisable must not null INSTANCE: the hooks check isEnabled(), and each feature is constructed only once

    // called from RenderLivingBase's model-visible check
    public static boolean shouldShowModel(Entity e) {
        try {
            if (INSTANCE == null || !INSTANCE.isEnabled()) return false;
            return covered(e);
        } catch (Throwable t) {
            return false;
        }
    }

    // called from isInvisibleToPlayer, which gates the nametag
    public static boolean shouldShowNametag(Entity e) {
        try {
            if (INSTANCE == null || !INSTANCE.isEnabled()) return false;
            return nametags.getSettingValue() && covered(e);
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean covered(Entity e) {
        if (e == null || !e.isInvisible()) return false;
        // armor stands are never revealed: servers use invisible ones as hologram text
        if (e instanceof EntityArmorStand) return false;
        // an invisible spectator is revealed when Spectators is on
        if (e instanceof EntityPlayer && ((EntityPlayer) e).isSpectator()) {
            return spectators.getSettingValue();
        }
        if (!filter.filter().isOff()) return filter.passes(e);
        if (e instanceof EntityPlayer) return players.getSettingValue();
        if (e instanceof EntityLivingBase) return mobs.getSettingValue();
        return false;
    }

    // also called from the integrated server's tracking code
    public static boolean showSpectators() {
        try {
            return INSTANCE != null && INSTANCE.isEnabled() && spectators.getSettingValue();
        } catch (Throwable t) {
            return false;
        }
    }
}
