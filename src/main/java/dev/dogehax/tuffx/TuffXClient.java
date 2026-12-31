package dev.dogehax.tuffx;

import net.minecraft.client.Minecraft;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.client.CPacketCustomPayload;
import net.minecraft.util.math.BlockPos;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

// client half of the TuffX+ protocol (github.com/TuffNetwork/TuffXPlus): below-y0 sections, modern items, ViaBlocks and ViaEntities
public final class TuffXClient {

    public static final String CH_Y0 = "eagler:below_y0";
    public static final String CH_ACTIONS = "eagler:tuffactions";
    public static final String CH_VIABLOCKS_OUT = "viablocks:handshake"; // client -> server
    public static final String CH_VIABLOCKS_IN = "viablocks:data";       // server -> client
    public static final String CH_ENTITIES_OUT = "entities:handshake";   // client -> server
    public static final String CH_ENTITIES_IN = "viaentities:data";      // server -> client

    public static boolean isTuffChannel(String channel) {
        return CH_Y0.equals(channel) || CH_ACTIONS.equals(channel)
                || CH_VIABLOCKS_IN.equals(channel) || CH_ENTITIES_IN.equals(channel);
    }

    // true once any TuffX channel answered; gates the modern features
    public static volatile boolean tuffServer;
    private static boolean announced;
    public static volatile boolean y0Enabled;
    // Material enum names from the server's creative menu, e.g. NETHERITE_SWORD
    public static final List<String> creativeItems = new ArrayList<>();
    // lower case; a synchronized set because TeaVM lacks the newer concurrent APIs
    public static final Set<String> restrictedModules = java.util.Collections.synchronizedSet(new HashSet<>());
    private static volatile boolean remoteConnection;

    private static volatile boolean handshakesSent;
    private static volatile boolean joinSeen;

    // creative give flow: (windowId << 16 | slot) -> ticks left / modern name
    private static final Map<Integer, Integer> slotOverrides = new ConcurrentHashMap<>();
    private static final Map<Integer, String> slotOverrideNames = new ConcurrentHashMap<>();

    private TuffXClient() {}

    // the dimension comes from the join packet: the player's field still holds the previous world here
    public static void onJoinGame(int newDimension) {
        joinSeen = true;
        resetSession();
        // singleplayer overworld: the integrated server streams below-zero data on the same channel
        try {
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
            if (mc != null && mc.isSingleplayer()) {
                y0Enabled = newDimension == 0;
            }
        } catch (Throwable ignored) {
        }
    }

    private static void resetSession() {
        tuffServer = false;
        announced = false;
        autoDisabled.clear();
        y0Enabled = false;
        handshakesSent = false;
        creativeItems.clear();
        restrictedModules.clear();
        clearSlotOverrides();
        ModernInventory.clearAll();
        BelowZeroWorld.clearAll();
        BelowZeroRenderer.clearAll();
        ModernBlocks.clearAll();
        ViaEntitiesClient.clearAll();
        dev.dogehax.modern.ModernProjectileResolver.clearAll();
        ModernAnchorTracker.clearAll();
    }

    // the new dimension comes from the caller: the player's field still holds the old one here
    public static void onDimensionChange(int newDimension) {
        BelowZeroWorld.clearAll();
        BelowZeroRenderer.clearAll();
        ModernBlocks.clearAll();
        ViaEntitiesClient.clearAll();
        ModernAnchorTracker.clearAll();
        dev.dogehax.modern.ModernProjectileResolver.clearAll();
        ModernInventory.clearAllExceptPlayer();
        // the server re-sends y0 status per world; reset our assumption
        y0Enabled = false;
        // singleplayer overworld: the flag is ours to set
        try {
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
            if (mc != null && mc.isSingleplayer() && newDimension == 0) {
                y0Enabled = true;
            }
        } catch (Throwable ignored) {
        }
    }

    public static void onDisconnect() {
        resetSession();
        joinSeen = false;
        remoteConnection = false;
    }

    public static void tick() {
        try {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.player == null || mc.getConnection() == null) {
                return;
            }
            remoteConnection = !mc.isSingleplayer();
            if (!joinSeen || handshakesSent || !remoteConnection) return;
            handshakesSent = true;
            // no REGISTER message: the plugin does not listen for one
            sendAction("swim_ready");
            sendAction("creative_ready");
            sendAction("restrictions_ready");
            sendY0("ready2", 0, 0, 0);
            sendRaw(CH_VIABLOCKS_OUT, utf("ADD_ALL"));
            sendRaw(CH_ENTITIES_OUT, new byte[0]);
        } catch (Throwable t) {
            System.err.println("[DogeHax] TuffX tick error: " + t);
        }
    }

    private static byte[] utf(String s) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(b);
        out.writeUTF(s);
        return b.toByteArray();
    }

    // eagler:tuffactions client->server packet: 3 ints + UByte-len action
    public static void sendAction(String action) {
        if (!isConnected()) return;
        try {
            ByteArrayOutputStream b = new ByteArrayOutputStream(64);
            DataOutputStream out = new DataOutputStream(b);
            out.writeInt(0);
            out.writeInt(0);
            out.writeInt(0);
            byte[] a = action.getBytes(StandardCharsets.UTF_8);
            out.writeByte(a.length);
            out.write(a);
            sendPacket(CH_ACTIONS, b.toByteArray());
        } catch (IOException ignored) {
        }
    }

    // 3 ints + UByte-len action + UByte-len name + int amount
    public static void sendGiveCreativeItem(String modernName, int amount) {
        if (!isConnected()) return;
        try {
            ByteArrayOutputStream b = new ByteArrayOutputStream(64);
            DataOutputStream out = new DataOutputStream(b);
            out.writeInt(0);
            out.writeInt(0);
            out.writeInt(0);
            byte[] a = "give_creative_item".getBytes(StandardCharsets.UTF_8);
            out.writeByte(a.length);
            out.write(a);
            byte[] n = modernName.getBytes(StandardCharsets.UTF_8);
            out.writeByte(n.length);
            out.write(n);
            out.writeInt(amount);
            sendPacket(CH_ACTIONS, b.toByteArray());
        } catch (IOException ignored) {
        }
    }

    // 3 ints + UByte-len action + UByte-len block name + UByte hotbar slot; false = run the vanilla pick
    public static boolean sendPickViablock(String blockName, int hotbarSlot) {
        if (!tuffServer || !isConnected()) return false;
        try {
            ByteArrayOutputStream b = new ByteArrayOutputStream(64);
            DataOutputStream out = new DataOutputStream(b);
            out.writeInt(0);
            out.writeInt(0);
            out.writeInt(0);
            byte[] a = "pick_viablock".getBytes(StandardCharsets.UTF_8);
            out.writeByte(a.length);
            out.write(a);
            byte[] n = blockName.getBytes(StandardCharsets.UTF_8);
            out.writeByte(n.length);
            out.write(n);
            out.writeByte(hotbarSlot);
            sendPacket(CH_ACTIONS, b.toByteArray());
            return true;
        } catch (IOException ignored) {
            return false;
        }
    }

    // eagler:below_y0 client->server packet: 3 ints (coords) + UByte-len subchannel name
    public static void sendY0(String subchannel, int x, int y, int z) {
        if (!isConnected()) return;
        try {
            ByteArrayOutputStream b = new ByteArrayOutputStream(48);
            DataOutputStream out = new DataOutputStream(b);
            out.writeInt(x);
            out.writeInt(y);
            out.writeInt(z);
            byte[] s = subchannel.getBytes(StandardCharsets.UTF_8);
            out.writeByte(s.length);
            out.write(s);
            sendPacket(CH_Y0, b.toByteArray());
        } catch (IOException ignored) {
        }
    }

    public static void sendUseOnBlock(BlockPos pos) {
        sendY0("use_on_block", pos.getX(), pos.getY(), pos.getZ());
    }

    private static void sendRaw(String channel, byte[] data) {
        if (!isConnected()) return;
        sendPacket(channel, data);
    }

    private static void sendPacket(String channel, byte[] data) {
        Minecraft mc = Minecraft.getMinecraft();
        NetHandlerPlayClient conn = mc.getConnection();
        if (conn == null) return;
        try {
            PacketBuffer buf = new PacketBuffer(io.netty.buffer.Unpooled.wrappedBuffer(data));
            conn.sendPacket(new CPacketCustomPayload(channel, buf));
        } catch (Throwable t) {
            System.err.println("[DogeHax] TuffX send failed: " + t);
        }
    }

    private static boolean isConnected() {
        Minecraft mc = Minecraft.getMinecraft();
        return mc.player != null && mc.getConnection() != null && remoteConnection;
    }

    public static void onPluginMessage(String channel, PacketBuffer buf) {
        try {
            if (CH_Y0.equals(channel)) {
                handleY0(buf);
            } else if (CH_ACTIONS.equals(channel)) {
                handleActions(buf);
            } else if (CH_VIABLOCKS_IN.equals(channel)) {
                ModernBlocks.handlePacket(buf);
            } else if (CH_ENTITIES_IN.equals(channel)) {
                ViaEntitiesClient.handlePacket(buf);
            }
        } catch (Throwable t) {
            System.err.println("[DogeHax] TuffX packet error on " + channel + ": " + t);
        }
    }

    private static void handleY0(PacketBuffer buf) throws IOException {
        String sub = readUTF(buf);
        if ("y0_status".equals(sub)) {
            tuffServer = true;
            announcedNotice();
            boolean on = buf.readBoolean();
            if (on && !y0Enabled) {
                // ack only on the false->true transition, or ready2 and y0_status ping-pong forever
                y0Enabled = true;
                BelowZeroRenderer.clearAll();
                sendY0("ready2", 0, 0, 0);
            } else if (!on) {
                y0Enabled = false;
                BelowZeroWorld.clearAll();
                BelowZeroRenderer.clearAll();
            }
        } else if ("dimension_change".equals(sub)) {
            int newDim = 0;
            try {
                // the dimension id is optional; an empty frame means overworld
                if (buf.readableBytes() >= 4) {
                    newDim = buf.readInt();
                }
            } catch (Throwable ignored) {
            }
            onDimensionChange(newDim);
            sendY0("ready2", 0, 0, 0); // re-greet for the new world
        } else if ("chunk_data".equals(sub)) {
            // a LAN world's below-zero stream is not TuffX: y0 stays off, no notice
            if (y0Enabled) {
                tuffServer = true;
                announcedNotice();
                BelowZeroWorld.applyChunkData(buf);
            }
        } else if ("block_update".equals(sub)) {
            if (y0Enabled) BelowZeroWorld.applyBlockUpdate(buf);
        } else if ("lighting_update".equals(sub)) {
            if (y0Enabled) BelowZeroWorld.applyLightingUpdate(buf);
        }
    }

    private static void handleActions(PacketBuffer buf) throws IOException {
        String sub = readUTF(buf);
        if ("creative_items".equals(sub)) {
            tuffServer = true;
            int count = buf.readInt();
            if (count < 0 || count > 4096) return;
            creativeItems.clear();
            for (int i = 0; i < count; i++) {
                creativeItems.add(readUTF(buf)); // item name
                readUTF(buf);                    // creative category (unused here)
            }
        } else if ("client_features_all".equals(sub)) {
            int count = buf.readInt();
            if (count < 0 || count > 4096) return;
            Set<String> fresh = new HashSet<>();
            for (int i = 0; i < count; i++) {
                String name = readUTF(buf);
                boolean allowed = buf.readBoolean(); // trailing per-entry boolean
                if (!allowed) fresh.add(name.toLowerCase(Locale.ROOT));
            }
            restrictedModules.clear();
            restrictedModules.addAll(fresh);
            applyRestrictions();
        } else if ("client_feature".equals(sub)) {
            String name = readUTF(buf);
            boolean allowed = buf.readBoolean(); // true = allowed again, false = restricted
            if (allowed) restrictedModules.remove(name.toLowerCase(Locale.ROOT));
            else restrictedModules.add(name.toLowerCase(Locale.ROOT));
            applyRestrictions();
        }
        // other subchannels (e.g. update_other_swim) are ignored: 1.12 has no crawl pose
    }

    // never shown in singleplayer: the integrated worker uses the same channels
    private static void announcedNotice() {
        if (announced) return;
        announced = true;
        try {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.player != null && !mc.isSingleplayer()) {
                mc.player.addChatMessage(new net.minecraft.util.text.TextComponentString(
                        "\u00a7b[DogeHax] \u00a77TuffX server detected - modern items and blocks enabled"));
            }
        } catch (Throwable ignored) {
        }
    }

    private static final Set<String> autoDisabled = new HashSet<>();

    private static void applyRestrictions() {
        try {
            dev.dogehax.feature.FeatureManager fm = dev.dogehax.DogeHax.featureManager;
            if (fm == null) return;
            for (dev.dogehax.feature.Feature f : fm.getFeatures()) {
                if (f.alwaysOn()) continue; // ClickGUI/Config stay on; nothing to remember either
                String key = f.getFeatureName().toLowerCase(Locale.ROOT);
                if (restrictedModules.contains(key)) {
                    if (f.isEnabled()) {
                        f.toggle();
                        autoDisabled.add(key);
                    }
                } else if (autoDisabled.remove(key) && !f.isEnabled() && !f.alwaysOn()) {
                    f.toggle(); // the server allowed this module again
                }
            }
        } catch (Throwable t) {
            System.err.println("[DogeHax] restrictions apply error: " + t);
        }
    }

    public static void onModernCreativePicked(String modernName, int amount, int windowId, int slot) {
        if (!tuffServer) return; // without TuffX the item is display-only
        sendGiveCreativeItem(modernName, amount);
        if (windowId >= 0 && slot >= 0) {
            addSlotOverride(windowId, slot, modernName);
            ModernInventory.setOverridePending(windowId, slot, modernName);
        }
    }

    public static void addSlotOverride(int windowId, int slot, String modernName) {
        if (slotOverrides.size() >= 64) return; // hard cap
        int key = (windowId << 16) | (slot & 0xFFFF);
        slotOverrides.put(key, 100); // ~5 seconds of ticks
        slotOverrideNames.put(key, modernName);
    }

    public static void tickSlotOverrides() {
        if (slotOverrides.isEmpty()) return;
        Iterator<Map.Entry<Integer, Integer>> it = slotOverrides.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, Integer> e = it.next();
            int v = e.getValue() - 1;
            if (v <= 0) {
                it.remove();
                slotOverrideNames.remove(e.getKey());
            } else {
                e.setValue(v);
            }
        }
    }

    public static String getSlotOverrideName(int windowId, int slot) {
        int key = (windowId << 16) | (slot & 0xFFFF);
        return slotOverrides.containsKey(key) ? slotOverrideNames.get(key) : null;
    }

    // the ~5s grace period for an override that has no expectation yet
    public static boolean hasTransientOverride(int windowId, int slot) {
        int key = (windowId << 16) | (slot & 0xFFFF);
        return slotOverrides.containsKey(key);
    }

    public static void clearSlotOverride(int windowId, int slot) {
        int key = (windowId << 16) | (slot & 0xFFFF);
        slotOverrides.remove(key);
        slotOverrideNames.remove(key);
    }

    public static void clearSlotOverrides() {
        slotOverrides.clear();
        slotOverrideNames.clear();
    }

    // writeUTF length is an unsigned short: every value up to 65535 is legal
    public static String readUTF(PacketBuffer buf) {
        int len = buf.readUnsignedShort();
        if (len < 0 || len > 65535) return "";
        byte[] b = new byte[len];
        buf.readBytes(b);
        return new String(b, StandardCharsets.UTF_8);
    }

    public static void renderWorld(float partialTicks) {
        if (!tuffServer && !ModernBlocks.hasClientData()) return;
        if (tuffServer) {
            BelowZeroRenderer.render(partialTicks);
        }
        ModernBlocks.render(partialTicks);
    }
}
