package dev.dogehax.util;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.MathHelper;

import java.util.Random;

public abstract class RotationUtil {

    private static final Random RANDOM = new Random();

    private static final float MIN_STEP = 0.5f;

    // vanilla formula (sens * 0.6 + 0.2)^3 * 8 * 0.15: whole multiples of this look like real mouse input
    public static float sensitivityStep() {
        Minecraft mc = Minecraft.getMinecraft();
        // the game applies Zoom's factor to the real mouse too, so the grid must include it
        float sens = mc.gameSettings.mouseSensitivity
                * dev.dogehax.feature.impl.render.ZoomFeature.sensMul;
        float f = sens * 0.6F + 0.2F;
        return f * f * f * 1.2F;
    }

    public static float turn(float current, float target, float maxStep, boolean gcdAlign) {
        float delta = MathHelper.wrapDegrees(target - current);
        if (Math.abs(delta) < 0.0001F) return current;
        float step = Math.max(maxStep, MIN_STEP);
        float mag;
        if (gcdAlign) {
            float grid = sensitivityStep();
            if (grid <= 0.0F || grid > 5.0F) {
                mag = Math.min(Math.abs(delta), step);
            } else {
                mag = Math.round(Math.min(Math.abs(delta), step) / grid) * grid;
                if (mag <= 0.0F) {
                    mag = Math.min(grid, Math.abs(delta));
                }
            }
        } else {
            mag = Math.min(Math.abs(delta), step);
        }
        if (mag > Math.abs(delta)) mag = Math.abs(delta);
        return current + Math.signum(delta) * mag;
    }

    public static boolean aimed(float yaw, float pitch, float targetYaw, float targetPitch, float tolerance) {
        float dy = MathHelper.wrapDegrees(targetYaw - yaw);
        float dp = MathHelper.wrapDegrees(targetPitch - pitch);
        return dy * dy + dp * dp <= tolerance * tolerance;
    }

    // mean of two uniform rolls: a bell shape instead of a flat metronome
    public static int humanDelay(int minTicks, int maxTicks) {
        if (maxTicks <= minTicks) return minTicks;
        int span = maxTicks - minTicks + 1;
        int a = RANDOM.nextInt(span);
        int b = RANDOM.nextInt(span);
        int v = minTicks + (a + b) / 2;
        if (v > maxTicks) v = maxTicks;
        return v;
    }

    public static double jitter(double base, double fraction) {
        if (fraction <= 0.0 || base <= 0.0) return base;
        double f = fraction;
        if (f > 1.0) f = 1.0;
        return base * (1.0 + (RANDOM.nextDouble() * 2.0 - 1.0) * f);
    }

    public static double jitterFromZero(double fraction, double scale) {
        if (fraction <= 0.0) return 0.0;
        if (scale <= 0.0) scale = 0.2;
        return RANDOM.nextDouble() * fraction * scale;
    }

    private static int lastSwingTick = Integer.MIN_VALUE;

    public static void noteSwing() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player != null) lastSwingTick = mc.player.ticksExisted;
    }

    // vanilla clients never send two attacks in one tick
    public static boolean swungThisTick() {
        Minecraft mc = Minecraft.getMinecraft();
        return mc.player != null && lastSwingTick == mc.player.ticksExisted;
    }

    public static float wobble(float degrees) {
        if (degrees <= 0.0F) return 0.0F;
        return (RANDOM.nextFloat() * 2.0F - 1.0F) * degrees;
    }

    public static boolean chance(double probability) {
        if (probability <= 0.0) return false;
        if (probability >= 1.0) return true;
        return RANDOM.nextDouble() < probability;
    }
}
