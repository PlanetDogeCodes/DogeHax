package dev.dogehax.feature.impl.player;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.util.StopWatch;
import dev.dogehax.util.UseKeyManager;
import net.lax1dude.eaglercraft.Keyboard;
import net.minecraft.client.Minecraft;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

public class EXPThrowerFeature extends Feature {

    public static DoubleSetting throwsPerSecond = new DoubleSetting("ThrowsPerSecond", 10, 1, 20, 1);

    private final StopWatch timer = new StopWatch();

    public EXPThrowerFeature() {
        super("EXPThrower", Category.Player, "Rapidly throws XP bottles from your hotbar");
        settings.add(throwsPerSecond);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.playerController == null) return;
        if (mc.currentScreen != null) return;
        if (mc.player.isSpectator()) return;
        if (AutoGapFeature.eatingActive || AutoEatFeature.eatingActive) return;

        if (!bind.isUnbound() && !Keyboard.isKeyDown(bind.getKeyCode())) return;

        long interval = (long) (1000.0 / Math.max(1.0, throwsPerSecond.getSettingValue()));
        if (!timer.passed(interval)) return;
        timer.reset();

        int bottleSlot = findBottleSlot(mc);
        if (bottleSlot == -1) return;

        // lift vanilla's 4-tick right-click gate so pulses above 5/s are not swallowed
        mc.rightClickDelayTimer = 0;

        if (mc.player.inventory.currentItem != bottleSlot) {
            mc.player.inventory.currentItem = bottleSlot;
        }

        UseKeyManager.hold(mc.gameSettings.keyBindUseItem.getKeyCode());
    }

    private static int findBottleSlot(Minecraft mc) {
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = mc.player.inventory.getStackInSlot(slot);
            if (!stack.func_190926_b() && stack.getItem() == Items.EXPERIENCE_BOTTLE) {
                return slot;
            }
        }
        return -1;
    }

    @Override
    public void onDisable() {
        super.onDisable();
        timer.reset();
    }
}
