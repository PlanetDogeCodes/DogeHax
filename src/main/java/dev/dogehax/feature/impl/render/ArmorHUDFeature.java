package dev.dogehax.feature.impl.render;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.item.ItemStack;

public class ArmorHUDFeature extends Feature {

    public static DoubleSetting posX = new DoubleSetting("X", 4, 0, 2000, 1);
    public static DoubleSetting posY = new DoubleSetting("Y", 74, 0, 2000, 1);
    public static BooleanSetting showDurability = new BooleanSetting("Durability", true);
    public static BooleanSetting showPercent = new BooleanSetting("Percent", false);
    public static BooleanSetting showHeldItem = new BooleanSetting("HeldItem", true);
    public static BooleanSetting horizontal = new BooleanSetting("Horizontal", false);

    public ArmorHUDFeature() {
        super("ArmorHUD", Category.Render, "Shows your armor (and held item) with exact durability");
        settings.add(posX);
        settings.add(posY);
        settings.add(showDurability);
        settings.add(showPercent);
        settings.add(showHeldItem);
        settings.add(horizontal);
    }

    @Override
    public void onRender2D() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.fontRendererObj == null || mc.getRenderItem() == null) return;
        if (mc.currentScreen != null) return;

        // armor slot ids run boots (0) to helmet (3); draw helmet first
        ItemStack[] worn = WORN_SCRATCH;
        for (int i = 0; i < 4; i++) {
            worn[i] = mc.player.inventory.armorInventory.get(3 - i);
        }
        ItemStack held = mc.player.getHeldItemMainhand();

        int x = posX.getSettingValue().intValue();
        int y = posY.getSettingValue().intValue();
        // 30 leaves a 10px band for the durability text under the icon
        int pitch = showDurability.getSettingValue() ? 30 : 20;
        int slotW = horizontal.getSettingValue() ? pitch : 0;
        int slotH = horizontal.getSettingValue() ? 0 : pitch;
        int shown = 0;

        try {
            for (ItemStack st : worn) {
                if (st == null || st.func_190926_b()) continue;
                drawSlot(mc, st, x + slotW * shown, y + slotH * shown);
                shown++;
            }
            if (showHeldItem.getSettingValue() && held != null && !held.func_190926_b()) {
                drawSlot(mc, held, x + slotW * shown, y + slotH * shown);
                shown++;
            }
        } catch (Throwable ignored) {
        }
    }

    private static void drawSlot(Minecraft mc, ItemStack st, int x, int y) {
        // zLevel is restored so a failed render never leaks it into the vanilla HUD
        mc.getRenderItem().zLevel = 200.0F;
        try {
            mc.getRenderItem().renderItemAndEffectIntoGUI(st, x, y);
            mc.getRenderItem().renderItemOverlays(mc.fontRendererObj, st, x, y);
        } finally {
            mc.getRenderItem().zLevel = 0.0F;
        }

        if (!showDurability.getSettingValue() || !st.isItemStackDamageable()) return;

        int maxDmg = st.getMaxDamage();
        int dmg = st.getItemDamage();
        int left = maxDmg - dmg;
        double ratio = maxDmg <= 0 ? 1.0D : (double) left / (double) maxDmg;

        int barW = 16;
        int green = (int) (ratio * 255.0D);
        int red = (int) ((1.0D - ratio) * 255.0D);
        int color = 0xFF000000 | (red << 16) | (green << 8);
        int bx = x;
        int by = y + 17;
        Gui.drawRect(bx, by, bx + barW, by + 2, 0xFF000000);
        int fill = (int) Math.round(barW * ratio);
        if (fill > 0) Gui.drawRect(bx, by, bx + fill, by + 2, color);

        if (showPercent.getSettingValue()) {
            String text = ((int) Math.round(ratio * 100.0D)) + "%";
            mc.fontRendererObj.drawStringWithShadow(text,
                    x + 8 - mc.fontRendererObj.getStringWidth(text) / 2F, y + 20, 0xFFE8E8E8);
        } else {
            String text = String.valueOf(left);
            mc.fontRendererObj.drawStringWithShadow(text,
                    x + 8 - mc.fontRendererObj.getStringWidth(text) / 2F, y + 20, 0xFFE8E8E8);
        }
    }

    // render thread only; reused every frame
    private static final ItemStack[] WORN_SCRATCH = new ItemStack[4];

}
