package dev.dogehax.util;

import java.util.List;

import net.lax1dude.eaglercraft.opengl.RealOpenGLEnums;
import net.lax1dude.eaglercraft.opengl.EaglercraftGPU;
import net.lax1dude.eaglercraft.opengl.GlStateManager;
import net.lax1dude.eaglercraft.opengl.WorldRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.Vec3d;

public abstract class WorldRenderUtil {

    // viewerPos is stale for the first frames after a world load, so overlays wait for the startup counter
    public static boolean overlaysReady() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.renderGlobal == null) return false;
        return mc.renderGlobal.dogehaxGetRenderStartupCounter() <= 0;
    }

    public static double cameraX() {
        RenderManager rm = Minecraft.getMinecraft().getRenderManager();
        return rm == null ? 0.0 : rm.viewerPosX;
    }

    public static double cameraY() {
        RenderManager rm = Minecraft.getMinecraft().getRenderManager();
        return rm == null ? 0.0 : rm.viewerPosY;
    }

    public static double cameraZ() {
        RenderManager rm = Minecraft.getMinecraft().getRenderManager();
        return rm == null ? 0.0 : rm.viewerPosZ;
    }

    public static void drawBox(AxisAlignedBB bb, int argb, boolean throughWalls) {
        double cx = cameraX(), cy = cameraY(), cz = cameraZ();
        float a = (argb >>> 24 & 255) / 255.0F;
        float r = (argb >> 16 & 255) / 255.0F;
        float g = (argb >> 8 & 255) / 255.0F;
        float b = (argb & 255) / 255.0F;

        double x1 = bb.minX - cx, y1 = bb.minY - cy, z1 = bb.minZ - cz;
        double x2 = bb.maxX - cx, y2 = bb.maxY - cy, z2 = bb.maxZ - cz;

        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.disableAlpha();
        GlStateManager.tryBlendFuncSeparate(RealOpenGLEnums.GL_SRC_ALPHA,
                RealOpenGLEnums.GL_ONE_MINUS_SRC_ALPHA, RealOpenGLEnums.GL_ONE, RealOpenGLEnums.GL_ZERO);
        if (throughWalls) {
            GlStateManager.disableDepth();
        }
        GlStateManager.depthMask(false);

        try {
            Tessellator tessellator = Tessellator.getInstance();
            WorldRenderer buffer = tessellator.getBuffer();
            buffer.begin(RealOpenGLEnums.GL_LINE_LOOP, DefaultVertexFormats.POSITION_COLOR);
            buffer.pos(x1, y1, z1).color(r, g, b, a).endVertex();
            buffer.pos(x2, y1, z1).color(r, g, b, a).endVertex();
            buffer.pos(x2, y1, z2).color(r, g, b, a).endVertex();
            buffer.pos(x1, y1, z2).color(r, g, b, a).endVertex();
            tessellator.draw();
            buffer.begin(RealOpenGLEnums.GL_LINE_LOOP, DefaultVertexFormats.POSITION_COLOR);
            buffer.pos(x1, y2, z1).color(r, g, b, a).endVertex();
            buffer.pos(x2, y2, z1).color(r, g, b, a).endVertex();
            buffer.pos(x2, y2, z2).color(r, g, b, a).endVertex();
            buffer.pos(x1, y2, z2).color(r, g, b, a).endVertex();
            tessellator.draw();
            buffer.begin(RealOpenGLEnums.GL_LINES, DefaultVertexFormats.POSITION_COLOR);
            buffer.pos(x1, y1, z1).color(r, g, b, a).endVertex();
            buffer.pos(x1, y2, z1).color(r, g, b, a).endVertex();
            buffer.pos(x2, y1, z1).color(r, g, b, a).endVertex();
            buffer.pos(x2, y2, z1).color(r, g, b, a).endVertex();
            buffer.pos(x2, y1, z2).color(r, g, b, a).endVertex();
            buffer.pos(x2, y2, z2).color(r, g, b, a).endVertex();
            buffer.pos(x1, y1, z2).color(r, g, b, a).endVertex();
            buffer.pos(x1, y2, z2).color(r, g, b, a).endVertex();
            tessellator.draw();
        } catch (Throwable t) {
            try {
                Tessellator.getInstance().draw();
            } catch (Throwable ignored) {
            }
            throw t;
        } finally {
            GlStateManager.depthMask(true);
            if (throughWalls) {
                GlStateManager.enableDepth();
            }
            GlStateManager.disableBlend();
            GlStateManager.enableAlpha();
            GlStateManager.enableTexture2D();
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    public static void drawBoxes(List<AxisAlignedBB> boxes, int argb, boolean throughWalls) {
        if (boxes == null || boxes.isEmpty()) return;
        double cx = cameraX(), cy = cameraY(), cz = cameraZ();
        float a = (argb >>> 24 & 255) / 255.0F;
        float r = (argb >> 16 & 255) / 255.0F;
        float g = (argb >> 8 & 255) / 255.0F;
        float b = (argb & 255) / 255.0F;

        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.disableAlpha();
        GlStateManager.tryBlendFuncSeparate(RealOpenGLEnums.GL_SRC_ALPHA,
                RealOpenGLEnums.GL_ONE_MINUS_SRC_ALPHA, RealOpenGLEnums.GL_ONE, RealOpenGLEnums.GL_ZERO);
        if (throughWalls) {
            GlStateManager.disableDepth();
        }
        GlStateManager.depthMask(false);

        try {
            Tessellator tessellator = Tessellator.getInstance();
            WorldRenderer buffer = tessellator.getBuffer();
            buffer.begin(RealOpenGLEnums.GL_LINES, DefaultVertexFormats.POSITION_COLOR);
            for (AxisAlignedBB bb : boxes) {
                double x1 = bb.minX - cx, y1 = bb.minY - cy, z1 = bb.minZ - cz;
                double x2 = bb.maxX - cx, y2 = bb.maxY - cy, z2 = bb.maxZ - cz;
                edge(buffer, x1, y1, z1, x2, y1, z1, r, g, b, a);
                edge(buffer, x2, y1, z1, x2, y1, z2, r, g, b, a);
                edge(buffer, x2, y1, z2, x1, y1, z2, r, g, b, a);
                edge(buffer, x1, y1, z2, x1, y1, z1, r, g, b, a);
                edge(buffer, x1, y2, z1, x2, y2, z1, r, g, b, a);
                edge(buffer, x2, y2, z1, x2, y2, z2, r, g, b, a);
                edge(buffer, x2, y2, z2, x1, y2, z2, r, g, b, a);
                edge(buffer, x1, y2, z2, x1, y2, z1, r, g, b, a);
                edge(buffer, x1, y1, z1, x1, y2, z1, r, g, b, a);
                edge(buffer, x2, y1, z1, x2, y2, z1, r, g, b, a);
                edge(buffer, x2, y1, z2, x2, y2, z2, r, g, b, a);
                edge(buffer, x1, y1, z2, x1, y2, z2, r, g, b, a);
            }
            tessellator.draw();
        } catch (Throwable t) {
            try {
                Tessellator.getInstance().draw();
            } catch (Throwable ignored) {
            }
            throw t;
        } finally {
            GlStateManager.depthMask(true);
            if (throughWalls) {
                GlStateManager.enableDepth();
            }
            GlStateManager.disableBlend();
            GlStateManager.enableAlpha();
            GlStateManager.enableTexture2D();
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    // one draw for boxes that each carry their own colour: argb[i] belongs to boxes.get(i)
    public static void drawBoxesColored(List<AxisAlignedBB> boxes, int[] argb, boolean throughWalls) {
        if (boxes == null || boxes.isEmpty()) return;
        double cx = cameraX(), cy = cameraY(), cz = cameraZ();

        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.disableAlpha();
        GlStateManager.tryBlendFuncSeparate(RealOpenGLEnums.GL_SRC_ALPHA,
                RealOpenGLEnums.GL_ONE_MINUS_SRC_ALPHA, RealOpenGLEnums.GL_ONE, RealOpenGLEnums.GL_ZERO);
        if (throughWalls) {
            GlStateManager.disableDepth();
        }
        GlStateManager.depthMask(false);

        try {
            Tessellator tessellator = Tessellator.getInstance();
            WorldRenderer buffer = tessellator.getBuffer();
            buffer.begin(RealOpenGLEnums.GL_LINES, DefaultVertexFormats.POSITION_COLOR);
            for (int i = 0; i < boxes.size(); i++) {
                AxisAlignedBB bb = boxes.get(i);
                int c = argb[i];
                float a = (c >>> 24 & 255) / 255.0F;
                float r = (c >> 16 & 255) / 255.0F;
                float g = (c >> 8 & 255) / 255.0F;
                float b = (c & 255) / 255.0F;
                double x1 = bb.minX - cx, y1 = bb.minY - cy, z1 = bb.minZ - cz;
                double x2 = bb.maxX - cx, y2 = bb.maxY - cy, z2 = bb.maxZ - cz;
                edge(buffer, x1, y1, z1, x2, y1, z1, r, g, b, a);
                edge(buffer, x2, y1, z1, x2, y1, z2, r, g, b, a);
                edge(buffer, x2, y1, z2, x1, y1, z2, r, g, b, a);
                edge(buffer, x1, y1, z2, x1, y1, z1, r, g, b, a);
                edge(buffer, x1, y2, z1, x2, y2, z1, r, g, b, a);
                edge(buffer, x2, y2, z1, x2, y2, z2, r, g, b, a);
                edge(buffer, x2, y2, z2, x1, y2, z2, r, g, b, a);
                edge(buffer, x1, y2, z2, x1, y2, z1, r, g, b, a);
                edge(buffer, x1, y1, z1, x1, y2, z1, r, g, b, a);
                edge(buffer, x2, y1, z1, x2, y2, z1, r, g, b, a);
                edge(buffer, x2, y1, z2, x2, y2, z2, r, g, b, a);
                edge(buffer, x1, y1, z2, x1, y2, z2, r, g, b, a);
            }
            tessellator.draw();
        } catch (Throwable t) {
            try {
                Tessellator.getInstance().draw();
            } catch (Throwable ignored) {
            }
            throw t;
        } finally {
            GlStateManager.depthMask(true);
            if (throughWalls) {
                GlStateManager.enableDepth();
            }
            GlStateManager.disableBlend();
            GlStateManager.enableAlpha();
            GlStateManager.enableTexture2D();
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    private static void edge(WorldRenderer buffer, double x1, double y1, double z1,
            double x2, double y2, double z2, float r, float g, float b, float a) {
        buffer.pos(x1, y1, z1).color(r, g, b, a).endVertex();
        buffer.pos(x2, y2, z2).color(r, g, b, a).endVertex();
    }

    public static void drawPolyline(java.util.Collection<Vec3d> points, int argb, boolean throughWalls) {
        drawPolyline(points, argb, argb, throughWalls, 1.0f);
    }

    public static void drawPolyline(java.util.Collection<Vec3d> points, int argbStart, int argbEnd,
                                    boolean throughWalls, float lineWidth) {
        if (points == null || points.size() < 2) return;
        double cx = cameraX(), cy = cameraY(), cz = cameraZ();
        int n = points.size() - 1;
        boolean flat = argbStart == argbEnd;

        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.disableAlpha();
        GlStateManager.tryBlendFuncSeparate(RealOpenGLEnums.GL_SRC_ALPHA,
                RealOpenGLEnums.GL_ONE_MINUS_SRC_ALPHA, RealOpenGLEnums.GL_ONE,
                RealOpenGLEnums.GL_ZERO);
        if (throughWalls) {
            GlStateManager.disableDepth();
        }
        GlStateManager.depthMask(false);
        if (lineWidth != 1.0f) EaglercraftGPU.glLineWidth(lineWidth);

        try {
            Tessellator tessellator = Tessellator.getInstance();
            WorldRenderer buffer = tessellator.getBuffer();
            buffer.begin(RealOpenGLEnums.GL_LINE_STRIP, DefaultVertexFormats.POSITION_COLOR);
            int i = 0;
            for (Vec3d p : points) {
                int c = flat ? argbStart : lerpColor(argbStart, argbEnd, n == 0 ? 0f : (float) i / n);
                buffer.pos(p.xCoord - cx, p.yCoord - cy, p.zCoord - cz)
                        .color((c >> 16 & 255) / 255.0F, (c >> 8 & 255) / 255.0F,
                                (c & 255) / 255.0F, (c >>> 24 & 255) / 255.0F).endVertex();
                i++;
            }
            tessellator.draw();
        } catch (Throwable t) {
            try {
                Tessellator.getInstance().draw();
            } catch (Throwable ignored) {
            }
            throw t;
        } finally {
            if (lineWidth != 1.0f) EaglercraftGPU.glLineWidth(1.0f);
            GlStateManager.depthMask(true);
            if (throughWalls) {
                GlStateManager.enableDepth();
            }
            GlStateManager.disableBlend();
            GlStateManager.enableAlpha();
            GlStateManager.enableTexture2D();
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    private static int lerpColor(int c1, int c2, float t) {
        int a1 = (c1 >>> 24) & 255, r1 = (c1 >> 16) & 255, g1 = (c1 >> 8) & 255, b1 = c1 & 255;
        int a2 = (c2 >>> 24) & 255, r2 = (c2 >> 16) & 255, g2 = (c2 >> 8) & 255, b2 = c2 & 255;
        int a = Math.round(a1 + (a2 - a1) * t);
        int r = Math.round(r1 + (r2 - r1) * t);
        int g = Math.round(g1 + (g2 - g1) * t);
        int b = Math.round(b1 + (b2 - b1) * t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    public static void drawLine(double x1, double y1, double z1, double x2, double y2, double z2,
                               int argb, boolean throughWalls) {
        drawLines(java.util.Collections.singletonList(new double[] { x1, y1, z1, x2, y2, z2 }),
                argb, throughWalls);
    }

    // each segment is a double[6] {x1, y1, z1, x2, y2, z2}
    public static void drawLines(List<double[]> segments, int argb, boolean throughWalls) {
        drawLines(segments, argb, throughWalls, 1.0f);
    }

    public static void drawLines(List<double[]> segments, int argb, boolean throughWalls, float lineWidth) {
        if (segments == null || segments.isEmpty()) return;
        double cx = cameraX(), cy = cameraY(), cz = cameraZ();
        float a = (argb >>> 24 & 255) / 255.0F;
        float r = (argb >> 16 & 255) / 255.0F;
        float g = (argb >> 8 & 255) / 255.0F;
        float b = (argb & 255) / 255.0F;

        if (lineWidth != 1.0f) EaglercraftGPU.glLineWidth(lineWidth);
        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.disableAlpha();
        GlStateManager.tryBlendFuncSeparate(RealOpenGLEnums.GL_SRC_ALPHA,
                RealOpenGLEnums.GL_ONE_MINUS_SRC_ALPHA, RealOpenGLEnums.GL_ONE, RealOpenGLEnums.GL_ZERO);
        if (throughWalls) {
            GlStateManager.disableDepth();
        }
        GlStateManager.depthMask(false);

        Tessellator tessellator = Tessellator.getInstance();
        WorldRenderer buffer = tessellator.getBuffer();
        try {
            buffer.begin(RealOpenGLEnums.GL_LINES, DefaultVertexFormats.POSITION_COLOR);
            for (double[] s : segments) {
                buffer.pos(s[0] - cx, s[1] - cy, s[2] - cz).color(r, g, b, a).endVertex();
                buffer.pos(s[3] - cx, s[4] - cy, s[5] - cz).color(r, g, b, a).endVertex();
            }
            tessellator.draw();
        } catch (Throwable t) {
            try {
                Tessellator.getInstance().draw();
            } catch (Throwable ignored) {
            }
            throw t;
        } finally {
            GlStateManager.depthMask(true);
            if (throughWalls) {
                GlStateManager.enableDepth();
            }
            GlStateManager.disableBlend();
            GlStateManager.enableAlpha();
            GlStateManager.enableTexture2D();
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            if (lineWidth != 1.0f) EaglercraftGPU.glLineWidth(1.0f);
        }
    }

    public static void drawLinesFlat(double[] segs, int segCount, int argb,
                                     boolean throughWalls, float lineWidth) {
        if (segs == null || segCount <= 0) return;
        double cx = cameraX(), cy = cameraY(), cz = cameraZ();
        float a = (argb >>> 24 & 255) / 255.0F;
        float r = (argb >> 16 & 255) / 255.0F;
        float g = (argb >> 8 & 255) / 255.0F;
        float b = (argb & 255) / 255.0F;

        if (lineWidth != 1.0f) EaglercraftGPU.glLineWidth(lineWidth);
        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.disableAlpha();
        GlStateManager.tryBlendFuncSeparate(RealOpenGLEnums.GL_SRC_ALPHA,
                RealOpenGLEnums.GL_ONE_MINUS_SRC_ALPHA, RealOpenGLEnums.GL_ONE, RealOpenGLEnums.GL_ZERO);
        if (throughWalls) {
            GlStateManager.disableDepth();
        }
        GlStateManager.depthMask(false);

        Tessellator tessellator = Tessellator.getInstance();
        WorldRenderer buffer = tessellator.getBuffer();
        try {
            buffer.begin(RealOpenGLEnums.GL_LINES, DefaultVertexFormats.POSITION_COLOR);
            for (int i = 0; i < segCount; i++) {
                int o = i * 6;
                buffer.pos(segs[o] - cx, segs[o + 1] - cy, segs[o + 2] - cz).color(r, g, b, a).endVertex();
                buffer.pos(segs[o + 3] - cx, segs[o + 4] - cy, segs[o + 5] - cz).color(r, g, b, a).endVertex();
            }
            tessellator.draw();
        } catch (Throwable t) {
            try {
                Tessellator.getInstance().draw();
            } catch (Throwable ignored) {
            }
            throw t;
        } finally {
            GlStateManager.depthMask(true);
            if (throughWalls) {
                GlStateManager.enableDepth();
            }
            GlStateManager.disableBlend();
            GlStateManager.enableAlpha();
            GlStateManager.enableTexture2D();
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            if (lineWidth != 1.0f) EaglercraftGPU.glLineWidth(1.0f);
        }
    }

    public static void drawFilledBoxes(List<AxisAlignedBB> boxes, int argb, boolean throughWalls) {
        if (boxes == null || boxes.isEmpty()) return;
        double cx = cameraX(), cy = cameraY(), cz = cameraZ();
        float a = (argb >>> 24 & 255) / 255.0F;
        float r = (argb >> 16 & 255) / 255.0F;
        float g = (argb >> 8 & 255) / 255.0F;
        float b = (argb & 255) / 255.0F;

        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.disableAlpha();
        GlStateManager.tryBlendFuncSeparate(RealOpenGLEnums.GL_SRC_ALPHA,
                RealOpenGLEnums.GL_ONE_MINUS_SRC_ALPHA, RealOpenGLEnums.GL_ONE, RealOpenGLEnums.GL_ZERO);
        if (throughWalls) {
            GlStateManager.disableDepth();
        }
        GlStateManager.depthMask(false);

        try {
            Tessellator tessellator = Tessellator.getInstance();
            WorldRenderer buffer = tessellator.getBuffer();
            buffer.begin(RealOpenGLEnums.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
            for (AxisAlignedBB bb : boxes) {
                double x1 = bb.minX - cx, y1 = bb.minY - cy, z1 = bb.minZ - cz;
                double x2 = bb.maxX - cx, y2 = bb.maxY - cy, z2 = bb.maxZ - cz;
                quad(buffer, // down (-Y)
                        x1, y1, z1, x2, y1, z1, x2, y1, z2, x1, y1, z2, r, g, b, a);
                quad(buffer, // up (+Y)
                        x1, y2, z2, x2, y2, z2, x2, y2, z1, x1, y2, z1, r, g, b, a);
                quad(buffer, // north (-Z)
                        x1, y1, z1, x1, y2, z1, x2, y2, z1, x2, y1, z1, r, g, b, a);
                quad(buffer, // south (+Z)
                        x2, y1, z2, x2, y2, z2, x1, y2, z2, x1, y1, z2, r, g, b, a);
                quad(buffer, // west (-X)
                        x1, y1, z2, x1, y2, z2, x1, y2, z1, x1, y1, z1, r, g, b, a);
                quad(buffer, // east (+X)
                        x2, y1, z1, x2, y2, z1, x2, y2, z2, x2, y1, z2, r, g, b, a);
            }
            tessellator.draw();
        } catch (Throwable t) {
            try {
                Tessellator.getInstance().draw();
            } catch (Throwable ignored) {
            }
            throw t;
        } finally {
            GlStateManager.depthMask(true);
            if (throughWalls) {
                GlStateManager.enableDepth();
            }
            GlStateManager.disableBlend();
            GlStateManager.enableAlpha();
            GlStateManager.enableTexture2D();
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    private static void quad(WorldRenderer buffer,
            double ax, double ay, double az, double bx, double by, double bz,
            double cx2, double cy2, double cz2, double dx, double dy, double dz,
            float r, float g, float b, float a) {
        buffer.pos(ax, ay, az).color(r, g, b, a).endVertex();
        buffer.pos(bx, by, bz).color(r, g, b, a).endVertex();
        buffer.pos(cx2, cy2, cz2).color(r, g, b, a).endVertex();
        buffer.pos(dx, dy, dz).color(r, g, b, a).endVertex();
    }
}
