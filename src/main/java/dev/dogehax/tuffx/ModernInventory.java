package dev.dogehax.tuffx;

import net.minecraft.client.Minecraft;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.client.CPacketClickWindow;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

// sticky modern-item inventory overlay. On a modern server the 1.12 protocol only carries ViaVersion's
// translated substitute, so this keeps a per-slot map of the real modern item that follows the item through
// container clicks; incoming SetSlot/WindowItems packets rewrite the substitute back to the placeholder.
public final class ModernInventory {

    // windowId << 16 | slot -> modern item name
    private static final Map<Integer, String> SLOT_NAMES = new HashMap<>();
    // same key -> [itemId, count, damage] the server was expected to hold
    private static final Map<Integer, int[]> SLOT_EXPECT = new HashMap<>();

    // the player inventory is 46 slots; containers go up to ~90
    private static final int MAX_SLOTS = 512;

    private ModernInventory() {}

    public static void clearAll() {
        SLOT_NAMES.clear();
        SLOT_EXPECT.clear();
    }

    // window 0 (the player inventory) survives: a dimension change re-syncs the same items
    public static void clearAllExceptPlayer() {
        java.util.Iterator<Map.Entry<Integer, String>> it = SLOT_NAMES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, String> e = it.next();
            if ((e.getKey() >>> 16) != 0) {
                it.remove();
                SLOT_EXPECT.remove(e.getKey());
            }
        }
    }

    public static int overrideCount() {
        return SLOT_NAMES.size();
    }

    private static int key(int windowId, int slot) {
        return (windowId << 16) | (slot & 0xFFFF);
    }

    public static String getName(int windowId, int slot) {
        if (SLOT_NAMES.isEmpty()) return null;
        return SLOT_NAMES.get(key(windowId, slot));
    }

    public static boolean hasOverride(int windowId, int slot) {
        return !SLOT_NAMES.isEmpty() && SLOT_NAMES.containsKey(key(windowId, slot));
    }

    public static ItemStack getPlaceholder(int windowId, int slot) {
        String name = getName(windowId, slot);
        return name == null ? null : dev.dogehax.modern.ModernItems.createPlaceholderStack(name);
    }

    // the placeholder takes count and damage from the server's stack
    public static ItemStack displayStack(String modernName, ItemStack template) {
        ItemStack ph = dev.dogehax.modern.ModernItems.createPlaceholderStack(modernName);
        if (ph == null) {
            return null;
        }
        if (template != null && !template.func_190926_b()) {
            ph.func_190920_e(Math.max(1, Math.min(64, template.func_190916_E())));
            if (template.getItemDamage() > 0) {
                ph.setItemDamage(template.getItemDamage());
            }
        }
        return ph;
    }

    // true when the hotbar slot shows the modern item, by resolver, sticky override or transient override
    public static boolean isDisplayedAs(Minecraft mc, int hotbarSlot, String modernName) {
        try {
            if (mc.player == null || hotbarSlot < 0 || hotbarSlot > 8) {
                return false;
            }
            ItemStack hotbar = mc.player.inventory.mainInventory.get(hotbarSlot);
            if (modernName.equals(dev.dogehax.modern.ModernResolver.resolve(hotbar))) {
                return true;
            }
            int containerSlot = 36 + hotbarSlot; // window 0: hotbar maps to 36-44
            String name = SLOT_NAMES.get(key(0, containerSlot));
            if (name == null) {
                name = dev.dogehax.tuffx.TuffXClient.getSlotOverrideName(0, containerSlot);
            }
            return modernName.equals(name);
        } catch (Throwable t) {
            return false;
        }
    }

    public static void setOverride(int windowId, int slot, String modernName, ItemStack shown) {
        if (modernName == null || slot < 0) {
            return;
        }
        if (SLOT_NAMES.size() >= MAX_SLOTS && !SLOT_NAMES.containsKey(key(windowId, slot))) {
            return; // hard cap
        }
        SLOT_NAMES.put(key(windowId, slot), modernName);
        SLOT_EXPECT.put(key(windowId, slot), fingerprint(shown));
    }

    // no expectation: the first incoming sync decides which wire form the server sends
    public static void setOverridePending(int windowId, int slot, String modernName) {
        if (modernName == null || slot < 0) {
            return;
        }
        if (SLOT_NAMES.size() >= MAX_SLOTS && !SLOT_NAMES.containsKey(key(windowId, slot))) {
            return;
        }
        SLOT_NAMES.put(key(windowId, slot), modernName);
        SLOT_EXPECT.remove(key(windowId, slot));
    }

    // the expectation is fingerprinted from the server's substitute stack; an empty server stack stays pending
    public static void setOverrideServerView(int windowId, int slot, String modernName, ItemStack serverStack) {
        if (modernName == null || slot < 0) {
            return;
        }
        if (SLOT_NAMES.size() >= MAX_SLOTS && !SLOT_NAMES.containsKey(key(windowId, slot))) {
            return;
        }
        SLOT_NAMES.put(key(windowId, slot), modernName);
        if (serverStack == null || serverStack.func_190926_b()) {
            SLOT_EXPECT.remove(key(windowId, slot)); // pending: the give is still in flight
        } else {
            SLOT_EXPECT.put(key(windowId, slot), fingerprint(serverStack));
        }
    }

    // also drops TuffX's transient entry for the slot
    public static void clearOverride(int windowId, int slot) {
        SLOT_NAMES.remove(key(windowId, slot));
        SLOT_EXPECT.remove(key(windowId, slot));
        try {
            dev.dogehax.tuffx.TuffXClient.clearSlotOverride(windowId, slot);
        } catch (Throwable ignored) {
        }
    }

    // true when the server stack still matches what this override expects
    public static boolean serverAgrees(int windowId, int slot, ItemStack serverStack) {
        int k = key(windowId, slot);
        if (serverStack == null || serverStack.func_190926_b()) {
            // no expectation: an empty slot is only trusted during the creative-give window
            if (SLOT_EXPECT.get(k) == null) {
                return dev.dogehax.tuffx.TuffXClient.hasTransientOverride(windowId, slot);
            }
            return false;
        }
        if (isModernStack(serverStack)) {
            // the wire carries the modern item itself: it must be the one we recorded
            int[] expect = SLOT_EXPECT.get(k);
            if (expect == null || expect.length != 3) {
                return true; // no expectation recorded: keep optimistically
            }
            return expect[0] == net.minecraft.item.Item.getIdFromItem(serverStack.getItem());
        }
        int[] expect = SLOT_EXPECT.get(k);
        int[] actual = fingerprint(serverStack);
        if (expect == null || expect.length != 3 || actual.length != 3) {
            return true; // no expectation recorded: keep optimistically
        }
        return expect[0] == actual[0] && expect[1] == actual[1];
    }

    private static boolean isModernStack(ItemStack stack) {
        return dev.dogehax.modern.ModernItems.toModernName(stack) != null;
    }

    private static int[] fingerprint(ItemStack stack) {
        if (stack == null || stack.func_190926_b()) {
            return new int[] {0, 0, 0};
        }
        return new int[] {net.minecraft.item.Item.getIdFromItem(stack.getItem()),
                stack.func_190916_E(), stack.getItemDamage()};
    }

    // must run before slotClick: a post-click snapshot is no diff base
    public static Map<Integer, String> snapshot(EntityPlayer player) {
        Map<Integer, String> snap = new HashMap<>();
        try {
            if (player == null || player.openContainer == null) {
                return snap;
            }
            for (Object o : player.openContainer.inventorySlots) {
                net.minecraft.inventory.Slot s = (net.minecraft.inventory.Slot) o;
                if (s.getHasStack()) {
                    String name = dev.dogehax.modern.ModernItems.toModernName(s.getStack());
                    if (name != null) {
                        snap.put(s.slotNumber, name);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return snap;
    }

    public static void onWindowClick(int windowId, int slotId, int mouseButton,
                                     net.minecraft.inventory.ClickType clickType, EntityPlayer player,
                                     ItemStack result) {
        onWindowClick(windowId, slotId, mouseButton, clickType, player, result, null);
    }

    public static void onWindowClick(int windowId, int slotId, int mouseButton,
                                     net.minecraft.inventory.ClickType clickType, EntityPlayer player,
                                     ItemStack result, Map<Integer, String> preClick) {
        try {
            if (player == null || player.openContainer == null) {
                return;
            }
            int wid = player.openContainer.windowId;
            net.minecraft.inventory.Container container = player.openContainer;

            // pre-click snapshot; a post-click scan is the weaker fallback
            Map<Integer, String> moving = preClick != null ? preClick : snapshot(player);
            if (moving.isEmpty()) {
                return; // nothing of ours in this container
            }

            for (Object o : container.inventorySlots) {
                net.minecraft.inventory.Slot s = (net.minecraft.inventory.Slot) o;
                if (!s.getHasStack()) {
                    continue;
                }
                String name = dev.dogehax.modern.ModernItems.toModernName(s.getStack());
                if (name == null) {
                    continue;
                }
                int slot = s.slotNumber;
                // seeded pending: the next sync records the real fingerprint
                setOverridePending(wid, slot, name);
            }

            // every previously-ours slot that no longer holds our stack lost it
            for (Map.Entry<Integer, String> e : moving.entrySet()) {
                int slot = e.getKey();
                net.minecraft.inventory.Slot s = findSlot(container, slot);
                if (s == null || !s.getHasStack()
                        || dev.dogehax.modern.ModernItems.toModernName(s.getStack()) == null) {
                    clearOverride(wid, slot);
                }
            }
        } catch (Throwable t) {
            System.err.println("[DogeHax] ModernInventory click track error: " + t);
        }
    }

    private static net.minecraft.inventory.Slot findSlot(net.minecraft.inventory.Container c, int slotNumber) {
        for (Object o : c.inventorySlots) {
            net.minecraft.inventory.Slot s = (net.minecraft.inventory.Slot) o;
            if (s.slotNumber == slotNumber) {
                return s;
            }
        }
        return null;
    }

    public static void tick() {
        try {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.player == null || SLOT_NAMES.isEmpty()) {
                return;
            }
            net.minecraft.inventory.Container container = mc.player.openContainer;
            if (container == null) {
                return;
            }
            int wid = container.windowId;
            Iterator<Map.Entry<Integer, String>> it = SLOT_NAMES.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<Integer, String> e = it.next();
                int windowId = e.getKey() >> 16;
                int slot = e.getKey() & 0xFFFF;
                if (windowId != wid) {
                    continue; // only reconcile the open container
                }
                net.minecraft.inventory.Slot s = findSlot(container, slot);
                if (s != null && !s.getHasStack()) {
                    // clearOverride, not a raw remove: it also drops the transient entry
                    it.remove();
                    clearOverride(windowId, slot);
                }
            }
        } catch (Throwable ignored) {
        }
    }
}
