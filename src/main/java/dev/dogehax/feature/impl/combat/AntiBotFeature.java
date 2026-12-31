package dev.dogehax.feature.impl.combat;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;

public class AntiBotFeature extends Feature {

    public static BooleanSetting tabList = new BooleanSetting("TabList", false);
    public static BooleanSetting zeroHealth = new BooleanSetting("ZeroHealth", true);
    public static BooleanSetting entityId = new BooleanSetting("EntityID", true);
    public static BooleanSetting zeroPing = new BooleanSetting("ZeroPing", false);
    public static BooleanSetting customName = new BooleanSetting("CustomName", false);

    private static AntiBotFeature INSTANCE;

    public AntiBotFeature() {
        super("AntiBot", Category.Combat, "Hides fake players from your auras and overlays");
        INSTANCE = this;
        settings.add(tabList);
        settings.add(zeroHealth);
        settings.add(entityId);
        settings.add(zeroPing);
        settings.add(customName);
    }

    @Override
    public void onEnable() {
        super.onEnable();
        INSTANCE = this;
    }

    // INSTANCE is never nulled on disable: the hooks check isEnabled(), and each feature is built once

    public static boolean isBot(EntityLivingBase e) {
        try {
            if (INSTANCE == null || !INSTANCE.isEnabled()) return false;
            if (!(e instanceof EntityPlayer)) return false;
            Minecraft mc = Minecraft.getMinecraft();
            EntityPlayer p = (EntityPlayer) e;

            if (entityId.getSettingValue() && p.getEntityId() < 1) return true;
            if (zeroHealth.getSettingValue() && p.getMaxHealth() <= 0.0F) return true;
            if (customName.getSettingValue() && p.hasCustomName()) return true;

            if (tabList.getSettingValue() || zeroPing.getSettingValue()) {
                NetworkPlayerInfo info = mc.getConnection() == null
                        ? null : mc.getConnection().getPlayerInfo(p.getGameProfile().getId());
                if (info == null) {
                    return tabList.getSettingValue();
                }
                if (zeroPing.getSettingValue() && info.getResponseTime() <= 0) return true;
            }
        } catch (Throwable ignored) {
            return false;
        }
        return false;
    }
}
