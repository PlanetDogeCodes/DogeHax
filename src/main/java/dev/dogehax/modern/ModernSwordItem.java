package dev.dogehax.modern;

import net.minecraft.block.state.IBlockState;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import com.google.common.collect.Multimap;

public class ModernSwordItem extends ItemSword {

    private final float damage;
    private final double attackSpeed;
    private final float efficiency;
    private final int enchantability;

    public ModernSwordItem(String name, float damage, double attackSpeed,
                           float efficiency, int enchantability, int maxUses) {
        super(Item.ToolMaterial.DIAMOND);
        this.damage = damage;
        this.attackSpeed = attackSpeed;
        this.efficiency = efficiency;
        this.enchantability = enchantability;
        this.setMaxDamage(maxUses);
        this.maxStackSize = 1;
        this.setUnlocalizedName("dogehax_" + name);
    }

    @Override
    public float getDamageVsEntity() {
        return this.damage;
    }

    @Override
    public int getItemEnchantability() {
        return this.enchantability;
    }

    @Override
    public float getStrVsBlock(ItemStack stack, IBlockState state) {
        return super.getStrVsBlock(stack, state);
    }

    @Override
    public Multimap<String, AttributeModifier> getItemAttributeModifiers(EntityEquipmentSlot equipmentSlot) {
        // new multimap instead of removeAll: TeaVM's WASM-GC runtime lacks the Guava path removeAll() calls
        Multimap<String, AttributeModifier> out = com.google.common.collect.HashMultimap.create();
        if (equipmentSlot == EntityEquipmentSlot.MAINHAND) {
            out.put(SharedMonsterAttributes.ATTACK_DAMAGE.getAttributeUnlocalizedName(),
                    new AttributeModifier(ATTACK_DAMAGE_MODIFIER, "Weapon modifier", (double) this.damage, 0));
            out.put(SharedMonsterAttributes.ATTACK_SPEED.getAttributeUnlocalizedName(),
                    new AttributeModifier(ATTACK_SPEED_MODIFIER, "Weapon modifier", this.attackSpeed, 0));
        }
        return out;
    }

    @Override
    public boolean hitEntity(ItemStack stack, net.minecraft.entity.EntityLivingBase target,
                             net.minecraft.entity.EntityLivingBase attacker) {
        stack.damageItem(1, attacker);
        return true;
    }

    @Override
    public boolean onBlockDestroyed(ItemStack stack, World worldIn, IBlockState state, BlockPos pos,
                                    net.minecraft.entity.EntityLivingBase entityLiving) {
        // vanilla rule: zero-hardness blocks cost no durability
        if (state.getBlockHardness(worldIn, pos) != 0.0F) {
            stack.damageItem(2, entityLiving);
        }
        return true;
    }

    @Override
    public boolean getIsRepairable(ItemStack toRepair, ItemStack repair) {
        return ModernBehavior.isRepairItem(this, repair);
    }
}
