package dev.dogehax.tuffx;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

// respawn anchors on a plain modern server. ViaBackwards downgrades them to obsidian, so an anchor is
// inferred from its placement: our own use of the anchor item, or obsidian appearing near a player holding
// one. Tracked positions are re-validated every tick and pushed to ModernBlocks for rendering.
public final class ModernAnchorTracker {

    private static final Map<BlockPos, Anchor> ANCHORS = new HashMap<>();

    // entity id -> tick the player last held a resolved anchor item
    private static final Map<Integer, Integer> HOLDERS = new HashMap<>();
    private static final Map<Integer, ItemStack> LAST_STACK = new HashMap<>();
    private static final Map<Integer, Boolean> RESOLVED = new HashMap<>();

    // ticks an anchor sighting stays valid without the block arriving
    private static final int ARRIVE_WINDOW = 20;

    // ticks a holder's anchor hold stays relevant
    private static final int HOLD_WINDOW = 40;

    private static int tickCounter;

    private static final class Anchor {
        int charges;
        int grace; // ticks left before world validation kicks in
        boolean arrived; // the obsidian block has been seen at the position

        Anchor() {
            this.grace = ARRIVE_WINDOW;
        }
    }

    private ModernAnchorTracker() {}

    public static boolean isAnchor(BlockPos pos) {
        return ANCHORS.containsKey(pos);
    }

    // -1 when not tracked
    public static int charges(BlockPos pos) {
        Anchor a = ANCHORS.get(pos);
        return a == null ? -1 : a.charges;
    }

    public static List<BlockPos> positions() {
        return new ArrayList<>(ANCHORS.keySet());
    }

    public static boolean hasAnchors() {
        return !ANCHORS.isEmpty();
    }

    // PlayerControllerMP.processRightClickBlock hook; runs after the vanilla prediction
    public static void onUseOnBlock(EntityPlayer player, BlockPos pos, net.minecraft.util.EnumFacing side,
                    EnumHand hand) {
        try {
            if (player == null || pos == null) {
                return;
            }
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.world == null || mc.isSingleplayer()) {
                return; // singleplayer anchors come through the real overlay
            }
            ItemStack held = player.getHeldItem(hand);
            if (held == null || held.func_190926_b()) {
                    return;
            }
            String modern = dev.dogehax.modern.ModernResolver.resolve(held);
            if ("respawn_anchor".equals(modern)) {
                    IBlockState clicked = mc.world.getBlockState(pos);
                    BlockPos target = clicked.getMaterial().isReplaceable()
                                    ? pos : pos.offset(side);
                    track(target);
            } else if (held.getItem() == Item.getItemFromBlock(Blocks.GLOWSTONE)) {
                    Anchor a = ANCHORS.get(pos);
                    if (a != null) {
                        a.charges = Math.min(4, a.charges + 1);
                        push(pos);
                    }
            }
        } catch (Throwable t) {
            System.err.println("[DogeHax] anchor use hook error: " + t);
        }
    }

    // NetHandlerPlayClient block-change hook
    public static void onBlockUpdate(BlockPos pos, IBlockState state) {
        try {
            if (pos == null || state == null) {
                    return;
            }
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.world == null || mc.player == null || mc.isSingleplayer()) {
                    return;
            }
            if (state.getBlock() != Blocks.OBSIDIAN) {
                    if (ANCHORS.remove(pos) != null) {
                        ModernBlocks.removeClientAnchor(pos);
                    }
                    return;
            }
            if (ANCHORS.containsKey(pos)) {
                    Anchor a = ANCHORS.get(pos);
                    a.arrived = true; // confirmed by the server
                    return;
            }
            if (HOLDERS.isEmpty()) {
                    return;
            }
            if (nearHolder(mc, pos)) {
                    track(pos);
            }
        } catch (Throwable t) {
            System.err.println("[DogeHax] anchor block hook error: " + t);
        }
    }

    public static void tick() {
        try {
            tickCounter++;
            Minecraft mc = Minecraft.getMinecraft();
            if ((tickCounter & 255) == 0 && !RESOLVED.isEmpty()) {
                // drop cache entries of players that left
                java.util.Iterator<Integer> it = RESOLVED.keySet().iterator();
                while (it.hasNext()) {
                    int id = it.next();
                    if (mc.world == null || mc.world.getEntityByID(id) == null) {
                        it.remove();
                        LAST_STACK.remove(id);
                    }
                }
            }
            if (mc.world == null) {
                    clearAll();
                    return;
            }
            if (mc.isSingleplayer()) {
                    // the integrated overlay covers singleplayer completely
                    if (!ANCHORS.isEmpty()) {
                        clearAll();
                    }
                    HOLDERS.clear();
                    LAST_STACK.clear();
                    RESOLVED.clear();
                    return;
            }
            for (EntityPlayer p : mc.world.playerEntities) {
                if (p == null) {
                        continue;
                }
                // resolve only when the held stack object changes
                int id = p.getEntityId();
                ItemStack held = p.getHeldItemMainhand();
                Boolean cached = RESOLVED.get(id);
                if (cached == null || LAST_STACK.get(id) != held) {
                        cached = Boolean.valueOf("respawn_anchor".equals(dev.dogehax.modern.ModernResolver.resolve(held)));
                        LAST_STACK.put(id, held);
                        RESOLVED.put(id, cached);
                }
                if (cached) {
                        HOLDERS.put(id, tickCounter);
                }
            }
            if (!HOLDERS.isEmpty()) {
                    Iterator<Map.Entry<Integer, Integer>> it = HOLDERS.entrySet().iterator();
                    while (it.hasNext()) {
                        if (tickCounter - it.next().getValue() > HOLD_WINDOW) {
                                it.remove();
                        }
                    }
            }
            if (ANCHORS.isEmpty()) {
                    return;
            }
            Iterator<Map.Entry<BlockPos, Anchor>> it = ANCHORS.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<BlockPos, Anchor> e = it.next();
                Anchor a = e.getValue();
                BlockPos pos = e.getKey();
                if (a.grace > 0) {
                        a.grace--;
                        if (mc.world.getBlockState(pos).getBlock() == Blocks.OBSIDIAN) {
                                a.arrived = true;
                        }
                        continue; // still waiting for the server's block
                }
                if (!mc.world.isBlockLoaded(pos)) {
                        continue; // chunk not around - keep, re-check later
                }
                if (mc.world.getBlockState(pos).getBlock() != Blocks.OBSIDIAN) {
                        it.remove();
                        ModernBlocks.removeClientAnchor(pos);
                } else {
                        a.arrived = true;
                }
            }
        } catch (Throwable t) {
            System.err.println("[DogeHax] anchor tracker tick error: " + t);
        }
    }

    public static void clearAll() {
        try {
            for (BlockPos pos : new ArrayList<>(ANCHORS.keySet())) {
                ModernBlocks.removeClientAnchor(pos);
            }
        } catch (Throwable ignored) {
        }
        ANCHORS.clear();
        HOLDERS.clear();
        LAST_STACK.clear();
        RESOLVED.clear();
    }

    private static void track(BlockPos pos) {
        if (pos == null || ANCHORS.size() >= 64) {
                return; // hard cap
        }
        Anchor a = new Anchor();
        a.charges = 0;
        ANCHORS.put(pos, a);
        push(pos);
    }

    private static void push(BlockPos pos) {
        Anchor a = ANCHORS.get(pos);
        if (a != null) {
                ModernBlocks.setClientAnchor(pos, a.charges);
        }
    }

    private static boolean nearHolder(Minecraft mc, BlockPos pos) {
        for (Map.Entry<Integer, Integer> e : HOLDERS.entrySet()) {
            if (tickCounter - e.getValue() > HOLD_WINDOW) {
                    continue;
            }
            if (mc.player != null && e.getKey() == mc.player.getEntityId()) {
                    continue; // our own placements come through the use hook
            }
            net.minecraft.entity.Entity holder = mc.world.getEntityByID(e.getKey());
            if (holder == null) {
                    continue;
            }
            double dx = holder.posX - (pos.getX() + 0.5);
            double dy = holder.posY - (pos.getY() + 0.5);
            double dz = holder.posZ - (pos.getZ() + 0.5);
            if (dx * dx + dy * dy + dz * dz <= 36.0D) { // within 6 blocks
                    return true;
            }
        }
        return false;
    }
}
