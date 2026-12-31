package dev.dogehax.gui.impl;

import net.lax1dude.eaglercraft.opengl.GlStateManager;
import net.lax1dude.eaglercraft.opengl.RealOpenGLEnums;
import net.lax1dude.eaglercraft.opengl.WorldRenderer;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;

public final class Rounded {

    public static int PANEL = 0;
    public static int ROW = 0;

    public static void setRadius(int radius) {
        if (radius < 0) radius = 0;
        if (radius > 6) radius = 6; // the arc tables top out at 6
        PANEL = radius;
        ROW = radius;
    }

    // INSETS[r][i] = horizontal inset of the arc at corner row i
    private static final int[][] INSETS = new int[7][];

    static {
        INSETS[0] = new int[0];
        for (int r = 1; r <= 6; r++) {
            int[] table = new int[r];
            for (int i = 0; i < r; i++) {
                double dy = r - i - 0.5;
                double inset = r - Math.sqrt(r * r - dy * dy);
                table[i] = Math.max(0, (int) Math.ceil(inset));
            }
            INSETS[r] = table;
        }
    }

    private Rounded() {
    }

    public static void rect(int x1, int y1, int x2, int y2, int r, int color) {
        corners(x1, y1, x2, y2, r, true, true, color);
    }

    public static void topRect(int x1, int y1, int x2, int y2, int r, int color) {
        corners(x1, y1, x2, y2, r, true, false, color);
    }

    public static void bottomRect(int x1, int y1, int x2, int y2, int r, int color) {
        corners(x1, y1, x2, y2, r, false, true, color);
    }

    private static void corners(int x1, int y1, int x2, int y2, int r,
                                boolean top, boolean bottom, int color) {
        if (x1 > x2) { int t = x1; x1 = x2; x2 = t; }
        if (y1 > y2) { int t = y1; y1 = y2; y2 = t; }
        int w = x2 - x1, h = y2 - y1;
        if (w <= 0 || h <= 0) {
            return;
        }
        r = clampRadius(r, w, h);
        int rows = arcRows(r);

        beginBatch(color);
        try {
            WorldRenderer b = Tessellator.getInstance().getBuffer();
            int bandTop = y1 + (top ? rows : 0);
            int bandBottom = y2 - (bottom ? rows : 0);
            if (bandBottom > bandTop) {
                quad(b, x1, bandTop, x2, bandBottom);
            }
            if (rows > 0) {
                int[] ins = INSETS[r];
                for (int i = 0; i < rows; i++) {
                    int inset = ins[i];
                    if (top) {
                        quad(b, x1 + inset, y1 + i, x2 - inset, y1 + i + 1);
                    }
                    if (bottom) {
                        quad(b, x1 + inset, y2 - i - 1, x2 - inset, y2 - i);
                    }
                }
            }
        } finally {
            endBatch();
        }
    }

    public static void gradientH(int x1, int y1, int x2, int y2, int r, int c1, int c2) {
        gradientRounded(x1, y1, x2, y2, r, c1, c2, false);
    }

    public static void gradientV(int x1, int y1, int x2, int y2, int r, int cTop, int cBottom) {
        gradientRounded(x1, y1, x2, y2, r, cTop, cBottom, true);
    }

    public static void gradientSegmentsH(int x1, int y1, int x2, int y2, int r, int[] colors) {
        if (x1 > x2) { int t = x1; x1 = x2; x2 = t; }
        if (y1 > y2) { int t = y1; y1 = y2; y2 = t; }
        int w = x2 - x1, h = y2 - y1;
        if (w <= 0 || h <= 0 || colors == null || colors.length < 2) {
            return;
        }
        r = clampRadius(r, w, h);
        int rows = arcRows(r);
        GlStateManager.enableBlend();
        GlStateManager.disableTexture2D();
        GlStateManager.disableAlpha();
        GlStateManager.tryBlendFuncSeparate(RealOpenGLEnums.GL_SRC_ALPHA,
                RealOpenGLEnums.GL_ONE_MINUS_SRC_ALPHA, RealOpenGLEnums.GL_ONE,
                RealOpenGLEnums.GL_ZERO);
        GlStateManager.shadeModel(RealOpenGLEnums.GL_SMOOTH);
        try {
            WorldRenderer b = Tessellator.getInstance().getBuffer();
            b.begin(7, DefaultVertexFormats.POSITION_COLOR);
            int n = colors.length - 1;
            for (int y = 0; y < h; y++) {
                int inTop = y < rows ? INSETS[r][y] : 0;
                int inBottom = y >= h - rows ? INSETS[r][h - 1 - y] : 0;
                int inset = Math.max(inTop, inBottom);
                int left = x1 + inset, right = x2 - inset;
                if (right <= left) {
                    continue;
                }
                for (int i = 0; i < n; i++) {
                    int sx = Math.max(left, x1 + w * i / n);
                    int ex = Math.min(right, x1 + w * (i + 1) / n);
                    if (ex > sx) {
                        strip(b, sx, y1 + y, ex, y1 + y + 1, colors[i], colors[i + 1]);
                    }
                }
            }
            Tessellator.getInstance().draw();
        } finally {
            GlStateManager.shadeModel(RealOpenGLEnums.GL_FLAT);
            GlStateManager.enableAlpha();
            GlStateManager.enableTexture2D();
            GlStateManager.disableBlend();
            GlStateManager.color(1f, 1f, 1f, 1f);
        }
    }

    private static void gradientRounded(int x1, int y1, int x2, int y2, int r,
                                       int c1, int c2, boolean vertical) {
        if (x1 > x2) { int t = x1; x1 = x2; x2 = t; }
        if (y1 > y2) { int t = y1; y1 = y2; y2 = t; }
        int w = x2 - x1, h = y2 - y1;
        if (w <= 0 || h <= 0) {
            return;
        }
        r = clampRadius(r, w, h);
        int rows = arcRows(r);
        GlStateManager.enableBlend();
        GlStateManager.disableTexture2D();
        GlStateManager.disableAlpha();
        GlStateManager.tryBlendFuncSeparate(RealOpenGLEnums.GL_SRC_ALPHA,
                RealOpenGLEnums.GL_ONE_MINUS_SRC_ALPHA, RealOpenGLEnums.GL_ONE,
                RealOpenGLEnums.GL_ZERO);
        GlStateManager.shadeModel(RealOpenGLEnums.GL_SMOOTH);
        try {
            WorldRenderer b = Tessellator.getInstance().getBuffer();
            b.begin(7, DefaultVertexFormats.POSITION_COLOR);
            for (int y = 0; y < h; y++) {
                int inTop = y < rows ? INSETS[r][y] : 0;
                int inBottom = y >= h - rows ? INSETS[r][h - 1 - y] : 0;
                int inset = Math.max(inTop, inBottom);
                if (vertical) {
                    float t = h == 1 ? 0f : (float) y / (h - 1);
                    int c = lerp(c1, c2, t);
                    float a = ((c >>> 24) & 255) / 255f;
                    float rr = ((c >> 16) & 255) / 255f;
                    float gg = ((c >> 8) & 255) / 255f;
                    float bb = (c & 255) / 255f;
                    b.pos(x1 + inset, y1 + y + 1, 0).color(rr, gg, bb, a).endVertex();
                    b.pos(x2 - inset, y1 + y + 1, 0).color(rr, gg, bb, a).endVertex();
                    b.pos(x2 - inset, y1 + y, 0).color(rr, gg, bb, a).endVertex();
                    b.pos(x1 + inset, y1 + y, 0).color(rr, gg, bb, a).endVertex();
                } else {
                    float a1 = ((c1 >>> 24) & 255) / 255f;
                    float r1 = ((c1 >> 16) & 255) / 255f;
                    float g1 = ((c1 >> 8) & 255) / 255f;
                    float b1 = (c1 & 255) / 255f;
                    float a2 = ((c2 >>> 24) & 255) / 255f;
                    float r2 = ((c2 >> 16) & 255) / 255f;
                    float g2 = ((c2 >> 8) & 255) / 255f;
                    float b2 = (c2 & 255) / 255f;
                    b.pos(x1 + inset, y1 + y + 1, 0).color(r1, g1, b1, a1).endVertex();
                    b.pos(x2 - inset, y1 + y + 1, 0).color(r2, g2, b2, a2).endVertex();
                    b.pos(x2 - inset, y1 + y, 0).color(r2, g2, b2, a2).endVertex();
                    b.pos(x1 + inset, y1 + y, 0).color(r1, g1, b1, a1).endVertex();
                }
            }
            Tessellator.getInstance().draw();
        } finally {
            GlStateManager.shadeModel(RealOpenGLEnums.GL_FLAT);
            GlStateManager.enableAlpha();
            GlStateManager.enableTexture2D();
            GlStateManager.disableBlend();
            GlStateManager.color(1f, 1f, 1f, 1f);
        }
    }

    private static int lerp(int c1, int c2, float t) {
        int a1 = (c1 >>> 24) & 255, r1 = (c1 >> 16) & 255, g1 = (c1 >> 8) & 255, b1 = c1 & 255;
        int a2 = (c2 >>> 24) & 255, r2 = (c2 >> 16) & 255, g2 = (c2 >> 8) & 255, b2 = c2 & 255;
        int a = Math.round(a1 + (a2 - a1) * t);
        int r = Math.round(r1 + (r2 - r1) * t);
        int g = Math.round(g1 + (g2 - g1) * t);
        int b = Math.round(b1 + (b2 - b1) * t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    public static void grid(int x1, int y1, int w, int h, int r, int cell) {
        if (w <= 0 || h <= 0 || cell <= 0) {
            return;
        }
        r = clampRadius(r, w, h);
        int rows = arcRows(r);
        int x2 = x1 + w, y2 = y1 + h;
        for (int pass = 0; pass < 2; pass++) {
            int color = pass == 0 ? 0xFFFFFFFF : 0xFF999999;
            beginBatch(color);
            try {
                WorldRenderer b = Tessellator.getInstance().getBuffer();
                for (int y = 0; y < h; y++) {
                    int inTop = y < rows ? INSETS[r][y] : 0;
                    int inBottom = y >= h - rows ? INSETS[r][h - 1 - y] : 0;
                    int inset = Math.max(inTop, inBottom);
                    int left = x1 + inset, right = x2 - inset;
                    if (right <= left) {
                        continue;
                    }
                    int rowCell = y / cell;
                    for (int cx = inset / cell * cell; cx < w - inset; cx += cell) {
                        boolean alternate = (cx / cell + rowCell) % 2 == 0;
                        if (pass == 0 ? !alternate : alternate) {
                            continue;
                        }
                        int sx = x1 + cx, ex = Math.min(sx + cell, right);
                        sx = Math.max(sx, left);
                        if (ex > sx) {
                            quad(b, sx, y1 + y, ex, y1 + y + 1);
                        }
                    }
                }
            } finally {
                endBatch();
            }
        }
    }

    private static int arcRows(int r) {
        if (r < 0) r = 0;
        if (r >= INSETS.length) r = INSETS.length - 1;
        int rows = 0;
        for (int inset : INSETS[r]) {
            if (inset <= 0) {
                break;
            }
            rows++;
        }
        return rows;
    }

    private static void strip(WorldRenderer b, int x1, int y1, int x2, int y2,
                              int c1, int c2) {
        float a1 = ((c1 >>> 24) & 255) / 255f;
        float r1 = ((c1 >> 16) & 255) / 255f;
        float g1 = ((c1 >> 8) & 255) / 255f;
        float b1 = (c1 & 255) / 255f;
        float a2 = ((c2 >>> 24) & 255) / 255f;
        float r2 = ((c2 >> 16) & 255) / 255f;
        float g2 = ((c2 >> 8) & 255) / 255f;
        float b2 = (c2 & 255) / 255f;
        b.pos(x1, y2, 0).color(r1, g1, b1, a1).endVertex();
        b.pos(x2, y2, 0).color(r2, g2, b2, a2).endVertex();
        b.pos(x2, y1, 0).color(r2, g2, b2, a2).endVertex();
        b.pos(x1, y1, 0).color(r1, g1, b1, a1).endVertex();
    }

    private static int clampRadius(int r, int w, int h) {
        if (r > 6) r = 6;
        int half = Math.min(w, h) / 2;
        if (r > half) r = half;
        return r < 0 ? 0 : r;
    }

    private static void beginBatch(int color) {
        GlStateManager.enableBlend();
        GlStateManager.disableTexture2D();
        GlStateManager.tryBlendFuncSeparate(RealOpenGLEnums.GL_SRC_ALPHA,
                RealOpenGLEnums.GL_ONE_MINUS_SRC_ALPHA, RealOpenGLEnums.GL_ONE,
                RealOpenGLEnums.GL_ZERO);
        GlStateManager.color(((color >> 16) & 255) / 255f,
                ((color >> 8) & 255) / 255f, (color & 255) / 255f,
                ((color >>> 24) & 255) / 255f);
        Tessellator.getInstance().getBuffer().begin(7, DefaultVertexFormats.POSITION);
    }

    private static void endBatch() {
        Tessellator.getInstance().draw();
        GlStateManager.enableTexture2D();
        GlStateManager.disableBlend();
        GlStateManager.color(1f, 1f, 1f, 1f);
    }

    private static void quad(WorldRenderer b, int x1, int y1, int x2, int y2) {
        b.pos(x1, y2, 0.0D).endVertex();
        b.pos(x2, y2, 0.0D).endVertex();
        b.pos(x2, y1, 0.0D).endVertex();
        b.pos(x1, y1, 0.0D).endVertex();
    }
}
