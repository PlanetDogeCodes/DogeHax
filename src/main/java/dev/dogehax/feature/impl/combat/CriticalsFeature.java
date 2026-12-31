package dev.dogehax.feature.impl.combat;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.ModeSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.play.client.CPacketPlayer;

public class CriticalsFeature extends Feature {

    public enum Mode { None, Packet, Jump, MiniJump }

    public static ModeSetting<Mode> mode = new ModeSetting<>("Mode", Mode.Packet);
    public static BooleanSetting jitterOffset = new BooleanSetting("JitterOffset", true);
    public static BooleanSetting skipUseless = new BooleanSetting("SkipUseless", true);

    // SprintFeature reads this and holds sprint during the hop so the landing hit crits
    public static volatile long LAST_HOP_MS = 0L;

    public static volatile boolean on = false;

    public CriticalsFeature() {
        super("Criticals", Category.Combat, "Makes your hits land as criticals");
        settings.add(mode);
        settings.add(jitterOffset);
        settings.add(skipUseless);
    }

    public static void preAttackPacket() {
        if (!on || mode.getSettingValue() != Mode.Packet) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.getConnection() == null) return;
        // Blink holds packets, so the airborne claim would never arrive and only the sprint stop would leak
        if (dev.dogehax.feature.impl.movement.BlinkFeature.active) return;

        // the server's sprint flag only follows CPacketEntityAction, so STOP_SPRINTING goes out before the checks below
        if (mc.player.isSprinting()) {
            mc.player.setSprinting(false);
            mc.getConnection().sendPacket(new net.minecraft.network.play.client.CPacketEntityAction(
                    mc.player,
                    net.minecraft.network.play.client.CPacketEntityAction.Action.STOP_SPRINTING));
        }

        // MaceKill cancels other movement packets during a charge, so the hop is skipped here
        if (dev.dogehax.feature.impl.combat.MaceKillFeature.machineActive()) return;

        if (skipUseless.getSettingValue()
                && (mc.player.isInWater() || mc.player.isOnLadder() || mc.player.isRiding())) {
            return;
        }
        if (mc.player.onGround) {
            // up then down, both airborne: the server only grows fallDistance on a downward Y delta
            double hop = 0.0625D;
            if (jitterOffset.getSettingValue()) {
                hop += dev.dogehax.util.RotationUtil.wobble(0.002F);
            }
            double x = mc.player.posX, y = mc.player.posY, z = mc.player.posZ;
            mc.getConnection().sendPacket(new CPacketPlayer.Position(x, y + hop, z, false));
            mc.getConnection().sendPacket(new CPacketPlayer.Position(x, y, z, false));
        }
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) return;

        // recomputed before the screen guard so a mode change behind an open gui applies at once
        Mode m = mode.getSettingValue();
        on = m != Mode.None && isEnabled();

        if (mc.currentScreen != null) return;

        if (m == Mode.Jump || m == Mode.MiniJump) {
            if (!mc.player.isSwingInProgress) return;
            if (mc.objectMouseOver == null || mc.objectMouseOver.entityHit == null) return;
            if (!mc.player.onGround) return;
            if (mc.player.isInWater() || mc.player.isRiding()) return;

            mc.player.setSprinting(false);
            LAST_HOP_MS = System.currentTimeMillis();
            if (m == Mode.Jump) {
                mc.player.jump();
                mc.player.dogehaxHoldJump(); // no double jump when space is held
            } else {
                mc.player.motionY = 0.11D;
            }
        }
    }

    @Override
    public void onEnable() {
        super.onEnable();
        on = mode.getSettingValue() != Mode.None;
    }

    @Override
    public void onDisable() {
        super.onDisable();
        on = false;
    }
}
