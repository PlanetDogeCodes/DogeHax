package dev.dogehax.tuffx;

import net.minecraft.block.state.IBlockState;
import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.math.BlockPos;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

// client store for the world below y=0 (TuffX eagler:below_y0), read by the collision and render hooks.
// Payloads (TuffXPlus plugin):
//  chunk_data       int chunkX, int chunkZ, int sectionY (-4..-1), then 12288 bytes = 4096 x
//                   (short (meta<<12)|(id&0xFFF) big endian, byte light sky<<4|block), index ((y<<8)|(z<<4)|x)*3
//  block_update     int x, int y, int z, short (meta<<12)|(id&0xFFF): already the 1.12 state id, stored as-is
//  lighting_update  int chunkX, int chunkZ, int sectionY, then 4096 light bytes indexed y*256+z*16+x, each sky<<4|block
public final class BelowZeroWorld {

    private static final int SECTIONS = 4; // world y -64..-1

    static final class BelowChunk {
        final short[][] states = new short[SECTIONS][];
        final byte[][] light = new byte[SECTIONS][];
    }

    private static final Map<Long, BelowChunk> CHUNKS = new HashMap<>();
    private static int totalSections;

    private BelowZeroWorld() {}

    static long key(int cx, int cz) {
        return ((long) (cx & 0x3FFFFFF) << 38) | ((long) (cz & 0x3FFFFFF) << 12);
    }

    public static void clearAll() {
        synchronized (CHUNKS) {
            CHUNKS.clear();
            totalSections = 0;
        }
    }

    public static int loadedSectionCount() {
        return totalSections;
    }

    public static boolean isEmpty() {
        return totalSections == 0;
    }

    static void applyChunkData(PacketBuffer buf) throws IOException {
        int cx = buf.readInt();
        int cz = buf.readInt();
        int sy = buf.readInt(); // section y, -4..-1
        if (sy < -SECTIONS || sy > -1) return;
        if (buf.readableBytes() < 12288) return;
        byte[] raw0 = new byte[12288];
        buf.readBytes(raw0);

        short[] states = new short[4096];
        byte[] light = new byte[4096];
        for (int i = 0; i < 4096; i++) {
            int o = i * 3;
            // (meta<<12)|id is already the 1.12 state id: stored verbatim
            states[i] = (short) (((raw0[o] & 0xFF) << 8) | (raw0[o + 1] & 0xFF));
            light[i] = raw0[o + 2];
        }
        synchronized (CHUNKS) {
            evictFarChunks(cx, cz);
            BelowChunk c = CHUNKS.computeIfAbsent(key(cx, cz), k -> new BelowChunk());
            int idx = sy + SECTIONS;
            if (c.states[idx] == null) totalSections++;
            c.states[idx] = states;
            c.light[idx] = light;
        }
        BelowZeroRenderer.sectionChanged(cx, cz, sy);
    }

    static void applyBlockUpdate(PacketBuffer buf) throws IOException {
        int x = buf.readInt();
        int y = buf.readInt();
        int z = buf.readInt();
        if (buf.readableBytes() < 2) return;
        int stateId = buf.readUnsignedShort(); // (meta << 12) | id = the 1.12 state id, verbatim
        if (y >= 0 || y < -64) return;
        int cx = x >> 4, cz = z >> 4;
        int sy = y >> 4; // -4..-1
        synchronized (CHUNKS) {
            BelowChunk c = CHUNKS.get(key(cx, cz));
            if (c == null) return;
            short[] arr = c.states[sy + SECTIONS];
            if (arr == null) return;
            arr[((y & 15) << 8) | ((z & 15) << 4) | (x & 15)] = (short) stateId;
        }
        BelowZeroRenderer.sectionChanged(cx, cz, sy);
        if (y == -1) {
            // the y=0 block above culled against this one: re-mesh it or a hole shows
            try {
                net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
                if (mc != null && mc.world != null) {
                    mc.world.markBlockRangeForRenderUpdate(x, 0, z, x, 0, z);
                }
            } catch (Throwable ignored) {
            }
        }
    }

    static void applyLightingUpdate(PacketBuffer buf) throws IOException {
        int cx = buf.readInt();
        int cz = buf.readInt();
        int sy = buf.readInt(); // section y, -4..-1
        if (sy < -SECTIONS || sy > -1) return;
        if (buf.readableBytes() < 4096) return;
        byte[] light = new byte[4096];
        buf.readBytes(light);
        synchronized (CHUNKS) {
            BelowChunk c = CHUNKS.get(key(cx, cz));
            if (c == null || c.states[sy + SECTIONS] == null) return;
            c.light[sy + SECTIONS] = light;
        }
        BelowZeroRenderer.sectionChanged(cx, cz, sy);
    }

    // keeps the store near the player; 2048 chunks of 4 sections is already ~100 MB
    private static void evictFarChunks(int cx, int cz) {
        int anchorX = cx, anchorZ = cz; // default anchor: the applied chunk
        try {
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
            if (mc != null && mc.player != null && mc.world != null) {
                anchorX = mc.player.chunkCoordX;
                anchorZ = mc.player.chunkCoordZ;
            }
        } catch (Throwable ignored) {
        }
        final int ax = anchorX;
        final int az = anchorZ;
        if (CHUNKS.size() <= 2048 && Math.abs(ax - cx) <= 32 && Math.abs(az - cz) <= 32) return;
        int margin = 32; // chunks beyond this from the anchor are gone
        CHUNKS.entrySet().removeIf(e -> {
            long k = e.getKey();
            int dx = (int) (k >> 38) - ax;
            int dz = (int) ((k << 26) >> 38) - az;
            return dx > margin || dx < -margin || dz < -margin || dz > margin;
        });
        // hard trim: far chunks only, so the cap is soft when everything is near
        while (CHUNKS.size() > 2048) {
            java.util.Iterator<Map.Entry<Long, BelowChunk>> hard = CHUNKS.entrySet().iterator();
            int removed = 0;
            while (hard.hasNext() && CHUNKS.size() > 2048) {
                Map.Entry<Long, BelowChunk> e = hard.next();
                long k = e.getKey();
                int dx = (int) (k >> 38) - ax;
                int dz = (int) ((k << 26) >> 38) - az;
                if (dx > margin || dx < -margin || dz < -margin || dz > margin) {
                    hard.remove();
                    removed++;
                }
            }
            if (removed == 0) {
                break; // all near: soft cap
            }
        }
        // the section counter must follow evictions
        int recount = 0;
        for (BelowChunk c : CHUNKS.values()) {
            for (int i = 0; i < SECTIONS; i++) {
                if (c.states[i] != null) {
                    recount++;
                }
            }
        }
        totalSections = recount;
    }

    // packed 1.12 state id, or -1
    private static int packedState(int x, int y, int z) {
        if (y >= 0 || y < -64) return -1;
        BelowChunk c;
        synchronized (CHUNKS) {
            c = CHUNKS.get(key(x >> 4, z >> 4));
            if (c == null) return -1;
            short[] arr = c.states[(y >> 4) + SECTIONS];
            if (arr == null) return -1;
            return arr[((y & 15) << 8) | ((z & 15) << 4) | (x & 15)] & 0xFFFF;
        }
    }

    public static IBlockState getBlockState(BlockPos pos) {
        int packed = packedState(pos.getX(), pos.getY(), pos.getZ());
        if (packed < 0) return null;
        if (Block.getBlockById(packed & 4095) == null) return null; // unregistered id: not a crash
        IBlockState s = Block.getStateById(packed);
        return s == null ? null : s;
    }

    public static IBlockState getBlockStateOrAir(BlockPos pos) {
        IBlockState s = getBlockState(pos);
        return s == null ? Blocks.AIR.getDefaultState() : s;
    }

    // sky<<4|block, or -1 when unknown
    public static int getLight(int x, int y, int z) {
        if (y >= 0 || y < -64) return -1;
        BelowChunk c;
        synchronized (CHUNKS) {
            c = CHUNKS.get(key(x >> 4, z >> 4));
            if (c == null) return -1;
            int i = (y >> 4) + SECTIONS;
            if (c.light[i] == null) return -1;
            return c.light[i][((y & 15) << 8) | ((z & 15) << 4) | (x & 15)] & 0xFF;
        }
    }

    public static void setBlockStateDirect(BlockPos pos, int packedStateId) {
        int y = pos.getY();
        if (y >= 0 || y < -64) return;
        synchronized (CHUNKS) {
            BelowChunk c = CHUNKS.get(key(pos.getX() >> 4, pos.getZ() >> 4));
            if (c == null) return;
            short[] arr = c.states[(y >> 4) + SECTIONS];
            if (arr == null) return;
            arr[((y & 15) << 8) | ((pos.getZ() & 15) << 4) | (pos.getX() & 15)] = (short) packedStateId;
        }
        BelowZeroRenderer.sectionChanged(pos.getX() >> 4, pos.getZ() >> 4, y >> 4);
        if (y == -1) {
            // the y=0 block above culled against this one: re-mesh it or a hole shows
            try {
                net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
                if (mc != null && mc.world != null) {
                    mc.world.markBlockRangeForRenderUpdate(pos.getX(), 0, pos.getZ(), pos.getX(), 0, pos.getZ());
                }
            } catch (Throwable ignored) {
            }
        }
    }

    public static boolean hasSection(int cx, int cz, int sy) {
        if (sy < -SECTIONS || sy > -1) return false;
        synchronized (CHUNKS) {
            BelowChunk c = CHUNKS.get(key(cx, cz));
            return c != null && c.states[sy + SECTIONS] != null;
        }
    }

    // raw arrays for the renderer; callers must not mutate them
    static short[] sectionStates(int cx, int cz, int sy, byte[][] lightOut) {
        if (sy < -SECTIONS || sy > -1) return null;
        synchronized (CHUNKS) {
            BelowChunk c = CHUNKS.get(key(cx, cz));
            if (c == null) return null;
            int i = sy + SECTIONS;
            if (lightOut != null && lightOut.length > 0) lightOut[0] = c.light[i];
            return c.states[i];
        }
    }
}
