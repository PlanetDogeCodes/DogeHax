package dev.dogehax.tuffx;

import net.lax1dude.eaglercraft.opengl.GlStateManager;
import net.lax1dude.eaglercraft.opengl.RealOpenGLEnums;
import net.lax1dude.eaglercraft.opengl.WorldRenderer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockModelShapes;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// renders the below-zero world with vanilla's baked models (the stored ids are real 1.12 states).
// Meshes are cached per section and rebuilt lazily, REBUILD_BUDGET sections per frame.
public final class BelowZeroRenderer {

    private static final int REBUILD_BUDGET = 2; // sections per frame
    private static final int MAX_MESHES = 2048;  // sections cached (4 x 16x16 chunks worth)
    private static final int MAX_QUADS_PER_SECTION = 4096; // pathological sections degrade, never OOM
    // vanilla FaceBakery.getFaceBrightness order (D,U,N,S,W,E)
    private static final float[] FACE_SHADE = {0.5f, 1.0f, 0.8f, 0.8f, 0.6f, 0.6f};
    private static final EnumFacing[] FACES = {EnumFacing.DOWN, EnumFacing.UP, EnumFacing.NORTH,
                    EnumFacing.SOUTH, EnumFacing.WEST, EnumFacing.EAST};

    private static final class Mesh {
        float[] data; // [x,y,z,u,v,r,g,b] * 4 per quad, SECTION-LOCAL coords
        int quads;
        boolean dirty;
        long lastUsed;
        // section origin, added in double at draw time so the mesh floats stay in 0..16
        int ox, oy, oz;
    }

    private static final Map<Long, Mesh> MESHES = new HashMap<>();
    private static int budgetUsed;

    // singleplayer: honest 1.12 states below y=0 are re-skinned with the 26.4 deepslate sprites
    private static final java.util.HashMap<Integer, String> BELOW_ZERO_ALIASES = new java.util.HashMap<>();

    private static String aliasSprite(int stateId) {
        if (BELOW_ZERO_ALIASES.isEmpty()) {
            // packed 1.12 state id -> atlas sprite (dogehax/item/<name>)
            BELOW_ZERO_ALIASES.put(1, "dogehax/item/deepslate");            // stone
            BELOW_ZERO_ALIASES.put(7, "dogehax/item/bedrock");             // bedrock
            BELOW_ZERO_ALIASES.put(16, "dogehax/item/deepslate_coal_ore"); // coal ore
            BELOW_ZERO_ALIASES.put(15, "dogehax/item/deepslate_iron_ore"); // iron ore
            BELOW_ZERO_ALIASES.put(14, "dogehax/item/deepslate_gold_ore"); // gold ore
            BELOW_ZERO_ALIASES.put(56, "dogehax/item/deepslate_diamond_ore");      // diamond
            BELOW_ZERO_ALIASES.put(73, "dogehax/item/deepslate_redstone_ore");    // redstone
            BELOW_ZERO_ALIASES.put(21, "dogehax/item/deepslate_lapis_ore");        // lapis
            BELOW_ZERO_ALIASES.put(129, "dogehax/item/deepslate_emerald_ore");     // emerald
        }
        return BELOW_ZERO_ALIASES.get(stateId & 4095);
    }

    // only deepslate has its own top sprite; every other aliased block uses the side sprite on all faces
    private static String aliasEndSprite(int stateId) {
        return (stateId & 4095) == 1 ? "dogehax/item/deepslate_top" : null; // stone -> deepslate_top
    }

    // returns false when the sprite is missing, so the caller falls back to the vanilla model
    private static boolean emitAliasedCube(List<float[]> out, int x, int y, int z,
                    String spriteName, String endSpriteName, byte[] light, int lightIdx,
                    Minecraft mc, int baseX, int baseY, int baseZ) {
        TextureMap map = mc.getTextureMapBlocks();
        TextureAtlasSprite sprite;
        TextureAtlasSprite endSprite;
        try {
            sprite = map.getAtlasSprite(spriteName);
            endSprite = endSpriteName != null ? map.getAtlasSprite(endSpriteName) : sprite;
        } catch (Throwable t) {
            return false;
        }
        // getAtlasSprite returns the "missingno" sprite instead of null for unknown names
        if (sprite == null || "missingno".equals(sprite.getIconName())) {
            return false;
        }
        if (endSprite == null || "missingno".equals(endSprite.getIconName())) {
            endSprite = sprite; // broken end sprite: degrade to the side sprite
        }
        float u0 = sprite.getMinU(), u1 = sprite.getMaxU();
        float v0 = sprite.getMinV(), v1 = sprite.getMaxV();
        float eu0 = endSprite.getMinU(), eu1 = endSprite.getMaxU();
        float ev0 = endSprite.getMinV(), ev1 = endSprite.getMaxV();
        float x0 = x, x1 = x + 1, y0 = y, y1 = y + 1, z0 = z, z1 = z + 1;
        int wx = baseX + x, wy = baseY + y, wz = baseZ + z;

        for (int f = 0; f < 6; f++) {
            EnumFacing face = FACES[f];
            IBlockState nb = neighborState(wx + face.getFrontOffsetX(),
                            wy + face.getFrontOffsetY(), wz + face.getFrontOffsetZ());
            if (nb != null && nb.isOpaqueCube()) {
                continue;
            }
            float lv = lightAt(light, lightIdx, x, y, z, face);
            float b = FACE_SHADE[face.getIndex()] * lv;
            boolean end = f == 1 || f == 0; // up / down
            float fu0 = end ? eu0 : u0, fu1 = end ? eu1 : u1;
            float fv0 = end ? ev0 : v0, fv1 = end ? ev1 : v1;
            // corner UVs follow the vanilla cube layout, same as ModernBlocks.emitCubeFaces
            switch (f) {
                case 0: // down: u=+x, v=-z (v=0 at the south edge, like vanilla)
                    face(out, x0, y0, z1, fu0, fv0,
                                x1, y0, z1, fu1, fv0,
                                x1, y0, z0, fu1, fv1,
                                x0, y0, z0, fu0, fv1, b);
                    break;
                case 1: // up: u=+x, v=+z (image top row faces north)
                    face(out, x0, y1, z0, fu0, fv0,
                                x0, y1, z1, fu0, fv1,
                                x1, y1, z1, fu1, fv1,
                                x1, y1, z0, fu1, fv0, b);
                    break;
                case 2: // north: viewed from -z, x0 is screen-right
                    face(out, x0, y0, z0, fu1, fv1,
                                x0, y1, z0, fu1, fv0,
                                x1, y1, z0, fu0, fv0,
                                x1, y0, z0, fu0, fv1, b);
                    break;
                case 3: // south: viewed from +z, x0 is screen-left
                    face(out, x0, y0, z1, fu0, fv1,
                                x1, y0, z1, fu1, fv1,
                                x1, y1, z1, fu1, fv0,
                                x0, y1, z1, fu0, fv0, b);
                    break;
                case 4: // west: viewed from -x, z0 is screen-left
                    face(out, x0, y0, z0, fu0, fv1,
                                x0, y0, z1, fu1, fv1,
                                x0, y1, z1, fu1, fv0,
                                x0, y1, z0, fu0, fv0, b);
                    break;
                default: // east: viewed from +x, z0 is screen-right
                    face(out, x1, y0, z0, fu1, fv1,
                                x1, y1, z0, fu1, fv0,
                                x1, y1, z1, fu0, fv0,
                                x1, y0, z1, fu0, fv1, b);
                    break;
            }
        }
        return true;
    }

    // light of the neighbour cell the face looks into; the block's own light at section borders
    private static float lightAt(byte[] light, int idx, int x, int y, int z, EnumFacing face) {
        if (light == null) {
            return 1f;
        }
        int nx = x + face.getFrontOffsetX();
        int ny = y + face.getFrontOffsetY();
        int nz = z + face.getFrontOffsetZ();
        if (nx >= 0 && nx < 16 && ny >= 0 && ny < 16 && nz >= 0 && nz < 16) {
            return lightValue(light[(ny << 8) | (nz << 4) | nx] & 0xFF);
        }
        return lightValue(light[idx & 4095]);
    }

    // UVs are given per corner: no single pattern fits every face's vertex order
    private static void face(List<float[]> out,
                    float ax, float ay, float az, float au, float av,
                    float bx, float by, float bz, float bu, float bv,
                    float cx2, float cy2, float cz2, float cu, float cv,
                    float dx, float dy, float dz, float du, float dv,
                    float bright) {
        float[] q = new float[32];
        put(q, 0, ax, ay, az, au, av, bright);
        put(q, 1, bx, by, bz, bu, bv, bright);
        put(q, 2, cx2, cy2, cz2, cu, cv, bright);
        put(q, 3, dx, dy, dz, du, dv, bright);
        out.add(q);
    }

    private static void put(float[] q, int v, float x, float y, float z, float u, float vv, float bright) {
        q[v * 8] = x;
        q[v * 8 + 1] = y;
        q[v * 8 + 2] = z;
        q[v * 8 + 3] = u;
        q[v * 8 + 4] = vv;
        q[v * 8 + 5] = bright;
        q[v * 8 + 6] = bright;
        q[v * 8 + 7] = bright;
    }

    private BelowZeroRenderer() {}

    static void clearAll() {
        synchronized (MESHES) {
            MESHES.clear();
        }
    }

    public static void sectionChanged(int cx, int cz, int sy) {
        if (MESHES.isEmpty()) return; // nothing is meshed until the below-zero layer is turned on
        long key = ((long) sy + 4L) << 56 | ((long) (cx & 0xFFFFFF) << 28) | (cz & 0xFFFFFFL);
        synchronized (MESHES) {
            Mesh m = MESHES.get(key);
            if (m != null) m.dirty = true;
        }
    }

    private static Mesh buildMesh(int cx, int cz, int sy) {
        byte[][] lightOut = new byte[1][];
        short[] states = BelowZeroWorld.sectionStates(cx, cz, sy, lightOut);
        if (states == null) return null;
        byte[] light = lightOut[0];

        Minecraft mc = Minecraft.getMinecraft();
        BlockModelShapes shapes = mc.getBlockRendererDispatcher().getBlockModelShapes();

        List<float[]> quads = new ArrayList<>(256);
        int baseX = cx << 4, baseY = sy << 4, baseZ = cz << 4;

        for (int y = 0; y < 16; y++) {
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    int idx = (y << 8) | (z << 4) | x;
                    int stateId = states[idx] & 0xFFFF;
                    if (stateId == 0) continue; // air
                    if (Block.getBlockById(stateId & 4095) == null) continue; // hostile id: skip, never throw
                    IBlockState state = Block.getStateById(stateId);
                    if (state == null) continue;
                    Block block = state.getBlock();
                    if (state.getMaterial() == net.minecraft.block.material.Material.AIR) continue;

                    String alias = aliasSprite(stateId);
                    if (alias != null && emitAliasedCube(quads, x, y, z, alias,
                                    aliasEndSprite(stateId), light, idx, mc, baseX, baseY, baseZ)) {
                        continue;
                    }

                    float lightVal = 1f;
                    if (light != null) lightVal = lightValue(light[idx & 4095]);
                    boolean opaque = state.isOpaqueCube();

                    for (int f = 0; f < 7; f++) {
                        EnumFacing face = f < 6 ? FACES[f] : null;
                        List<BakedQuad> modelQuads = null;
                        try {
                            modelQuads = shapes.getModelForState(state).getQuads(state, face, 0L);
                        } catch (Throwable ignored) {
                        }
                        if (modelQuads == null || modelQuads.isEmpty()) continue;
                        if (face != null && opaque) {
                            int nx = baseX + x + face.getFrontOffsetX();
                            int ny = baseY + y + face.getFrontOffsetY();
                            int nz = baseZ + z + face.getFrontOffsetZ();
                            IBlockState nb = neighborState(nx, ny, nz);
                            if (nb != null && nb.isOpaqueCube()) continue;
                        }
                        float shade = face == null ? 1f : FACE_SHADE[face.getIndex()];
                        float lv = lightVal;
                        if (face != null && light != null) {
                            // neighbour light, like vanilla
                            int nx = x + face.getFrontOffsetX();
                            int ny = y + face.getFrontOffsetY();
                            int nz = z + face.getFrontOffsetZ();
                            if (nx >= 0 && nx < 16 && ny >= 0 && ny < 16 && nz >= 0 && nz < 16) {
                                int li = light[(ny << 8) | (nz << 4) | nx] & 0xFF;
                                lv = lightValue(li);
                            }
                        }
                        for (BakedQuad q : modelQuads) {
                            emitQuad(quads, q, x, y, z, shade * lv, block, state);
                        }
                    }
                }
            }
        }

        Mesh mesh = new Mesh();
        mesh.ox = baseX;
        mesh.oy = baseY;
        mesh.oz = baseZ;
        if (quads.size() > MAX_QUADS_PER_SECTION) {
            quads.subList(MAX_QUADS_PER_SECTION, quads.size()).clear();
        }
        mesh.quads = quads.size();
        mesh.dirty = false;
        mesh.lastUsed = System.currentTimeMillis();
        if (mesh.quads == 0) {
            mesh.data = null;
            return mesh; // empty section: draw nothing, skip on later frames
        }
        float[] data = new float[mesh.quads * 32];
        int o = 0;
        for (float[] q : quads) {
            System.arraycopy(q, 0, data, o, 32);
            o += 32;
        }
        mesh.data = data;
        return mesh;
    }

    private static float lightValue(int packed) {
        int sky = (packed >> 4) & 0xF;
        int block = packed & 0xF;
        int l = Math.max(sky, block);
        return 0.15f + 0.85f * (l / 15f);
    }

    private static IBlockState neighborState(int wx, int wy, int wz) {
        if (wy < 0) {
            return BelowZeroWorld.getBlockState(new BlockPos(wx, wy, wz));
        }
        try {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.world != null) return mc.world.getBlockState(new BlockPos(wx, wy, wz));
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void emitQuad(List<float[]> out, BakedQuad quad, int lx, int ly, int lz,
                                  float brightness, Block block, IBlockState state) {
        TextureAtlasSprite sprite = quad.getSprite();
        if (sprite == null) return;
        int[] vd = quad.getVertexData();
        float[] verts = new float[32];
        boolean tinted = quad.hasTintIndex();
        float tr = 1f, tg = 1f, tb = 1f;
        if (tinted) {
            // tinted quads (grass, leaves) take the block color resolver, plain white otherwise
            try {
                int c = Minecraft.getMinecraft().getBlockColors().colorMultiplier(state, null, null, 0);
                if (c != -1) {
                    tr = (c >> 16 & 255) / 255f;
                    tg = (c >> 8 & 255) / 255f;
                    tb = (c & 255) / 255f;
                }
            } catch (Throwable ignored) {
            }
        }
        for (int v = 0; v < 4; v++) {
            int k = v * 7;
            verts[v * 8] = Float.intBitsToFloat(vd[k]) + lx;
            verts[v * 8 + 1] = Float.intBitsToFloat(vd[k + 1]) + ly;
            verts[v * 8 + 2] = Float.intBitsToFloat(vd[k + 2]) + lz;
            verts[v * 8 + 3] = Float.intBitsToFloat(vd[k + 4]); // u (atlas space)
            verts[v * 8 + 4] = Float.intBitsToFloat(vd[k + 5]); // v (atlas space)
            verts[v * 8 + 5] = brightness * tr;
            verts[v * 8 + 6] = brightness * tg;
            verts[v * 8 + 7] = brightness * tb;
        }
        out.add(verts);
    }

    static void render(float partialTicks) {
        if (!TuffXClient.y0Enabled) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null || mc.player == null) return;

        net.minecraft.client.renderer.entity.RenderManager rm = mc.getRenderManager();
        if (rm == null) return;
        double camX = rm.viewerPosX;
        double camY = rm.viewerPosY;
        double camZ = rm.viewerPosZ;

        int viewDistBlocks = Math.max(4, mc.gameSettings.renderDistanceChunks * 16);
        int camChunkX = (int) Math.floor(camX) >> 4;
        int camChunkZ = (int) Math.floor(camZ) >> 4;
        int chunkRange = viewDistBlocks / 16;

        budgetUsed = 0;

        GlStateManager.pushMatrix();
        try {
            mc.getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
            GlStateManager.enableTexture2D();
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(RealOpenGLEnums.GL_SRC_ALPHA,
                    RealOpenGLEnums.GL_ONE_MINUS_SRC_ALPHA, RealOpenGLEnums.GL_ONE,
                    RealOpenGLEnums.GL_ZERO);
            GlStateManager.shadeModel(RealOpenGLEnums.GL_SMOOTH);
            GlStateManager.disableCull(); // some models have intentional backfaces
            GlStateManager.depthMask(true);
            GlStateManager.enableDepth();

            Tessellator tessellator = Tessellator.getInstance();
            WorldRenderer buffer = tessellator.getBuffer();
            buffer.begin(RealOpenGLEnums.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);

            int emitted = 0;
            boolean capped = false;
            // top layer first, so the quad cap drops the deepest, farthest sections
            for (int sy = -1; sy >= -4 && !capped; sy--) {
                for (int r = 0; r <= chunkRange && !capped; r++) {
                    for (int dx = -r; dx <= r && !capped; dx++) {
                        for (int dz = -r; dz <= r && !capped; dz++) {
                            if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                            int cx = camChunkX + dx, cz = camChunkZ + dz;
                            if (!BelowZeroWorld.hasSection(cx, cz, sy)) continue;
                            Mesh mesh = obtainMesh(cx, cz, sy);
                            if (mesh == null || mesh.data == null) continue;

                            for (int q = 0; q < mesh.quads; q++) {
                                int o = q * 32;
                                for (int v = 0; v < 4; v++) {
                                    int vo = o + v * 8;
                                    // (origin - camera) in double first, then the local float
                                    buffer.pos((mesh.ox - camX) + mesh.data[vo],
                                            (mesh.oy - camY) + mesh.data[vo + 1],
                                            (mesh.oz - camZ) + mesh.data[vo + 2]);
                                    buffer.tex(mesh.data[vo + 3], mesh.data[vo + 4]);
                                    buffer.color(mesh.data[vo + 5], mesh.data[vo + 6], mesh.data[vo + 7], 1f);
                                    buffer.endVertex();
                                }
                                if (++emitted > 32768) { // hard cap: stop ALL loops
                                    capped = true;
                                    break;
                                }
                            }
                            mesh.lastUsed = System.currentTimeMillis();
                        }
                    }
                }
            }
            // always draw, even with zero quads: an unmatched begin() breaks the shared Tessellator
            tessellator.draw();

        } catch (Throwable t) {
            System.err.println("[DogeHax] below-zero render error: " + t);
            try {
                Tessellator.getInstance().draw();
            } catch (Throwable ignored) {
            }
        } finally {
            try {
                GlStateManager.enableCull();
                GlStateManager.shadeModel(RealOpenGLEnums.GL_FLAT);
                GlStateManager.disableBlend();
                GlStateManager.color(1f, 1f, 1f, 1f);
            } catch (Throwable ignored) {
            }
            GlStateManager.popMatrix();
        }
    }

    private static Mesh obtainMesh(int cx, int cz, int sy) {
        long key = ((long) sy + 4L) << 56 | ((long) (cx & 0xFFFFFF) << 28) | (cz & 0xFFFFFFL);
        synchronized (MESHES) {
            Mesh m = MESHES.get(key);
            if (m != null && !m.dirty) {
                return m.quads == 0 ? null : m; // cached: nothing or ready
            }
            if (m != null && budgetUsed >= REBUILD_BUDGET) {
                // stale but over budget: draw the old geometry instead of blinking out
                return m.data == null ? null : m;
            }
            if (budgetUsed >= REBUILD_BUDGET) {
                return null;
            }
            budgetUsed++;
        }
        Mesh fresh = buildMesh(cx, cz, sy);
        if (fresh == null) return null;
        synchronized (MESHES) {
            if (MESHES.size() > MAX_MESHES) {
                // LRU eviction: stale or empty meshes first, then the oldest
                long cutoff = System.currentTimeMillis() - 5000;
                MESHES.entrySet().removeIf(e -> e.getValue().lastUsed < cutoff || e.getValue().quads == 0);
                if (MESHES.size() > MAX_MESHES) {
                    MESHES.entrySet().stream()
                            .sorted((x, y) -> Long.compare(x.getValue().lastUsed, y.getValue().lastUsed))
                            .limit(MESHES.size() - MAX_MESHES)
                            .forEach(e -> MESHES.remove(e.getKey()));
                }
            }
            MESHES.put(key, fresh);
        }
        return fresh.quads == 0 ? null : fresh;
    }
}
