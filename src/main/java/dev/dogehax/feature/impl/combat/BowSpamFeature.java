package dev.dogehax.feature.impl.combat;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.util.UseKeyManager;
import net.minecraft.client.Minecraft;
import net.minecraft.init.Items;
import net.minecraft.item.ItemBow;
import net.minecraft.item.ItemStack;

public class BowSpamFeature extends Feature {

    public static DoubleSetting charge = new DoubleSetting("Charge", 5, 4, 20, 1);
    public static BooleanSetting whenHoldingRightClick = new BooleanSetting("OnlyWhenHoldingRightClick", false);

    public BowSpamFeature() {
        super("BowSpam", Category.Combat, "Automatically charges and fires your bow");
        settings.add(charge);
        settings.add(whenHoldingRightClick);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.playerController == null) return;
        if (mc.currentScreen != null) return;
        if (mc.player.isSpectator()) return;

        if (whenHoldingRightClick.getSettingValue()
                && !mc.gameSettings.keyBindUseItem.isKeyDown()) {
            return;
        }

        ItemStack held = mc.player.getHeldItemMainhand();
        if (held.func_190926_b() || !(held.getItem() instanceof ItemBow)) {
            return;
        }
        if (!hasArrows(mc)) return;

        if (mc.player.isHandActive()) {
            // fire through the vanilla release call: the physical use key may still be held
            if (mc.player.getItemInUseMaxCount() >= charge.getSettingValue().intValue()) {
                mc.playerController.onStoppedUsingItem(mc.player);
            } else {
                UseKeyManager.hold(mc.gameSettings.keyBindUseItem.getKeyCode());
            }
        } else {
            UseKeyManager.hold(mc.gameSettings.keyBindUseItem.getKeyCode());
        }
    }

    private static boolean hasArrows(Minecraft mc) {
        if (mc.player.capabilities.isCreativeMode) return true;
        for (int i = 0; i < 36; i++) {
            ItemStack s = mc.player.inventory.getStackInSlot(i);
            if (!s.func_190926_b() && isArrow(s)) return true;
        }
        // slot 40 is the offhand; a vanilla bow also draws arrows from it
        ItemStack off = mc.player.inventory.getStackInSlot(40);
        return !off.func_190926_b() && isArrow(off);
    }

    private static boolean isArrow(ItemStack s) {
        return s.getItem() == Items.ARROW || s.getItem() instanceof net.minecraft.item.ItemArrow;
    }
}
