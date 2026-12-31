package dev.dogehax.feature.impl.player;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;

public class NoEntityTraceFeature extends Feature {

    // EntityRenderer.getMouseOver skips entity picking while this is on
    public static volatile boolean on = false;

    public NoEntityTraceFeature() {
        super("NoEntityTrace", Category.Player,
                "Your block clicks pass through entities when you hold a block, a tool or nothing");
    }

    public static boolean traceThroughEntities() {
        return on && holdingBlockOrNothing();
    }

    private static boolean holdingBlockOrNothing() {
        try {
            ItemStack held = net.minecraft.client.Minecraft.getMinecraft().player.getHeldItemMainhand();
            if (held.func_190926_b()) return true;
            return held.getItem() instanceof ItemBlock
                    || held.getItem() instanceof net.minecraft.item.ItemTool
                    || held.getItem() instanceof net.minecraft.item.ItemShears
                    || held.getItem() instanceof net.minecraft.item.ItemHoe;
        } catch (Throwable t) {
            return false;
        }
    }

    @Override
    public void onEnable() {
        super.onEnable();
        on = true;
    }

    @Override
    public void onDisable() {
        super.onDisable();
        on = false;
    }
}
