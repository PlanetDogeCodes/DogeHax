package dev.dogehax.feature.impl.render;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.client.Minecraft;

public class ChamsFeature extends Feature {

    public static BooleanSetting players = new BooleanSetting("Players", true);
    public static BooleanSetting mobs = new BooleanSetting("Mobs", false);
    public static dev.dogehax.settings.impl.EntityFilterSetting filter =
            new dev.dogehax.settings.impl.EntityFilterSetting("Filter");

    private static ChamsFeature INSTANCE;

    public ChamsFeature() {
        super("Chams", Category.Render, "Renders players and mobs through walls as full models");
        INSTANCE = this;
        settings.add(players);
        settings.add(mobs);
        settings.add(filter);
    }

    @Override
    public void onEnable() {
        super.onEnable();
        INSTANCE = this;
    }

    // INSTANCE is never nulled on disable: the hooks check isEnabled(), and each feature is built once

    public static boolean shouldCham(Entity e) {
        try {
            if (INSTANCE == null || !INSTANCE.isEnabled()) return false;
            return covered(e);
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean covered(Entity e) {
        if (e == null || e == Minecraft.getMinecraft().player) return false;
        if (e instanceof EntityLivingBase && ((EntityLivingBase) e).deathTime > 0) {
            return false;
        }
        if (!filter.filter().isOff()) return filter.passes(e);
        if (e instanceof EntityPlayer) return players.getSettingValue();
        if (e instanceof EntityLivingBase) return mobs.getSettingValue();
        return false;
    }
}
