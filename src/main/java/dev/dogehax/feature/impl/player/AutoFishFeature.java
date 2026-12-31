package dev.dogehax.feature.impl.player;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.util.StopWatch;
import dev.dogehax.util.UseKeyManager;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.projectile.EntityFishHook;
import net.minecraft.item.ItemFishingRod;
import net.minecraft.item.ItemStack;

public class AutoFishFeature extends Feature {

    public static BooleanSetting autoSwitch = new BooleanSetting("AutoSwitch", true);
    public static BooleanSetting antiBreak = new BooleanSetting("AntiBreak", true);
    public static DoubleSetting recastDelay = new DoubleSetting("RecastDelay", 0.5, 0.1, 5, 0.1);
    public static DoubleSetting waitMin = new DoubleSetting("WaitMin", 5, 1, 30, 1);
    public static DoubleSetting waitMax = new DoubleSetting("WaitMax", 15, 2, 60, 1);

    // a real bite dips the bobber to about -0.24, a splash never past -0.07
    private static final double DIP_MOTION_Y = -0.15;

    private final StopWatch waitTimer = new StopWatch();
    private final StopWatch recastTimer = new StopWatch();
    private long currentWindow = 10000;
    private boolean hadHook = false;

    public AutoFishFeature() {
        super("AutoFish", Category.Player, "Automatically fishes with your rod");
        settings.add(autoSwitch);
        settings.add(antiBreak);
        settings.add(recastDelay);
        settings.add(waitMin);
        settings.add(waitMax);
    }

    @Override
    public void onEnable() {
        super.onEnable();
        waitTimer.reset();
        recastTimer.reset();
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.playerController == null) return;
        if (mc.currentScreen != null) return;
        if (mc.player.isSpectator()) return;
        if (dev.dogehax.feature.impl.player.AutoGapFeature.eatingActive
                || dev.dogehax.feature.impl.player.AutoEatFeature.eatingActive || dev.dogehax.feature.impl.player.AutoSoupFeature.eatingActive) return;

        EntityFishHook hook = mc.player.fishEntity;

        if (hook != null && !hook.isDead) {
            if (!hadHook) {
                waitTimer.reset();
                long min = (long) (waitMin.getSettingValue() * 1000.0);
                long max = (long) (waitMax.getSettingValue() * 1000.0);
                currentWindow = max > min ? min + (long) (Math.random() * (max - min)) : min;
                hadHook = true;
            }
            // the flying arc dips too, so a dip only counts once the bobber is in water and settled
            boolean settled = hook.ticksExisted > 8
                    && mc.world.getBlockState(hook.getPosition()).getMaterial()
                            == net.minecraft.block.material.Material.WATER;
            boolean dipped = settled && hook.motionY < DIP_MOTION_Y;
            boolean timedOut = waitTimer.passed(currentWindow);
            if (dipped || timedOut) {
                useRod(mc);
                recastTimer.reset();
                hadHook = false;
            }
            return;
        }
        // the bobber vanished without a reel, so the recast delay starts now
        if (hadHook) {
            recastTimer.reset();
        }
        hadHook = false;

        long recast = (long) (recastDelay.getSettingValue() * 1000.0);
        if (recast < 200L) recast = 200L; // vanilla's 4-tick right-click gate
        if (!recastTimer.passed(recast)) return;

        if (useRod(mc)) {
            long min = (long) (waitMin.getSettingValue() * 1000.0);
            long max = (long) (waitMax.getSettingValue() * 1000.0);
            currentWindow = max > min ? min + (long) (Math.random() * (max - min)) : min;
            waitTimer.reset();
        }
    }

    private boolean useRod(Minecraft mc) {
        int rodSlot = findRodSlot(mc);
        if (rodSlot == -1) return false;

        if (mc.player.inventory.currentItem != rodSlot) {
            if (!autoSwitch.getSettingValue()) return false;
            mc.player.inventory.currentItem = rodSlot;
        }

        UseKeyManager.hold(mc.gameSettings.keyBindUseItem.getKeyCode());
        return true;
    }

    private int findRodSlot(Minecraft mc) {
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = mc.player.inventory.getStackInSlot(slot);
            if (stack.func_190926_b() || !(stack.getItem() instanceof ItemFishingRod)) continue;
            if (antiBreak.getSettingValue()
                    && stack.getMaxDamage() - stack.getItemDamage() <= 5) continue;
            return slot;
        }
        return -1;
    }

    @Override
    public void onDisable() {
        super.onDisable();
    }
}
