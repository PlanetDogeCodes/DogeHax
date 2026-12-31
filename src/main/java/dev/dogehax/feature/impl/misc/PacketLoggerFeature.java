package dev.dogehax.feature.impl.misc;

import dev.dogehax.Category;
import dev.dogehax.event.Event;
import dev.dogehax.event.impl.EventReceivePacket;
import dev.dogehax.event.impl.EventSendPacket;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.Packet;
import net.minecraft.util.text.TextComponentString;

public class PacketLoggerFeature extends Feature {

    public static DoubleSetting everyNth = new DoubleSetting("EveryNth", 20, 1, 100, 1);
    public static BooleanSetting dump = new BooleanSetting("DumpData", false);
    public static BooleanSetting chatPrint = new BooleanSetting("ChatPrint", true);

    private int counter = 0;

    public PacketLoggerFeature() {
        super("PacketLogger", Category.Miscellaneous, "Prints passing packets to chat at a fixed rate");
        settings.add(everyNth);
        settings.add(dump);
        settings.add(chatPrint);
    }

    @Override
    public void onEvent(Event e) {
        Packet packet;
        String direction;
        if (e instanceof EventReceivePacket) {
            packet = ((EventReceivePacket) e).packet;
            direction = "<- S2C";
        } else if (e instanceof EventSendPacket) {
            packet = ((EventSendPacket) e).packet;
            direction = "-> C2S";
        } else {
            return;
        }
        if (packet == null) return;

        counter++;
        int n = (int) Math.max(1, everyNth.getSettingValue());
        if (counter % n != 0) return;

        String time = new java.text.SimpleDateFormat("[HH:mm:ss.SSS]").format(new java.util.Date());
        String line = time + " " + (direction.startsWith("<-") ? "<- " : "-> ")
                + packet.getClass().getSimpleName() + " (#" + counter + ")";
        if (dump.getSettingValue()) {
            String data = packet.toString();
            if (data.length() > 150) data = data.substring(0, 150) + "...";
            line += " " + data;
        }

        if (chatPrint.getSettingValue()) {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.player != null) {
                mc.player.addChatMessage(new TextComponentString(line));
            }
        }
    }

    @Override
    public void onEnable() {
        super.onEnable();
        counter = 0;
    }

    @Override
    public void onDisable() {
        super.onDisable();
        if (counter > 0) {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.player != null) {
                mc.player.addChatMessage(new TextComponentString(
                        "[PacketLogger] stopped after " + counter + " packets"));
            }
        }
        counter = 0;
    }
}
