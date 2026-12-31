package dev.dogehax.feature.impl.render;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BlockListSetting;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.ColorSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.util.WorldRenderUtil;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ChunkProviderClient;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class BlockESPFeature extends Feature {

    public static BlockListSetting blocks = new BlockListSetting("Blocks", "diamond_ore");
    public static ColorSetting color = new ColorSetting("Color", 0xFF00FFC8);
    public static BooleanSetting tracers = new BooleanSetting("Tracers", false);
    public static ColorSetting tracerColor = new ColorSetting("TracerColor", 0xFF00FFC8);
    public static DoubleSetting distance = new DoubleSetting("Distance", 128, 32, 256, 8);
    public static DoubleSetting lineWidth = new DoubleSetting("LineWidth", 1.5, 0.5, 4, 0.5);

    static BlockESPFeature instance;

    private final HashMap<Long, ArrayList<Long>> byChunk = new HashMap<>();
    // value 1 means present: no Long boxing for the six neighbour probes per box
    private final dev.dogehax.util.LongIntMap matched = new dev.dogehax.util.LongIntMap(1024);
    private final dev.dogehax.util.LongIntMap scanned = new dev.dogehax.util.LongIntMap(512);
    private int matchedVersion;
    private int cacheVersion = -1;
    private double cacheX, cacheY, cacheZ, cacheDist;
    private boolean cacheTracers;
    // {packed, distSq} pairs reused across ticks so a rebuild allocates nothing
    private final ArrayList<long[]> inRange = new ArrayList<>();
    private final ArrayList<long[]> pairPool = new ArrayList<>();
    private final ArrayList<Long> pending = new ArrayList<>();
    private World lastWorld;
    private int lastListVersion = -1;

    private final List<AxisAlignedBB> renderBoxes = new ArrayList<>();
    private final List<double[]> renderLines = new ArrayList<>();
    private long[] renderPoints = new long[0];
    private int renderPointCount;

    // the caps keep a pathological search (stone, water) from stalling the heap
    private static final int SCANS_PER_TICK = 3;
    private static final int MAX_BOXES = 24576;
    private static final int MAX_TRACER_POINTS = 512;
    private static final int MAX_PER_CHUNK = 2048;
    private static final int MAX_TOTAL = 65536;

    public BlockESPFeature() {
        super("BlockESP", Category.Render, "Highlights the exact blocks you list (1.12 registry names, e.g. diamond_ore mob_spawner)");
        instance = this;
        settings.add(blocks);
        settings.add(color);
        settings.add(distance);
        settings.add(tracers);
        settings.add(tracerColor);
        settings.add(lineWidth);
    }

    private static long pack(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (long) (y & 0xFFF);
    }

    private static int unpackX(long p) {
        long v = (p >> 38) & 0x3FFFFFFL;
        return (int) (v >= 0x2000000L ? v - 0x4000000L : v);
    }

    private static int unpackY(long p) {
        // sign-extend the 12-bit y so y=-1 decodes as -1, not 4095
        return (int) ((p << 52) >> 52);
    }

    private static int unpackZ(long p) {
        long v = (p >> 12) & 0x3FFFFFFL;
        return (int) (v >= 0x2000000L ? v - 0x4000000L : v);
    }

    // called from handleChunkData; the scan is deferred to a later tick so the data is filled in first
    public static void onChunkData(int chunkX, int chunkZ) {
        BlockESPFeature i = instance;
        if (i == null || !i.isEnabled()) return;
        i.requestScan(ChunkPos.asLong(chunkX, chunkZ));
    }

    public static void onChunkUnload(int chunkX, int chunkZ) {
        BlockESPFeature i = instance;
        if (i == null || !i.isEnabled()) return;
        i.dropChunk(ChunkPos.asLong(chunkX, chunkZ));
    }

    // called from invalidateRegionAndSetBlock; oldState is read before the world write
    public static void onBlockChanged(BlockPos pos, IBlockState oldState, IBlockState newState) {
        BlockESPFeature i = instance;
        if (i == null || !i.isEnabled()) return;
        i.blockChanged(pos, oldState, newState);
    }

    public static boolean active() {
        BlockESPFeature i = instance;
        return i != null && i.isEnabled();
    }

    private void blockChanged(BlockPos pos, IBlockState oldState, IBlockState newState) {
        long chunkKey = ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4);
        if (scanned.get(chunkKey, 0) == 0) return;

        Set<Block> wanted = blocks.getBlocks();
        boolean was = oldState != null && wanted.contains(oldState.getBlock());
        boolean now = wanted.contains(newState.getBlock());
        if (was == now) return;

        long packed = pack(pos.getX(), pos.getY(), pos.getZ());
        if (now) {
            if (matched.get(packed, 0) == 0) {
                matched.put(packed, 1);
                byChunk.computeIfAbsent(chunkKey, k -> new ArrayList<>()).add(packed);
                matchedVersion++;
            }
        } else if (matched.remove(packed)) {
            ArrayList<Long> list = byChunk.get(chunkKey);
            if (list != null) list.remove(packed);
            matchedVersion++;
        }
    }

    private void requestScan(long chunkKey) {
        if (!pending.contains(chunkKey)) pending.add(chunkKey);
    }

    private void dropChunk(long chunkKey) {
        scanned.remove(chunkKey);
        pending.remove(chunkKey);
        ArrayList<Long> list = byChunk.remove(chunkKey);
        if (list != null) {
            for (long p : list) matched.remove(p);
            matchedVersion++;
        }
    }

    private void resetAll() {
        byChunk.clear();
        matched.clear();
        scanned.clear();
        pending.clear();
        renderBoxes.clear();
        renderLines.clear();
        renderPointCount = 0;
        matchedVersion++;
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) {
            resetAll();
            lastWorld = null;
            return;
        }

        if (lastWorld != mc.world) {
            resetAll();
            lastWorld = mc.world;
        }
        if (lastListVersion != blocks.version()) {
            resetAll();
            lastListVersion = blocks.version();
        }

        ChunkProviderClient provider = (ChunkProviderClient) mc.world.getChunkProvider();
        double maxDist = distance.getSettingValue();
        int chunkRadius = (int) Math.ceil(maxDist / 16.0);
        int pcx = (int) mc.player.posX >> 4;
        int pcz = (int) mc.player.posZ >> 4;
        if (matched.size() < MAX_TOTAL) {
            for (int cx = pcx - chunkRadius; cx <= pcx + chunkRadius; cx++) {
                for (int cz = pcz - chunkRadius; cz <= pcz + chunkRadius; cz++) {
                    long key = ChunkPos.asLong(cx, cz);
                    if (scanned.get(key, 0) != 0) continue;
                    if (provider.getLoadedChunk(cx, cz) == null) continue;
                    requestScan(key);
                }
            }
        }

        int scans = matched.size() >= MAX_TOTAL ? 0 : SCANS_PER_TICK;
        for (int n = 0; n < scans && !pending.isEmpty(); n++) {
            int best = 0;
            long bestKey = pending.get(0);
            int bx = unpackChunkX(bestKey), bz = unpackChunkZ(bestKey);
            double bestDist = (bx - pcx) * (double) (bx - pcx) + (bz - pcz) * (double) (bz - pcz);
            for (int i = 1; i < pending.size(); i++) {
                long key = pending.get(i);
                int ix = unpackChunkX(key), iz = unpackChunkZ(key);
                double d = (ix - pcx) * (double) (ix - pcx) + (iz - pcz) * (double) (iz - pcz);
                if (d < bestDist) {
                    best = i;
                    bestKey = key;
                    bestDist = d;
                }
            }
            pending.remove(best);
            scanChunk(bestKey, provider);
        }

        rebuildRenderCache(mc, maxDist, pcx, pcz);
    }

    private static int unpackChunkX(long key) {
        return (int) (key & 0xFFFFFFFFL);
    }

    private static int unpackChunkZ(long key) {
        return (int) (key >>> 32);
    }

    private void scanChunk(long chunkKey, ChunkProviderClient provider) {
        int cx = unpackChunkX(chunkKey);
        int cz = unpackChunkZ(chunkKey);

        ArrayList<Long> oldList = byChunk.remove(chunkKey);
        if (oldList != null) {
            for (long p : oldList) matched.remove(p);
        }
        scanned.put(chunkKey, 1);
        matchedVersion++;

        Chunk chunk = provider.getLoadedChunk(cx, cz);
        if (chunk == null || chunk.isEmpty()) return;

        Set<Block> wanted = blocks.getBlocks();
        if (wanted.isEmpty()) return;

        ArrayList<Long> found = null;
        ExtendedBlockStorage[] sections = chunk.getBlockStorageArray();
        outer:
        for (int s = 0; s < sections.length; s++) {
            ExtendedBlockStorage storage = sections[s];
            if (storage == null) continue;
            int baseY = s << 4;
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        IBlockState state = storage.get(x, y, z);
                        if (!wanted.contains(state.getBlock())) continue;
                        if (found == null) found = new ArrayList<>();
                        long packed = pack((cx << 4) + x, baseY + y, (cz << 4) + z);
                        found.add(packed);
                        if (found.size() >= MAX_PER_CHUNK) {
                            break outer;
                        }
                    }
                }
            }
        }

        if (found != null) {
            byChunk.put(chunkKey, found);
            for (long p : found) matched.put(p, 1);
        }
    }

    private void rebuildRenderCache(Minecraft mc, double maxDist, int pcx, int pcz) {
        // nothing the boxes depend on has moved since the last rebuild: keep them
        boolean tracersOn = tracers.getSettingValue();
        double px = mc.player.posX, py = mc.player.posY, pz = mc.player.posZ;
        if (cacheVersion == matchedVersion && cacheDist == maxDist && cacheTracers == tracersOn
                        && cacheX == px && cacheY == py && cacheZ == pz) {
            return;
        }

        renderBoxes.clear();
        renderLines.clear();
        renderPointCount = 0;
        if (matched.size() == 0) {
            markCache(maxDist, tracersOn, px, py, pz);
            return;
        }

        double maxDistSq = maxDist * maxDist;
        // the pool stays in fill order; the list is rebuilt from it every time because a sort permutes the list
        inRange.clear();
        int count = 0;
        for (Map.Entry<Long, ArrayList<Long>> entry : byChunk.entrySet()) {
            for (long p : entry.getValue()) {
                int x = unpackX(p), y = unpackY(p), z = unpackZ(p);
                double dx = x + 0.5 - px, dy = y + 0.5 - py, dz = z + 0.5 - pz;
                double distSq = dx * dx + dy * dy + dz * dz;
                if (distSq > maxDistSq) continue;
                long[] pair;
                if (count < pairPool.size()) {
                    pair = pairPool.get(count);
                } else {
                    pair = new long[2];
                    pairPool.add(pair);
                }
                pair[0] = p;
                pair[1] = Double.doubleToLongBits(distSq);
                inRange.add(pair);
                count++;
            }
        }
        if (count == 0) {
            markCache(maxDist, tracersOn, px, py, pz);
            return;
        }

        boolean sorted = false;
        if (inRange.size() > MAX_BOXES) {
            inRange.sort((a, b) -> Long.compare(a[1], b[1]));
            while (inRange.size() > MAX_BOXES) inRange.remove(inRange.size() - 1);
            sorted = true;
        }

        for (long[] pair : inRange) {
            long p = pair[0];
            int x = unpackX(p), y = unpackY(p), z = unpackZ(p);
            if (isSurrounded(x, y, z)) continue;
            renderBoxes.add(new AxisAlignedBB(x, y, z, x + 1, y + 1, z + 1));
        }

        if (tracersOn) {
            if (!sorted) inRange.sort((a, b) -> Long.compare(a[1], b[1]));
            if (renderPoints.length < MAX_TRACER_POINTS) {
                renderPoints = new long[MAX_TRACER_POINTS];
            }
            for (long[] pair : inRange) {
                if (renderPointCount >= MAX_TRACER_POINTS) break;
                renderPoints[renderPointCount++] = pair[0];
            }
        }
        markCache(maxDist, tracersOn, px, py, pz);
    }

    // called only after a rebuild finished, so a failed rebuild is retried next tick
    private void markCache(double maxDist, boolean tracersOn, double px, double py, double pz) {
        cacheVersion = matchedVersion;
        cacheDist = maxDist;
        cacheTracers = tracersOn;
        cacheX = px;
        cacheY = py;
        cacheZ = pz;
    }

    private boolean isSurrounded(int x, int y, int z) {
        return matched.get(pack(x + 1, y, z), 0) != 0
                && matched.get(pack(x - 1, y, z), 0) != 0
                && matched.get(pack(x, y + 1, z), 0) != 0
                && matched.get(pack(x, y - 1, z), 0) != 0
                && matched.get(pack(x, y, z + 1), 0) != 0
                && matched.get(pack(x, y, z - 1), 0) != 0;
    }

    private static double[] lineScratch;

    @Override
    public void onRender3D(float partialTicks) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) return;
        // stale viewerPos window right after a world load
        if (!dev.dogehax.util.WorldRenderUtil.overlaysReady()) return;

        int argb = color.getSettingValue();
        if (!renderBoxes.isEmpty()) {
            WorldRenderUtil.drawBoxes(renderBoxes, argb, true);
        }

        if (renderPointCount > 0) {
            net.minecraft.entity.Entity view = mc.getRenderViewEntity();
            if (view == null) view = mc.player;
            double cx = view.prevPosX + (view.posX - view.prevPosX) * partialTicks;
            double cy = view.prevPosY + (view.posY - view.prevPosY) * partialTicks + view.getEyeHeight();
            double cz = view.prevPosZ + (view.posZ - view.prevPosZ) * partialTicks;

            if (lineScratch == null || lineScratch.length < renderPointCount * 6) {
                lineScratch = new double[Math.max(16, renderPointCount * 6)];
            }
            for (int i = 0; i < renderPointCount; i++) {
                long p = renderPoints[i];
                int x = unpackX(p), y = unpackY(p), z = unpackZ(p);
                int o = i * 6;
                lineScratch[o] = cx; lineScratch[o + 1] = cy; lineScratch[o + 2] = cz;
                lineScratch[o + 3] = x + 0.5; lineScratch[o + 4] = y + 0.5; lineScratch[o + 5] = z + 0.5;
            }
            WorldRenderUtil.drawLinesFlat(lineScratch, renderPointCount, tracerColor.getSettingValue(), true,
                    lineWidth.getSettingValue().floatValue());
        }
    }

    @Override
    public void onDisable() {
        super.onDisable();
        resetAll();
    }

    @Override
    public void onWorldUnload() {
        lastWorld = null;
    }
}
