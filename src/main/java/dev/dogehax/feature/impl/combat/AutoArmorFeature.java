package dev.dogehax.feature.impl.combat;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.settings.impl.ModeSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Enchantments;
import net.minecraft.init.Items;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;

public class AutoArmorFeature extends Feature {

    public enum ActMode { NoGui, Always }

    public enum Protection { Protection, Blast, Fire, Projectile }

    public static ModeSetting<ActMode> mode = new ModeSetting<>("Mode", ActMode.NoGui);
    public static DoubleSetting delay = new DoubleSetting("SwapDelay", 2, 0, 20, 1);

    public static dev.dogehax.settings.impl.ItemFilterSetting filter =
            new dev.dogehax.settings.impl.ItemFilterSetting("Filter");
    public static BooleanSetting antiBreak = new BooleanSetting("AntiBreak", false);
    public static DoubleSetting minDurability = new DoubleSetting("MinDurability", 10, 1, 50, 1);
    public static ModeSetting<Protection> preferredProtection = new ModeSetting<>("PreferredProtection", Protection.Protection);
    public static BooleanSetting blastLeggings = new BooleanSetting("BlastLeggings", false);
    public static BooleanSetting ignoreElytra = new BooleanSetting("IgnoreElytra", true);

    private int timer = 0;

    // container slots 5-8 are helmet, chest, legs, boots
    private static final EntityEquipmentSlot[] SLOTS = { EntityEquipmentSlot.HEAD, EntityEquipmentSlot.CHEST,
            EntityEquipmentSlot.LEGS, EntityEquipmentSlot.FEET };

    public AutoArmorFeature() {
        super("AutoArmor", Category.Combat, "Equips your best armor automatically");
        settings.add(mode);
        settings.add(filter);
        settings.add(delay);
        settings.add(antiBreak);
        settings.add(minDurability);
        settings.add(preferredProtection);
        settings.add(blastLeggings);
        settings.add(ignoreElytra);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.playerController == null) return;

        if (mc.currentScreen != null
                && !(mode.getSettingValue() == ActMode.Always && mc.currentScreen instanceof GuiInventory)) {
            return;
        }
        // never click while the player is holding an item on the cursor
        if (!mc.player.inventory.getItemStack().func_190926_b()) return;

        if (timer > 0) {
            timer--;
            return;
        }

        for (int i = 0; i < 4; i++) {
            int armorSlotId = 5 + i;
            if (i == 1 && mc.player.isElytraFlying()) continue;
            ItemStack worn = mc.player.inventory.armorInventory.get(3 - i); // armorInventory[0] is boots
            if (i == 1 && ignoreElytra.getSettingValue() && worn.getItem() == Items.ELYTRA) continue;
            if (!worn.func_190926_b() && EnchantmentHelper.func_190938_b(worn)) continue; // binding curse: keep it on

            int bestInv = -1;
            double bestScore = -1;
            for (int invSlot = 0; invSlot < 36; invSlot++) {
                ItemStack stack = mc.player.inventory.getStackInSlot(invSlot);
                if (stack.func_190926_b() || !(stack.getItem() instanceof ItemArmor)) continue;
                ItemArmor armor = (ItemArmor) stack.getItem();
                if (armor.armorType != SLOTS[i]) continue;
                if (!filter.passes(stack)) continue;
                if (antiBreak.getSettingValue()
                        && stack.getMaxDamage() - stack.getItemDamage() <= minDurability.getSettingValue()) continue;
                double score = score(stack, SLOTS[i]);
                if (score > bestScore) {
                    bestScore = score;
                    bestInv = invSlot;
                }
            }

            // a worn elytra (or any non-armor piece) scores zero instead of throwing
            double wornScore = worn.func_190926_b() || !(worn.getItem() instanceof ItemArmor) ? 0 : score(worn, SLOTS[i]);
            if (bestInv != -1 && bestScore > wornScore) {
                equip(mc, bestInv, armorSlotId);
                timer = (int) Math.max(0, delay.getSettingValue());
                return;
            }
        }
    }

    private static double score(ItemStack stack, EntityEquipmentSlot slot) {
        ItemArmor armor = (ItemArmor) stack.getItem();
        double base = armor.damageReduceAmount + armor.getArmorMaterial().getToughness();
        Enchantment preferred = preferredEnchantment(slot);
        double ench = 3 * EnchantmentHelper.getEnchantmentLevel(preferred, stack)
                + EnchantmentHelper.getEnchantmentLevel(Enchantments.PROTECTION, stack)
                + EnchantmentHelper.getEnchantmentLevel(Enchantments.BLAST_PROTECTION, stack)
                + EnchantmentHelper.getEnchantmentLevel(Enchantments.FIRE_PROTECTION, stack)
                + EnchantmentHelper.getEnchantmentLevel(Enchantments.PROJECTILE_PROTECTION, stack)
                + EnchantmentHelper.getEnchantmentLevel(Enchantments.UNBREAKING, stack);
        double durability = stack.getMaxDamage() <= 0 ? 1.0
                : (double) (stack.getMaxDamage() - stack.getItemDamage()) / (double) stack.getMaxDamage();
        return (base * 2 + ench) * Math.max(0.0, Math.min(1.0, durability));
    }

    private static Enchantment preferredEnchantment(EntityEquipmentSlot slot) {
        if (blastLeggings.getSettingValue() && slot == EntityEquipmentSlot.LEGS) {
            return Enchantments.BLAST_PROTECTION;
        }
        switch (preferredProtection.getSettingValue()) {
            case Blast: return Enchantments.BLAST_PROTECTION;
            case Fire: return Enchantments.FIRE_PROTECTION;
            case Projectile: return Enchantments.PROJECTILE_PROTECTION;
            default: return Enchantments.PROTECTION;
        }
    }

    private static void equip(Minecraft mc, int invSlot, int armorSlotId) {
        EntityPlayer player = mc.player;
        int windowId = player.openContainer.windowId;
        // container layout: main inventory is 9-35 and the hotbar is 36-44
        int containerSlot = invSlot < 9 ? 36 + invSlot : invSlot;

        if (player.inventory.armorInventory.get(8 - armorSlotId).func_190926_b()) {
            mc.playerController.windowClick(windowId, containerSlot, 0, ClickType.QUICK_MOVE, player);
        } else {
            // pick up the new piece, swap it into the armor slot, drop the old one in the first empty slot
            int empty = firstEmptyContainerSlot(mc);
            if (empty == -1) return;
            mc.playerController.windowClick(windowId, containerSlot, 0, ClickType.PICKUP, player);
            mc.playerController.windowClick(windowId, armorSlotId, 0, ClickType.PICKUP, player);
            mc.playerController.windowClick(windowId, empty, 0, ClickType.PICKUP, player);
        }
    }

    private static int firstEmptyContainerSlot(Minecraft mc) {
        for (int invSlot = 9; invSlot < 36; invSlot++) {
            if (mc.player.inventory.getStackInSlot(invSlot).func_190926_b()) return invSlot;
        }
        for (int invSlot = 36; invSlot < 45; invSlot++) {
            if (mc.player.inventory.getStackInSlot(invSlot - 36).func_190926_b()) return invSlot;
        }
        return -1;
    }

    @Override
    public void onDisable() {
        super.onDisable();
        timer = 0;
    }
}
