package dev.dogehax.feature.impl.render;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.ColorSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.settings.impl.ModeSetting;
import dev.dogehax.util.EntityHelper;
import dev.dogehax.util.WorldRenderUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.RayTraceResult;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ESPFeature extends Feature {

    public enum ShapeMode { Lines, Fill, Both }

    public static ModeSetting<ShapeMode> shapeMode = new ModeSetting<>("ShapeMode", ShapeMode.Both);
    public static DoubleSetting fillOpacity = new DoubleSetting("FillOpacity", 0.3, 0, 1, 0.05);
    public static DoubleSetting distance = new DoubleSetting("Distance", 64, 16, 256, 8);
    public static DoubleSetting fadeDistance = new DoubleSetting("FadeDistance", 3, 0, 12, 0.5);
    public static BooleanSetting throughWalls = new BooleanSetting("ThroughWalls", true);
    public static BooleanSetting highlightTarget = new BooleanSetting("HighlightTarget", false);
    public static ColorSetting targetColor = new ColorSetting("TargetColor", 0xFFC8C8C8);

    public static BooleanSetting players = new BooleanSetting("Players", true);
    public static BooleanSetting monsters = new BooleanSetting("Monsters", false);
    public static BooleanSetting animals = new BooleanSetting("Animals", false);
    public static BooleanSetting waterAnimals = new BooleanSetting("WaterAnimals", false);
    public static BooleanSetting ambient = new BooleanSetting("Ambient", false);
    public static BooleanSetting items = new BooleanSetting("Items", false);
    public static BooleanSetting misc = new BooleanSetting("Misc", false);

    public static dev.dogehax.settings.impl.EntityFilterSetting filter =
            new dev.dogehax.settings.impl.EntityFilterSetting("Filter");

    public static BooleanSetting distanceColors = new BooleanSetting("DistanceColors", false);
    public static ColorSetting playersColor = new ColorSetting("PlayersColor", 0xFFFFFFFF);
    public static ColorSetting animalsColor = new ColorSetting("AnimalsColor", 0xFF19FF19);
    public static ColorSetting waterAnimalsColor = new ColorSetting("WaterAnimalsColor", 0xFF1919FF);
    public static ColorSetting monstersColor = new ColorSetting("MonstersColor", 0xFFFF1919);
    public static ColorSetting ambientColor = new ColorSetting("AmbientColor", 0xFF191919);
    public static ColorSetting miscColor = new ColorSetting("MiscColor", 0xFFAFAFAF);

    public ESPFeature() {
        super("ESP", Category.Render, "Draws boxes around entities");
        settings.add(shapeMode);
        settings.add(fillOpacity);
        settings.add(distance);
        settings.add(fadeDistance);
        settings.add(throughWalls);
        settings.add(highlightTarget);
        settings.add(targetColor);
        settings.add(players);
        settings.add(monsters);
        settings.add(animals);
        settings.add(waterAnimals);
        settings.add(ambient);
        settings.add(items);
        settings.add(misc);
        settings.add(filter);
        settings.add(distanceColors);
        settings.add(playersColor);
        settings.add(animalsColor);
        settings.add(waterAnimalsColor);
        settings.add(monstersColor);
        settings.add(ambientColor);
        settings.add(miscColor);
    }

    private boolean passesFilters(Entity e) {
        return passesFilters(EntityHelper.classify(e));
    }

    private boolean passesFilters(dev.dogehax.util.EntityHelper.Kind kind) {
        switch (kind) {
            case PLAYER: return players.getSettingValue();
            case MONSTER: return monsters.getSettingValue();
            case ANIMAL: return animals.getSettingValue();
            case WATER_ANIMAL: return waterAnimals.getSettingValue();
            case AMBIENT: return ambient.getSettingValue();
            case ITEM: return items.getSettingValue();
            default: return misc.getSettingValue();
        }
    }

    private int colorFor(dev.dogehax.util.EntityHelper.Kind kind, double distSq) {
        if (distanceColors.getSettingValue()) {
            double dist = Math.sqrt(distSq);
            double t = Math.min(1.0, dist / 64.0);
            t = (int) (t * 24.0) / 24.0; // quantized to limit the number of color buckets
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
        switch (kind) {
            case PLAYER: return playersColor.getSettingValue();
            case MONSTER: return monstersColor.getSettingValue();
            case ANIMAL: return animalsColor.getSettingValue();
            case WATER_ANIMAL: return waterAnimalsColor.getSettingValue();
            case AMBIENT: return ambientColor.getSettingValue();
            default: return miscColor.getSettingValue();
        }
    }

    @Override
    public void onRender3D(float partialTicks) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) return;
        // stale viewerPos window right after a world load
        if (!dev.dogehax.util.WorldRenderUtil.overlaysReady()) return;

        ShapeMode shape = shapeMode.getSettingValue();
        boolean walls = throughWalls.getSettingValue();
        double maxDist = distance.getSettingValue();
        double maxDistSq = maxDist * maxDist;
        double fade = Math.max(0.01, fadeDistance.getSettingValue());
        double baseAlpha = fillOpacity.getSettingValue();
        boolean wantFills = (shape == ShapeMode.Fill || shape == ShapeMode.Both) && baseAlpha > 0.0;

        Entity crosshair = null;
        if (highlightTarget.getSettingValue() && mc.objectMouseOver != null
                && mc.objectMouseOver.typeOfHit == RayTraceResult.Type.ENTITY) {
            crosshair = mc.objectMouseOver.entityHit;
        }

        List<Entity> entities = mc.world.loadedEntityList;
        Map<Integer, List<AxisAlignedBB>> outlines = SCRATCH_OUTLINES;
        Map<Integer, List<AxisAlignedBB>> fills = wantFills ? SCRATCH_FILLS : null;
        outlines.clear();
        if (fills != null) fills.clear();
        // the last colour and its lists, since neighbouring entities usually share one
        int lastOutlineKey = 0;
        List<AxisAlignedBB> lastOutline = null;
        int lastFillKey = 0;
        List<AxisAlignedBB> lastFill = null;

        for (int i = 0; i < entities.size(); i++) {
            Entity e = entities.get(i);
            if (e == null || e.isDead) continue;
            if (e == mc.player) continue;
            if (EntityHelper.hiddenByClient(e)) continue;
            dev.dogehax.util.EntityHelper.Kind kind = EntityHelper.classify(e);
            if (filter.filter().isOff() ? !passesFilters(kind) : !filter.passes(e)) continue;
            if (EntityHelper.isFriend(e)) continue;

            double dx = e.posX - mc.player.posX;
            double dy = e.posY - mc.player.posY;
            double dz = e.posZ - mc.player.posZ;
            double distSq = dx * dx + dy * dy + dz * dz;
            if (distSq > maxDistSq) continue;

            int argb = (e == crosshair) ? targetColor.getSettingValue() : colorFor(kind, distSq);
            AxisAlignedBB box = interpolate(e.getEntityBoundingBox(), e, partialTicks);

            if (shape == ShapeMode.Lines || shape == ShapeMode.Both) {
                List<AxisAlignedBB> list = lastOutline;
                if (list == null || argb != lastOutlineKey) {
                    lastOutlineKey = argb;
                    lastOutline = list = bucketOf(outlines, argb);
                }
                list.add(box);
            }
            if (wantFills) {
                // fade the fill out near the player; a fully faded box is skipped
                double dist = Math.sqrt(distSq);
                double factor = dist < fade ? Math.max(0.0, dist / fade) : 1.0;
                int alpha = (int) Math.round(baseAlpha * factor * 255);
                if (alpha > 0) {
                    int fillArgb = (argb & 0x00FFFFFF) | (alpha << 24);
                    List<AxisAlignedBB> list = lastFill;
                    if (list == null || fillArgb != lastFillKey) {
                        lastFillKey = fillArgb;
                        lastFill = list = bucketOf(fills, fillArgb);
                    }
                    list.add(box);
                }
            }
        }

        if (fills != null) {
            for (Map.Entry<Integer, List<AxisAlignedBB>> entry : fills.entrySet()) {
                WorldRenderUtil.drawFilledBoxes(entry.getValue(), entry.getKey(), walls);
            }
        }
        for (Map.Entry<Integer, List<AxisAlignedBB>> entry : outlines.entrySet()) {
            WorldRenderUtil.drawBoxes(entry.getValue(), entry.getKey(), walls);
        }
    }

    // render thread only; reused every frame
    private static final Map<Integer, List<AxisAlignedBB>> SCRATCH_OUTLINES = new HashMap<>();
    private static final Map<Integer, List<AxisAlignedBB>> SCRATCH_FILLS = new HashMap<>();

    private static List<AxisAlignedBB> bucketOf(Map<Integer, List<AxisAlignedBB>> m, int argb) {
        List<AxisAlignedBB> l = m.get(argb);
        if (l == null) {
            l = new ArrayList<>();
            m.put(argb, l);
        }
        return l;
    }

    // the box sits at pos and the camera at prev + delta*pt, so shift back by delta*(1-pt)
    static AxisAlignedBB interpolate(AxisAlignedBB box, Entity e, float partialTicks) {
        double dx = (e.posX - e.prevPosX) * (1.0 - partialTicks);
        double dy = (e.posY - e.prevPosY) * (1.0 - partialTicks);
        double dz = (e.posZ - e.prevPosZ) * (1.0 - partialTicks);
        if (dx == 0.0 && dy == 0.0 && dz == 0.0) return box;
        return box.offset(-dx, -dy, -dz);
    }

    @Override
    public void onDisable() {
        super.onDisable();
    }
}
