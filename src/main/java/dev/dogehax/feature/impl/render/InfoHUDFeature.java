package dev.dogehax.feature.impl.render;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import net.lax1dude.eaglercraft.HString;
import net.minecraft.client.Minecraft;
import net.minecraft.util.math.MathHelper;

public class InfoHUDFeature extends Feature {

    public static BooleanSetting showCoords = new BooleanSetting("Coordinates", true);
    public static BooleanSetting showFacing = new BooleanSetting("Facing", true);
    public static BooleanSetting showBiome = new BooleanSetting("Biome", true);
    public static BooleanSetting netherCoords = new BooleanSetting("NetherCoords", false);

    public InfoHUDFeature() {
        super("InfoHUD", Category.Render, "Coordinates, facing and biome HUD");
        settings.add(showCoords);
        settings.add(showFacing);
        settings.add(showBiome);
        settings.add(netherCoords);
    }

    @Override
    public void onRender2D() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null || mc.fontRendererObj == null) return;

        // the lines only change when the position, the view or a setting does; frames in between reuse them
        boolean c = showCoords.getSettingValue(), n = netherCoords.getSettingValue();
        boolean f = showFacing.getSettingValue(), b = showBiome.getSettingValue();
        if (b) {
            // the biome lookup is not free: refresh it every 10 frames and reset on a dimension change
            if (biomeCacheDim != mc.player.dimension || biomeCacheTicks-- <= 0 || biomeCache == null) {
                biomeCacheDim = mc.player.dimension;
                biomeCacheTicks = 10;
                biomeCache = null;
                try {
                    biomeCache = mc.world.getBiome(
                            new net.minecraft.util.math.BlockPos(mc.player.posX,
                                    mc.player.getEntityBoundingBox().minY, mc.player.posZ)).getBiomeName();
                } catch (Exception e) {
                }
            }
        }
        // the cache keys are the rounded values that are shown, not the raw doubles
        int rx = halfUp(mc.player.posX), ry = halfUp(mc.player.posY), rz = halfUp(mc.player.posZ);
        int dx = mc.player.dimension == 0 ? halfUp(mc.player.posX / 8.0) : halfUp(mc.player.posX * 8.0);
        int dz = mc.player.dimension == 0 ? halfUp(mc.player.posZ / 8.0) : halfUp(mc.player.posZ * 8.0);
        if (lines != null && cacheX == rx && cacheY == ry && cacheZ == rz
                        && cacheNX == dx && cacheNZ == dz
                        && cacheYaw == Float.floatToIntBits(mc.player.rotationYaw)
                        && cacheDim == mc.player.dimension && cacheC == c && cacheN == n
                        && cacheF == f && cacheB == b && cacheBiome == biomeCache) {
            draw(mc);
            return;
        }
        cacheX = rx;
        cacheY = ry;
        cacheZ = rz;
        cacheNX = dx;
        cacheNZ = dz;
        cacheYaw = Float.floatToIntBits(mc.player.rotationYaw);
        cacheDim = mc.player.dimension;
        cacheC = c;
        cacheN = n;
        cacheF = f;
        cacheB = b;
        cacheBiome = biomeCache;
        if (lines == null) lines = new java.util.ArrayList<>();
        lines.clear();
        if (c) {
            lines.add(HString.format("XYZ: %.0f / %.0f / %.0f",
                    mc.player.posX, mc.player.posY, mc.player.posZ));
        }
        if (n) {
            if (mc.player.dimension == -1) {
                lines.add(HString.format("Overworld: %.0f / %.0f / %.0f",
                        mc.player.posX * 8.0D, mc.player.posY, mc.player.posZ * 8.0D));
            } else if (mc.player.dimension == 0) {
                lines.add(HString.format("Nether: %.0f / %.0f / %.0f",
                        mc.player.posX / 8.0D, mc.player.posY, mc.player.posZ / 8.0D));
            }
        }
        if (f) {
            lines.add("Facing: " + facingOf(MathHelper.wrapDegrees(mc.player.rotationYaw)));
        }
        if (b && biomeCache != null) {
            lines.add("Biome: " + biomeCache);
        }

        draw(mc);
    }

    private void draw(Minecraft mc) {
        int y = 12; // sits under the watermark
        for (int i = 0; i < lines.size(); i++) {
            mc.fontRendererObj.drawStringWithShadow(lines.get(i), 2, y, 0xFFE8E8E8);
            y += mc.fontRendererObj.FONT_HEIGHT;
        }
    }

    private java.util.ArrayList<String> lines;
    private int cacheX, cacheY, cacheZ; // rounded: see onRender2D
    private int cacheNX, cacheNZ; // the derived nether/overworld pair

    // %.0f rounds half-even, which is what Math.rint does
    private static int halfUp(double v) {
        return (int) Math.rint(v);
    }
    private int cacheYaw, cacheDim = Integer.MIN_VALUE;
    private boolean cacheC, cacheN, cacheF, cacheB;
    private String cacheBiome;

    private static String biomeCache;
    private static int biomeCacheTicks;
    private static int biomeCacheDim = Integer.MIN_VALUE;

    private static String facingOf(float yaw) {
        // yaw 0 is south; each step is 45 degrees
        if (yaw < -157.5F) return "North";
        if (yaw < -112.5F) return "North-East";
        if (yaw < -67.5F) return "East";
        if (yaw < -22.5F) return "South-East";
        if (yaw < 22.5F) return "South";
        if (yaw < 67.5F) return "South-West";
        if (yaw < 112.5F) return "West";
        if (yaw < 157.5F) return "North-West";
        return "North";
    }
}
