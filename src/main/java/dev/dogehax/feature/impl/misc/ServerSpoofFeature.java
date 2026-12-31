package dev.dogehax.feature.impl.misc;

import dev.dogehax.Category;
import dev.dogehax.event.Event;
import dev.dogehax.event.impl.EventSendPacket;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.ModeSetting;
import io.netty.buffer.Unpooled;
import net.minecraft.client.Minecraft;
import net.minecraft.network.Packet;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.client.CPacketCustomPayload;

public class ServerSpoofFeature extends Feature {

    public enum Brand { Vanilla, Fabric, DogeHax }

    public static ModeSetting<Brand> brand = new ModeSetting<>("Brand", Brand.Vanilla);

    public ServerSpoofFeature() {
        super("ServerSpoof", Category.Miscellaneous, "Spoofs the client brand sent to the server");
        settings.add(brand);
    }

    @Override
    public void onEvent(Event e) {
        if (!(e instanceof EventSendPacket)) return;
        EventSendPacket send = (EventSendPacket) e;
        Packet<?> packet = send.packet;
        if (!(packet instanceof CPacketCustomPayload)) return;

        CPacketCustomPayload payload = (CPacketCustomPayload) packet;
        if (!"MC|Brand".equals(payload.getChannelName())) return;

        String spoof = "vanilla";
        if (brand.getSettingValue() == Brand.Fabric) spoof = "fabric";
        else if (brand.getSettingValue() == Brand.DogeHax) spoof = "dogehax";

        CPacketCustomPayload spoofed = new CPacketCustomPayload("MC|Brand",
                new PacketBuffer(Unpooled.buffer()).writeString(spoof));
        send.setPacket(spoofed);
    }
}
