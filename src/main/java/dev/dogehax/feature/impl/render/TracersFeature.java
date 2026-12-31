package dev.dogehax.feature.impl.render;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.ColorSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.settings.impl.ModeSetting;
import dev.dogehax.util.EntityHelper;
import dev.dogehax.util.ProjectionUtil;
import dev.dogehax.util.ProjectionUtil.Vec3dCenter;
import dev.dogehax.util.WorldRenderUtil;
import net.lax1dude.eaglercraft.opengl.RealOpenGLEnums;
import net.minecraft.client.Minecraft;
import net.lax1dude.eaglercraft.opengl.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.lax1dude.eaglercraft.opengl.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class TracersFeature extends Feature {

    public enum TracerStyle { Lines, Offscreen }

    public enum TargetPoint { Head, Body, Feet }

    public static DoubleSetting maxDistance = new DoubleSetting("MaxDistance", 256, 16, 256, 8);
    public static BooleanSetting ignoreFriends = new BooleanSetting("IgnoreFriends", true);
    public static BooleanSetting showInvisible = new BooleanSetting("ShowInvisible", true);
    public static BooleanSetting ignoreSelf = new BooleanSetting("IgnoreSelf", false);

    public static BooleanSetting players = new BooleanSetting("Players", true);
    public static BooleanSetting monsters = new BooleanSetting("Monsters", false);
    public static BooleanSetting animals = new BooleanSetting("Animals", false);
    public static BooleanSetting waterAnimals = new BooleanSetting("WaterAnimals", false);
    public static BooleanSetting ambient = new BooleanSetting("Ambient", false);
    public static BooleanSetting items = new BooleanSetting("Items", false);
    public static BooleanSetting misc = new BooleanSetting("Misc", false);

    public static dev.dogehax.settings.impl.EntityFilterSetting filter =
            new dev.dogehax.settings.impl.EntityFilterSetting("Filter");

    public static ModeSetting<TracerStyle> style = new ModeSetting<>("Style", TracerStyle.Lines);
    public static ModeSetting<TargetPoint> target = new ModeSetting<>("Target", TargetPoint.Body);
    public static BooleanSetting stem = new BooleanSetting("Stem", true);
    public static BooleanSetting throughWalls = new BooleanSetting("ThroughWalls", true);
    public static DoubleSetting lineWidth = new DoubleSetting("LineWidth", 1.5, 0.5, 4, 0.5);
    public static DoubleSetting distanceOffscreen = new DoubleSetting("DistanceOffscreen", 64, 8, 128, 1);
    public static DoubleSetting sizeOffscreen = new DoubleSetting("SizeOffscreen", 4, 1, 16, 0.5);
    public static BooleanSetting blinkOffscreen = new BooleanSetting("BlinkOffscreen", false);
    public static DoubleSetting blinkOffscreenSpeed = new DoubleSetting("BlinkOffscreenSpeed", 1, 0.25, 4, 0.25);

    public static BooleanSetting distanceColors = new BooleanSetting("DistanceColors", false);
    public static BooleanSetting friendOverride = new BooleanSetting("FriendOverride", true);
    public static ColorSetting friendColor = new ColorSetting("FriendColor", 0xFF00E5FF);
    public static ColorSetting playersColor = new ColorSetting("PlayersColor", 0xFFCDCDCD);
    public static ColorSetting animalsColor = new ColorSetting("AnimalsColor", 0xFF91FF91);
    public static ColorSetting waterAnimalsColor = new ColorSetting("WaterAnimalsColor", 0xFF9191FF);
    public static ColorSetting monstersColor = new ColorSetting("MonstersColor", 0xFFFF9191);
    public static ColorSetting ambientColor = new ColorSetting("AmbientColor", 0xFF4B4B4B);
    public static ColorSetting miscColor = new ColorSetting("MiscColor", 0xFF919191);

    public TracersFeature() {
        super("Tracers", Category.Render, "Lines from your crosshair to nearby entities");
        settings.add(maxDistance);
        settings.add(ignoreFriends);
        settings.add(showInvisible);
        settings.add(ignoreSelf);
        settings.add(players);
        settings.add(monsters);
        settings.add(animals);
        settings.add(waterAnimals);
        settings.add(ambient);
        settings.add(items);
        settings.add(misc);
        settings.add(filter);
        settings.add(style);
        settings.add(target);
        settings.add(stem);
        settings.add(throughWalls);
        settings.add(lineWidth);
        settings.add(distanceOffscreen);
        settings.add(sizeOffscreen);
        settings.add(blinkOffscreen);
        settings.add(blinkOffscreenSpeed);
        settings.add(distanceColors);
        settings.add(friendOverride);
        settings.add(friendColor);
        settings.add(playersColor);
        settings.add(animalsColor);
        settings.add(waterAnimalsColor);
        settings.add(monstersColor);
        settings.add(ambientColor);
        settings.add(miscColor);
    }

    private boolean passesFilters(Entity e) {
        switch (EntityHelper.classify(e)) {
            case PLAYER: return players.getSettingValue();
            case MONSTER: return monsters.getSettingValue();
            case ANIMAL: return animals.getSettingValue();
            case WATER_ANIMAL: return waterAnimals.getSettingValue();
            case AMBIENT: return ambient.getSettingValue();
            case ITEM: return items.getSettingValue();
            default: return misc.getSettingValue();
        }
    }

    // green near, yellow mid, red far, spread over 64 blocks
    private static int distanceColor(double distSq) {
        double t = Math.min(1.0, Math.sqrt(distSq) / 64.0);
        t = (int) (t * 24.0) / 24.0; // quantized: at most 24 colors, so the batches hold
        double r, g;
        if (t < 0.5) {
            r = t * 2.0;
            g = 1.0;
        } else {
            r = 1.0;
            g = 1.0 - (t - 0.5) * 2.0;
        }
        return 0xFF000000 | ((int) Math.round(r * 255) << 16) | ((int) Math.round(g * 255) << 8);
    }

    private int colorFor(Entity e, double distSq, boolean friend) {
        if (friend && !distanceColors.getSettingValue()) return friendColor.getSettingValue();
        if (distanceColors.getSettingValue()) {
            if (friend && friendOverride.getSettingValue()) return friendColor.getSettingValue();
            return distanceColor(distSq);
        }
        switch (EntityHelper.classify(e)) {
            case PLAYER: return playersColor.getSettingValue();
            case MONSTER: return monstersColor.getSettingValue();
            case ANIMAL: return animalsColor.getSettingValue();
            case WATER_ANIMAL: return waterAnimalsColor.getSettingValue();
            case AMBIENT: return ambientColor.getSettingValue();
            default: return miscColor.getSettingValue();
        }
    }

    private boolean shouldBeIgnored(Minecraft mc, Entity e, Entity view, double maxDistSq) {
        if (e == null || e.isDead) return true;
        // freecam looks like third person but reports thirdPersonView 0, so count it as off-body
        boolean cameraOffBody = mc.gameSettings.thirdPersonView != 0
                || dev.dogehax.feature.impl.render.FreecamFeature.isActive();
        if (e == mc.player && (cameraOffBody ? ignoreSelf.getSettingValue() : true)) return true;
        if (e == view && ignoreSelf.getSettingValue()) return true;
        if (EntityHelper.hiddenByClient(e)) return true;
        if (filter.filter().isOff() ? !passesFilters(e) : !filter.passes(e)) return true;
        if (ignoreFriends.getSettingValue() && EntityHelper.isFriend(e)) return true;
        if (!showInvisible.getSettingValue() && e.isInvisible()) return true;
        double dx = e.posX - view.posX;
        double dy = e.posY - view.posY;
        double dz = e.posZ - view.posZ;
        return dx * dx + dy * dy + dz * dz > maxDistSq;
    }

    @Override
    public void onRender3D(float partialTicks) {
        if (style.getSettingValue() != TracerStyle.Lines) return;

        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) return;
        // stale viewerPos window right after a world load
        if (!WorldRenderUtil.overlaysReady()) return;

        Entity view = mc.getRenderViewEntity();
        if (view == null) view = mc.player;

        Vec3dCenter origin = ProjectionUtil.crosshairPoint();
        if (origin == null) return;

        double maxDist = maxDistance.getSettingValue();
        double maxDistSq = maxDist * maxDist;
        boolean wantStem = stem.getSettingValue();

        List<Entity> entities = mc.world.loadedEntityList;
        Map<Integer, double[]> byColor = COLOR_BUFFERS;
        Map<Integer, int[]> byColorCount = COLOR_COUNTS;
        // only the counts are reset; the grown buffers stay for reuse
        for (int[] c : byColorCount.values()) c[0] = 0;
        // the last colour used and its buffers: neighbouring entities usually share one, which skips the boxed lookups
        int lastKey = 0;
        double[] lastBuf = null;
        int[] lastCnt = null;

        for (int i = 0; i < entities.size(); i++) {
            Entity e = entities.get(i);
            if (shouldBeIgnored(mc, e, view, maxDistSq)) continue;

            double x = e.prevPosX + (e.posX - e.prevPosX) * partialTicks;
            double y = e.prevPosY + (e.posY - e.prevPosY) * partialTicks;
            double z = e.prevPosZ + (e.posZ - e.prevPosZ) * partialTicks;

            double height = e.height;
            switch (target.getSettingValue()) {
                case Head: y += height; break;
                case Body: y += height * 0.5; break;
                default: break;
            }

            double dx = e.posX - view.posX;
            double dy = e.posY - view.posY;
            double dz = e.posZ - view.posZ;
            boolean friend = EntityHelper.isFriend(e);
            int argb = colorFor(e, dx * dx + dy * dy + dz * dz, friend);
            int lines = wantStem ? 2 : 1;
            double[] buf;
            int[] cnt;
            if (lastBuf != null && argb == lastKey) {
                buf = lastBuf;
                cnt = lastCnt;
            } else {
                lastKey = argb;
                buf = byColor.get(argb);
                cnt = byColorCount.get(argb);
            }
            if (buf == null) {
                buf = new double[12];
                cnt = new int[1];
                byColor.put(argb, buf);
                byColorCount.put(argb, cnt);
            } else if ((cnt[0] + lines) * 6 > buf.length) {
                double[] bigger = new double[Math.max(buf.length * 2, (cnt[0] + lines) * 6)];
                System.arraycopy(buf, 0, bigger, 0, cnt[0] * 6);
                byColor.put(argb, bigger);
                buf = bigger;
            }
            lastBuf = buf;
            lastCnt = cnt;
            int o = cnt[0] * 6;
            buf[o] = origin.x; buf[o + 1] = origin.y; buf[o + 2] = origin.z;
            buf[o + 3] = x; buf[o + 4] = y; buf[o + 5] = z;
            cnt[0] += 1;
            if (wantStem) {
                double baseY = e.prevPosY + (e.posY - e.prevPosY) * partialTicks;
                o = cnt[0] * 6;
                buf[o] = x; buf[o + 1] = baseY; buf[o + 2] = z;
                buf[o + 3] = x; buf[o + 4] = baseY + height; buf[o + 5] = z;
                cnt[0] += 1;
            }
        }

        float width = lineWidth.getSettingValue().floatValue();
        boolean walls = throughWalls.getSettingValue();
        for (Map.Entry<Integer, double[]> entry : byColor.entrySet()) {
            WorldRenderUtil.drawLinesFlat(entry.getValue(), byColorCount.get(entry.getKey())[0],
                    entry.getKey(), walls, width);
        }
    }

    // flat segment buffers per color, reused across frames (render thread only)
    private static final Map<Integer, double[]> COLOR_BUFFERS = new HashMap<>();
    private static final Map<Integer, int[]> COLOR_COUNTS = new HashMap<>();

    @Override
    public void onRender2D() {
        if (style.getSettingValue() != TracerStyle.Offscreen) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null || mc.displayWidth == 0) return;
        if (!ProjectionUtil.ready()) return;
        // stale camera window right after a world load
        if (!WorldRenderUtil.overlaysReady()) return;

        Entity view = mc.getRenderViewEntity();
        if (view == null) view = mc.player;

        double maxDist = maxDistance.getSettingValue();
        double maxDistSq = maxDist * maxDist;

        float centerX = dev.dogehax.util.ProjectionUtil.scaledWidth() / 2f;
        float centerY = dev.dogehax.util.ProjectionUtil.scaledHeight() / 2f;

        double dist = distanceOffscreen.getSettingValue();
        double size = sizeOffscreen.getSettingValue();
        boolean blink = blinkOffscreen.getSettingValue();
        double blinkSpeed = blinkOffscreenSpeed.getSettingValue();
        float blinkAlpha = 1f;
        if (blink) {
            double phase = (System.currentTimeMillis() / 1000.0) * blinkSpeed;
            blinkAlpha = (float) (0.5 + 0.5 * Math.sin(phase * Math.PI * 2.0));
        }

        float pt = ProjectionUtil.partialTicks();
        float[] proj = new float[3];
        List<Entity> entities = mc.world.loadedEntityList;
        boolean anyTriangle = false;
        Tessellator tessellator = Tessellator.getInstance();
        WorldRenderer buffer = tessellator.getBuffer();

        for (int i = 0; i < entities.size(); i++) {
            Entity e = entities.get(i);
            if (shouldBeIgnored(mc, e, view, maxDistSq)) continue;
            if (e == view) continue;

            double ex = e.prevPosX + (e.posX - e.prevPosX) * pt;
            double ey = e.prevPosY + (e.posY - e.prevPosY) * pt + e.getEyeHeight() * 0.5;
            double ez = e.prevPosZ + (e.posZ - e.prevPosZ) * pt;
            if (!ProjectionUtil.projectWorldToScreen(ex, ey, ez, proj)) continue;
            if (proj[2] > 0.5f) continue; // on screen already

            float dx = proj[0] - centerX;
            float dy = proj[1] - centerY;
            double theta = Math.atan2(dy, dx);

            double px = centerX + Math.cos(theta) * dist;
            double py = centerY + Math.sin(theta) * dist;

            double dx1 = e.posX - view.posX;
            double dy1 = e.posY - view.posY;
            double dz1 = e.posZ - view.posZ;
            int argb = colorFor(e, dx1 * dx1 + dy1 * dy1 + dz1 * dz1, EntityHelper.isFriend(e));
            if (blink) {
                int alpha = (argb >>> 24) & 0xFF;
                argb = ((int) Math.round(alpha * blinkAlpha) << 24) | (argb & 0x00FFFFFF);
            }

            // arrow: apex ahead of the anchor, base behind it, rotated along theta
            double cos = Math.cos(theta), sin = Math.sin(theta);
            double ax = px + cos * size * 0.73205, ay = py + sin * size * 0.73205;
            double bx = px + (-cos * size - sin * size), by = py + (-sin * size + cos * size);
            double cx = px + (-cos * size + sin * size), cy = py + (-sin * size - cos * size);

            if (!anyTriangle) {
                GlStateManager.enableBlend();
                GlStateManager.disableTexture2D();
                GlStateManager.tryBlendFuncSeparate(RealOpenGLEnums.GL_SRC_ALPHA,
                        RealOpenGLEnums.GL_ONE_MINUS_SRC_ALPHA, RealOpenGLEnums.GL_ONE,
                        RealOpenGLEnums.GL_ZERO);
                buffer.begin(RealOpenGLEnums.GL_TRIANGLES, DefaultVertexFormats.POSITION_COLOR);
                anyTriangle = true;
            }
            float a = (argb >>> 24 & 255) / 255.0F;
            float r = (argb >> 16 & 255) / 255.0F;
            float g = (argb >> 8 & 255) / 255.0F;
            float b = (argb & 255) / 255.0F;
            buffer.pos(ax, ay, 0).color(r, g, b, a).endVertex();
            buffer.pos(bx, by, 0).color(r, g, b, a).endVertex();
            buffer.pos(cx, cy, 0).color(r, g, b, a).endVertex();
        }

        if (anyTriangle) {
            tessellator.draw();
            GlStateManager.disableBlend();
            GlStateManager.enableTexture2D();
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    @Override
    public void onDisable() {
        super.onDisable();
    }
}
