package dev.dogehax.feature.impl.player;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.DoubleSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.inventory.ClickType;
import net.minecraft.item.ItemStack;

public class AutoReplenishFeature extends Feature {

    public static DoubleSetting threshold = new DoubleSetting("Threshold", 16, 1, 63, 1);

    public static DoubleSetting interval = new DoubleSetting("Interval", 4, 1, 40, 1);

    private int cooldown = 0;

    public AutoReplenishFeature() {
        super("AutoReplenish", Category.Player, "Keeps low hotbar stacks topped up from your inventory");
        settings.add(threshold);
        settings.add(interval);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.playerController == null) return;

        if (cooldown > 0) {
            cooldown--;
            return;
        }

        if (mc.player.openContainer != mc.player.inventoryContainer) return;
        if (mc.currentScreen != null
                && !(mc.currentScreen instanceof net.minecraft.client.gui.inventory.GuiInventory)) {
            return;
        }

        int thresh = threshold.getSettingValue().intValue();

        for (int h = 0; h < 9; h++) {
            ItemStack hot = mc.player.inventory.getStackInSlot(h);
            if (hot == null || hot.func_190926_b()) continue;
            if (hot.getMaxStackSize() <= 1) continue;
            if (hot.func_190916_E() >= thresh) continue;

            for (int inv = 9; inv < 36; inv++) {
                ItemStack spare = mc.player.inventory.getStackInSlot(inv);
                if (spare == null || spare.func_190926_b() || spare == hot) continue;
                if (!ItemStack.areItemsEqual(hot, spare)) continue;
                if (!ItemStack.areItemStackTagsEqual(hot, spare)) continue;

                mc.playerController.windowClick(
                        mc.player.openContainer.windowId,
                        dev.dogehax.util.InvUtils.toContainerSlot(inv), 0, ClickType.QUICK_MOVE, mc.player);
                // the countdown ticks before the next move, so interval 1 means every tick
                cooldown = Math.max(0, interval.getSettingValue().intValue() - 1);
                return;
            }
        }
    }

    @Override
    public void onDisable() {
        super.onDisable();
        cooldown = 0;
    }
}
