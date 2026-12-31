package dev.dogehax.tuffx;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

import net.lax1dude.eaglercraft.EaglercraftRandom;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.server.SPacketCustomPayload;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

// the singleplayer below-zero world: generated and stored on the integrated-server worker, streamed to
// the client in the TuffX eagler:below_y0 format. Generation is seeded only from the world seed and the
// chunk coords, so a chunk without a saved below-zero tag regenerates identically every time.
public final class BelowZeroGen {

    private static final int SECTIONS = 4; // world y -64..-1
    private static final int MAX_CHUNKS = 2048; // store cap (same as client)

    // chunkKey -> 4 sections of 4096 packed 1.12 state ids (null section = absent)
    private static final Map<Long, short[][]> CHUNKS = new HashMap<>();
    private static volatile boolean active;

    private BelowZeroGen() {}

    private static volatile World worldRef;

    // title-screen export has no world: generate() would fall back to seed 0 without this
    private static volatile Long exportSeed;

    public static void setExportSeed(long seed) {
        exportSeed = seed;
    }

    static void setWorld(World world) {
        worldRef = world;
    }

    // no dimension bits: the layer is overworld-only, and they would overlap cx
    static long key(int cx, int cz) {
        return ((long) (cx & 0x3FFFFFF)) << 38 | ((long) (cz & 0x3FFFFFF) << 12);
    }

    public static void clearAll() {
        synchronized (CHUNKS) {
            CHUNKS.clear();
        }
        active = false;
        // do not keep the old WorldServer alive through the reference
        worldRef = null;
    }

    public static boolean isActive() {
        return active && !CHUNKS.isEmpty();
    }

    public static void ensureChunk(World world, int cx, int cz) {
        if (world == null || world.provider.getDimensionType().getId() != 0) {
            return;
        }
        setWorld(world);
        ensureOverworldChunk(cx, cz);
    }

    private static void ensureOverworldChunk(int cx, int cz) {
        synchronized (CHUNKS) {
            if (CHUNKS.containsKey(key(cx, cz))) {
                return;
            }
        }
        short[][] sections = generate(worldRef, cx, cz);
        synchronized (CHUNKS) {
            if (CHUNKS.size() > MAX_CHUNKS) {
                prune(cx, cz);
            }
            CHUNKS.put(key(cx, cz), sections);
            active = true;
        }
    }

    public static IBlockState getBlockState(BlockPos pos) {
        int y = pos.getY();
        if (y >= 0 || y < -64) {
            return null;
        }
        synchronized (CHUNKS) {
            short[][] c = CHUNKS.get(key(pos.getX() >> 4, pos.getZ() >> 4));
            if (c == null) {
                return null;
            }
            short[] arr = c[(y >> 4) + SECTIONS];
            if (arr == null) {
                return null;
            }
            int packed = arr[((y & 15) << 8) | ((pos.getZ() & 15) << 4) | (pos.getX() & 15)] & 0xFFFF;
            if (net.minecraft.block.Block.getBlockById(packed & 4095) == null) {
                return null;
            }
            IBlockState s = net.minecraft.block.Block.getStateById(packed);
            return s;
        }
    }

    // the caller notifies players
    public static boolean setBlockState(BlockPos pos, IBlockState state) {
        int y = pos.getY();
        if (y >= 0 || y < -64) {
            return false;
        }
        synchronized (CHUNKS) {
            short[][] c = CHUNKS.get(key(pos.getX() >> 4, pos.getZ() >> 4));
            if (c == null) {
                return false;
            }
            int i = (y >> 4) + SECTIONS;
            if (c[i] == null) {
                return false;
            }
            int packed = state == null ? 0 : net.minecraft.block.Block.getStateId(state.getBlock().getStateFromMeta(state.getBlock().getMetaFromState(state)));
            c[i][((y & 15) << 8) | ((pos.getZ() & 15) << 4) | (pos.getX() & 15)] = (short) packed;
            return true;
        }
    }

    // the same eagler:below_y0 chunk_data frame a TuffX server sends
    public static void sendToPlayer(EntityPlayerMP player, int cx, int cz) {
        if (player == null || player.connection == null || player.dimension != 0) {
            return; // overworld only
        }
        // file-loaded chunks never went through provideChunk: generate on demand
        if (!CHUNKS.containsKey(key(cx, cz))) {
            ensureOverworldChunk(cx, cz);
        }
        short[][] c;
        synchronized (CHUNKS) {
            c = CHUNKS.get(key(cx, cz));
        }
        if (c == null) {
            return;
        }
        for (int s = 0; s < SECTIONS; s++) {
            short[] states = c[s];
            if (states == null) {
                continue;
            }
            try {
                ByteArrayOutputStream b = new ByteArrayOutputStream(12288 + 32);
                DataOutputStream out = new DataOutputStream(b);
                out.writeUTF("chunk_data");
                out.writeInt(cx);
                out.writeInt(cz);
                out.writeInt(s - SECTIONS); // sectionY -4..-1, plugin convention
                for (int i = 0; i < 4096; i++) {
                    int st = states[i] & 0xFFFF;
                    out.write(st >>> 8);
                    out.write(st & 0xFF);
                    // block light 4: light 0 renders entities and held items pitch black
                    out.write(0x04);
                }
                player.connection.sendPacket(new SPacketCustomPayload("eagler:below_y0",
                        new PacketBuffer(io.netty.buffer.Unpooled.wrappedBuffer(b.toByteArray()))));
            } catch (Throwable t) {
                System.err.println("[DogeHax] below-zero send failed: " + t);
                return;
            }
        }
    }

    public static void broadcastBlockUpdate(Iterable<EntityPlayerMP> players, int x, int y, int z, IBlockState state) {
        if (y >= 0 || y < -64) {
            return;
        }
        int packed = state == null ? 0
                : net.minecraft.block.Block.getStateId(state.getBlock().getStateFromMeta(state.getBlock().getMetaFromState(state)));
        try {
            ByteArrayOutputStream b = new ByteArrayOutputStream(32);
            DataOutputStream out = new DataOutputStream(b);
            out.writeUTF("block_update");
            out.writeInt(x);
            out.writeInt(y);
            out.writeInt(z);
            out.writeShort(packed & 0xFFFF);
            byte[] frame = b.toByteArray();
            for (EntityPlayerMP p : players) {
                if (p != null && p.connection != null) {
                    p.connection.sendPacket(new SPacketCustomPayload("eagler:below_y0",
                            new PacketBuffer(io.netty.buffer.Unpooled.wrappedBuffer(frame.clone()))));
                }
            }
        } catch (Throwable t) {
            System.err.println("[DogeHax] below-zero broadcast failed: " + t);
        }
    }

    // snapshot for the 26.4 world export; generates chunks never provided this session
    public static short[][] exportChunk(int cx, int cz) {
        if (!CHUNKS.containsKey(key(cx, cz))) {
            ensureOverworldChunk(cx, cz);
        }
        synchronized (CHUNKS) {
            short[][] c = CHUNKS.get(key(cx, cz));
            if (c == null) {
                return null;
            }
            short[][] copy = new short[c.length][];
            for (int i = 0; i < c.length; i++) {
                copy[i] = c[i] == null ? null : c[i].clone();
            }
            return copy;
        }
    }

    // null when the compound is absent or corrupt
    public static short[][] decodeStoredNbt(NBTTagCompound doge) {
        if (doge == null) {
            return null;
        }
        short[][] sections = new short[SECTIONS][];
        try {
            for (int s = 0; s < SECTIONS; s++) {
                String name = "s" + (s - SECTIONS);
                if (!doge.hasKey(name, 7)) {
                    continue;
                }
                byte[] rle = doge.getByteArray(name);
                short[] states = new short[4096];
                int o = 0;
                for (int i = 0; i + 3 <= rle.length && o < 4096; i += 3) {
                    int v = (rle[i] & 0xFF) | ((rle[i + 1] & 0xFF) << 8);
                    int run = rle[i + 2] & 0xFF;
                    for (int k = 0; k < run && o < 4096; k++) {
                        states[o++] = (short) v;
                    }
                }
                if (o != 4096) {
                    return null; // corrupt RLE
                }
                sections[s] = states;
            }
        } catch (Throwable t) {
            return null;
        }
        boolean any = false;
        for (short[] a : sections) {
            if (a != null) {
                any = true;
                break;
            }
        }
        return any ? sections : null;
    }

    // RLE keeps a uniform deepslate section down to a few dozen bytes
    public static void writeToNBT(World world, int cx, int cz, NBTTagCompound level) {
        if (level == null || world == null || world.provider.getDimensionType().getId() != 0) {
            return; // the layer exists only in the overworld
        }
        synchronized (CHUNKS) {
            short[][] c = CHUNKS.get(key(cx, cz));
            if (c == null) {
                return;
            }
            NBTTagCompound doge = new NBTTagCompound();
            for (int s = 0; s < SECTIONS; s++) {
                short[] states = c[s];
                if (states == null) {
                    continue;
                }
                // RLE: [packedShort lo, hi, runLen byte] triples
                ByteArrayOutputStream rle = new ByteArrayOutputStream(256);
                int run = 1;
                int cur = states[0] & 0xFFFF;
                for (int i = 1; i < 4096; i++) {
                    int v = states[i] & 0xFFFF;
                    if (v == cur && run < 255) {
                        run++;
                    } else {
                        rle.write(cur & 0xFF);
                        rle.write(cur >>> 8);
                        rle.write(run);
                        cur = v;
                        run = 1;
                    }
                }
                rle.write(cur & 0xFF);
                rle.write(cur >>> 8);
                rle.write(run);
                doge.setByteArray("s" + (s - SECTIONS), rle.toByteArray());
            }
            if (!doge.hasNoTags()) {
                level.setTag("dogehax:below_zero", doge);
            }
        }
    }

    public static void readFromNBT(World world, int cx, int cz, NBTTagCompound level) {
        if (level == null || world == null || world.provider.getDimensionType().getId() != 0) {
            return; // the layer exists only in the overworld
        }
        if (!level.hasKey("dogehax:below_zero", 10)) {
            return; // not saved yet: ensureChunk regenerates deterministically
        }
        NBTTagCompound doge = level.getCompoundTag("dogehax:below_zero");
        short[][] sections = new short[SECTIONS][];
        try {
            for (int s = 0; s < SECTIONS; s++) {
                String name = "s" + (s - SECTIONS);
                if (!doge.hasKey(name, 7)) {
                    continue;
                }
                byte[] rle = doge.getByteArray(name);
                short[] states = new short[4096];
                int o = 0;
                for (int i = 0; i + 3 <= rle.length && o < 4096; i += 3) {
                    int v = (rle[i] & 0xFF) | ((rle[i + 1] & 0xFF) << 8);
                    int run = rle[i + 2] & 0xFF;
                    for (int k = 0; k < run && o < 4096; k++) {
                        states[o++] = (short) v;
                    }
                }
                if (o != 4096) {
                    return; // corrupt RLE: regenerate instead of half-loading
                }
                sections[s] = states;
            }
        } catch (Throwable t) {
            return; // corrupt: deterministic regeneration is the fallback
        }
        synchronized (CHUNKS) {
            if (CHUNKS.size() > MAX_CHUNKS) {
                prune(cx, cz);
            }
            CHUNKS.put(key(cx, cz), sections);
            active = true;
        }
    }

    // fixed RNG call order: the same seed and chunk always regenerate the same sections
    private static short[][] generate(World world, int cx, int cz) {
        Long override = world == null ? exportSeed : null;
        long seed = world != null ? world.getSeed() : (override != null ? override.longValue() : 0L);
        EaglercraftRandom rand = new EaglercraftRandom(
                        seed ^ ((long) cx * 341873128712L + (long) cz * 132897987541L));

        int stone = packed(Blocks.STONE, 0);
        int bedrock = packed(Blocks.BEDROCK, 0);

        short[][] sections = new short[SECTIONS][];
        for (int s = 0; s < SECTIONS; s++) {
            sections[s] = new short[4096];
        }

        for (int ly = 0; ly < 64; ly++) {
            int worldY = ly - 64;
            int s = (worldY >> 4) + SECTIONS;
            int inY = worldY & 15;
            int depth = 63 - ly; // blocks below the y=0 line
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    int id;
                    if (depth >= 62) {
                        id = bedrock; // flat bottom two layers
                    } else if (depth == 61 && rand.nextInt(4) != 0) {
                        id = bedrock; // jittered third layer
                    } else if (depth == 60 && rand.nextInt(2) == 0) {
                        id = bedrock; // sparse fourth layer
                    } else {
                        id = stone;
                    }
                    sections[s][(inY << 8) | (z << 4) | x] = (short) id;
                }
            }
        }

        vein(rand, sections, packed(Blocks.DIAMOND_ORE, 0), 4, 6, -60, -16);   // deep: like 26.4
        vein(rand, sections, packed(Blocks.REDSTONE_ORE, 0), 6, 7, -60, -14);
        vein(rand, sections, packed(Blocks.LAPIS_ORE, 0), 3, 6, -60, -16);
        vein(rand, sections, packed(Blocks.GOLD_ORE, 0), 4, 8, -56, -28);
        vein(rand, sections, packed(Blocks.IRON_ORE, 0), 10, 9, -60, -8);      // iron goes high
        vein(rand, sections, packed(Blocks.COAL_ORE, 0), 8, 10, -56, -8);      // coal shallower
        vein(rand, sections, packed(Blocks.EMERALD_ORE, 0), 1, 3, -60, -40);   // rare

        int tunnels = 2 + rand.nextInt(3);
        for (int t = 0; t < tunnels; t++) {
            double px = rand.nextInt(16);
            double pz = rand.nextInt(16);
            double py = -10 - rand.nextInt(48);
            double dirX = rand.nextInt(10) / 5.0 - 1.0;
            double dirZ = rand.nextInt(10) / 5.0 - 1.0;
            int steps = 24 + rand.nextInt(40);
            for (int st = 0; st < steps; st++) {
                carveSphere(sections, px, py, pz, 1.6 + (st % 5) * 0.25);
                px += dirX * 1.4 + (rand.nextInt(100) / 100.0 - 0.5);
                py += 0.35 * (rand.nextInt(100) / 100.0 - 0.2);
                pz += dirZ * 1.4 + (rand.nextInt(100) / 100.0 - 0.5);
                if (py < -60) {
                    py = -60;
                }
                if (py > -4) {
                    py = -4;
                }
            }
        }
        return sections;
    }

    // count veins of size blocks each, random-walking inside [minY, maxY]
    private static void vein(EaglercraftRandom rand, short[][] sections, int ore,
                    int count, int size, int minY, int maxY) {
        for (int v = 0; v < count; v++) {
            int x = rand.nextInt(16);
            int z = rand.nextInt(16);
            int y = minY + rand.nextInt(Math.max(1, maxY - minY));
            for (int n = 0; n < size; n++) {
                setSectionBlock(sections, x, y, z, ore, true);
                switch (rand.nextInt(6)) {
                    case 0:
                        x = Math.max(0, Math.min(15, x + 1));
                        break;
                    case 1:
                        x = Math.max(0, Math.min(15, x - 1));
                        break;
                    case 2:
                        z = Math.max(0, Math.min(15, z + 1));
                        break;
                    case 3:
                        z = Math.max(0, Math.min(15, z - 1));
                        break;
                    case 4:
                        y = Math.max(minY, Math.min(maxY - 1, y + 1));
                        break;
                    default:
                        y = Math.max(minY, Math.min(maxY - 1, y - 1));
                        break;
                }
            }
        }
    }

    // never touches the bedrock floor (below -60); onlySolid keeps veins out of caves
    private static void setSectionBlock(short[][] sections, int x, int y, int z, int id, boolean onlySolid) {
        if (y < -60 || y > -1 || x < 0 || x > 15 || z < 0 || z > 15) {
            return;
        }
        int s = (y >> 4) + SECTIONS;
        if (s < 0 || s >= SECTIONS) {
            return;
        }
        int idx = ((y & 15) << 8) | (z << 4) | x;
        if (onlySolid && sections[s][idx] == 0) {
            return;
        }
        sections[s][idx] = (short) id;
    }

    private static void carveSphere(short[][] sections, double x, double y, double z, double r) {
        int minY = Math.max(-64, (int) Math.floor(y - r));
        int maxY = Math.min(-1, (int) Math.ceil(y + r));
        for (int by = minY; by <= maxY; by++) {
            for (int bz = (int) Math.floor(z - r); bz <= (int) Math.ceil(z + r); bz++) {
                for (int bx = (int) Math.floor(x - r); bx <= (int) Math.ceil(x + r); bx++) {
                    if (bx < 0 || bx > 15 || bz < 0 || bz > 15) {
                        continue;
                    }
                    double dx = bx + 0.5 - x, dy = by + 0.5 - y, dz = bz + 0.5 - z;
                    if (dx * dx + dy * dy + dz * dz > r * r) {
                        continue;
                    }
                    int s = (by >> 4) + SECTIONS;
                    if (s < 0 || s >= SECTIONS) {
                        continue;
                    }
                    if (by <= -61) {
                        continue; // never carve the bedrock floor away
                    }
                    sections[s][((by & 15) << 8) | (bz << 4) | bx] = 0; // air
                }
            }
        }
    }

    private static int packed(net.minecraft.block.Block block, int meta) {
        IBlockState state = block.getStateFromMeta(meta);
        return net.minecraft.block.Block.getStateId(state) & 0xFFFF;
    }

    // a loaded chunk is never evicted: its player edits would be lost on the next save
    private static void prune(int anchorX, int anchorZ) {
        final int margin = 40;
        CHUNKS.entrySet().removeIf(e -> {
            long k = e.getKey();
            int cx = (int) (k >> 38);
            int cz = (int) ((k << 26) >> 38);
            int dx = cx - anchorX;
            int dz = cz - anchorZ;
            if (dx <= margin && dx >= -margin && dz <= margin && dz >= -margin) {
                return false; // near: keep
            }
            World w = worldRef;
            if (w != null) {
                try {
                    if (w.isBlockLoaded(new BlockPos(cx << 4, 1, cz << 4))) {
                        return false;
                    }
                } catch (Throwable ignored) {
                }
            }
            return true;
        });
        // hard trim: only unloaded chunks go, so the cap is soft when everything is loaded
        while (CHUNKS.size() > MAX_CHUNKS) {
            Iterator<Map.Entry<Long, short[][]>> it = CHUNKS.entrySet().iterator();
            int removed = 0;
            while (it.hasNext() && CHUNKS.size() > MAX_CHUNKS) {
                Map.Entry<Long, short[][]> e = it.next();
                long k = e.getKey();
                int cx = (int) (k >> 38);
                int cz = (int) ((k << 26) >> 38);
                World w = worldRef;
                boolean loaded = false;
                if (w != null) {
                    try {
                        loaded = w.isBlockLoaded(new BlockPos(cx << 4, 1, cz << 4));
                    } catch (Throwable ignored) {
                    }
                }
                if (!loaded) {
                    it.remove();
                    removed++;
                }
            }
            if (removed == 0) {
                break; // everything left is loaded: soft cap
            }
        }
    }
}
