package dev.dogehax.feature.impl.render;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.ColorSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.util.WorldRenderUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

public class BreadcrumbsFeature extends Feature {

    public static ColorSetting color = new ColorSetting("Color", 0xFFE11919);
    public static DoubleSetting trailLength = new DoubleSetting("TrailLength", 500, 10, 5000, 10);
    public static DoubleSetting dotSpacing = new DoubleSetting("DotSpacing", 1.0, 0.2, 4.0, 0.1);
    public static BooleanSetting throughWalls = new BooleanSetting("ThroughWalls", false);
    public static DoubleSetting lineWidth = new DoubleSetting("LineWidth", 1.0, 1.0, 4.0, 0.5);

    private final java.util.ArrayDeque<Vec3d> points = new java.util.ArrayDeque<>();
    private double lastX, lastY, lastZ;
    private boolean hasLast;
    private Object lastWorld = null;

    public BreadcrumbsFeature() {
        super("Breadcrumbs", Category.Render, "Shows a trail of dots behind where you have walked");
        settings.add(color);
        settings.add(trailLength);
        settings.add(dotSpacing);
        settings.add(throughWalls);
        settings.add(lineWidth);
    }

    @Override
    public void onEnable() {
        hasLast = false;
    }

    @Override
    public void onDisable() {
        points.clear();
        hasLast = false;
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) {
            points.clear();
            hasLast = false;
            return;
        }
        if (lastWorld != mc.world) {
            // a dimension change swaps the world with no null-player tick in between
            lastWorld = mc.world;
            points.clear();
            hasLast = false;
        }

        double x = mc.player.posX, y = mc.player.posY, z = mc.player.posZ;
        if (!hasLast) {
            lastX = x;
            lastY = y;
            lastZ = z;
            hasLast = true;
            return;
        }

        double spacing = Math.max(0.2, dotSpacing.getSettingValue());
        double dx = x - lastX, dy = y - lastY, dz = z - lastZ;
        if (dx * dx + dy * dy + dz * dz < spacing * spacing) return;

        points.add(new Vec3d(x, y + 0.1, z)); // lifted slightly above the feet
        lastX = x;
        lastY = y;
        lastZ = z;

        int max = Math.max(10, trailLength.getSettingValue().intValue());
        while (points.size() > max) points.poll();
    }

    @Override
    public void onRender3D(float partialTicks) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) return;
        if (points.size() < 2) return;
        // stale viewerPos window right after a world load
        if (!WorldRenderUtil.overlaysReady()) return;

        WorldRenderUtil.drawPolyline(points, color.getSettingValue(), color.getSettingValue(),
                throughWalls.getSettingValue(), Math.max(1.0F, lineWidth.getSettingValue().floatValue()));
    }

    @Override
    public void onWorldUnload() {
        lastWorld = null;
    }
}
