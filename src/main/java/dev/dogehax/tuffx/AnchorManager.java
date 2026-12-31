package dev.dogehax.tuffx;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.ArrayList;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

// singleplayer respawn anchors: an obsidian stand-in block plus per-position charge state, run by the integrated server
public final class AnchorManager {

    // dim -> (posKey -> charges 0..4); the 26/26/12 position key fills all 64 bits, so the dimension is a separate map level
    private static final Map<Integer, Map<Long, Integer>> BY_DIM = new HashMap<>();

    private static final int MAX_ANCHORS_PER_DIM = 1024;

    private AnchorManager() {}

    static long key(BlockPos pos) {
        return ((long) (pos.getX() & 0x3FFFFFF)) << 38
                | ((long) (pos.getZ() & 0x3FFFFFF)) << 12 | (pos.getY() & 0xFFFL);
    }

    private static int keyX(long k) {
        return (int) (k >> 38);
    }

    private static int keyZ(long k) {
        return (int) ((k << 26) >> 38);
    }

    private static int keyY(long k) {
        return (int) ((k << 52) >> 52);
    }

    private static Map<Long, Integer> mapFor(int dim, boolean create) {
        synchronized (BY_DIM) {
            Map<Long, Integer> m = BY_DIM.get(dim);
            if (m == null && create) {
                m = new HashMap<>();
                BY_DIM.put(dim, m);
            }
            return m;
        }
    }

    public static void clearAll() {
        synchronized (BY_DIM) {
            BY_DIM.clear();
        }
    }

    public static int anchorCount() {
        synchronized (BY_DIM) {
            int n = 0;
            for (Map<Long, Integer> m : BY_DIM.values()) {
                n += m.size();
            }
            return n;
        }
    }

    public static boolean isAnchor(World world, BlockPos pos) {
        return world != null && isAnchor(dimensionOf(world), pos);
    }

    private static int dimensionOf(World world) {
        try {
            return world.provider.getDimensionType().getId();
        } catch (Throwable t) {
            return 0;
        }
    }

    public static boolean isAnchor(int dim, BlockPos pos) {
        Map<Long, Integer> m;
        synchronized (BY_DIM) {
            m = BY_DIM.get(dim);
        }
        return m != null && m.containsKey(key(pos));
    }

    // charges in this dimension, or -1
    public static int charges(int dim, BlockPos pos) {
        Map<Long, Integer> m;
        synchronized (BY_DIM) {
            m = BY_DIM.get(dim);
        }
        if (m == null) {
            return -1;
        }
        Integer c = m.get(key(pos));
        return c == null ? -1 : c;
    }

    // whichever dimension holds this position, or -1
    public static int charges(BlockPos pos) {
        synchronized (BY_DIM) {
            for (Map<Long, Integer> m : BY_DIM.values()) {
                Integer c = m.get(key(pos));
                if (c != null) {
                    return c;
                }
            }
        }
        return -1;
    }

    public static EnumActionResult onUse(World world, EntityPlayer player, ItemStack stack,
                    BlockPos pos, net.minecraft.util.EnumFacing facing, EnumHand hand,
                    float hitX, float hitY, float hitZ) {
        if (world == null || player == null || pos == null) {
            return EnumActionResult.PASS;
        }
        if (player.isSpectator()) {
            return EnumActionResult.PASS;
        }
        int dim = dimensionOf(world);
        net.minecraft.block.state.IBlockState clicked = world.getBlockState(pos);

        if (isAnchor(dim, pos)) {
            int charges = charges(dim, pos);
            boolean glowstone = stack != null && !stack.func_190926_b()
                            && stack.getItem() == net.minecraft.item.Item.getItemFromBlock(Blocks.GLOWSTONE);
            if (glowstone && charges < 4) {
                setCharges(world, pos, charges + 1);
                if (!player.capabilities.isCreativeMode) {
                    stack.func_190918_g(1);
                }
                correctClientPrediction(world, pos, facing);
                world.playSound(null, pos, SoundEvents.BLOCK_NOTE_PLING, SoundCategory.BLOCKS, 0.7F, 1.0F + charges * 0.2F);
                return EnumActionResult.SUCCESS;
            }
            if (!glowstone && charges > 0) {
                if (dim == -1) {
                    try {
                        player.setSpawnPoint(pos, true);
                        correctClientPrediction(world, pos, facing);
                        world.playSound(null, pos, SoundEvents.BLOCK_PORTAL_AMBIENT,
                                        SoundCategory.BLOCKS, 0.6F, 1.2F);
                    } catch (Throwable ignored) {
                    }
                    return EnumActionResult.SUCCESS;
                }
                correctClientPrediction(world, pos, facing);
                explode(world, pos);
                return EnumActionResult.SUCCESS;
            }
            if (glowstone) {
                correctClientPrediction(world, pos, facing);
                return EnumActionResult.SUCCESS; // glowstone on a full anchor: swallow the click
            }
            return EnumActionResult.PASS; // no glowstone on an uncharged anchor: leave it to vanilla
        }

        if (stack == null || stack.func_190926_b() || player.isSpectator()) {
            return EnumActionResult.PASS;
        }
        String modernName = dev.dogehax.modern.ModernItems.toModernName(stack);
        if (!"respawn_anchor".equals(modernName)) {
            return EnumActionResult.PASS;
        }
        if (!clicked.getBlock().isReplaceable(world, pos)) {
            // vanilla rule: interactive blocks win over item use when not sneaking
            boolean interactive = isInteractiveBlock(clicked.getBlock());
            if (interactive && !player.isSneaking()) {
                return EnumActionResult.PASS;
            }
        }
        net.minecraft.util.math.BlockPos target = clicked.getBlock().isReplaceable(world, pos)
                        ? pos : pos.offset(facing);
        if (!world.isAirBlock(target)
                        && !world.getBlockState(target).getBlock().isReplaceable(world, target)) {
            return EnumActionResult.PASS;
        }
        // vanilla mayPlace rule: nothing inside an entity's hitbox
        if (!world.checkNoEntityCollision(new net.minecraft.util.math.AxisAlignedBB(target))) {
            return EnumActionResult.PASS;
        }
        if (!world.setBlockState(target, Blocks.OBSIDIAN.getDefaultState(), 3)) {
            return EnumActionResult.PASS; // refused: no phantom state
        }
        Map<Long, Integer> m = mapFor(dim, true);
        synchronized (m) {
            m.put(key(target), 0);
        }
        sendOverlay(world, target, 0);
        world.playSound(null, target, SoundEvents.BLOCK_STONE_PLACE, SoundCategory.BLOCKS, 0.8F, 0.8F);
        if (!player.capabilities.isCreativeMode) {
            stack.func_190918_g(1);
        }
        return EnumActionResult.SUCCESS;
    }

    public static boolean onBreak(World world, EntityPlayer player, BlockPos pos) {
        int dim = world != null ? dimensionOf(world) : 0;
        if (!isAnchor(dim, pos)) {
            return false;
        }
        int charges = charges(dim, pos);
        world.setBlockToAir(pos);
        removeAnchor(world, pos);
        if (charges <= 0) {
            ItemStack drop = dev.dogehax.modern.ModernItems.createPlaceholderStack("respawn_anchor");
            if (drop != null && !player.capabilities.isCreativeMode) {
                EntityItem item = player.dropItem(drop, false);
                if (item != null) {
                    item.setNoPickupDelay();
                }
            }
        } else {
            explode(world, pos);
        }
        return true;
    }

    // vanilla anchor power (5); the blast-resistant obsidian is removed first
    public static void explode(World world, BlockPos pos) {
        world.setBlockToAir(pos);
        removeAnchor(world, pos);
        world.newExplosion(null, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D,
                        5.0F, false, true);
    }

    // re-syncs the clicked face and the block above: the two spots an ItemBlock prediction can leave a ghost block
    private static void correctClientPrediction(World world, BlockPos pos, net.minecraft.util.EnumFacing facing) {
        try {
            if (world == null || world.isRemote) {
                return;
            }
            if (facing != null) {
                IBlockState real = world.getBlockState(pos.offset(facing));
                world.notifyBlockUpdate(pos.offset(facing), real, real, 3);
            }
            IBlockState real = world.getBlockState(pos.up());
            world.notifyBlockUpdate(pos.up(), real, real, 3);
        } catch (Throwable ignored) {
        }
    }

    private static void setCharges(World world, BlockPos pos, int charges) {
        Map<Long, Integer> m = mapFor(dimensionOf(world), true);
        synchronized (m) {
            m.put(key(pos), Math.max(0, Math.min(4, charges)));
        }
        sendOverlay(world, pos, charges);
    }

    public static void sendToPlayerForChunk(EntityPlayerMP player, int cx, int cz) {
        if (player == null || player.connection == null) {
            return;
        }
        List<BlockPos> inChunk = new ArrayList<>();
        List<Integer> inChunkCharges = new ArrayList<>();
        int dim = player.dimension;
        Map<Long, Integer> m;
        synchronized (BY_DIM) {
            m = BY_DIM.get(dim);
        }
        if (m != null) {
            synchronized (m) {
                for (Map.Entry<Long, Integer> e : m.entrySet()) {
                    long k = e.getKey();
                    if ((keyX(k) >> 4) == cx && (keyZ(k) >> 4) == cz) {
                        inChunk.add(new BlockPos(keyX(k), keyY(k), keyZ(k)));
                        inChunkCharges.add(e.getValue());
                    }
                }
            }
        }
        for (int i = 0; i < inChunk.size(); i++) {
            sendOverlayTo(player, inChunk.get(i), inChunkCharges.get(i));
        }
    }

    // store removal and overlay clear always go together
    private static void removeAnchor(World world, BlockPos pos) {
        Map<Long, Integer> m;
        int dim = dimensionOf(world);
        synchronized (BY_DIM) {
            m = BY_DIM.get(dim);
        }
        if (m != null) {
            synchronized (m) {
                m.remove(key(pos));
            }
        }
        clearOverlay(world, pos);
    }

    // blocks that capture a right-click in vanilla: a placement loses to them unless the player sneaks
    private static boolean isInteractiveBlock(net.minecraft.block.Block block) {
        if (block == null) {
            return false;
        }
        return block == Blocks.CHEST || block == Blocks.ENDER_CHEST || block == Blocks.TRAPPED_CHEST
                        || block == Blocks.CRAFTING_TABLE || block == Blocks.FURNACE
                        || block == Blocks.LIT_FURNACE || block == Blocks.DISPENSER
                        || block == Blocks.DROPPER || block == Blocks.HOPPER
                        || block == Blocks.ANVIL || block == Blocks.ENCHANTING_TABLE
                        || block == Blocks.BREWING_STAND || block == Blocks.LEVER
                        || block == Blocks.STONE_BUTTON || block == Blocks.WOODEN_BUTTON
                        || block == Blocks.NOTEBLOCK || block == Blocks.JUKEBOX
                        || block == Blocks.BEACON || block == Blocks.UNPOWERED_REPEATER
                        || block == Blocks.POWERED_REPEATER || block == Blocks.UNPOWERED_COMPARATOR
                        || block == Blocks.POWERED_COMPARATOR
                        || block == Blocks.DAYLIGHT_DETECTOR || block == Blocks.DAYLIGHT_DETECTOR_INVERTED
                        || block == Blocks.BED || block == Blocks.CAULDRON
                        || block == Blocks.COMMAND_BLOCK || block == Blocks.STRUCTURE_BLOCK
                        || block instanceof net.minecraft.block.BlockDoor
                        || block instanceof net.minecraft.block.BlockTrapDoor
                        || block instanceof net.minecraft.block.BlockFenceGate;
    }

    private static void sendOverlay(World world, BlockPos pos, int charges) {
        try {
            send(world, overlayFrame(pos, charges));
        } catch (Throwable t) {
            System.err.println("[DogeHax] anchor overlay failed: " + t);
        }
    }

    private static void sendOverlayTo(EntityPlayerMP player, BlockPos pos, int charges) {
        try {
            sendTo(player, overlayFrame(pos, charges));
        } catch (Throwable t) {
            System.err.println("[DogeHax] anchor overlay resync failed: " + t);
        }
    }

    private static void sendTo(EntityPlayerMP player, byte[] frame) {
        if (player == null || player.connection == null) {
            return;
        }
        try {
            player.connection.sendPacket(new net.minecraft.network.play.server.SPacketCustomPayload(
                            "viablocks:data",
                            new net.minecraft.network.PacketBuffer(
                                            io.netty.buffer.Unpooled.wrappedBuffer(frame))));
        } catch (Throwable t) {
            System.err.println("[DogeHax] anchor overlay send-to-player failed: " + t);
        }
    }

    // INIT_PALETTE + ADD_SINGLE in one packet; the full palette replace goes first so client ids never drift
    private static byte[] overlayFrame(BlockPos pos, int charges) throws java.io.IOException {
        int clamped = Math.max(0, Math.min(4, charges));
        ByteArrayOutputStream b = new ByteArrayOutputStream(160);
        DataOutputStream out = new DataOutputStream(b);
        // 1. full palette replace: [air, anchor charges 0..4] -> id 1..5
        out.writeUTF("INIT_PALETTE");
        out.writeInt(6);
        out.writeUTF("minecraft:air"); // dummy: occupies index 0 / id 0 (clear)
        for (int c = 0; c <= 4; c++) {
            out.writeUTF("minecraft:respawn_anchor[charges=" + c + "]");
        }
        // 2. the position update; id = charges + 1 (palette index N)
        out.writeUTF("ADD_SINGLE");
        out.writeInt(clamped + 1);
        out.writeLong(packedLocation(pos)); // full 64-bit packed position
        return b.toByteArray();
    }

    private static void clearOverlay(World world, BlockPos pos) {
        try {
            send(world, clearFrame(pos));
        } catch (Throwable t) {
            System.err.println("[DogeHax] anchor overlay clear failed: " + t);
        }
    }

    // ADD_SINGLE with id 0 is the client-side clear
    private static byte[] clearFrame(BlockPos pos) throws java.io.IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream(64);
        DataOutputStream out = new DataOutputStream(b);
        out.writeUTF("ADD_SINGLE");
        out.writeInt(0);
        out.writeLong(packedLocation(pos));
        return b.toByteArray();
    }

    // x<<38 | z<<12 | y&0xFFF, the layout ModernBlocks.applyPosition decodes
    private static long packedLocation(BlockPos pos) {
        return ((long) (pos.getX() & 0x3FFFFFF)) << 38
                        | ((long) (pos.getZ() & 0x3FFFFFF)) << 12 | (pos.getY() & 0xFFFL);
    }

    private static void send(World world, byte[] frame) {
        if (world == null) {
            return;
        }
        try {
            for (Object o : world.playerEntities) {
                if (o instanceof EntityPlayerMP) {
                    ((EntityPlayerMP) o).connection.sendPacket(
                                    new net.minecraft.network.play.server.SPacketCustomPayload(
                                                    "viablocks:data",
                                                    new net.minecraft.network.PacketBuffer(
                                                                    io.netty.buffer.Unpooled.wrappedBuffer(frame))));
                }
            }
        } catch (Throwable t) {
            System.err.println("[DogeHax] anchor overlay send failed: " + t);
        }
    }

    public static void writeToNBT(World world, int cx, int cz, NBTTagCompound level) {
        if (level == null || world == null) {
            return;
        }
        int dim = dimensionOf(world);
        Map<Long, Integer> m;
        synchronized (BY_DIM) {
            m = BY_DIM.get(dim);
        }
        if (m == null) {
            return;
        }
        synchronized (m) {
            prune(world, m, cx << 4, cz << 4); // bounded store, centred on this chunk
            NBTTagCompound doge = new NBTTagCompound();
            for (Map.Entry<Long, Integer> e : m.entrySet()) {
                long k = e.getKey();
                int x = keyX(k), z = keyZ(k), y = keyY(k);
                if ((x >> 4) != cx || (z >> 4) != cz) {
                    continue;
                }
                doge.setInteger(x + "," + y + "," + z, e.getValue());
            }
            if (!doge.hasNoTags()) {
                level.setTag("dogehax:anchors", doge);
            }
        }
    }

    public static void readFromNBT(World world, int cx, int cz, NBTTagCompound level) {
        if (level == null || world == null || !level.hasKey("dogehax:anchors", 10)) {
            return;
        }
        int dim = dimensionOf(world);
        NBTTagCompound doge = level.getCompoundTag("dogehax:anchors");
        Map<Long, Integer> m = mapFor(dim, true);
        synchronized (m) {
            for (String key : doge.getKeySet()) {
                try {
                    String[] xyz = key.split(",");
                    if (xyz.length != 3) {
                        continue;
                    }
                    int x = Integer.parseInt(xyz[0]);
                    int y = Integer.parseInt(xyz[1]);
                    int z = Integer.parseInt(xyz[2]);
                    if ((x >> 4) != cx || (z >> 4) != cz) {
                        continue;
                    }
                    m.put(key(new BlockPos(x, y, z)),
                                    Math.max(0, Math.min(4, doge.getInteger(key))));
                } catch (Throwable ignored) {
                }
            }
        }
    }

    // only far, unloaded anchors are evicted; each eviction clears its client overlay
    private static void prune(World world, Map<Long, Integer> m, int centerX, int centerZ) {
        if (m.size() <= MAX_ANCHORS_PER_DIM) {
            return;
        }
        List<BlockPos> toClear = new ArrayList<>();
        Iterator<Map.Entry<Long, Integer>> it = m.entrySet().iterator();
        while (it.hasNext() && m.size() > MAX_ANCHORS_PER_DIM) {
            Map.Entry<Long, Integer> e = it.next();
            long k = e.getKey();
            BlockPos p = new BlockPos(keyX(k), keyY(k), keyZ(k));
            boolean far = Math.abs(keyX(k) - centerX) > 128 || Math.abs(keyZ(k) - centerZ) > 128;
            boolean unloaded = !world.isBlockLoaded(new BlockPos(p.getX(), 1, p.getZ()));
            if (far && unloaded) {
                it.remove();
                toClear.add(p);
            }
        }
        for (BlockPos p : toClear) {
            clearOverlay(world, p);
        }
    }
}
