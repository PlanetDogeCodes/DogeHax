package dev.dogehax.feature.impl.render;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.ColorSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.util.WorldRenderUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.util.math.AxisAlignedBB;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

public class TrailFeature extends Feature {

    public static ColorSetting color = new ColorSetting("Color", 0xFF3FC7FF);
    public static DoubleSetting lifetime = new DoubleSetting("Lifetime", 1.0, 0.1, 10.0, 0.1);

    private static class Dot {
        final double x, y, z;
        final long spawn;

        Dot(double x, double y, double z, long spawn) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.spawn = spawn;
        }

        private AxisAlignedBB box;

        AxisAlignedBB box() {
            if (box == null) {
                box = new AxisAlignedBB(x - 0.075, y, z - 0.075, x + 0.075, y + 0.15, z + 0.075);
            }
            return box;
        }
    }

    private final List<Dot> dots = new ArrayList<>();
    private Object lastWorld = null;

    public TrailFeature() {
        super("Trail", Category.Render, "Fading trail dots behind you while moving");
        settings.add(color);
        settings.add(lifetime);
    }

    @Override
    public void onDisable() {
        dots.clear();
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) {
            dots.clear();
            return;
        }
        if (lastWorld != mc.world) {
            // a dimension change swaps the world with no null-player tick in between
            lastWorld = mc.world;
            dots.clear();
        }

        long now = System.currentTimeMillis();
        long life = (long) (Math.max(0.1, lifetime.getSettingValue()) * 1000.0);

        Iterator<Dot> it = dots.iterator();
        while (it.hasNext()) {
            if (now - it.next().spawn >= life) it.remove();
        }

        if (mc.player.motionX != 0.0 || mc.player.motionY != 0.0 || mc.player.motionZ != 0.0) {
            dots.add(new Dot(mc.player.posX, mc.player.posY, mc.player.posZ, now));
        }
    }

    private static final List<AxisAlignedBB>[] LEVELS = makeLevels();
    private static final List<AxisAlignedBB> FADE = new ArrayList<>();
    private static int[] fadeColors = new int[64];

    @SuppressWarnings("unchecked")
    private static List<AxisAlignedBB>[] makeLevels() {
        List<AxisAlignedBB>[] out = new List[17];
        for (int i = 0; i < out.length; i++) out[i] = new ArrayList<>();
        return out;
    }

    @Override
    public void onRender3D(float partialTicks) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null || dots.isEmpty()) return;
        // stale viewerPos window right after a world load
        if (!WorldRenderUtil.overlaysReady()) return;

        long now = System.currentTimeMillis();
        long life = (long) (Math.max(0.1, lifetime.getSettingValue()) * 1000.0);

        int argb = color.getSettingValue();
        int maxA = argb >>> 24 & 255;

        // fade quantised to 16 levels; the whole trail goes out as one draw with a colour per box
        for (int i = 0; i < LEVELS.length; i++) LEVELS[i].clear();
        for (Dot dot : dots) {
            double age = (now - dot.spawn) / (double) life;
            if (age >= 1.0) continue;
            if (age < 0.0) age = 0.0;
            int level = (int) ((1.0 - age) * 16.0);
            if (level < 0) level = 0;
            if (level > 16) level = 16;
            LEVELS[level].add(dot.box());
        }
        int count = 0;
        for (int i = 0; i < LEVELS.length; i++) count += LEVELS[i].size();
        if (count == 0) return;
        if (fadeColors.length < count) fadeColors = new int[Math.max(count, fadeColors.length * 2)];
        FADE.clear();
        for (int i = 0; i < LEVELS.length; i++) {
            int a = (maxA * i) >> 4;
            int c = (a << 24) | (argb & 0x00FFFFFF);
            for (int k = 0; k < LEVELS[i].size(); k++) {
                fadeColors[FADE.size()] = c;
                FADE.add(LEVELS[i].get(k));
            }
        }
        WorldRenderUtil.drawBoxesColored(FADE, fadeColors, false);
    }

    @Override
    public void onWorldUnload() {
        lastWorld = null;
    }
}
