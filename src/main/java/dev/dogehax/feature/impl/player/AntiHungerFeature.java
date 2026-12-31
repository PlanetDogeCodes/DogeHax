package dev.dogehax.feature.impl.player;

import dev.dogehax.Category;
import dev.dogehax.event.Event;
import dev.dogehax.event.impl.EventSendPacket;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.play.client.CPacketEntityAction;

public class AntiHungerFeature extends Feature {

    public static BooleanSetting sprint = new BooleanSetting("Sprint", true);
    public static BooleanSetting onGround = new BooleanSetting("OnGround", true);

    private boolean lastPhysicsGround = true;

    public AntiHungerFeature() {
        super("AntiHunger", Category.Player, "Stops the server from draining your hunger");
        settings.add(sprint);
        settings.add(onGround);
    }

    @Override
    public void onEvent(Event e) {
        if (!(e instanceof EventSendPacket)) return;
        Object packet = ((EventSendPacket) e).getPacket();

        if (sprint.getSettingValue() && packet instanceof CPacketEntityAction) {
            CPacketEntityAction.Action action = ((CPacketEntityAction) packet).getAction();
            if (action == CPacketEntityAction.Action.START_SPRINTING) {
                e.setCancelled(true);
            }
        }

        if (onGround.getSettingValue() && packet instanceof net.minecraft.network.play.client.CPacketPlayer) {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.player == null || mc.playerController == null) return;

            // MaceKill's landing packets must keep onGround=true
            if (dev.dogehax.feature.impl.combat.MaceKillFeature.isSendingOwnPackets()) return;

            boolean physicsGround = mc.player.onGround;
            boolean landing = physicsGround && !lastPhysicsGround;
            lastPhysicsGround = physicsGround;

            // the landing tick keeps its honest onGround or the server keeps accumulating fall distance
            boolean canSpoof = physicsGround
                    && !landing
                    && mc.player.fallDistance <= 0.0F
                    && !mc.playerController.isHittingBlock
                    && !mc.player.isRiding()
                    && !mc.player.isInWater();
            if (canSpoof) {
                ((net.minecraft.network.play.client.CPacketPlayer) packet).onGround = false;
            }
        }
    }

    @Override
    public void onEnable() {
        super.onEnable();
        lastPhysicsGround = true;
    }
}
