package dev.dogehax.feature.impl.player;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.settings.impl.ItemFilterSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.inventory.ClickType;
import net.minecraft.item.ItemStack;

public class AutoDropFeature extends Feature {

    public static ItemFilterSetting filter = new ItemFilterSetting("Filter");

    public static BooleanSetting hotbarOnly = new BooleanSetting("HotbarOnly", false);

    public static DoubleSetting delay = new DoubleSetting("Delay", 3, 1, 20, 1);

    public static BooleanSetting pauseInGuis = new BooleanSetting("PauseInGuis", true);

    private int cooldown = 0;

    public AutoDropFeature() {
        super("AutoDrop", Category.Player, "Automatically throws filtered items out of your inventory");
        settings.add(filter);
        settings.add(hotbarOnly);
        settings.add(delay);
        settings.add(pauseInGuis);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.playerController == null || mc.world == null) return;

        if (filter.filter().isOff()) return;

        if (cooldown > 0) {
            cooldown--;
            return;
        }

        if (mc.player.openContainer != mc.player.inventoryContainer) return;
        if (pauseInGuis.getSettingValue()
                && mc.currentScreen != null
                && !(mc.currentScreen instanceof net.minecraft.client.gui.inventory.GuiInventory)) {
            return;
        }

        int max = hotbarOnly.getSettingValue() ? 9 : 36;
        for (int i = 0; i < max; i++) {
            ItemStack stack = mc.player.inventory.getStackInSlot(i);
            if (stack == null || stack.func_190926_b()) continue;
            if (!filter.passes(stack)) continue;

            // button 1 + THROW drops the whole stack
            int containerSlot = dev.dogehax.util.InvUtils.toContainerSlot(i);
            if (containerSlot < 0) continue;
            mc.playerController.windowClick(
                    mc.player.openContainer.windowId, containerSlot, 1, ClickType.THROW, mc.player);
            cooldown = delay.getSettingValue().intValue();
            return;
        }
    }

    @Override
    public void onDisable() {
        super.onDisable();
        cooldown = 0;
    }
}
