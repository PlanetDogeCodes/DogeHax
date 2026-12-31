package dev.dogehax.tuffx;

import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;

import java.util.List;

// routes below-y=0 block access to whichever store holds the data: BelowZeroWorld in the client
// instance (TuffX stream) or BelowZeroGen in the integrated-server worker (singleplayer)
public final class BelowZeroBridge {

    private BelowZeroBridge() {}

    public static boolean enabled() {
        if (TuffXClient.y0Enabled && !BelowZeroWorld.isEmpty()) {
            return true;
        }
        return BelowZeroGen.isActive();
    }

    // overworld only: the stores are keyed without a dimension, nether/end access would alias into them
    public static boolean enabledFor(net.minecraft.world.World world) {
        if (world == null) {
            return false;
        }
        try {
            if (world.provider.getDimensionType().getId() != 0) {
                return false;
            }
        } catch (Throwable t) {
            return false;
        }
        return enabled();
    }

    public static IBlockState getState(BlockPos pos) {
        if (pos.getY() >= 0 || pos.getY() < -64) {
            return null;
        }
        if (TuffXClient.y0Enabled) {
            IBlockState s = BelowZeroWorld.getBlockState(pos);
            if (s != null) {
                return s;
            }
        }
        return BelowZeroGen.getBlockState(pos);
    }

    // returns true when a store took the write; the worker caller broadcasts afterwards
    public static boolean setState(BlockPos pos, IBlockState state) {
        int y = pos.getY();
        if (y >= 0 || y < -64) {
            return false;
        }
        boolean handled = false;
        // client instance: direct prediction write
        if (TuffXClient.y0Enabled && BelowZeroWorld.hasSection(pos.getX() >> 4, pos.getZ() >> 4, y >> 4)) {
            int packed = state == null ? 0
                    : net.minecraft.block.Block.getStateId(state.getBlock().getStateFromMeta(state.getBlock().getMetaFromState(state)));
            BelowZeroWorld.setBlockStateDirect(pos, packed);
            handled = true;
        }
        // worker instance: authoritative store + broadcast
        if (BelowZeroGen.setBlockState(pos, state)) {
            handled = true;
        }
        return handled;
    }

    public static boolean hasData(BlockPos pos) {
        int y = pos.getY();
        if (y >= 0 || y < -64) {
            return false;
        }
        if (TuffXClient.y0Enabled
                        && BelowZeroWorld.hasSection(pos.getX() >> 4, pos.getZ() >> 4, y >> 4)) {
            return true;
        }
        return BelowZeroGen.getBlockState(pos) != null;
    }

    // sky<<4|block, or -1 when unknown
    public static int getLight(int x, int y, int z) {
        if (TuffXClient.y0Enabled) {
            int l = BelowZeroWorld.getLight(x, y, z);
            if (l >= 0) {
                return l;
            }
        }
        return BelowZeroGen.isActive() ? 4 : -1; // dim cave baseline, never pitch black
    }

    // called from the World.setBlockState hook on the worker
    public static void broadcast(net.minecraft.world.World world, BlockPos pos, IBlockState state) {
        try {
            List<net.minecraft.entity.player.EntityPlayer> players = world.playerEntities;
            java.util.ArrayList<net.minecraft.entity.player.EntityPlayerMP> out = new java.util.ArrayList<>();
            for (net.minecraft.entity.player.EntityPlayer p : players) {
                if (p instanceof net.minecraft.entity.player.EntityPlayerMP) {
                    out.add((net.minecraft.entity.player.EntityPlayerMP) p);
                }
            }
            BelowZeroGen.broadcastBlockUpdate(out, pos.getX(), pos.getY(), pos.getZ(), state);
        } catch (Throwable t) {
            System.err.println("[DogeHax] below-zero broadcast error: " + t);
        }
    }
}
