package dev.dogehax.feature.impl.player;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.util.UseKeyManager;
import net.minecraft.client.Minecraft;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

public class AutoSoupFeature extends Feature {

    public static DoubleSetting health = new DoubleSetting("Health", 12, 1, 19, 1);
    public static DoubleSetting delay = new DoubleSetting("Delay", 2, 0, 20, 1);

    private int cooldown;
    private int prevSlot = -1;
    private boolean eating;
    private boolean waiting;

    public AutoSoupFeature() {
        super("AutoSoup", Category.Player,
                "Eats mushroom, rabbit or beetroot stew when your health runs low");
        settings.add(health);
        settings.add(delay);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.playerController == null) {
            prevSlot = -1;
            eating = false;
            waiting = false;
            cooldown = 0;
            eatingActive = false;
            return;
        }
        if (mc.currentScreen != null || mc.player.isSpectator()) {
            eatingActive = false;
            stopEating(mc);
            return;
        }

        int soup = findSoup(mc);
        boolean need = mc.player.getHealth() + mc.player.getAbsorptionAmount() <= health.getSettingValue();

        if (cooldown > 0) cooldown--;

        if (need && soup != -1) {
            if (!eating) {
                if (cooldown > 0) return;
                prevSlot = mc.player.inventory.currentItem;
                eating = true;
                waiting = false;
            } else if (!waiting && !isStew(mc.player.inventory.getStackInSlot(mc.player.inventory.currentItem))) {
                // the bowl came back: this stew is finished and the delay now applies to the next one
                waiting = true;
                cooldown = Math.max(1, delay.getSettingValue().intValue());
            }
            if (waiting) {
                if (cooldown > 0) {
                    eatingActive = false;
                    return;
                }
                waiting = false;
            }
            if (mc.player.inventory.currentItem != soup) {
                mc.player.inventory.currentItem = soup;
            }
            // stew needs the full use cycle, so the key stays held
            UseKeyManager.hold(mc.gameSettings.keyBindUseItem.getKeyCode());
            eatingActive = true;
            return;
        }

        eatingActive = false;
        stopEating(mc);
    }

    private static boolean isStew(ItemStack stack) {
        return !stack.func_190926_b() && (stack.getItem() == Items.MUSHROOM_STEW
                || stack.getItem() == Items.RABBIT_STEW || stack.getItem() == Items.BEETROOT_SOUP);
    }

    public static volatile boolean eatingActive = false;

    private static int findSoup(Minecraft mc) {
        for (int slot = 0; slot < 9; slot++) {
            if (isStew(mc.player.inventory.getStackInSlot(slot))) return slot;
        }
        return -1;
    }

    private void stopEating(Minecraft mc) {
        if (eating) {
            if (prevSlot >= 0 && mc.player != null) {
                mc.player.inventory.currentItem = prevSlot;
            }
            cooldown = Math.max(1, delay.getSettingValue().intValue());
        }
        prevSlot = -1;
        eating = false;
        waiting = false;
    }

    @Override
    public void onDisable() {
        super.onDisable();
        Minecraft mc = Minecraft.getMinecraft();
        stopEating(mc);
        eatingActive = false;
        cooldown = 0;
    }

    @Override
    public void onWorldUnload() {
        prevSlot = -1;
        eating = false;
        waiting = false;
        cooldown = 0;
        eatingActive = false;
    }
}
