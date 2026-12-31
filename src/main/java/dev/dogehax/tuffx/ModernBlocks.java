package dev.dogehax.tuffx;

import dev.dogehax.util.LongIntMap;
import net.lax1dude.eaglercraft.opengl.GlStateManager;
import net.lax1dude.eaglercraft.opengl.RealOpenGLEnums;
import net.lax1dude.eaglercraft.opengl.WorldRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// ViaBlocks: a TuffX server sends modern blockstates for exact positions,
// drawn here over whatever 1.12 substitute ViaVersion picked.
// Frames (all strings are TuffXClient.readUTF):
// INIT_PALETTE        int count, count x UTF state
// NEW_PALETTE_ENTRY   UTF state
// ADD_CHUNK           int groups, groups x (int id, int n, n x long pos)
// ADD_SINGLE          int id (0 = clear), long pos
// welcome             UTF chat json
// pos = (x & 0x3FFFFFF) << 38 | (z & 0x3FFFFFF) << 12 | (y & 0xFFF)
public final class ModernBlocks {

    private static final int MAX_POSITIONS = 24576;
    private static final float INFLATE = 0.002f;
    private static final int DRAW_BUDGET = 8192;
    private static final int[] DRAWN = new int[1]; // blocks drawn this frame, shared by the draw helpers
    private static final int VIEW_DIST_SQ = 216 * 216;
    // buckets reach further than the view so the far edge does not pop while walking
    private static final int BUILD_DIST_SQ = 232 * 232;

    private static final List<String> PALETTE = new ArrayList<>();
    private static final LongIntMap POSITIONS = new LongIntMap(4096);
    private static final LongIntMap CLIENT_POSITIONS = new LongIntMap(256);
    private static final Map<String, Boolean> TEXTURE_OK = new HashMap<>();
    private static final Map<String, FaceSet> FACE_CACHE = new HashMap<>();

    static final int CLIENT_PALETTE_BASE = 0x40000;
    private static final String[] CLIENT_ANCHOR_STATES = {
            "minecraft:respawn_anchor[charges=0]", "minecraft:respawn_anchor[charges=1]",
            "minecraft:respawn_anchor[charges=2]", "minecraft:respawn_anchor[charges=3]",
            "minecraft:respawn_anchor[charges=4]",
    };

    private static final String[] PLANT_HINTS = {
            "grass", "fern", "flower", "sapling", "mushroom", "wheat", "carrots",
            "potatoes", "beetroot", "tulip", "orchid", "daisy", "poppy", "allium",
            "bluet", "cornflower", "lily", "dandelion", "peony", "rose_bush",
            "sunflower", "lilac", "vine", "kelp", "seagrass", "roots", "sprout",
            "azalea", "bush", "crop", "stem_grown", "sugar_cane", "bamboo",
            "dead_bush", "torchflower", "pitcher", "open_eyeblossom"
    };

    private static final class FaceSet {
        final String side, top, bottom;
        FaceSet(String s, String t, String b) { side = s; top = t; bottom = b; }
        boolean unusable() { return side == null && top == null && bottom == null; }
        boolean uniform() { return side != null && side.equals(top) && side.equals(bottom); }
    }

    private static final class Style {
        final FaceSet faces;
        final boolean cross;
        Style(FaceSet faces, boolean cross) { this.faces = faces; this.cross = cross; }
    }

    private static final class Bucket {
        long[] data = new long[96];
        int n;
        void add(int x, int y, int z) {
            if (n + 3 > data.length) {
                long[] bigger = new long[Math.max(data.length * 2, n + 3)];
                System.arraycopy(data, 0, bigger, 0, n);
                data = bigger;
            }
            data[n] = x;
            data[n + 1] = y;
            data[n + 2] = z;
            n += 3;
        }
    }

    private static final HashMap<Integer, Bucket> BUCKETS = new HashMap<>();
    private static final HashMap<String, ResourceLocation> LOCATIONS = new HashMap<>();
    private static Frustum frustum; // created on the first render pass, when GL is ready
    private static final int[] VISIBLE = new int[DRAW_BUDGET];
    private static final HashMap<Integer, Style> STYLES = new HashMap<>();
    private static boolean bucketsDirty = true;
    private static int bucketX = Integer.MIN_VALUE, bucketZ = Integer.MIN_VALUE;

    private ModernBlocks() {}

    static void clearAll() {
        PALETTE.clear();
        POSITIONS.clear();
        CLIENT_POSITIONS.clear();
        TEXTURE_OK.clear();
        FACE_CACHE.clear();
        STYLES.clear();
        BUCKETS.clear();
        bucketsDirty = true;
    }

    public static int positionCount() {
        return POSITIONS.size() + CLIENT_POSITIONS.size();
    }

    public static boolean hasClientData() {
        return !CLIENT_POSITIONS.isEmpty();
    }

    public static void setClientAnchor(BlockPos pos, int charges) {
        if (pos == null) return;
        if (charges < 0) charges = 0;
        if (charges > 4) charges = 4;
        CLIENT_POSITIONS.put(packKey(pos.getX(), pos.getY(), pos.getZ()), charges + 1);
        bucketsDirty = true;
    }

    public static void removeClientAnchor(BlockPos pos) {
        if (pos == null) return;
        if (CLIENT_POSITIONS.remove(packKey(pos.getX(), pos.getY(), pos.getZ()))) bucketsDirty = true;
    }

    public static void clearClientAnchors() {
        if (CLIENT_POSITIONS.isEmpty()) return;
        CLIENT_POSITIONS.clear();
        bucketsDirty = true;
    }

    static void handlePacket(net.minecraft.network.PacketBuffer buf) {
        TuffXClient.tuffServer = true;
        int frames = 0;
        try {
            while (buf.isReadable() && frames < 256) {
                handleFrame(buf);
                frames++;
            }
        } catch (Throwable t) {
            System.err.println("[DogeHax] viablocks frame error (after " + frames + " frames): " + t);
        }
    }

    private static void handleFrame(net.minecraft.network.PacketBuffer buf) throws java.io.IOException {
        String sub = TuffXClient.readUTF(buf);
        if ("INIT_PALETTE".equals(sub)) {
            int count = buf.readInt();
            if (count < 0 || count > 65536) {
                throw new java.io.EOFException("viablocks INIT_PALETTE count out of range: " + count);
            }
            List<String> fresh = new ArrayList<>(Math.min(count, 1024));
            for (int i = 0; i < count; i++) {
                fresh.add(TuffXClient.readUTF(buf));
            }
            PALETTE.clear();
            PALETTE.addAll(fresh);
            STYLES.clear();
            FACE_CACHE.clear();
            TEXTURE_OK.clear();
            BUCKETS.clear();
            bucketsDirty = true;
        } else if ("NEW_PALETTE_ENTRY".equals(sub)) {
            String state = TuffXClient.readUTF(buf);
            if (PALETTE.size() < 65536) PALETTE.add(state);
        } else if ("ADD_CHUNK".equals(sub)) {
            int groups = buf.readInt();
            if (groups < 0 || groups > 4096) {
                throw new java.io.EOFException("viablocks ADD_CHUNK groups out of range: " + groups);
            }
            for (int g = 0; g < groups; g++) {
                int id = buf.readInt();
                int n = buf.readInt();
                if (n < 0 || n > 65536) {
                    throw new java.io.EOFException("viablocks ADD_CHUNK run out of range: " + n);
                }
                for (int i = 0; i < n; i++) {
                    applyPosition(buf.readLong(), id);
                }
            }
            pruneIfNeeded();
        } else if ("ADD_SINGLE".equals(sub)) {
            int id = buf.readInt();
            long packed = buf.readLong();
            applyPosition(packed, id);
            pruneIfNeeded();
        } else if ("welcome".equals(sub)) {
            showWelcome(TuffXClient.readUTF(buf));
        } else {
            throw new java.io.EOFException("unknown viablocks subchannel: " + sub);
        }
    }

    // plugin id 0 clears; real ids are stored 1-based, so +1 can never wrap into "clear"
    private static void applyPosition(long packed, int id) {
        if (id < 0 || id > 65536) return;
        int x = (int) (packed >> 38);
        int z = (int) ((packed << 26) >> 38);
        int y = (int) ((packed << 52) >> 52);
        long key = packKey(x, y, z);
        if (id == 0) {
            if (POSITIONS.remove(key)) bucketsDirty = true;
        } else {
            POSITIONS.put(key, id + 1);
            bucketsDirty = true;
        }
    }

    private static long packKey(int x, int y, int z) {
        return ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | ((long) y & 0xFFFL);
    }

    private static void pruneIfNeeded() {
        if (POSITIONS.size() <= MAX_POSITIONS) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) {
            POSITIONS.clear();
            bucketsDirty = true;
            return;
        }
        int px = (int) mc.player.posX, pz = (int) mc.player.posZ;
        for (int i = POSITIONS.size() - 1; i >= 0 && POSITIONS.size() > MAX_POSITIONS; i--) {
            long v = POSITIONS.keyAt(i);
            int dx = (int) (v >> 38) - px;
            int dz = (int) ((v << 26) >> 38) - pz;
            if (dx * dx + dz * dz > 512 * 512) POSITIONS.removeAt(i);
        }
        // still over: drop the newest entries
        while (POSITIONS.size() > MAX_POSITIONS) POSITIONS.removeAt(POSITIONS.size() - 1);
        bucketsDirty = true;
    }

    private static void showWelcome(String json) {
        try {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.player != null && json != null && !json.isEmpty()) {
                String text = json.replaceAll("\\{.*?:", "").replaceAll("[{}\\[\\]\"]", " ")
                        .replaceAll("text:", " ").trim();
                if (!text.isEmpty()) {
                    mc.player.addChatMessage(
                            new net.minecraft.util.text.TextComponentString("[ViaBlocks] " + text));
                }
            }
        } catch (Throwable ignored) {
        }
    }

    public static String getModernBlockAt(BlockPos pos) {
        int y = pos.getY();
        if (y < -2048 || y > 2047) return null;
        long key = packKey(pos.getX(), y, pos.getZ());
        int client = CLIENT_POSITIONS.get(key, 0);
        if (client >= 1 && client <= CLIENT_ANCHOR_STATES.length) {
            return CLIENT_ANCHOR_STATES[client - 1];
        }
        int idx = POSITIONS.get(key, 0);
        if (idx < 1 || idx - 1 >= PALETTE.size()) return null;
        return PALETTE.get(idx - 1);
    }

    static void render(float partialTicks) {
        if (POSITIONS.isEmpty() && CLIENT_POSITIONS.isEmpty()) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null || mc.player == null) return;
        net.minecraft.client.renderer.entity.RenderManager rm = mc.getRenderManager();
        if (rm == null) return;
        double camX = rm.viewerPosX, camY = rm.viewerPosY, camZ = rm.viewerPosZ;
        int px = (int) mc.player.posX, pz = (int) mc.player.posZ;

        if (bucketsDirty || Math.abs(px - bucketX) > 8 || Math.abs(pz - bucketZ) > 8) {
            rebuildBuckets(px, pz);
        }
        if (BUCKETS.isEmpty()) return;

        if (frustum == null) frustum = new Frustum();
        frustum.setPosition(camX, camY, camZ);
        TextureManager tm = mc.getTextureManager();
        Tessellator tessellator = Tessellator.getInstance();
        WorldRenderer buffer = tessellator.getBuffer();
        int[] drawn = DRAWN;
        drawn[0] = 0;

        GlStateManager.pushMatrix();
        try {
            GlStateManager.enableTexture2D();
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(RealOpenGLEnums.GL_SRC_ALPHA,
                    RealOpenGLEnums.GL_ONE_MINUS_SRC_ALPHA, RealOpenGLEnums.GL_ONE,
                    RealOpenGLEnums.GL_ZERO);
            GlStateManager.enableDepth();
            GlStateManager.enableCull();
            GlStateManager.color(1f, 1f, 1f, 1f);

            for (Map.Entry<Integer, Bucket> entry : BUCKETS.entrySet()) {
                Bucket bucket = entry.getValue();
                if (bucket.n == 0 || drawn[0] >= DRAW_BUDGET) continue;
                Style style = styleFor(entry.getKey());
                if (style == null || style.faces.unusable()) continue;
                try {
                    if (style.cross) {
                        if (!bindTexture(tm, style.faces.side != null ? style.faces.side : style.faces.top)) continue;
                        GlStateManager.disableCull();
                        drawBatch(tessellator, buffer, bucket, frustum, camX, camY, camZ, drawn, true);
                        GlStateManager.enableCull();
                    } else if (style.faces.uniform()) {
                        if (!bindTexture(tm, style.faces.side)) continue;
                        drawBatch(tessellator, buffer, bucket, frustum, camX, camY, camZ, drawn, false);
                    } else {
                        drawFaces(tm, tessellator, buffer, bucket, style.faces, frustum, camX, camY, camZ, drawn);
                    }
                } catch (Throwable t) {
                    System.err.println("[DogeHax] ViaBlocks bucket render error: " + t);
                    try {
                        tessellator.draw();
                    } catch (Throwable ignored) {
                    }
                }
            }
        } catch (Throwable t) {
            System.err.println("[DogeHax] ViaBlocks render error: " + t);
            try {
                tessellator.draw();
            } catch (Throwable ignored) {
            }
        } finally {
            try {
                GlStateManager.disableBlend();
                GlStateManager.enableCull();
                GlStateManager.color(1f, 1f, 1f, 1f);
            } catch (Throwable ignored) {
            }
            GlStateManager.popMatrix();
        }
    }

    private static void rebuildBuckets(int px, int pz) {
        for (Bucket b : BUCKETS.values()) b.n = 0;
        for (int i = 0, n = POSITIONS.size(); i < n; i++) {
            long v = POSITIONS.keyAt(i);
            int x = (int) (v >> 38);
            int z = (int) ((v << 26) >> 38);
            int dx = x - px, dz = z - pz;
            if (dx * dx + dz * dz > BUILD_DIST_SQ) continue;
            bucketFor(POSITIONS.valueAt(i)).add(x, (int) (v << 52 >> 52), z);
        }
        for (int i = 0, n = CLIENT_POSITIONS.size(); i < n; i++) {
            long v = CLIENT_POSITIONS.keyAt(i);
            int x = (int) (v >> 38);
            int z = (int) ((v << 26) >> 38);
            int dx = x - px, dz = z - pz;
            if (dx * dx + dz * dz > BUILD_DIST_SQ) continue;
            bucketFor(CLIENT_PALETTE_BASE + CLIENT_POSITIONS.valueAt(i)).add(x, (int) (v << 52 >> 52), z);
        }
        bucketX = px;
        bucketZ = pz;
        bucketsDirty = false;
    }

    private static Bucket bucketFor(int key) {
        Bucket b = BUCKETS.get(key);
        if (b == null) {
            b = new Bucket();
            BUCKETS.put(key, b);
        }
        return b;
    }

    private static final int FACE_SIDE = 1, FACE_TOP = 2, FACE_BOTTOM = 4;

    private static Style styleFor(int paletteIdx) {
        Style style = STYLES.get(paletteIdx);
        if (style != null) return style;
        String state = stateName(paletteIdx);
        if (state == null) return null;
        FaceSet faces = facesFor(state);
        if (faces.unusable()) return null;
        style = new Style(faces, isPlant(state));
        STYLES.put(paletteIdx, style);
        return style;
    }

    private static String stateName(int paletteIdx) {
        if (paletteIdx > CLIENT_PALETTE_BASE) {
            int i = paletteIdx - CLIENT_PALETTE_BASE - 1;
            return i >= 0 && i < CLIENT_ANCHOR_STATES.length ? CLIENT_ANCHOR_STATES[i] : null;
        }
        return paletteIdx >= 1 && paletteIdx - 1 < PALETTE.size() ? PALETTE.get(paletteIdx - 1) : null;
    }

    private static String baseName(String state) {
        String s = state;
        if (s.startsWith("minecraft:")) s = s.substring(10);
        int cut = s.indexOf('[');
        return cut > 0 ? s.substring(0, cut) : s;
    }

    private static FaceSet facesFor(String state) {
        FaceSet cached = FACE_CACHE.get(state);
        if (cached != null) return cached;
        FaceSet fs;
        if (baseName(state).startsWith("respawn_anchor")) {
            int charges = 0;
            int at = state.indexOf("charges=");
            if (at >= 0) {
                try {
                    charges = Integer.parseInt(state.substring(at + 8).replaceAll("[^0-9].*$", ""));
                } catch (Throwable ignored) {
                }
            }
            if (charges < 0) charges = 0;
            if (charges > 4) charges = 4;
            fs = new FaceSet(
                    stillPath("respawn_anchor_side" + charges),
                    stillPath("respawn_anchor_top"),
                    stillPath("respawn_anchor_bottom"));
            if (fs.unusable()) {
                String plain = stillPath("respawn_anchor");
                fs = new FaceSet(plain, plain, plain);
            }
        } else {
            String base = stillPath(baseName(state));
            String top = stillPath(baseName(state) + "_top");
            String bottom = stillPath(baseName(state) + "_bottom");
            if (top == null) top = base;
            if (bottom == null) bottom = top;
            fs = new FaceSet(base, top, bottom);
        }
        FACE_CACHE.put(state, fs);
        return fs;
    }

    private static String stillPath(String name) {
        String frame = "textures/dogehax/block/" + name + "_frame.png";
        Boolean ok = TEXTURE_OK.get(frame);
        if (ok == null) {
            ok = resourceExists(frame);
            TEXTURE_OK.put(frame, ok);
        }
        if (ok) return frame;
        String plain = "textures/dogehax/block/" + name + ".png";
        ok = TEXTURE_OK.get(plain);
        if (ok == null) {
            ok = resourceExists(plain);
            TEXTURE_OK.put(plain, ok);
        }
        return ok ? plain : null;
    }

    private static boolean resourceExists(String path) {
        try {
            return Minecraft.getMinecraft().getResourceManager()
                    .getResource(new ResourceLocation(path)) != null;
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean bindTexture(TextureManager tm, String path) {
        if (path == null) return false;
        try {
            ResourceLocation loc = LOCATIONS.get(path);
            if (loc == null) {
                loc = new ResourceLocation(path);
                LOCATIONS.put(path, loc);
            }
            tm.bindTexture(loc);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean isPlant(String state) {
        String b = baseName(state);
        for (String h : PLANT_HINTS) {
            if (b.contains(h)) return true;
        }
        return false;
    }

    private static final float SHADE_TOP = 1.0F, SHADE_BOTTOM = 0.5F,
            SHADE_NORTH_SOUTH = 0.8F, SHADE_EAST_WEST = 0.6F;

    private static boolean visible(Frustum frustum, long x, long y, long z) {
        return frustum.isBoxInFrustum(x - INFLATE, y - INFLATE, z - INFLATE,
                x + 1 + INFLATE, y + 1 + INFLATE, z + 1 + INFLATE);
    }

    private static void drawBatch(Tessellator tessellator, WorldRenderer buffer, Bucket bucket,
                                  Frustum frustum, double camX, double camY, double camZ,
                                  int[] drawn, boolean cross) {
        buffer.begin(RealOpenGLEnums.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
        try {
            for (int i = 0; i + 2 < bucket.n; i += 3) {
                if (drawn[0] >= DRAW_BUDGET) break;
                if (!visible(frustum, bucket.data[i], bucket.data[i + 1], bucket.data[i + 2])) continue;
                drawn[0]++;
                if (cross) {
                    emitCross(buffer, (int) bucket.data[i], bucket.data[i + 1], bucket.data[i + 2], camX, camY, camZ);
                } else {
                    emitCubeFaces(buffer, bucket.data[i], bucket.data[i + 1], bucket.data[i + 2],
                            camX, camY, camZ, FACE_SIDE | FACE_TOP | FACE_BOTTOM);
                }
            }
        } finally {
            tessellator.draw();
        }
    }

    // the visible set is collected once; every block in it gets all of its face groups
    private static void drawFaces(TextureManager tm, Tessellator tessellator, WorldRenderer buffer,
                                  Bucket bucket, FaceSet faces, Frustum frustum,
                                  double camX, double camY, double camZ, int[] drawn) {
        int room = DRAW_BUDGET - drawn[0];
        int count = 0;
        for (int i = 0; i + 2 < bucket.n && count < room; i += 3) {
            if (!visible(frustum, bucket.data[i], bucket.data[i + 1], bucket.data[i + 2])) continue;
            VISIBLE[count] = i;
            count++;
        }
        if (count == 0) return;
        drawFaceGroup(tm, tessellator, buffer, bucket, faces.side, FACE_SIDE, camX, camY, camZ, count);
        drawFaceGroup(tm, tessellator, buffer, bucket, faces.top, FACE_TOP, camX, camY, camZ, count);
        drawFaceGroup(tm, tessellator, buffer, bucket, faces.bottom, FACE_BOTTOM, camX, camY, camZ, count);
        drawn[0] += count;
    }

    private static void drawFaceGroup(TextureManager tm, Tessellator tessellator, WorldRenderer buffer,
                                      Bucket bucket, String path, int faceMask,
                                      double camX, double camY, double camZ, int count) {
        if (path == null) return;
        if (!bindTexture(tm, path)) return;
        buffer.begin(RealOpenGLEnums.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
        try {
            for (int v = 0; v < count; v++) {
                int i = VISIBLE[v];
                emitCubeFaces(buffer, bucket.data[i], bucket.data[i + 1], bucket.data[i + 2],
                        camX, camY, camZ, faceMask);
            }
        } finally {
            tessellator.draw();
        }
    }

    // UVs follow vanilla 1.12 per face so textures come out upright and unmirrored from outside
    private static void emitCubeFaces(WorldRenderer buffer, long x, long y, long z,
                                      double camX, double camY, double camZ, int faceMask) {
        double x0 = x - INFLATE, x1 = x + 1 + INFLATE;
        double y0 = y - INFLATE, y1 = y + 1 + INFLATE;
        double z0 = z - INFLATE, z1 = z + 1 + INFLATE;
        double fx0 = x0 - camX, fy0 = y0 - camY, fz0 = z0 - camZ;
        double fx1 = x1 - camX, fy1 = y1 - camY, fz1 = z1 - camZ;

        if ((faceMask & FACE_BOTTOM) != 0) {
            quadUV(buffer, fx0, fy0, fz1, 0, 0,
                    fx1, fy0, fz1, 1, 0,
                    fx1, fy0, fz0, 1, 1,
                    fx0, fy0, fz0, 0, 1, SHADE_BOTTOM);
        }
        if ((faceMask & FACE_TOP) != 0) {
            quadUV(buffer, fx0, fy1, fz0, 0, 0,
                    fx0, fy1, fz1, 0, 1,
                    fx1, fy1, fz1, 1, 1,
                    fx1, fy1, fz0, 1, 0, SHADE_TOP);
        }
        if ((faceMask & FACE_SIDE) != 0) {
            quadUV(buffer, fx0, fy0, fz0, 1, 1,
                    fx0, fy1, fz0, 1, 0,
                    fx1, fy1, fz0, 0, 0,
                    fx1, fy0, fz0, 0, 1, SHADE_NORTH_SOUTH);
            quadUV(buffer, fx0, fy0, fz1, 0, 1,
                    fx1, fy0, fz1, 1, 1,
                    fx1, fy1, fz1, 1, 0,
                    fx0, fy1, fz1, 0, 0, SHADE_NORTH_SOUTH);
            quadUV(buffer, fx0, fy0, fz0, 0, 1,
                    fx0, fy0, fz1, 1, 1,
                    fx0, fy1, fz1, 1, 0,
                    fx0, fy1, fz0, 0, 0, SHADE_EAST_WEST);
            quadUV(buffer, fx1, fy0, fz0, 1, 1,
                    fx1, fy1, fz0, 1, 0,
                    fx1, fy1, fz1, 0, 0,
                    fx1, fy0, fz1, 0, 1, SHADE_EAST_WEST);
        }
    }

    private static void quad(WorldRenderer buffer, double ax, double ay, double az,
                             double bx, double by, double bz,
                             double cx, double cy, double cz,
                             double dx, double dy, double dz, float shade) {
        buffer.pos(ax, ay, az).tex(0, 1).color(shade, shade, shade, 1f).endVertex();
        buffer.pos(bx, by, bz).tex(0, 0).color(shade, shade, shade, 1f).endVertex();
        buffer.pos(cx, cy, cz).tex(1, 0).color(shade, shade, shade, 1f).endVertex();
        buffer.pos(dx, dy, dz).tex(1, 1).color(shade, shade, shade, 1f).endVertex();
    }

    private static void quadUV(WorldRenderer buffer,
                               double ax, double ay, double az, float au, float av,
                               double bx, double by, double bz, float bu, float bv,
                               double cx, double cy, double cz, float cu, float cv,
                               double dx, double dy, double dz, float du, float dv,
                               float shade) {
        buffer.pos(ax, ay, az).tex(au, av).color(shade, shade, shade, 1f).endVertex();
        buffer.pos(bx, by, bz).tex(bu, bv).color(shade, shade, shade, 1f).endVertex();
        buffer.pos(cx, cy, cz).tex(cu, cv).color(shade, shade, shade, 1f).endVertex();
        buffer.pos(dx, dy, dz).tex(du, dv).color(shade, shade, shade, 1f).endVertex();
    }

    // each plane gets a front and a back quad; a single quad shows mirrored from behind
    private static void emitCross(WorldRenderer buffer, long x, long y, long z,
                                  double camX, double camY, double camZ) {
        double cx = x + 0.5 - camX, cy = y - camY, cz = z + 0.5 - camZ;
        double r = 0.45;
        quad(buffer, cx - r, cy, cz - r, cx - r, cy + 1, cz - r, cx + r, cy + 1, cz + r, cx + r, cy, cz + r, SHADE_TOP);
        quad(buffer, cx - r, cy, cz - r, cx + r, cy, cz + r, cx + r, cy + 1, cz + r, cx - r, cy + 1, cz - r, SHADE_TOP);
        quad(buffer, cx - r, cy, cz + r, cx - r, cy + 1, cz + r, cx + r, cy + 1, cz - r, cx + r, cy, cz - r, SHADE_TOP);
        quad(buffer, cx - r, cy, cz + r, cx + r, cy, cz - r, cx + r, cy + 1, cz - r, cx - r, cy + 1, cz + r, SHADE_TOP);
    }
}
