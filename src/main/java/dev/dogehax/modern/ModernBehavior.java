package dev.dogehax.modern;

import net.minecraft.entity.projectile.EntityWindCharge;
import net.minecraft.init.Items;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

public final class ModernBehavior {

    private ModernBehavior() {}

    // Stats order: damage, attackSpeed, efficiency, enchantability, maxUses
    private static final ModernToolItems.Stats NETHERITE_TOOL =
            new ModernToolItems.Stats(5.0F, -2.8F, 9.0F, 15, 2031);
    private static final ModernToolItems.Stats COPPER_TOOL =
            new ModernToolItems.Stats(3.0F, -2.9F, 5.5F, 14, 190);

    private static final class ArmorStats {
        final int[] prot = new int[4]; // indexed by EntityEquipmentSlot.getIndex(): feet=0, legs=1, chest=2, head=3
        final float toughness;
        final int factor;
        final int ench;

        ArmorStats(int head, int chest, int legs, int feet, float toughness, int factor, int ench) {
            prot[3] = head;
            prot[2] = chest;
            prot[1] = legs;
            prot[0] = feet;
            this.toughness = toughness;
            this.factor = factor;
            this.ench = ench;
        }
    }

    private static final ArmorStats NETHERITE_ARMOR = new ArmorStats(3, 8, 6, 3, 3.0F, 37, 15);
    private static final ArmorStats COPPER_ARMOR = new ArmorStats(2, 5, 4, 2, 1.0F, 15, 14);
    private static final ArmorStats TURTLE_ARMOR = new ArmorStats(2, 0, 0, 0, 2.0F, 25, 10);

    // ItemArmor.MAX_DAMAGE_ARRAY: feet, legs, chest, head
    private static final int[] SLOT_DURABILITY = {13, 15, 16, 11};

    public static Item create(String name) {
        if ("wind_charge".equals(name) || "ice_ball".equals(name)) {
            return new ModernWindChargeItem(name);
        }

        ArmorStats armor = armorStats(name);
        if (armor != null) {
            ModernArmorItem item = new ModernArmorItem(name, armorKey(name), slotFor(name),
                    armor.prot[slotFor(name).getIndex()], armor.toughness, armor.ench,
                    SLOT_DURABILITY[slotFor(name).getIndex()] * armor.factor);
            if (armorKey(name).equals("netherite")) {
                item.setKnockbackResistance(0.1D); // +0.1 knockback resistance per netherite piece
            }
            return item;
        }
        if ("turtle_helmet".equals(name)) {
            return new ModernArmorItem(name, "turtle", EntityEquipmentSlot.HEAD,
                    2, 0.0F, 10, 275);
        }

        if (name.endsWith("_sword") || name.endsWith("_spear")) {
            ModernToolItems.Stats s = materialOf(name);
            float damage = "netherite_sword".equals(name) ? 7.0F
                    : "netherite_spear".equals(name) ? 7.5F
                    : name.contains("spear") ? s.damage + 1.0F
                    : s.damage + 3.0F;
            double speed = name.contains("spear") ? -2.6D : -2.4D;
            return new ModernSwordItem(name, damage, speed, s.efficiency, s.enchantability, s.maxUses);
        }
        if ("mace".equals(name)) {
            // 6 damage (modifier 5) and 0.6 attack speed (modifier -3.4)
            return new ModernSwordItem(name, 5.0F, -3.4D, 8.0F, 15, 500);
        }

        ModernToolItems.Stats s = materialOf(name);
        if (name.endsWith("_pickaxe")) {
            return new ModernToolItems.Pickaxe(name, pickStats(s));
        }
        if (name.endsWith("_axe")) {
            return new ModernToolItems.Axe(name, axeStats(s));
        }
        if (name.endsWith("_shovel")) {
            return new ModernToolItems.Shovel(name, shovelStats(s));
        }
        if (name.endsWith("_hoe")) {
            return new ModernToolItems.Hoe(name, hoeStats(s));
        }

        int[] food = foodStats(name);
        if (food != null) {
            return new ModernFoodItem(name, food[0], food[1] / 10.0F);
        }

        if (name.endsWith("_egg") && !name.contains("turtle")) {
            // 1.12 has no entity for the modern mobs these spawn
            return new ModernItem(name);
        }

        return new ModernItem(name);
    }

    private static ModernToolItems.Stats materialOf(String name) {
        return name.startsWith("netherite") || name.startsWith("diamond") && !name.contains("spear")
                ? NETHERITE_TOOL
                : name.startsWith("copper") || name.startsWith("stone") || name.startsWith("wooden")
                        || name.startsWith("iron") || name.startsWith("golden")
                        ? COPPER_TOOL // closest 1.12 stand-in for the lower tiers
                        : NETHERITE_TOOL;
    }

    private static ModernToolItems.Stats pickStats(ModernToolItems.Stats s) {
        return new ModernToolItems.Stats(s.damage, -2.8F, s.efficiency, s.enchantability, s.maxUses);
    }

    private static ModernToolItems.Stats axeStats(ModernToolItems.Stats s) {
        return new ModernToolItems.Stats(s.damage + 4.0F, -3.0F, s.efficiency, s.enchantability, s.maxUses);
    }

    private static ModernToolItems.Stats shovelStats(ModernToolItems.Stats s) {
        return new ModernToolItems.Stats(s.damage + 0.5F, -3.0F, s.efficiency, s.enchantability, s.maxUses);
    }

    private static ModernToolItems.Stats hoeStats(ModernToolItems.Stats s) {
        return new ModernToolItems.Stats(0.0F, 0.0F, s.efficiency, s.enchantability, s.maxUses);
    }

    private static ArmorStats armorStats(String name) {
        if (name.startsWith("netherite_helmet") || name.startsWith("netherite_chestplate")
                || name.startsWith("netherite_leggings") || name.startsWith("netherite_boots")) {
            return NETHERITE_ARMOR;
        }
        if (name.startsWith("copper_helmet") || name.startsWith("copper_chestplate")
                || name.startsWith("copper_leggings") || name.startsWith("copper_boots")) {
            return COPPER_ARMOR;
        }
        return null;
    }

    private static String armorKey(String name) {
        if (name.startsWith("netherite_")) {
            return "netherite";
        }
        if (name.startsWith("copper_")) {
            return "copper";
        }
        return "turtle";
    }

    private static EntityEquipmentSlot slotFor(String name) {
        if (name.contains("helmet")) {
            return EntityEquipmentSlot.HEAD;
        }
        if (name.contains("chestplate")) {
            return EntityEquipmentSlot.CHEST;
        }
        if (name.contains("leggings")) {
            return EntityEquipmentSlot.LEGS;
        }
        return EntityEquipmentSlot.FEET;
    }

    // {hunger, saturation * 10}, or null
    private static int[] foodStats(String name) {
        switch (name) {
            case "glow_berries":
            case "sweet_berries":
                return new int[] {2, 4};
            case "dried_kelp":
                return new int[] {1, 6};
            case "honey_bottle":
                return new int[] {6, 12};
            case "suspicious_stew":
                return new int[] {6, 6};
            case "chorus_fruit":
                return new int[] {4, 24};
            default:
                return null;
        }
    }

    // the vanilla diamond check must come first: a plain Items.DIAMOND has no modern name
    public static boolean isRepairItem(Item gear, ItemStack repair) {
        if (repair == null || repair.func_190926_b()) {
            return false;
        }
        String gearName = gear instanceof ModernItem ? ((ModernItem) gear).getModernName() : "";
        if (gearName.startsWith("diamond")) {
            if (repair.getItem() == net.minecraft.init.Items.DIAMOND) {
                return true;
            }
            return "diamond".equals(ModernItems.toModernName(repair));
        }
        String name = ModernItems.toModernName(repair);
        if (name == null) {
            return false;
        }
        if (gearName.startsWith("netherite")) {
            return "netherite_ingot".equals(name);
        }
        if (gearName.startsWith("copper")) {
            return "copper_ingot".equals(name);
        }
        if (gearName.startsWith("turtle")) {
            return "turtle_scute".equals(name);
        }
        return false;
    }
}
