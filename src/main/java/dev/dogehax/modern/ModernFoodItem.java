package dev.dogehax.modern;

import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;

public class ModernFoodItem extends ItemFood {

    public ModernFoodItem(String name, int hunger, float saturation) {
        super(hunger, saturation, false);
        this.setUnlocalizedName("dogehax_" + name);
    }
}
