package dev.dogehax.feature.impl.player;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.util.UseKeyManager;
import net.minecraft.client.Minecraft;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

public class AutoGapFeature extends Feature {

    public static BooleanSetting healthEnabled = new BooleanSetting("HealthTrigger", true);
    public static DoubleSetting threshold = new DoubleSetting("Threshold", 15, 1, 40, 1);
    public static BooleanSetting allowEgap = new BooleanSetting("AllowEGap", true);
    public static BooleanSetting potionsFireRes = new BooleanSetting("PotionsFireRes", true);
    public static BooleanSetting potionsRegen = new BooleanSetting("PotionsRegen", false);
    public static BooleanSetting potionsAbsorption = new BooleanSetting("PotionsAbsorption", false);
    public static DoubleSetting beforeExpiry = new DoubleSetting("BeforeExpiry", 60, 0, 600, 10);

    public static volatile boolean eatingActive = false;

    private boolean eating = false;
    private int prevSlot = -1;

    public AutoGapFeature() {
        super("AutoGap", Category.Player, "Eats a golden apple when low on health");
        settings.add(healthEnabled);
        settings.add(threshold);
        settings.add(allowEgap);
        settings.add(potionsFireRes);
        settings.add(potionsRegen);
        settings.add(potionsAbsorption);
        settings.add(beforeExpiry);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) return;

        boolean healthTriggered = healthEnabled.getSettingValue()
                && mc.player.getHealth() + mc.player.getAbsorptionAmount() < threshold.getSettingValue();
        boolean hungryForGap = healthTriggered || potionTrigger(mc);
        int gapSlot = hungryForGap ? findGapSlot(mc, potionTriggerNeedsEgap(mc)) : -1;

        if (hungryForGap && gapSlot != -1 && mc.currentScreen == null) {
            if (!eating) {
                prevSlot = mc.player.inventory.currentItem;
                eating = true;
            }
            if (mc.player.inventory.currentItem != gapSlot) {
                mc.player.inventory.currentItem = gapSlot;
            }
            eatingActive = true;
            setUseKey();
        } else {
            eatingActive = false;
            stopEating(mc);
        }
    }

    private int findGapSlot(Minecraft mc, boolean needEgap) {
        int egapSlot = -1;
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = mc.player.inventory.getStackInSlot(slot);
            if (stack.func_190926_b() || stack.getItem() != Items.GOLDEN_APPLE) continue;
            if (stack.getMetadata() == 0) {
                if (needEgap) continue;
                return slot;
            }
            if (egapSlot == -1) egapSlot = slot; // metadata 1 = enchanted
        }
        return allowEgap.getSettingValue() ? egapSlot : -1;
    }

    private static boolean potionTrigger(Minecraft mc) {
        if (potionsFireRes.getSettingValue()
                && effectMissingOrExpiring(mc, net.minecraft.init.MobEffects.FIRE_RESISTANCE)) {
            return true;
        }
        if (potionsRegen.getSettingValue()
                && effectMissingOrExpiring(mc, net.minecraft.init.MobEffects.REGENERATION)) {
            return true;
        }
        if (potionsAbsorption.getSettingValue()
                && effectMissingOrExpiring(mc, net.minecraft.init.MobEffects.ABSORPTION)) {
            return true;
        }
        return false;
    }

    private static boolean potionTriggerNeedsEgap(Minecraft mc) {
        // in 1.12 only the enchanted apple gives fire resistance
        return potionsFireRes.getSettingValue()
                && effectMissingOrExpiring(mc, net.minecraft.init.MobEffects.FIRE_RESISTANCE);
    }

    private static boolean effectMissingOrExpiring(Minecraft mc, net.minecraft.potion.Potion potion) {
        // a missing effect never triggers, or every world join would eat an egap
        if (!mc.player.isPotionActive(potion)) return false;
        net.minecraft.potion.PotionEffect effect = mc.player.getActivePotionEffect(potion);
        return effect.getDuration() <= beforeExpiry.getSettingValue();
    }

    private void stopEating(Minecraft mc) {
        if (eating) {
            if (prevSlot >= 0 && mc.player != null) {
                mc.player.inventory.currentItem = prevSlot;
            }
            prevSlot = -1;
            eating = false;
        }
    }

    private static void setUseKey() {
        Minecraft mc = Minecraft.getMinecraft();
        UseKeyManager.hold(mc.gameSettings.keyBindUseItem.getKeyCode());
    }

    @Override
    public void onDisable() {
        super.onDisable();
        eatingActive = false;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc != null) {
            stopEating(mc);
        } else {
            eating = false;
            prevSlot = -1;
        }
    }
}
