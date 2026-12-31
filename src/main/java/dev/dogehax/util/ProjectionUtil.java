package dev.dogehax.util;

import net.lax1dude.eaglercraft.opengl.EaglercraftGPU;
import net.lax1dude.eaglercraft.opengl.GlStateManager;
import net.lax1dude.eaglercraft.opengl.RealOpenGLEnums;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.entity.Entity;

public abstract class ProjectionUtil {

    private static final float[] MODELVIEW = new float[16];
    private static final float[] PROJECTION = new float[16];
    private static final int[] VIEWPORT = new int[4];
    private static boolean captured;
    private static int guiScale = 1;
    private static float lastPartialTicks;
    private static int scaleW = -1, scaleH = -1, scaleSetting = -2;
    private static int scaleCachedW = -1, scaleCachedH = -1;
    private static boolean scaleUnicode;

    public static void beginFrame(float partialTicks) {
        lastPartialTicks = partialTicks;
        GlStateManager.getFloat(RealOpenGLEnums.GL_MODELVIEW_MATRIX, MODELVIEW);
        GlStateManager.getFloat(RealOpenGLEnums.GL_PROJECTION_MATRIX, PROJECTION);
        EaglercraftGPU.glGetInteger(RealOpenGLEnums.GL_VIEWPORT, VIEWPORT);
        try {
            Minecraft mc = Minecraft.getMinecraft();
            int wantScale = mc == null || mc.gameSettings == null ? -1 : mc.gameSettings.guiScale;
            boolean wantUnicode = mc == null ? false : mc.isUnicode();
            if (mc == null || mc.displayWidth != scaleW || mc.displayHeight != scaleH
                            || wantScale != scaleSetting || wantUnicode != scaleUnicode) {
                scaleW = mc != null ? mc.displayWidth : -1;
                scaleH = mc != null ? mc.displayHeight : -1;
                scaleSetting = wantScale;
                scaleUnicode = wantUnicode;
                ScaledResolution sr = new ScaledResolution(mc);
                guiScale = Math.max(1, sr.getScaleFactor());
                scaleCachedW = sr.getScaledWidth();
                scaleCachedH = sr.getScaledHeight();
            }
        } catch (Throwable ignored) {
            guiScale = 1;
        }
        captured = true;
    }

    public static int scaledWidth() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null) return 0;
        if (scaleCachedW < 0 && mc.displayWidth > 0) {
            try {
                ScaledResolution sr = new ScaledResolution(mc);
                scaleCachedW = sr.getScaledWidth();
                scaleCachedH = sr.getScaledHeight();
            } catch (Throwable ignored) {
                return 0;
            }
        }
        return scaleCachedW;
    }

    public static int scaledHeight() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null) return 0;
        if (scaleCachedH < 0 && mc.displayWidth > 0) {
            try {
                ScaledResolution sr = new ScaledResolution(mc);
                scaleCachedW = sr.getScaledWidth();
                scaleCachedH = sr.getScaledHeight();
            } catch (Throwable ignored) {
                return 0;
            }
        }
        return scaleCachedH;
    }

    public static boolean ready() {
        return captured;
    }

    public static float partialTicks() {
        return lastPartialTicks;
    }

    // out = {x, y, visible} in GUI units; visible = in front of the camera and inside the viewport
    public static boolean projectWorldToScreen(double wx, double wy, double wz, float[] out) {
        if (!captured || out == null || out.length < 3) return false;

        double cx = WorldRenderUtil.cameraX();
        double cy = WorldRenderUtil.cameraY();
        double cz = WorldRenderUtil.cameraZ();
        double vx = wx - cx, vy = wy - cy, vz = wz - cz;

        // MODELVIEW is rotation-only here; column-major: result[r] = sum_c m[c*4+r] * v[c]
        double ex = MODELVIEW[0] * vx + MODELVIEW[4] * vy + MODELVIEW[8] * vz + MODELVIEW[12];
        double ey = MODELVIEW[1] * vx + MODELVIEW[5] * vy + MODELVIEW[9] * vz + MODELVIEW[13];
        double ez = MODELVIEW[2] * vx + MODELVIEW[6] * vy + MODELVIEW[10] * vz + MODELVIEW[14];
        double ew = MODELVIEW[3] * vx + MODELVIEW[7] * vy + MODELVIEW[11] * vz + MODELVIEW[15];

        double cxp = PROJECTION[0] * ex + PROJECTION[4] * ey + PROJECTION[8] * ez + PROJECTION[12] * ew;
        double cyp = PROJECTION[1] * ex + PROJECTION[5] * ey + PROJECTION[9] * ez + PROJECTION[13] * ew;
        double czp = PROJECTION[2] * ex + PROJECTION[6] * ey + PROJECTION[10] * ez + PROJECTION[14] * ew;
        double cwp = PROJECTION[3] * ex + PROJECTION[7] * ey + PROJECTION[11] * ez + PROJECTION[15] * ew;

        if (Math.abs(cwp) < 1.0E-6) return false;

        // dividing by negative w mirrors x/y: undo it so the direction still points at the entity
        boolean behind = cwp < 0.0;
        double inv = 1.0 / cwp;
        double ndcX = cxp * inv * (behind ? -1.0 : 1.0);
        double ndcY = cyp * inv * (behind ? -1.0 : 1.0);

        double px = (ndcX * 0.5 + 0.5) * VIEWPORT[2] + VIEWPORT[0];
        double py = (1.0 - (ndcY * 0.5 + 0.5)) * VIEWPORT[3] + VIEWPORT[1];

        out[0] = (float) (px / guiScale);
        out[1] = (float) (py / guiScale);
        out[2] = (!behind
                && px >= VIEWPORT[0] && px < VIEWPORT[0] + VIEWPORT[2]
                && py >= VIEWPORT[1] && py < VIEWPORT[1] + VIEWPORT[3]) ? 1f : 0f;
        return true;
    }

    // own unproject: the platform gluUnProject multiplies the matrices in the wrong order and projectViewFromEntity double-adds the eye height
    public static Vec3dCenter crosshairPoint() {
        if (!captured) return null;
        try {
            net.lax1dude.eaglercraft.vector.Matrix4f m = new net.lax1dude.eaglercraft.vector.Matrix4f();
            m.load(MODELVIEW);
            net.lax1dude.eaglercraft.vector.Matrix4f p = new net.lax1dude.eaglercraft.vector.Matrix4f();
            p.load(PROJECTION);
            net.lax1dude.eaglercraft.vector.Matrix4f pm = new net.lax1dude.eaglercraft.vector.Matrix4f();
            net.lax1dude.eaglercraft.vector.Matrix4f.mul(p, m, pm);
            net.lax1dude.eaglercraft.vector.Matrix4f inv = new net.lax1dude.eaglercraft.vector.Matrix4f();
            if (net.lax1dude.eaglercraft.vector.Matrix4f.invert(pm, inv) == null) return null;
            net.lax1dude.eaglercraft.vector.Vector4f ndc =
                    new net.lax1dude.eaglercraft.vector.Vector4f(0f, 0f, 0f, 1f);
            net.lax1dude.eaglercraft.vector.Vector4f out =
                    new net.lax1dude.eaglercraft.vector.Vector4f();
            net.lax1dude.eaglercraft.vector.Matrix4f.transform(inv, ndc, out);
            if (Math.abs(out.w) < 1.0E-6) return null;
            return new Vec3dCenter(
                    WorldRenderUtil.cameraX() + out.x / out.w,
                    WorldRenderUtil.cameraY() + out.y / out.w,
                    WorldRenderUtil.cameraZ() + out.z / out.w);
        } catch (Throwable t) {
            return null;
        }
    }

    public static final class Vec3dCenter {
        public final double x, y, z;
        Vec3dCenter(double x, double y, double z) { this.x = x; this.y = y; this.z = z; }
    }
}
