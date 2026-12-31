package dev.dogehax.modern;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityWindCharge;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.stats.StatList;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.world.World;

public class ModernWindChargeItem extends ModernItem {

    public ModernWindChargeItem(String name) {
        super(name);
        this.setMaxStackSize(64);
    }

    @Override
    public ActionResult<ItemStack> onItemRightClick(World worldIn, EntityPlayer playerIn, EnumHand handIn) {
        ItemStack itemstack = playerIn.getHeldItem(handIn);

        worldIn.playSound(null, playerIn.posX, playerIn.posY, playerIn.posZ,
                SoundEvents.ENTITY_ENDERPEARL_THROW, SoundCategory.NEUTRAL, 0.5F,
                0.4F / (itemRand.nextFloat() * 0.4F + 0.8F));
        playerIn.getCooldownTracker().setCooldown(this, 10); // the 0.5s modern cooldown

        if (!worldIn.isRemote) {
            EntityWindCharge charge = new EntityWindCharge(worldIn, playerIn);
            charge.setHeadingFromThrower(playerIn, playerIn.rotationPitch, playerIn.rotationYaw,
                    0.0F, 1.5F, 1.0F); // the vanilla 1.5 throw velocity (pearl/snowball)
            worldIn.spawnEntityInWorld(charge);
        }

        if (!playerIn.capabilities.isCreativeMode) {
            itemstack.func_190918_g(1);
        }
        playerIn.addStat(StatList.getObjectUseStats(this));
        return new ActionResult<ItemStack>(EnumActionResult.SUCCESS, itemstack);
    }
}
