package dev.dogehax.util;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

public abstract class InvUtils {

    public static boolean canMergeInto(net.minecraft.entity.player.InventoryPlayer inv, ItemStack stack) {
        if (stack == null || stack.func_190926_b()) return false;
        try {
            for (int i = 0; i < 36; i++) {
                ItemStack s = inv.getStackInSlot(i);
                if (s.func_190926_b() || s == stack) continue;
                if (net.minecraft.item.ItemStack.areItemsEqual(s, stack)
                        && net.minecraft.item.ItemStack.areItemStackTagsEqual(s, stack)
                        && s.func_190916_E() < s.getMaxStackSize()) {
                    return true;
                }
            }
        } catch (Throwable t) {
            return false;
        }
        return false;
    }

    // InventoryPlayer indices: 0-8 hotbar, 9-35 main, 40 offhand
    public static int toContainerSlot(int invIndex) {
        if (invIndex >= 0 && invIndex <= 8) return 36 + invIndex;
        if (invIndex >= 9 && invIndex <= 35) return invIndex;
        if (invIndex == 40) return 45;
        return -1;
    }

    // slot ids are only valid for the player's own container
    public static boolean canClickInventory(Minecraft mc) {
        return mc.player != null && mc.player.openContainer == mc.player.inventoryContainer
                && (mc.currentScreen == null || mc.currentScreen instanceof GuiInventory);
    }

    public static int find(Minecraft mc, Item item) {
        for (int i = 0; i < 36; i++) {
            ItemStack s = mc.player.inventory.getStackInSlot(i);
            if (!s.func_190926_b() && s.getItem() == item) return i;
        }
        ItemStack off = mc.player.inventory.getStackInSlot(40);
        if (!off.func_190926_b() && off.getItem() == item) return 40;
        return -1;
    }

    public static int findInHotbar(Minecraft mc, Item item) {
        ItemStack held = mc.player.inventory.getCurrentItem();
        if (!held.func_190926_b() && held.getItem() == item) return mc.player.inventory.currentItem;
        for (int i = 0; i < 9; i++) {
            ItemStack s = mc.player.inventory.getStackInSlot(i);
            if (!s.func_190926_b() && s.getItem() == item) return i;
        }
        return -1;
    }

    public static int count(Minecraft mc, Item item) {
        int n = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack s = mc.player.inventory.getStackInSlot(i);
            if (!s.func_190926_b() && s.getItem() == item) n += s.func_190916_E();
        }
        ItemStack off = mc.player.inventory.getStackInSlot(40);
        if (!off.func_190926_b() && off.getItem() == item) n += off.func_190916_E();
        return n;
    }

    public static int swap(int slot) {
        Minecraft mc = Minecraft.getMinecraft();
        int prev = mc.player.inventory.currentItem;
        if (slot >= 0 && slot <= 8 && slot != prev) {
            mc.player.inventory.currentItem = slot;
        }
        return prev;
    }

    public static void swapBack(int prevSlot) {
        Minecraft mc = Minecraft.getMinecraft();
        if (prevSlot >= 0 && prevSlot <= 8 && mc.player.inventory.currentItem != prevSlot) {
            mc.player.inventory.currentItem = prevSlot;
            if (mc.playerController != null && mc.playerController.currentPlayerItem != prevSlot) {
                mc.playerController.currentPlayerItem = prevSlot;
                mc.getConnection().sendPacket(
                        new net.minecraft.network.play.client.CPacketHeldItemChange(prevSlot));
            }
        }
    }

    public static boolean moveToOffhand(int fromInvIndex) {
        Minecraft mc = Minecraft.getMinecraft();
        if (!canClickInventory(mc)) return false;
        int from = toContainerSlot(fromInvIndex);
        int to = 45;
        if (from < 0 || from == to) return false;

        ItemStack off = mc.player.inventory.getStackInSlot(40);
        mc.playerController.windowClick(0, from, 0, ClickType.PICKUP, mc.player);
        mc.playerController.windowClick(0, to, 0, ClickType.PICKUP, mc.player);
        if (!off.func_190926_b()) {
            mc.playerController.windowClick(0, from, 0, ClickType.PICKUP, mc.player);
        }
        return true;
    }

    public static boolean moveToHotbar(Minecraft mc, int fromInvIndex, int hotbarSlot) {
        if (!canClickInventory(mc)) return false;
        int from = toContainerSlot(fromInvIndex);
        int to = toContainerSlot(hotbarSlot);
        if (from < 0 || to < 0 || from == to) return false;

        ItemStack dst = mc.player.inventory.getStackInSlot(hotbarSlot);
        mc.playerController.windowClick(0, from, 0, ClickType.PICKUP, mc.player);
        mc.playerController.windowClick(0, to, 0, ClickType.PICKUP, mc.player);
        if (!dst.func_190926_b()) {
            mc.playerController.windowClick(0, from, 0, ClickType.PICKUP, mc.player);
        }
        return true;
    }

    public static boolean isArmorSlotEmpty(Minecraft mc, EntityEquipmentSlot slot) {
        ItemStack s = mc.player.getItemStackFromSlot(slot);
        return s.func_190926_b();
    }
}
