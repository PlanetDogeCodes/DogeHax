package dev.dogehax.feature.impl.player;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.util.RotationUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.inventory.GuiChest;
import net.minecraft.client.gui.inventory.GuiShulkerBox;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

public class ChestStealerFeature extends Feature {

    public static DoubleSetting delay = new DoubleSetting("Delay", 2, 0, 20, 1);
    public static DoubleSetting delayRandom = new DoubleSetting("DelayRandom", 2, 0, 10, 1);
    public static BooleanSetting closeAfter = new BooleanSetting("CloseAfter", true);

    public static dev.dogehax.settings.impl.ItemFilterSetting filter =
            new dev.dogehax.settings.impl.ItemFilterSetting("Filter");

    private int timer = 0;

    public ChestStealerFeature() {
        super("ChestStealer", Category.Player, "Moves everything from an opened chest into your inventory");
        settings.add(delay);
        settings.add(filter);
        settings.add(delayRandom);
        settings.add(closeAfter);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.playerController == null) return;

        boolean isContainer = mc.currentScreen instanceof GuiChest
                || mc.currentScreen instanceof GuiShulkerBox;
        if (!isContainer) {
            timer = 0;
            return;
        }

        if (timer > 0) {
            timer--;
            return;
        }

        Container container = mc.player.openContainer;
        if (container == null) return;

        // the player's 36 inventory slots come after the container's
        int invStart = container.inventorySlots.size() - 36;

        for (int i = 0; i < invStart; i++) {
            Slot slot = container.getSlot(i);
            if (slot == null) continue;
            ItemStack stack = slot.getStack();
            if (stack == null || stack.func_190926_b()) continue;
            if (!filter.passes(stack)) continue;

            // a full inventory may still have partial stacks to merge into
            if (mc.player.inventory.getFirstEmptyStack() == -1
                    && !dev.dogehax.util.InvUtils.canMergeInto(mc.player.inventory, stack)) {
                if (closeAfter.getSettingValue()) {
                    mc.player.closeScreen();
                }
                return;
            }

            mc.playerController.windowClick(
                    container.windowId, i, 0, ClickType.QUICK_MOVE, mc.player);
            int base = delay.getSettingValue().intValue();
            int rnd = delayRandom.getSettingValue().intValue();
            timer = base + (rnd > 0 ? RotationUtil.humanDelay(0, rnd) : 0);
            return;
        }

        if (closeAfter.getSettingValue()) {
            mc.player.closeScreen();
        }
    }

    @Override
    public void onDisable() {
        super.onDisable();
        timer = 0;
    }
}
