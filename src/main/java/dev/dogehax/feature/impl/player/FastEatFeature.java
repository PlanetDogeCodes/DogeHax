package dev.dogehax.feature.impl.player;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.DoubleSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

// remote servers keep their own use timer, so there the speedup is client-side only
public class FastEatFeature extends Feature {

    public static DoubleSetting delay = new DoubleSetting("Delay", 4, 0, 30, 1);

    public FastEatFeature() {
        super("FastEat", Category.Player, "Eat and drink faster (singleplayer worlds only)");
        settings.add(delay);
    }

    public static int burnPerTick(EntityLivingBase entity) {
        try {
            if (!on) return 0;
            // a remote server keeps its own use timer, so there is nothing to speed up on its client copy
            if (entity.world.isRemote && !Minecraft.getMinecraft().isSingleplayer()) return 0;
            ItemStack held = entity.getActiveItemStack();
            if (held.func_190926_b() || !isConsumable(held)) return 0;
            if (!isOurPlayer(entity)) return 0;
            int duration = held.getMaxItemUseDuration();
            if (entity.getItemInUseCount() > 0
                    && duration - entity.getItemInUseCount() >= delay.getSettingValue().intValue()) {
                return Math.max(0, entity.getItemInUseCount() - 1);
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    private static boolean isOurPlayer(EntityLivingBase entity) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.player == null) return false;
        // on the integrated-server thread the host's player is matched by entity id
        return entity.getEntityId() == mc.player.getEntityId();
    }

    private static boolean isConsumable(ItemStack stack) {
        Item item = stack.getItem();
        return item instanceof net.minecraft.item.ItemFood
                || item == net.minecraft.init.Items.POTIONITEM
                || item == net.minecraft.init.Items.MILK_BUCKET
                || item == net.minecraft.init.Items.MUSHROOM_STEW
                || item == net.minecraft.init.Items.RABBIT_STEW
                || item == net.minecraft.init.Items.BEETROOT_SOUP;
    }

    // read from the integrated-server thread too, hence volatile
    public static volatile boolean on = false;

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
