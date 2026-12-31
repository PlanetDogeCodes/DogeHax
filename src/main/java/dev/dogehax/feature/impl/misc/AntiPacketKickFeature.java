package dev.dogehax.feature.impl.misc;

import dev.dogehax.Category;
import dev.dogehax.event.Event;
import dev.dogehax.event.impl.EventReceivePacket;
import dev.dogehax.feature.Feature;
import net.minecraft.network.play.server.SPacketDisconnect;

public class AntiPacketKickFeature extends Feature {

    public AntiPacketKickFeature() {
        super("AntiPacketKick", Category.Miscellaneous, "Hides disconnect packets from the client");
    }

    @Override
    public void onEvent(Event e) {
        if (!(e instanceof EventReceivePacket)) return;
        if (((EventReceivePacket) e).packet instanceof SPacketDisconnect) {
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
            // a kick while still connecting must be shown or the connecting screen hangs
            if (mc.player == null) return;
            // the server has already closed its side; this only hides the disconnect screen
            e.setCancelled(true);
        }
    }
}
