package dev.dogehax.modern;


import com.google.common.collect.Multimap;

import net.lax1dude.eaglercraft.EaglercraftUUID;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;

public class ModernArmorItem extends ItemArmor {

    // the vanilla per-slot armor modifier UUIDs: matching them replaces the slot's modifier instead of stacking a second one
    private static final net.lax1dude.eaglercraft.EaglercraftUUID[] DOGEHAX_ARMOR_MODIFIERS =
            new net.lax1dude.eaglercraft.EaglercraftUUID[] {
                    net.lax1dude.eaglercraft.EaglercraftUUID.fromString("845DB27C-C624-495F-8C9F-6020A9A58B6B"),
                    net.lax1dude.eaglercraft.EaglercraftUUID.fromString("D8499B04-0E66-4726-AB29-64469D734E0D"),
                    net.lax1dude.eaglercraft.EaglercraftUUID.fromString("9F3D476D-C118-4544-8365-64846904B48E"),
                    net.lax1dude.eaglercraft.EaglercraftUUID.fromString("2AD3F246-FEE1-4E67-B886-69FD380BB150") };

    private final String materialKey;
    private final int protection;
    private final float toughness;
    private final int enchantability;
    private double knockbackResistance;

    public ModernArmorItem(String name, String materialKey, EntityEquipmentSlot slot,
                           int protection, float toughness, int enchantability, int maxUses) {
        super(ItemArmor.ArmorMaterial.DIAMOND, 2, slot);
        this.materialKey = materialKey;
        this.protection = protection;
        this.toughness = toughness;
        this.enchantability = enchantability;
        this.setMaxDamage(maxUses);
        this.maxStackSize = 1;
        this.setUnlocalizedName("dogehax_" + name);
    }

    public ModernArmorItem setKnockbackResistance(double kb) {
        this.knockbackResistance = kb;
        return this;
    }

    public ResourceLocation getModernArmorTexture(EntityEquipmentSlot slot) {
        boolean legs = slot == EntityEquipmentSlot.LEGS;
        return new ResourceLocation("minecraft",
                "textures/models/armor/dogehax_" + materialKey + "_layer_" + (legs ? 2 : 1) + ".png");
    }

    @Override
    public int getItemEnchantability() {
        return this.enchantability;
    }

    @Override
    public Multimap<String, AttributeModifier> getItemAttributeModifiers(EntityEquipmentSlot equipmentSlot) {
        // new multimap instead of removeAll: TeaVM's WASM-GC runtime lacks the Guava path removeAll() calls
        Multimap<String, AttributeModifier> out = com.google.common.collect.HashMultimap.create();
        if (equipmentSlot == this.armorType) {
            out.put(SharedMonsterAttributes.ARMOR.getAttributeUnlocalizedName(),
                    new AttributeModifier(DOGEHAX_ARMOR_MODIFIERS[equipmentSlot.getIndex()],
                            "Armor modifier", (double) this.protection, 0));
            out.put(SharedMonsterAttributes.ARMOR_TOUGHNESS.getAttributeUnlocalizedName(),
                    new AttributeModifier(DOGEHAX_ARMOR_MODIFIERS[equipmentSlot.getIndex()],
                            "Armor toughness", (double) this.toughness, 0));
            if (this.knockbackResistance > 0.0D) {
                out.put(SharedMonsterAttributes.KNOCKBACK_RESISTANCE.getAttributeUnlocalizedName(),
                        new AttributeModifier(DOGEHAX_ARMOR_MODIFIERS[equipmentSlot.getIndex()],
                                "Knockback resistance", this.knockbackResistance, 0));
            }
        }
        return out;
    }

    @Override
    public boolean getIsRepairable(ItemStack toRepair, ItemStack repair) {
        return ModernBehavior.isRepairItem(this, repair);
    }

}
