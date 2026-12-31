package dev.dogehax.feature.impl.misc;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.util.EntityHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityMinecartEmpty;
import net.minecraft.entity.passive.AbstractHorse;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.entity.passive.EntitySkeletonHorse;
import net.minecraft.entity.passive.EntityZombieHorse;
import net.minecraft.util.EnumHand;

public class AutoMountFeature extends Feature {

    public static DoubleSetting range = new DoubleSetting("Range", 4, 1, 6, 0.1);
    public static BooleanSetting hostileOnly = new BooleanSetting("Hostile Only", false);

    public static dev.dogehax.settings.impl.EntityFilterSetting filter =
            new dev.dogehax.settings.impl.EntityFilterSetting("Filter");
    public static BooleanSetting checkSaddle = new BooleanSetting("CheckSaddle", false);
    public static BooleanSetting rotate = new BooleanSetting("Rotate", true);
    public static DoubleSetting delay = new DoubleSetting("Delay", 10, 0, 40, 1);

    private int cooldownTicks = 0;

    public AutoMountFeature() {
        super("AutoMount", Category.Miscellaneous, "Automatically mounts rideable entities with an empty hand");
        settings.add(range);
        settings.add(hostileOnly);
        settings.add(filter);
        settings.add(checkSaddle);
        settings.add(rotate);
        settings.add(delay);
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
        if (mc.player.isRiding()) return;
        if (mc.player.isSneaking()) return;

        if (!mc.player.getHeldItem(EnumHand.MAIN_HAND).func_190926_b()) return;

        double rangeSq = range.getSettingValue() * range.getSettingValue();
        Entity best = null;
        double bestDist = Double.MAX_VALUE;

        for (Entity e : mc.world.loadedEntityList) {
            if (e == mc.player || e.isDead || !e.isEntityAlive() || e.isBeingRidden()) continue;
            if (!filter.passes(e)) continue;
            if (e.getDistanceSq(mc.player.posX, mc.player.posY, mc.player.posZ) > rangeSq) continue;

            boolean rideable;
            if (hostileOnly.getSettingValue()) {
                rideable = e instanceof EntitySkeletonHorse || e instanceof EntityZombieHorse;
            } else {
                rideable = isRideable(e);
            }
            if (!rideable) continue;

            double distSq = mc.player.getDistanceSq(e.posX, e.posY, e.posZ);
            if (distSq >= bestDist) continue;
            best = e;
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
        // an untamed horse refuses every click, so throttle instead of re-clicking each tick
        cooldownTicks = Math.max(1, (int) delay.getSettingValue().doubleValue());
    }

    @Override
    public void onDisable() {
        super.onDisable();
        cooldownTicks = 0;
    }

    private boolean isRideable(Entity e) {
        if (e instanceof AbstractHorse) {
            // skeleton and zombie horses can never be saddled
            boolean unSaddleable = e instanceof net.minecraft.entity.passive.EntitySkeletonHorse
                    || e instanceof net.minecraft.entity.passive.EntityZombieHorse;
            if (!unSaddleable && checkSaddle.getSettingValue() && !((AbstractHorse) e).isHorseSaddled()) {
                return false;
            }
            return true;
        }
        if (e instanceof EntityPig) return ((EntityPig) e).getSaddled();
        if (e instanceof net.minecraft.entity.item.EntityBoat) return true;
        if (e instanceof EntityMinecartEmpty) return true;
        return false;
    }
}
