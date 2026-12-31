package dev.dogehax.feature.impl.combat;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.util.EntityHelper;
import dev.dogehax.util.RotationUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemAxe;
import net.minecraft.item.ItemSword;
import net.minecraft.util.EnumHand;

public class TriggerBotFeature extends Feature {

    public static DoubleSetting range = new DoubleSetting("Range", 3.0, 2.0, 6.0, 0.1);
    public static DoubleSetting minDelay = new DoubleSetting("MinDelay", 0, 0, 20, 1);
    public static DoubleSetting maxDelay = new DoubleSetting("MaxDelay", 2, 0, 20, 1);
    public static BooleanSetting smartDelay = new BooleanSetting("SmartDelay", false);
    public static BooleanSetting onlyWeapon = new BooleanSetting("OnlyWeapon", false);
    public static BooleanSetting pauseOnUse = new BooleanSetting("PauseOnUse", false);
    public static BooleanSetting cooldown = new BooleanSetting("WaitCooldown", true);
    public static BooleanSetting players = new BooleanSetting("Players", true);
    public static BooleanSetting monsters = new BooleanSetting("Monsters", true);
    public static BooleanSetting animals = new BooleanSetting("Animals", false);

    public static dev.dogehax.settings.impl.EntityFilterSetting filter =
            new dev.dogehax.settings.impl.EntityFilterSetting("Filter");

    private int cooldownTicks = 0;

    public TriggerBotFeature() {
        super("TriggerBot", Category.Combat, "Attacks the entity under your crosshair while attacking");
        settings.add(range);
        settings.add(minDelay);
        settings.add(maxDelay);
        settings.add(smartDelay);
        settings.add(onlyWeapon);
        settings.add(pauseOnUse);
        settings.add(cooldown);
        settings.add(players);
        settings.add(monsters);
        settings.add(animals);
        settings.add(filter);
    }

    @Override
    public void onUpdate() {
        if (cooldownTicks > 0) {
            cooldownTicks--;
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null || mc.playerController == null) return;
        if (mc.currentScreen != null) return;
        if (mc.player.isSpectator()) return;
        if (!mc.gameSettings.keyBindAttack.isKeyDown()) return;
        if (pauseOnUse.getSettingValue() && mc.player.isHandActive()) return;
        if (onlyWeapon.getSettingValue()) {
            net.minecraft.item.ItemStack held = mc.player.getHeldItemMainhand();
            if (held.func_190926_b() || !(held.getItem() instanceof ItemSword
                    || held.getItem() instanceof ItemAxe)) return;
        }
        if (mc.objectMouseOver == null || mc.objectMouseOver.entityHit == null) return;

        Entity hit = mc.objectMouseOver.entityHit;
        if (!(hit instanceof EntityLivingBase) || !EntityHelper.isCandidate(hit)) return;
        if (!EntityHelper.passesFilters(hit, players.getSettingValue(),
                monsters.getSettingValue(), animals.getSettingValue(), filter)) return;
        // the server drops hits past its own reach, even when the crosshair ray reaches
        if (!EntityHelper.inAttackRange(mc, hit, range.getSettingValue())) return;

        // a real client never sends two attack packets in one tick
        if (dev.dogehax.util.RotationUtil.swungThisTick()) return;

        if (smartDelay.getSettingValue() && ((EntityLivingBase) hit).hurtTime > 0) return;

        if (cooldown.getSettingValue() && mc.player.getCooledAttackStrength(0.5F) < 0.95F) return;

        // a charging mace may hold the swing; the cooldown only starts when a swing goes out
        if (MaceKillFeature.preAttackPacket(hit)) {
            CriticalsFeature.preAttackPacket();
            mc.playerController.attackEntity(mc.player, hit);
            mc.player.swingArm(EnumHand.MAIN_HAND);
            dev.dogehax.util.RotationUtil.noteSwing();
            cooldownTicks = RotationUtil.humanDelay(
                    Math.min(minDelay.getSettingValue().intValue(), maxDelay.getSettingValue().intValue()),
                    Math.max(minDelay.getSettingValue().intValue(), maxDelay.getSettingValue().intValue()));
        }
    }

    @Override
    public void onDisable() {
        super.onDisable();
        cooldownTicks = 0;
    }
}
