package dev.dogehax.feature.impl.misc;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.util.EntityHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.EntitySheep;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumHand;

public class AutoShearerFeature extends Feature {

    public static DoubleSetting range = new DoubleSetting("Range", 5, 1, 6, 0.1);
    public static DoubleSetting delay = new DoubleSetting("Delay", 10, 0, 40, 1);
    public static BooleanSetting antiBreak = new BooleanSetting("AntiBreak", false);

    public static dev.dogehax.settings.impl.EntityFilterSetting filter =
            new dev.dogehax.settings.impl.EntityFilterSetting("Filter");
    public static BooleanSetting rotate = new BooleanSetting("Rotate", true);

    private int cooldownTicks = 0;

    public AutoShearerFeature() {
        super("AutoShearer", Category.Miscellaneous, "Automatically shears sheep with your held shears");
        settings.add(range);
        settings.add(delay);
        settings.add(antiBreak);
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
        if (held.func_190926_b() || held.getItem() != Items.SHEARS) return;
        // one durability left means the next shear would break the shears
        if (antiBreak.getSettingValue() && held.getItemDamage() >= held.getMaxDamage() - 1) {
            return;
        }

        double rangeSq = range.getSettingValue() * range.getSettingValue();
        EntitySheep best = null;
        double bestDist = Double.MAX_VALUE;

        for (Entity e : mc.world.loadedEntityList) {
            if (!(e instanceof EntitySheep)) continue;
            if (!filter.passes(e)) continue;
            EntitySheep sheep = (EntitySheep) e;
            if (sheep.isDead || !sheep.isEntityAlive()) continue;
            if (sheep.getSheared()) continue;
            if (sheep.isChild()) continue;
            double distSq = mc.player.getDistanceSq(sheep.posX, sheep.posY, sheep.posZ);
            if (distSq > rangeSq || distSq >= bestDist) continue;
            best = sheep;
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
