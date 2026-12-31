package dev.dogehax.feature.impl.misc;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.util.EntityHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.EntityAnimal;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumHand;

public class AutoBreedFeature extends Feature {

    public static DoubleSetting range = new DoubleSetting("Range", 4.5, 1.0, 6.0, 0.1);
    public static DoubleSetting delay = new DoubleSetting("Delay", 10, 0, 40, 1);
    public static BooleanSetting rotate = new BooleanSetting("Rotate", true);
    public static BooleanSetting babies = new BooleanSetting("Babies", false);

    public static dev.dogehax.settings.impl.EntityFilterSetting filter =
            new dev.dogehax.settings.impl.EntityFilterSetting("Filter");

    private int cooldownTicks = 0;

    public AutoBreedFeature() {
        super("AutoBreed", Category.Miscellaneous, "Automatically breeds nearby animals with your held food");
        settings.add(range);
        settings.add(delay);
        settings.add(rotate);
        settings.add(babies);
        settings.add(filter);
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
        if (held.func_190926_b()) return;

        double rangeSq = range.getSettingValue() * range.getSettingValue();
        EntityAnimal best = null;
        double bestDist = Double.MAX_VALUE;

        for (Entity e : mc.world.loadedEntityList) {
            if (!(e instanceof EntityAnimal)) continue;
            if (!filter.passes(e)) continue;
            EntityAnimal animal = (EntityAnimal) e;
            if (animal.isDead || !animal.isEntityAlive()) continue;
            if (animal.isChild() && !babies.getSettingValue()) continue;
            double distSq = mc.player.getDistanceSq(animal.posX, animal.posY, animal.posZ);
            if (distSq > rangeSq || distSq >= bestDist) continue;
            // love mode is never synced to the client, so there is no love check here
            if (!animal.isBreedingItem(held)) continue;
            best = animal;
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
