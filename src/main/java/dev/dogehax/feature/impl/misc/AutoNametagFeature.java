package dev.dogehax.feature.impl.misc;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.util.EntityHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumHand;

public class AutoNametagFeature extends Feature {

    public static DoubleSetting radius = new DoubleSetting("Radius", 5, 1, 6, 0.1);
    public static DoubleSetting delay = new DoubleSetting("Delay", 10, 0, 40, 1);
    public static BooleanSetting renametag = new BooleanSetting("Renametag", true);

    public static dev.dogehax.settings.impl.EntityFilterSetting filter =
            new dev.dogehax.settings.impl.EntityFilterSetting("Filter");
    public static BooleanSetting rotate = new BooleanSetting("Rotate", true);

    private int cooldownTicks = 0;

    public AutoNametagFeature() {
        super("AutoNametag", Category.Miscellaneous, "Automatically name-tags nearby unnamed mobs");
        settings.add(radius);
        settings.add(delay);
        settings.add(renametag);
        settings.add(filter);
        settings.add(rotate);
    }

    private int scanGap;

    @Override
    public void onUpdate() {
        if (cooldownTicks > 0) {
            cooldownTicks--;
            return;
        }
        if (scanGap > 0) {
            scanGap--;
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null || mc.playerController == null) return;
        if (mc.currentScreen != null) return;
        if (mc.player.isSpectator()) return;

        ItemStack held = mc.player.getHeldItem(EnumHand.MAIN_HAND);
        if (held.func_190926_b() || held.getItem() != Items.NAME_TAG) return;
        // an un-renamed tag does nothing on use, so never click with one
        if (!held.hasDisplayName()) return;

        double radiusSq = radius.getSettingValue() * radius.getSettingValue();
        EntityLivingBase best = null;
        double bestDist = Double.MAX_VALUE;

        for (Entity e : mc.world.loadedEntityList) {
            if (!(e instanceof EntityLivingBase) || e instanceof EntityPlayer) continue;
            if (!filter.passes(e)) continue;
            EntityLivingBase living = (EntityLivingBase) e;
            if (living.isDead || !living.isEntityAlive()) continue;
            if (!living.getCustomNameTag().isEmpty()) {
                if (!renametag.getSettingValue()
                        || living.getCustomNameTag().equals(held.getDisplayName())) {
                    continue;
                }
            }
            double distSq = mc.player.getDistanceSq(living.posX, living.posY, living.posZ);
            if (distSq > radiusSq || distSq >= bestDist) continue;
            best = living;
            bestDist = distSq;
        }
        if (best == null) {
            scanGap = 3; // idle: one rescan every 4 ticks is enough
            return;
        }

        if (rotate.getSettingValue()
                && !dev.dogehax.feature.impl.combat.KillAuraFeature.steeringNow()) {
            // an aura steering the camera owns it this tick - our write would clobber it
            mc.player.rotationYaw = EntityHelper.yawTo(best);
            mc.player.rotationPitch = EntityHelper.pitchTo(best);
        }

        mc.playerController.interactWithEntity(mc.player, best, EnumHand.MAIN_HAND);
        mc.player.swingArm(EnumHand.MAIN_HAND);
        cooldownTicks = (int) Math.max(1, delay.getSettingValue().doubleValue());
    }

    @Override
    public void onDisable() {
        super.onDisable();
        cooldownTicks = 0;
    }
}
