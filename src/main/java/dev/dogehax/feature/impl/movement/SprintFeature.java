package dev.dogehax.feature.impl.movement;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.ModeSetting;
import net.minecraft.client.Minecraft;

public class SprintFeature extends Feature {

    public enum SprintMode { Strict, Rage }

    public static ModeSetting<SprintMode> sprintMode = new ModeSetting<>("Mode", SprintMode.Strict);
    public static BooleanSetting unsprintOnHit = new BooleanSetting("UnSprintOnHit", false);

    public SprintFeature() {
        super("Sprint", Category.Movement, "Keeps you sprinting automatically");
        settings.add(sprintMode);
        settings.add(unsprintOnHit);
    }

    @Override
    public void onEvent(dev.dogehax.event.Event e) {
        // the server's sprint flag only follows CPacketEntityAction, so STOP_SPRINTING must go out before the attack
        if (unsprintOnHit.getSettingValue()
                && e instanceof dev.dogehax.event.impl.EventSendPacket) {
            Object packet = ((dev.dogehax.event.impl.EventSendPacket) e).getPacket();
            if (packet instanceof net.minecraft.network.play.client.CPacketUseEntity) {
                net.minecraft.network.play.client.CPacketUseEntity use =
                        (net.minecraft.network.play.client.CPacketUseEntity) packet;
                if (use.getAction() == net.minecraft.network.play.client.CPacketUseEntity.Action.ATTACK) {
                    Minecraft mc = Minecraft.getMinecraft();
                    if (mc.player != null && mc.player.isSprinting() && mc.getConnection() != null) {
                        mc.player.setSprinting(false);
                        mc.getConnection().sendPacket(new net.minecraft.network.play.client.CPacketEntityAction(
                                mc.player,
                                net.minecraft.network.play.client.CPacketEntityAction.Action.STOP_SPRINTING));
                    }
                }
            }
        }
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) return;
        if (mc.currentScreen != null) return;

        boolean moving;
        if (sprintMode.getSettingValue() == SprintMode.Rage) {
            moving = mc.gameSettings.keyBindForward.isKeyDown()
                    || mc.gameSettings.keyBindBack.isKeyDown()
                    || mc.gameSettings.keyBindLeft.isKeyDown()
                    || mc.gameSettings.keyBindRight.isKeyDown();
        } else {
            moving = mc.gameSettings.keyBindForward.isKeyDown();
        }

        if (moving
                && !mc.player.isSneaking()
                && !mc.player.isRiding()
                && mc.player.getFoodStats().getFoodLevel() > 6) {
            // Criticals needs sprint off while a hop is airborne (~550ms)
            if (System.currentTimeMillis() - dev.dogehax.feature.impl.combat.CriticalsFeature.LAST_HOP_MS < 600L) {
                return;
            }
            mc.player.setSprinting(true);
        }
    }
}
