package dev.dogehax.feature.impl.movement;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.settings.impl.ModeSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.init.MobEffects;

enum JesusMode {
    Solid, Dolphin
}

public class JesusFeature extends Feature {

    public static ModeSetting<JesusMode> mode = new ModeSetting<>("Mode", JesusMode.Solid);
    public static BooleanSetting lava = new BooleanSetting("Lava", false);
    public static BooleanSetting dipIfBurning = new BooleanSetting("DipIfBurning", true);
    public static BooleanSetting dipOnSneak = new BooleanSetting("DipOnSneak", true);
    public static BooleanSetting dipOnFall = new BooleanSetting("DipOnFall", true);
    public static DoubleSetting dipFallHeight = new DoubleSetting("DipFallHeight", 4, 1, 20, 1);
    public static BooleanSetting dipIfFireResistant = new BooleanSetting("DipIfFireResistant", true);
    public static DoubleSetting boost = new DoubleSetting("Boost", 1.2, 1.0, 1.2, 0.05); // max 1.2: water friction 0.8 keeps net motion decaying
    public static BooleanSetting ncpBypass = new BooleanSetting("NcpBypass", false);
    public static BooleanSetting slowDown = new BooleanSetting("SlowDown", false);

    private int ncpTicks = 0;

    public JesusFeature() {
        super("Jesus", Category.Movement, "Walk on water (and optionally lava) like Jesus");
        settings.add(mode);
        settings.add(lava);
        settings.add(dipIfBurning);
        settings.add(dipOnSneak);
        settings.add(dipOnFall);
        settings.add(dipFallHeight);
        settings.add(dipIfFireResistant);
        settings.add(boost);
        settings.add(ncpBypass);
        settings.add(slowDown);
    }

    private boolean shouldDip(Minecraft mc, boolean inLava, double fallFromPeak) {
        if (mc.player.capabilities.isFlying) return true;
        if (mc.player.isRiding()) return true;

        // Flight in Velocity mode owns motionY, so let it win
        if (flight == null) {
            flight = dev.dogehax.DogeHax.featureManager.getFeature(dev.dogehax.feature.impl.movement.FlightFeature.class);
        }
        if (flight != null && flight.isEnabled()
                && flight.mode.getSettingValue() == dev.dogehax.feature.impl.movement.FlightFeature.FlightMode.Velocity) {
            return true;
        }

        if (inLava && dipIfFireResistant.getSettingValue()
                && mc.player.isPotionActive(MobEffects.FIRE_RESISTANCE)) return true;

        if (dipIfBurning.getSettingValue() && !inLava && mc.player.isBurning()) return true;
        if (dipOnSneak.getSettingValue()) {
            // Sneak(Vanilla) also sets isSneaking, but it is not a dip request
            boolean moduleSneaking = false;
            try {
                dev.dogehax.feature.impl.movement.SneakFeature sneak = dev.dogehax.DogeHax.featureManager
                                .getFeature(dev.dogehax.feature.impl.movement.SneakFeature.class);
                moduleSneaking = sneak != null && sneak.isEnabled()
                                && dev.dogehax.feature.impl.movement.SneakFeature.mode.getSettingValue()
                                                == dev.dogehax.feature.impl.movement.SneakFeature.SneakMode.Vanilla;
            } catch (Throwable ignored) {
            }
            if (mc.gameSettings.keyBindSneak.isKeyDown()
                    || (mc.player.isSneaking() && !moduleSneaking)) return true;
        }
        if (dipOnFall.getSettingValue() && fallFromPeak > dipFallHeight.getSettingValue()) {
            return true;
        }

        return false;
    }

    // own fall-distance marker: NoFall zeroes fallDistance every tick
    private double peakY = Double.NaN;
    private dev.dogehax.feature.impl.movement.FlightFeature flight;
    private net.minecraft.client.multiplayer.WorldClient peakWorld;

    @Override
    public void onDisable() {
        super.onDisable();
        peakY = Double.NaN;
        peakWorld = null;
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) return;
        if (mc.player.isRiding()) return;
        if (mc.world != peakWorld) {
            peakWorld = mc.world;
            peakY = Double.NaN;
        }

        // snapshot the fall before this tick's peak reset
        double fallFromPeak = Double.isNaN(peakY) ? 0.0 : peakY - mc.player.posY;
        boolean settled = mc.player.motionY > -0.1;
        if (mc.player.onGround
                || ((mc.player.isInWater() || mc.player.isInLava()) && settled)) {
            peakY = mc.player.posY;
        } else if (Double.isNaN(peakY) || mc.player.posY > peakY) {
            peakY = mc.player.posY;
        }

        boolean inWater = mc.player.isInWater();
        boolean inLava = lava.getSettingValue() && mc.player.isInLava();
        if (!inWater && !inLava) {
            ncpTicks = 0;
            return;
        }

        if (shouldDip(mc, inLava, fallFromPeak)) return;

        if (mode.getSettingValue() == JesusMode.Solid) {
            if (mc.player.motionY < 0.11) {
                mc.player.motionY = 0.11;
            }
            double bs = Math.min(1.2, boost.getSettingValue());
            mc.player.motionX *= bs;
            mc.player.motionZ *= bs;
            if (ncpBypass.getSettingValue() && ++ncpTicks >= 5) {
                // one tick in five, sink 0.05 so NCP's hovering-over-liquid check never accumulates
                ncpTicks = 0;
                mc.player.motionY = -0.05D;
                if (slowDown.getSettingValue()) {
                    mc.player.motionX = 0.0D;
                    mc.player.motionZ = 0.0D;
                }
            }
        } else {
            ncpTicks = 0;
            if (mc.player.motionY < 0.0) {
                mc.player.motionY *= 0.5;
            }
            double b = Math.min(1.2, boost.getSettingValue());
            mc.player.motionX *= b;
            mc.player.motionZ *= b;
        }
    }

    @Override
    public void onWorldUnload() {
        peakWorld = null;
    }
}
