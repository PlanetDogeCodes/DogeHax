package dev.dogehax.feature.impl.movement;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.settings.impl.ModeSetting;
import net.minecraft.client.Minecraft;

public class FlightFeature extends Feature {

    public enum FlightMode { Abilities, Velocity }

    public enum AntiKickMode { Normal, Packet, None }

    public static ModeSetting<FlightMode> mode = new ModeSetting<>("Mode", FlightMode.Abilities);
    public static DoubleSetting speed = new DoubleSetting("Speed", 1.0, 1.0, 5.0, 0.25);
    public static DoubleSetting velocitySpeed = new DoubleSetting("VelocitySpeed", 0.5, 0.05, 2.0, 0.05);
    public static BooleanSetting verticalSpeedMatch = new BooleanSetting("VerticalSpeedMatch", false);
    public static BooleanSetting noSneak = new BooleanSetting("NoSneak", false);
    public static ModeSetting<AntiKickMode> antiKickMode = new ModeSetting<>("AntiKick", AntiKickMode.Normal);
    public static DoubleSetting antiKickDelay = new DoubleSetting("AntiKickDelay", 20, 1, 200, 1);
    public static DoubleSetting offTime = new DoubleSetting("OffTime", 1, 1, 20, 1);

    public static boolean packetDipThisTick = false;

    private boolean wasFlying = false;
    private boolean wasAllowFlying = false;
    private float prevFlySpeed = 0.05F;
    private boolean captured = false;
    private Object capturedPlayer = null;
    private FlightMode lastMode = null;
    private int kickTimer = 0;
    private int dipTicks = 0;

    public FlightFeature() {
        super("Flight", Category.Movement, "FLYYYY! NoFall is recommended with this module");
        settings.add(mode);
        settings.add(speed);
        settings.add(velocitySpeed);
        settings.add(verticalSpeedMatch);
        settings.add(noSneak);
        settings.add(antiKickMode);
        settings.add(antiKickDelay);
        settings.add(offTime);
    }

    @Override
    public void onEnable() {
        super.onEnable();
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) return;
        if (!captured || capturedPlayer != mc.player) {
            wasFlying = mc.player.capabilities.isFlying;
            wasAllowFlying = mc.player.capabilities.allowFlying;
            prevFlySpeed = mc.player.capabilities.getFlySpeed();
            capturedPlayer = mc.player;
            captured = true;
        }
        if (mode.getSettingValue() == FlightMode.Abilities && !mc.player.isSpectator()) {
            // local flags only: telling a survival server we fly earns the flying kick
            mc.player.capabilities.isFlying = true;
            if (!mc.player.capabilities.isCreativeMode) {
                mc.player.capabilities.allowFlying = true;
            }
        }
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) return;
        if (!captured || capturedPlayer != mc.player) {
            wasFlying = mc.player.capabilities.isFlying;
            wasAllowFlying = mc.player.capabilities.allowFlying;
            prevFlySpeed = mc.player.capabilities.getFlySpeed();
            capturedPlayer = mc.player;
            captured = true;
        }

        if (lastMode == null) lastMode = mode.getSettingValue();
        if (lastMode == FlightMode.Abilities && mode.getSettingValue() == FlightMode.Velocity
                && !mc.player.capabilities.isCreativeMode) {
            mc.player.capabilities.allowFlying = wasAllowFlying;
        }
        lastMode = mode.getSettingValue();

        packetDipThisTick = false;
        boolean spectator = mc.player.isSpectator();
        boolean dipping = false;
        if (!spectator && !mc.player.capabilities.isCreativeMode) {
            AntiKickMode kick = antiKickMode.getSettingValue();
            if (kick != AntiKickMode.None) {
                if (dipTicks > 0) {
                    dipping = true; // set before the decrement: the last dip tick still counts
                    dipTicks--;
                    if (kick == AntiKickMode.Normal) {
                        mc.player.motionY = -0.0313D; // the classic fall-detection dip
                    } else {
                        packetDipThisTick = true;
                    }
                } else {
                    kickTimer++;
                    if (kickTimer >= antiKickDelay.getSettingValue().intValue()) {
                        kickTimer = 0;
                        dipTicks = offTime.getSettingValue().intValue();
                    }
                }
            }
        }

        if (mode.getSettingValue() == FlightMode.Abilities) {
            // vanilla clears isFlying and resends the abilities packet when onGround, so only re-assert while airborne
            if (!mc.player.onGround) {
                mc.player.capabilities.isFlying = true;
            } else if (mc.gameSettings.keyBindJump.isKeyDown()) {
                mc.player.capabilities.isFlying = true;
                mc.player.motionY = Math.max(mc.player.motionY, 0.42D);
            }
            mc.player.capabilities.setFlySpeed(0.05F * speed.getSettingValue().floatValue());
        } else {
            mc.player.capabilities.isFlying = false;
            mc.player.motionX = 0.0;
            mc.player.motionY = 0.0;
            mc.player.motionZ = 0.0;

            double vs = velocitySpeed.getSettingValue() * (verticalSpeedMatch.getSettingValue() ? 1.0 : 0.5);
            if (mc.gameSettings.keyBindJump.isKeyDown()) {
                mc.player.motionY = vs;
            } else if (mc.gameSettings.keyBindSneak.isKeyDown() && !noSneak.getSettingValue()) {
                mc.player.motionY = -vs;
            }

            double forward = mc.player.movementInput.field_192832_b; // moveForward (obfuscated name upstream)
            double strafe = mc.player.movementInput.moveStrafe;
            if (forward != 0.0 || strafe != 0.0) {
                float yaw = mc.player.rotationYaw;
                if (forward != 0.0 && strafe != 0.0) {
                    forward *= 0.7071067811865476;
                    strafe *= 0.7071067811865476;
                }
                double rad = Math.toRadians(yaw);
                double sin = Math.sin(rad), cos = Math.cos(rad);
                mc.player.motionX += strafe * cos - forward * sin;
                mc.player.motionZ += strafe * sin + forward * cos;
                double hs = velocitySpeed.getSettingValue();
                double len = Math.sqrt(mc.player.motionX * mc.player.motionX + mc.player.motionZ * mc.player.motionZ);
                if (len > 0.0001) {
                    mc.player.motionX = mc.player.motionX / len * hs;
                    mc.player.motionZ = mc.player.motionZ / len * hs;
                }
            }
            if (noSneak.getSettingValue()) {
                mc.player.onGround = false;
            }
            // the rebuild above zeroed the dip, so re-apply it or Velocity mode floats flat and gets kicked
            if (dipping && antiKickMode.getSettingValue() == AntiKickMode.Normal) {
                mc.player.motionY = -0.0313D;
            }
        }
    }

    @Override
    public void onDisable() {
        super.onDisable();
        Minecraft mc = Minecraft.getMinecraft();
        captured = false;
        capturedPlayer = null;
        kickTimer = 0;
        dipTicks = 0;
        packetDipThisTick = false;
        lastMode = null;
        if (mc.player == null) return;
        mc.player.capabilities.isFlying = wasFlying && mc.player.capabilities.isFlying;
        mc.player.capabilities.allowFlying = wasAllowFlying || mc.player.capabilities.isCreativeMode;
        mc.player.capabilities.setFlySpeed(prevFlySpeed);
    }
}
