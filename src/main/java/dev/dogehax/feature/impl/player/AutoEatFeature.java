package dev.dogehax.feature.impl.player;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.settings.impl.ModeSetting;
import dev.dogehax.util.UseKeyManager;
import net.minecraft.client.Minecraft;
import net.minecraft.init.Items;
import net.minecraft.inventory.ClickType;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;

public class AutoEatFeature extends Feature {

    public enum FoodPriority { Saturation, Hunger, Combined }

    public enum ThresholdMode { Health, Hunger, Both, Any }

    public static DoubleSetting threshold = new DoubleSetting("Threshold", 16, 6, 19, 1);
    public static BooleanSetting healthTrigger = new BooleanSetting("HealthTrigger", true);
    public static DoubleSetting healthThreshold = new DoubleSetting("HealthThreshold", 10, 1, 19, 1);
    public static ModeSetting<FoodPriority> foodPriority = new ModeSetting<>("FoodPriority", FoodPriority.Saturation);
    public static BooleanSetting saveGapples = new BooleanSetting("SaveGapples", false);
    public static BooleanSetting ignoreJunkFood = new BooleanSetting("IgnoreJunkFood", false);
    public static BooleanSetting searchInventory = new BooleanSetting("SearchInventory", false);
    public static BooleanSetting pauseAuras = new BooleanSetting("PauseAuras", true);
    public static ModeSetting<ThresholdMode> thresholdMode = new ModeSetting<>("ThresholdMode", ThresholdMode.Any);

    public static dev.dogehax.settings.impl.ItemFilterSetting filter =
            new dev.dogehax.settings.impl.ItemFilterSetting("Filter");

    public static volatile boolean eatingActive = false;

    private int prevSlot = -1;

    public AutoEatFeature() {
        super("AutoEat", Category.Player, "Eats automatically when hungry or hurt");
        settings.add(threshold);
        settings.add(healthTrigger);
        settings.add(healthThreshold);
        settings.add(foodPriority);
        settings.add(saveGapples);
        settings.add(ignoreJunkFood);
        settings.add(searchInventory);
        settings.add(pauseAuras);
        settings.add(thresholdMode);
        settings.add(filter);
    }

    public static boolean isEating() {
        return eatingActive;
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) return;

        boolean hungry = mc.player.getFoodStats().getFoodLevel() <= threshold.getSettingValue();
        boolean hurt = healthTrigger.getSettingValue()
                && mc.player.getHealth() <= healthThreshold.getSettingValue();
        boolean wantFood;
        switch (thresholdMode.getSettingValue()) {
            case Health: wantFood = hurt; break;
            case Hunger: wantFood = hungry; break;
            case Both: wantFood = hungry && hurt; break;
            default: wantFood = hungry || hurt; break;
        }
        int foodSlot = (wantFood && !AutoGapFeature.eatingActive) ? findFoodSlot(mc) : -1;

        if (foodSlot != -1 && mc.currentScreen == null) {
            if (foodSlot > 8) {
                if (mc.playerController == null) return;
                mc.playerController.windowClick(mc.player.inventoryContainer.windowId,
                        foodSlot, mc.player.inventory.currentItem, ClickType.SWAP, mc.player);
                foodSlot = mc.player.inventory.currentItem;
            }
            if (prevSlot == -1) {
                prevSlot = mc.player.inventory.currentItem;
            }
            if (mc.player.inventory.currentItem != foodSlot) {
                mc.player.inventory.currentItem = foodSlot;
            }
            UseKeyManager.hold(mc.gameSettings.keyBindUseItem.getKeyCode());
            eatingActive = true;
        } else {
            eatingActive = false;
            // AutoGap owns the hotbar this tick; prevSlot stays so the original slot is restored later
            if (!AutoGapFeature.eatingActive) {
                restoreSlot(mc);
            }
        }
    }

    private void restoreSlot(Minecraft mc) {
        if (prevSlot == -1 || mc.player == null) return;
        if (mc.player.inventory.currentItem != prevSlot) {
            mc.player.inventory.currentItem = prevSlot;
        }
        prevSlot = -1;
    }

    private static int findFoodSlot(Minecraft mc) {
        int best = -1;
        double bestScore = -1.0D;
        int scanTo = searchInventory.getSettingValue() ? 36 : 9;
        for (int slot = 0; slot < scanTo; slot++) {
            ItemStack stack = mc.player.inventory.getStackInSlot(slot);
            if (stack.func_190926_b() || !(stack.getItem() instanceof ItemFood)) continue;
            if (!filter.passes(stack)) continue;
            if (saveGapples.getSettingValue() && stack.getItem() == Items.GOLDEN_APPLE) continue;
            // pufferfish is Items.FISH with metadata 3
            if (ignoreJunkFood.getSettingValue()) {
                if (stack.getItem() == Items.ROTTEN_FLESH
                        || stack.getItem() == Items.SPIDER_EYE
                        || stack.getItem() == Items.POISONOUS_POTATO
                        || stack.getItem() == Items.CHORUS_FRUIT
                        || (stack.getItem() == Items.FISH && stack.getMetadata() == 3)) continue;
            }
            ItemFood food = (ItemFood) stack.getItem();
            double heal = food.getHealAmount(stack);
            double sat = food.getSaturationModifier(stack) * heal; // saturation points the meal adds
            double score;
            switch (foodPriority.getSettingValue()) {
                case Hunger: score = heal; break;
                case Combined: score = heal + sat / 2.0D; break;
                default: score = sat; break;
            }
            if (score > bestScore) {
                bestScore = score;
                best = slot;
            }
        }
        return best;
    }

    @Override
    public void onDisable() {
        super.onDisable();
        eatingActive = false;
        if (AutoGapFeature.eatingActive) {
            prevSlot = -1;
            return;
        }
        restoreSlot(Minecraft.getMinecraft());
    }
}
