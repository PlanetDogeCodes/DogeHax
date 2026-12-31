package dev.dogehax.modern;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemAxe;
import net.minecraft.item.ItemHoe;
import net.minecraft.item.ItemPickaxe;
import net.minecraft.item.ItemSpade;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemTool;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import com.google.common.collect.Multimap;

public final class ModernToolItems {

    private ModernToolItems() {}

    static final class Stats {
        final float damage;
        final float attackSpeed;
        final float efficiency;
        final int enchantability;
        final int maxUses;

        Stats(float damage, float attackSpeed, float efficiency, int enchantability, int maxUses) {
            this.damage = damage;
            this.attackSpeed = attackSpeed;
            this.efficiency = efficiency;
            this.enchantability = enchantability;
            this.maxUses = maxUses;
        }
    }

    public static class Pickaxe extends ItemPickaxe {
        private final Stats s;

        public Pickaxe(String name, Stats s) {
            super(Item.ToolMaterial.DIAMOND);
            this.s = s;
            this.efficiencyOnProperMaterial = s.efficiency;
            this.damageVsEntity = s.damage;
            this.attackSpeed = s.attackSpeed;
            this.setMaxDamage(s.maxUses);
            this.maxStackSize = 1;
            this.setUnlocalizedName("dogehax_" + name);
        }

        @Override
        public int getItemEnchantability() {
            return this.s.enchantability;
        }

        @Override
        public boolean canHarvestBlock(IBlockState blockIn) {
            return super.canHarvestBlock(blockIn);
        }

        @Override
        public Multimap<String, AttributeModifier> getItemAttributeModifiers(EntityEquipmentSlot equipmentSlot) {
            return ModernToolItems.modifiers(super.getItemAttributeModifiers(equipmentSlot), equipmentSlot,
                    this.s, ATTACK_DAMAGE_MODIFIER, ATTACK_SPEED_MODIFIER);
        }

        @Override
        public boolean getIsRepairable(ItemStack toRepair, ItemStack repair) {
            return ModernBehavior.isRepairItem(this, repair);
        }
    }

    public static class Axe extends ItemAxe {
        private final Stats s;

        public Axe(String name, Stats s) {
            super(Item.ToolMaterial.DIAMOND);
            this.s = s;
            this.efficiencyOnProperMaterial = s.efficiency;
            this.damageVsEntity = s.damage;
            this.attackSpeed = s.attackSpeed;
            this.setMaxDamage(s.maxUses);
            this.maxStackSize = 1;
            this.setUnlocalizedName("dogehax_" + name);
        }

        @Override
        public int getItemEnchantability() {
            return this.s.enchantability;
        }

        @Override
        public Multimap<String, AttributeModifier> getItemAttributeModifiers(EntityEquipmentSlot equipmentSlot) {
            return ModernToolItems.modifiers(super.getItemAttributeModifiers(equipmentSlot), equipmentSlot,
                    this.s, ATTACK_DAMAGE_MODIFIER, ATTACK_SPEED_MODIFIER);
        }

        @Override
        public boolean getIsRepairable(ItemStack toRepair, ItemStack repair) {
            return ModernBehavior.isRepairItem(this, repair);
        }
    }

    public static class Shovel extends ItemSpade {
        private final Stats s;

        public Shovel(String name, Stats s) {
            super(Item.ToolMaterial.DIAMOND);
            this.s = s;
            this.efficiencyOnProperMaterial = s.efficiency;
            this.damageVsEntity = s.damage;
            this.attackSpeed = s.attackSpeed;
            this.setMaxDamage(s.maxUses);
            this.maxStackSize = 1;
            this.setUnlocalizedName("dogehax_" + name);
        }

        @Override
        public int getItemEnchantability() {
            return this.s.enchantability;
        }

        @Override
        public Multimap<String, AttributeModifier> getItemAttributeModifiers(EntityEquipmentSlot equipmentSlot) {
            return ModernToolItems.modifiers(super.getItemAttributeModifiers(equipmentSlot), equipmentSlot,
                    this.s, ATTACK_DAMAGE_MODIFIER, ATTACK_SPEED_MODIFIER);
        }

        @Override
        public boolean getIsRepairable(ItemStack toRepair, ItemStack repair) {
            return ModernBehavior.isRepairItem(this, repair);
        }
    }

    public static class Hoe extends ItemHoe {
        private final Stats s;

        public Hoe(String name, Stats s) {
            super(Item.ToolMaterial.DIAMOND);
            this.s = s;
            this.setMaxDamage(s.maxUses);
            this.maxStackSize = 1;
            this.setUnlocalizedName("dogehax_" + name);
        }

        @Override
        public int getItemEnchantability() {
            return this.s.enchantability;
        }

        @Override
        public Multimap<String, AttributeModifier> getItemAttributeModifiers(EntityEquipmentSlot equipmentSlot) {
            return ModernToolItems.modifiers(super.getItemAttributeModifiers(equipmentSlot), equipmentSlot,
                    this.s, ATTACK_DAMAGE_MODIFIER, ATTACK_SPEED_MODIFIER);
        }

        @Override
        public boolean getIsRepairable(ItemStack toRepair, ItemStack repair) {
            return ModernBehavior.isRepairItem(this, repair);
        }
    }

    // fresh multimap, never removeAll: TeaVM's WASM-GC runtime lacks the Guava path removeAll() calls
    static Multimap<String, AttributeModifier> modifiers(
            Multimap<String, AttributeModifier> base, EntityEquipmentSlot slot, Stats s,
            net.lax1dude.eaglercraft.EaglercraftUUID damageId,
            net.lax1dude.eaglercraft.EaglercraftUUID speedId) {
        if (slot != EntityEquipmentSlot.MAINHAND) {
            return base;
        }
        Multimap<String, AttributeModifier> out = com.google.common.collect.HashMultimap.create();
        out.put(SharedMonsterAttributes.ATTACK_DAMAGE.getAttributeUnlocalizedName(),
                new AttributeModifier(damageId, "Tool modifier", (double) s.damage, 0));
        out.put(SharedMonsterAttributes.ATTACK_SPEED.getAttributeUnlocalizedName(),
                new AttributeModifier(speedId, "Tool modifier", s.attackSpeed, 0));
        return out;
    }
}
