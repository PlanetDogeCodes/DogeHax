package dev.dogehax.feature.impl.misc;

import dev.dogehax.Category;
import dev.dogehax.event.Event;
import dev.dogehax.event.impl.EventReceivePacket;
import dev.dogehax.event.impl.EventSendPacket;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.CPacketPlayer;
import net.minecraft.network.play.server.SPacketEntityTeleport;
import net.minecraft.network.play.server.SPacketEntityVelocity;
import net.minecraft.network.play.server.SPacketExplosion;
import net.minecraft.network.play.server.SPacketPlayerPosLook;
import net.minecraft.network.play.server.SPacketTimeUpdate;

public class PacketCancellerFeature extends Feature {

    public static BooleanSetting cancelVelocity = new BooleanSetting("CancelEntityVelocity", false);
    public static BooleanSetting cancelExplosion = new BooleanSetting("CancelExplosion", false);
    public static BooleanSetting cancelPosLook = new BooleanSetting("CancelPlayerPosLook", false);
    public static BooleanSetting cancelTeleport = new BooleanSetting("CancelEntityTeleport", false);
    public static BooleanSetting cancelTimeUpdate = new BooleanSetting("CancelTimeUpdate", false);

    public static BooleanSetting cancelPosition = new BooleanSetting("CancelPosition", false);
    public static BooleanSetting cancelRotation = new BooleanSetting("CancelRotation", false);
    public static BooleanSetting cancelPosRot = new BooleanSetting("CancelPositionRotation", false);

    public PacketCancellerFeature() {
        super("PacketCanceller", Category.Miscellaneous, "Cancels chosen packets both ways - cancelling position/movement packets usually gets you kicked");
        settings.add(cancelVelocity);
        settings.add(cancelExplosion);
        settings.add(cancelPosLook);
        settings.add(cancelTeleport);
        settings.add(cancelTimeUpdate);
        settings.add(cancelPosition);
        settings.add(cancelRotation);
        settings.add(cancelPosRot);
    }

    @Override
    public void onEvent(Event e) {
        if (e instanceof EventReceivePacket) {
            Packet p = ((EventReceivePacket) e).packet;
            if (p == null) return;
            if (cancelVelocity.getSettingValue() && p instanceof SPacketEntityVelocity) e.setCancelled(true);
            else if (cancelExplosion.getSettingValue() && p instanceof SPacketExplosion) e.setCancelled(true);
            else if (cancelPosLook.getSettingValue() && p instanceof SPacketPlayerPosLook) e.setCancelled(true);
            else if (cancelTeleport.getSettingValue() && p instanceof SPacketEntityTeleport) e.setCancelled(true);
            else if (cancelTimeUpdate.getSettingValue() && p instanceof SPacketTimeUpdate) e.setCancelled(true);
        } else if (e instanceof EventSendPacket) {
            Packet p = ((EventSendPacket) e).packet;
            if (p == null) return;
            // Blink's flush and MaceKill's bursts must never be cancelled or the server position desyncs
            if (dev.dogehax.feature.impl.movement.BlinkFeature.isFlushing()) return;
            if (dev.dogehax.feature.impl.combat.MaceKillFeature.isSendingOwnPackets()) return;
            if (cancelPosition.getSettingValue() && p instanceof CPacketPlayer.Position) e.setCancelled(true);
            else if (cancelRotation.getSettingValue() && p instanceof CPacketPlayer.Rotation) e.setCancelled(true);
            else if (cancelPosRot.getSettingValue() && p instanceof CPacketPlayer.PositionRotation) e.setCancelled(true);
        }
    }
}
