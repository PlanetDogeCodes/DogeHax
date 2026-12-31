package dev.dogehax.feature.impl.player;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.util.InvUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumHand;

public class MidClickPearlFeature extends Feature {

    public static BooleanSetting onlyEmptyHand = new BooleanSetting("OnlyEmptyHand", false);
    public static DoubleSetting cooldown = new DoubleSetting("Cooldown", 10, 0, 100, 5);

    private int cooldownTicks = 0;

    public MidClickPearlFeature() {
        super("MidClickPearl", Category.Player, "Middle-click to throw an ender pearl");
        INSTANCE = this;
        settings.add(onlyEmptyHand);
        settings.add(cooldown);
    }

    public static boolean onMiddleClick(Minecraft mc) {
        if (INSTANCE == null || !INSTANCE.isEnabled()) return false;
        if (mc.player == null || mc.world == null || mc.playerController == null) return false;
        if (mc.currentScreen != null) return false;
        if (mc.player.isSpectator()) return false;
        // creative middle-click is the block pick; leave it alone
        if (mc.player.capabilities.isCreativeMode) return false;
        if (INSTANCE.cooldownTicks > 0) return false;

        // vanilla's pick-entity keeps the click
        if (mc.objectMouseOver != null && mc.objectMouseOver.entityHit != null) return false;

        ItemStack held = mc.player.getHeldItemMainhand();
        if (INSTANCE.onlyEmptyHand.getSettingValue() && !held.func_190926_b()) return false;

        int pearlSlot = InvUtils.findInHotbar(mc, Items.ENDER_PEARL);
        if (pearlSlot == -1) return false;

        int prevSlot = mc.player.inventory.currentItem;
        try {
            if (pearlSlot != prevSlot) InvUtils.swap(pearlSlot);
            mc.playerController.processRightClick(
                    mc.player, mc.world, EnumHand.MAIN_HAND);
        } finally {
            if (pearlSlot != prevSlot) InvUtils.swapBack(prevSlot);
        }
        INSTANCE.cooldownTicks = INSTANCE.cooldown.getSettingValue().intValue();
        return true;
    }

    private static MidClickPearlFeature INSTANCE;

    @Override
    public void onUpdate() {
        if (cooldownTicks > 0) cooldownTicks--;
    }

    @Override
    public void onDisable() {
        super.onDisable();
        cooldownTicks = 0;
    }
}
