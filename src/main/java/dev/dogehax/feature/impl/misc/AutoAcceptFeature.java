package dev.dogehax.feature.impl.misc;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.settings.impl.ModeSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.play.server.SPacketChat;
import net.minecraft.util.text.TextComponentString;

public class AutoAcceptFeature extends Feature {

    public enum AcceptCommand { TPACCEPT, TPYES }

    public static ModeSetting<AcceptCommand> command = new ModeSetting<>("Command", AcceptCommand.TPACCEPT);
    public static BooleanSetting acceptTpa = new BooleanSetting("AcceptTpa", true);
    public static BooleanSetting acceptTpahere = new BooleanSetting("AcceptTpahere", false);
    public static BooleanSetting friendsOnly = new BooleanSetting("FriendsOnly", false);
    public static DoubleSetting delay = new DoubleSetting("Delay", 15, 0, 200, 5); // ticks

    private String pendingName;
    private int countdown = -1;

    public AutoAcceptFeature() {
        super("AutoAccept", Category.Miscellaneous, "Automatically accepts teleport requests");
        settings.add(acceptTpa);
        settings.add(acceptTpahere);
        settings.add(friendsOnly);
        settings.add(command);
        settings.add(delay);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) {
            pendingName = null;
            countdown = -1;
            return;
        }
        if (countdown < 0) return;
        if (--countdown > 0) return;

        countdown = -1;
        String who = pendingName;
        pendingName = null;
        if (who == null) return;
        try {
            mc.player.sendChatMessage(
                    command.getSettingValue() == AcceptCommand.TPYES ? "/tpyes" : "/tpaccept");
            mc.player.addChatMessage(new TextComponentString(
                    "[AutoAccept] Accepted " + who));
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onEvent(dev.dogehax.event.Event e) {
        if (!(e instanceof dev.dogehax.event.impl.EventReceivePacket)) return;
        Object packet = ((dev.dogehax.event.impl.EventReceivePacket) e).getPacket();
        if (!(packet instanceof SPacketChat)) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) return;

        try {
            String text = ((SPacketChat) packet).getChatComponent().getUnformattedText();
            if (text == null) return;
            // Essentials wording: "X has requested to teleport to you." or "...that you teleport to them."
            int idx = text.indexOf(" has requested");
            if (idx <= 0) return;
            boolean tpahere = text.contains("that you teleport to them");

            if (tpahere ? !acceptTpahere.getSettingValue() : !acceptTpa.getSettingValue()) return;

            // only the last word: chat names can carry [Rank] prefixes
            String head = text.substring(0, idx).trim();
            int sp = head.lastIndexOf(' ');
            String name = (sp >= 0 ? head.substring(sp + 1) : head).trim();
            if (name.indexOf('\u00a7') >= 0) {
                name = name.replaceAll("\u00a7.", "");
            }
            if (name.isEmpty() || name.length() > 16) return;

            if (friendsOnly.getSettingValue()
                    && !dev.dogehax.command.impl.FriendCommand.isFriend(name)) {
                return;
            }

            // the name must be a player online now, so plain chat text cannot trigger /tpaccept
            if (mc.getConnection() == null) return;
            if (mc.getConnection().getPlayerInfo(name) == null
                    && findPlayerIgnoreCase(mc, name) == null) {
                return;
            }

            pendingName = name;
            countdown = Math.max(1, delay.getSettingValue().intValue());
        } catch (Throwable ignored) {
        }
    }

    private static String findPlayerIgnoreCase(Minecraft mc, String name) {
        try {
            for (net.minecraft.client.network.NetworkPlayerInfo info : mc.getConnection().getPlayerInfoMap()) {
                String n = info.getGameProfile().getName();
                if (n != null && n.equalsIgnoreCase(name)) return n;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    @Override
    public void onDisable() {
        super.onDisable();
        pendingName = null;
        countdown = -1;
    }
}
