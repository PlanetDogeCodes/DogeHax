package dev.dogehax.feature.impl.combat;

import dev.dogehax.Category;
import java.util.Map;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.settings.impl.ModeSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemAxe;
import net.minecraft.item.ItemSword;
import net.minecraft.util.math.RayTraceResult;

public class AutoWeaponFeature extends Feature {

    public enum Weapon { Sword, Axe }

    public static ModeSetting<Weapon> weapon = new ModeSetting<>("Weapon", Weapon.Sword);
    public static DoubleSetting threshold = new DoubleSetting("Threshold", 4, 0, 10, 1);
    public static BooleanSetting antiBreak = new BooleanSetting("AntiBreak", false);

    public static dev.dogehax.settings.impl.ItemFilterSetting filter =
            new dev.dogehax.settings.impl.ItemFilterSetting("Filter");

    public AutoWeaponFeature() {
        super("AutoWeapon", Category.Combat, "Switches to your best weapon before attacking");
        settings.add(weapon);
        settings.add(threshold);
        settings.add(antiBreak);
        settings.add(filter);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.playerController == null || mc.world == null) return;
        if (mc.currentScreen != null) return;
        // do not pull the hotbar away while AutoEat or AutoSoup is eating
        if (dev.dogehax.feature.impl.player.AutoEatFeature.eatingActive || dev.dogehax.feature.impl.player.AutoSoupFeature.eatingActive) return;
        if (!mc.gameSettings.keyBindAttack.isKeyDown()) return;
        if (mc.objectMouseOver == null || mc.objectMouseOver.entityHit == null) return;

        int slotS = mc.player.inventory.currentItem;
        int slotA = mc.player.inventory.currentItem;
        double damageS = 0;
        double damageA = 0;

        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = mc.player.inventory.getStackInSlot(slot);
            if (stack.func_190926_b()) continue;
            if (!filter.passes(stack)) continue;
            if (antiBreak.getSettingValue() && stack.getMaxDamage() > 0
                    && stack.getMaxDamage() - stack.getItemDamage() <= 10) continue;

            if (stack.getItem() instanceof ItemSword) {
                double dmg = weaponDamage(stack.getItem());
                if (dmg > damageS) {
                    damageS = dmg;
                    slotS = slot;
                }
            } else if (stack.getItem() instanceof ItemAxe) {
                double dmg = weaponDamage(stack.getItem());
                if (dmg > damageA) {
                    damageA = dmg;
                    slotA = slot;
                }
            }
        }

        int best;
        if (weapon.getSettingValue() == Weapon.Sword) {
            best = (damageA - damageS > threshold.getSettingValue()) ? slotA : slotS;
        } else {
            best = (damageS - damageA > threshold.getSettingValue()) ? slotS : slotA;
        }

        if (best != mc.player.inventory.currentItem) {
            mc.player.inventory.currentItem = best;
        }
    }

    private static double weaponDamage(Item item) {
        try {
            com.google.common.collect.Multimap<String, net.minecraft.entity.ai.attributes.AttributeModifier> mods
                            = item.getItemAttributeModifiers(net.minecraft.inventory.EntityEquipmentSlot.MAINHAND);
            for (Map.Entry<String, net.minecraft.entity.ai.attributes.AttributeModifier> e : mods.entries()) {
                if (e.getKey().equals(net.minecraft.entity.SharedMonsterAttributes.ATTACK_DAMAGE
                                .getAttributeUnlocalizedName())) {
                    // 1.0 is the player's base damage; the modifier is the item's share
                    return 1.0 + e.getValue().getAmount();
                }
            }
        } catch (Throwable ignored) {
        }
        return 1.0;
    }
}
