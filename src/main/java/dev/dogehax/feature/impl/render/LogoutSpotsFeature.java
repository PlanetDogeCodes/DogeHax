package dev.dogehax.feature.impl.render;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.ColorSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.util.WorldRenderUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

public class LogoutSpotsFeature extends Feature {

    public static DoubleSetting maxAge = new DoubleSetting("MaxAge", 5, 1, 60, 1); // minutes
    public static BooleanSetting render = new BooleanSetting("Render", true);
    public static BooleanSetting chatMessage = new BooleanSetting("ChatMessage", false);
    public static BooleanSetting fullHeight = new BooleanSetting("FullHeight", true);
    public static ColorSetting color = new ColorSetting("Color", 0xFF808080);

    private static class Spot {
        final String name;
        final double x, y, z;
        final long time;

        Spot(String name, double x, double y, double z, long time) {
            this.name = name;
            this.x = x;
            this.y = y;
            this.z = z;
            this.time = time;
        }
    }

    private final List<Spot> spots = new ArrayList<>();
    private final Map<String, double[]> lastSeen = new HashMap<>();
    private Object baselineWorld = null;

    public LogoutSpotsFeature() {
        super("LogoutSpots", Category.Render, "Draws a box where another player logged out");
        settings.add(maxAge);
        settings.add(render);
        settings.add(chatMessage);
        settings.add(fullHeight);
        settings.add(color);
    }

    @Override
    public void onDisable() {
        spots.clear();
        lastSeen.clear();
        baselineWorld = null;
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) {
            spots.clear();
            lastSeen.clear();
            baselineWorld = null;
            return;
        }

        // a new world starts with an empty player list, so rebuild the baseline instead of diffing
        if (baselineWorld != mc.world) {
            lastSeen.clear();
            spots.clear();
            baselineWorld = mc.world;
        }

        Map<String, double[]> current = new HashMap<>();
        for (EntityPlayer p : mc.world.playerEntities) {
            if (p == null || p.getName() == null) continue;
            current.put(p.getName(), new double[]{p.posX, p.posY, p.posZ});
        }

        long now = System.currentTimeMillis();

        // gone means absent from the tab list too; leaving tracking range is not a logout
        java.util.Set<String> tabList = new java.util.HashSet<>();
        if (mc.getConnection() != null) {
            for (net.minecraft.client.network.NetworkPlayerInfo info : mc.getConnection().getPlayerInfoMap()) {
                String nm = info.getGameProfile().getName();
                if (nm != null) tabList.add(nm);
            }
        }
        for (Map.Entry<String, double[]> entry : lastSeen.entrySet()) {
            if (current.containsKey(entry.getKey())) continue;
            if (tabList.contains(entry.getKey())) continue;
            double[] pos = entry.getValue();
            Spot spot = new Spot(entry.getKey(), pos[0], pos[1], pos[2], now);

            Iterator<Spot> it = spots.iterator();
            while (it.hasNext()) {
                if (it.next().name.equals(spot.name)) it.remove();
            }
            spots.add(spot);

            if (chatMessage.getSettingValue() && mc.ingameGUI != null) {
                mc.ingameGUI.getChatGUI().printChatMessage(new TextComponentString(TextFormatting.GRAY
                        + "[LogoutSpots] " + TextFormatting.RED + spot.name + TextFormatting.GRAY
                        + " logged out at " + (int) spot.x + " " + (int) spot.y + " " + (int) spot.z));
            }
        }

        Iterator<Spot> it = spots.iterator();
        while (it.hasNext()) {
            if (current.containsKey(it.next().name)) it.remove();
        }

        long maxMs = (long) (Math.max(1, maxAge.getSettingValue()) * 60.0 * 1000.0);
        it = spots.iterator();
        while (it.hasNext()) {
            if (now - it.next().time >= maxMs) it.remove();
        }

        lastSeen.clear();
        lastSeen.putAll(current);
    }

    @Override
    public void onRender3D(float partialTicks) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) return;
        if (!WorldRenderUtil.overlaysReady()) return; // stale viewerPos window after world load
        if (!render.getSettingValue()) return;

        int argb = color.getSettingValue();
        java.util.List<AxisAlignedBB> batch = new java.util.ArrayList<>(spots.size());
        for (Spot spot : spots) {
            // 1.8 is player height; 0.1 leaves a flat marker
            double topY = fullHeight.getSettingValue() ? spot.y + 1.8 : spot.y + 0.1;
            batch.add(new AxisAlignedBB(
                    spot.x - 0.3, spot.y, spot.z - 0.3,
                    spot.x + 0.3, topY, spot.z + 0.3));
        }
        WorldRenderUtil.drawBoxes(batch, argb, true);
    }

    @Override
    public void onWorldUnload() {
        baselineWorld = null;
    }
}
