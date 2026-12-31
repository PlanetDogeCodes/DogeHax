package dev.dogehax.feature.impl.player;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.util.StopWatch;
import dev.dogehax.util.UseKeyManager;
import net.minecraft.client.Minecraft;
import net.minecraft.util.EnumHand;

public class AutoClickerFeature extends Feature {

    public static DoubleSetting cps = new DoubleSetting("CPS", 8, 1, 20, 0.5);
    public static DoubleSetting rightCps = new DoubleSetting("RightCPS", 0, 0, 20, 0.5);
    public static BooleanSetting jitter = new BooleanSetting("Jitter", false);
    public static BooleanSetting onlyWithAttackKey = new BooleanSetting("OnlyWithAttackKey", false);
    public static BooleanSetting fullCharge = new BooleanSetting("FullCharge", false);

    private final StopWatch timer = new StopWatch();
    private final StopWatch rightTimer = new StopWatch();

    public AutoClickerFeature() {
        super("AutoClicker", Category.Player, "Clicks automatically at your chosen CPS");
        settings.add(cps);
        settings.add(rightCps);
        settings.add(jitter);
        settings.add(onlyWithAttackKey);
        settings.add(fullCharge);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.playerController == null || mc.world == null) return;
        if (mc.currentScreen != null) return;
        if (mc.player.isSpectator()) return;
        if (onlyWithAttackKey.getSettingValue() && !mc.gameSettings.keyBindAttack.isKeyDown()) return;

        // lift vanilla's 4-tick right-click delay so pulses above 5/s are not swallowed
        if (rightCps.getSettingValue() > 0 && !mc.player.isHandActive()) {
            mc.rightClickDelayTimer = 0;
            if (rightTimer.passed((long) (1000.0 / Math.max(1.0, rightCps.getSettingValue())))) {
                rightTimer.reset();
                UseKeyManager.hold(mc.gameSettings.keyBindUseItem.getKeyCode());
            }
        }

        long interval = (long) (1000.0 / Math.max(1.0, cps.getSettingValue()));
        if (jitter.getSettingValue()) {
            interval = (long) (interval * (0.85 + Math.random() * 0.3)); // ±15% human-ish
        }

        if (!timer.passed(Math.max(20, interval))) return;
        timer.reset();

        if (mc.objectMouseOver != null && mc.objectMouseOver.entityHit != null
                && mc.objectMouseOver.entityHit != mc.player) {
            // one attack packet per tick (an aura may have attacked already); FullCharge waits for 99% charge
            if (!dev.dogehax.util.RotationUtil.swungThisTick()
                    && (!fullCharge.getSettingValue() || mc.player.getCooledAttackStrength(0.5F) >= 0.99F)) {
                if (dev.dogehax.feature.impl.combat.MaceKillFeature
                        .preAttackPacket(mc.objectMouseOver.entityHit)) {
                    dev.dogehax.feature.impl.combat.CriticalsFeature.preAttackPacket();
                    mc.playerController.attackEntity(mc.player, mc.objectMouseOver.entityHit);
                }
            }
        }
        mc.player.swingArm(EnumHand.MAIN_HAND);
    }

    @Override
    public void onDisable() {
        super.onDisable();
        timer.reset();
        rightTimer.reset();
    }
}
