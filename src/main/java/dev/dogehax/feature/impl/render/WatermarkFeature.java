package dev.dogehax.feature.impl.render;

import dev.dogehax.Category;
import dev.dogehax.DogeHax;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.ColorSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.NetworkPlayerInfo;

public class WatermarkFeature extends Feature {

    public static ColorSetting textColor = new ColorSetting("Text", 0xFFF4D23F);
    public static BooleanSetting showFps = new BooleanSetting("FPS", true);
    public static BooleanSetting showPing = new BooleanSetting("Ping", true);

    public WatermarkFeature() {
        super("Watermark", Category.Render, "Client name HUD in the top-left");
        settings.add(textColor);
        settings.add(showFps);
        settings.add(showPing);
    }

    private static String cached;
    private static int cachedFps = -1, cachedPing = -1;

    @Override
    public void onRender2D() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.fontRendererObj == null) return;

        int fps = showFps.getSettingValue() ? Minecraft.debugFPS : -1;
        int ping = showPing.getSettingValue() ? getPingSafe(mc) : -1;
        if (cached == null || fps != cachedFps || ping != cachedPing) {
            cachedFps = fps;
            cachedPing = ping;
            StringBuilder sb = new StringBuilder(DogeHax.Name).append(' ').append(DogeHax.Version);
            if (fps >= 0) {
                sb.append(" | ").append(fps).append(" fps");
            }
            if (ping >= 0) {
                sb.append(" | ").append(ping).append(" ms");
            }
            cached = sb.toString();
        }
        mc.fontRendererObj.drawStringWithShadow(cached, 2, 2, textColor.getSettingValue());
    }

    private static int getPingSafe(Minecraft mc) {
        try {
            return getPing(mc);
        } catch (Throwable t) {
            return -1;
        }
    }

    private static int getPing(Minecraft mc) {
        try {
            if (mc.getConnection() == null || mc.player == null) return 0;
            NetworkPlayerInfo info = mc.getConnection().getPlayerInfo(mc.player.getUniqueID());
            return info == null ? 0 : info.getResponseTime();
        } catch (Exception e) {
            return 0;
        }
    }
}
