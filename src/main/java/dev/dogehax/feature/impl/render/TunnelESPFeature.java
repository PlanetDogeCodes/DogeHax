package dev.dogehax.feature.impl.render;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.ColorSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.util.WorldRenderUtil;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class TunnelESPFeature extends Feature {

    public static DoubleSetting range = new DoubleSetting("Range", 32, 8, 64, 1);
    public static DoubleSetting height = new DoubleSetting("Height", 0.2, 0.05, 2, 0.05);
    public static BooleanSetting connected = new BooleanSetting("Connected", true);
    public static ColorSetting color = new ColorSetting("Color", 0xFFFFAF19);

    private static class TunnelBlock {
        final BlockPos pos;
        final boolean ew; // true: the tunnel runs east-west, false: north-south
        AxisAlignedBB box; // thin floor box, cached and rebuilt only when Height moves

        TunnelBlock(BlockPos pos, boolean ew) {
            this.pos = pos;
            this.ew = ew;
        }
    }

    @SuppressWarnings("unchecked")
    private final List<TunnelBlock>[] slices = new List[8];
    private final List<AxisAlignedBB> mergedBoxes = new ArrayList<>();
    private Object lastWorld = null;
    private int slice = 0;

    public TunnelESPFeature() {
        super("TunnelESP", Category.Render, "Highlights 1x2 air tunnels around you");
        settings.add(range);
        settings.add(height);
        settings.add(connected);
        settings.add(color);
        for (int i = 0; i < slices.length; i++) slices[i] = new ArrayList<>();
    }

    @Override
    public void onDisable() {
        for (List<TunnelBlock> list : slices) list.clear();
        mergedBoxes.clear();
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) {
            for (List<TunnelBlock> list : slices) list.clear();
            mergedBoxes.clear();
            return;
        }
        if (lastWorld != mc.world) {
            // a dimension change swaps the world with no null tick in between
            lastWorld = mc.world;
            for (List<TunnelBlock> list : slices) list.clear();
            mergedBoxes.clear();
        }

        // round-robin: columns are split into 8 slices by x & 7 and one slice is rescanned per tick
        int s = slice;
        slice = (slice + 1) & 7;

        int px = (int) Math.floor(mc.player.posX);
        int py = (int) Math.floor(mc.player.posY);
        int pz = (int) Math.floor(mc.player.posZ);
        int r = Math.max(8, (int) Math.min(64, range.getSettingValue()));

        List<TunnelBlock> out = new ArrayList<>();

        for (int x = px - r; x <= px + r; x++) {
            if ((x & 7) != s) continue;

            for (int z = pz - r; z <= pz + r; z++) {
                for (int y = py - 8; y <= py + 8; y++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (!isPassable(mc, pos)) continue;
                    if (!isPassable(mc, pos.up())) continue;
                    if (isPassable(mc, pos.down())) continue;

                    // a tunnel has exactly one axis open: both open is a field, neither is a shaft
                    boolean nsOpen = isPassable(mc, pos.north()) || isPassable(mc, pos.south());
                    boolean ewOpen = isPassable(mc, pos.east()) || isPassable(mc, pos.west());
                    if (nsOpen && ewOpen) continue;
                    if (!nsOpen && !ewOpen) continue;

                    out.add(new TunnelBlock(pos, !nsOpen));
                }
            }
        }

        slices[s] = out;
        rebuildMergedBoxes();
    }

    // drawBoxes cannot cull interior edges, so each run start draws one box spanning its whole run
    private void rebuildMergedBoxes() {
        mergedBoxes.clear();
        if (!connected.getSettingValue()) return;

        double h = Math.max(0.05, height.getSettingValue());
        Set<Long> ewSet = new HashSet<>();
        Set<Long> nsSet = new HashSet<>();
        for (List<TunnelBlock> sliceList : slices) {
            for (TunnelBlock tb : sliceList) {
                (tb.ew ? ewSet : nsSet).add(tb.pos.toLong());
            }
        }
        for (List<TunnelBlock> sliceList : slices) {
            for (TunnelBlock tb : sliceList) {
                Set<Long> set = tb.ew ? ewSet : nsSet;
                BlockPos p = tb.pos;
                if (set.contains((tb.ew ? p.west() : p.north()).toLong())) continue;
                int len = 1;
                BlockPos n = tb.ew ? p.east() : p.south();
                while (set.contains(n.toLong())) {
                    len++;
                    n = tb.ew ? n.east() : n.south();
                }
                mergedBoxes.add(tb.ew
                        ? new AxisAlignedBB(p.getX(), p.getY(), p.getZ(), p.getX() + len, p.getY() + h, p.getZ() + 1)
                        : new AxisAlignedBB(p.getX(), p.getY(), p.getZ(), p.getX() + 1, p.getY() + h, p.getZ() + len));
            }
        }
    }

    private static boolean isPassable(Minecraft mc, BlockPos pos) {
        IBlockState state = mc.world.getBlockState(pos);
        return state.getBlock().isPassable(mc.world, pos);
    }

    @Override
    public void onRender3D(float partialTicks) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) return;
        // stale viewerPos window right after a world load
        if (!WorldRenderUtil.overlaysReady()) return;

        int argb = color.getSettingValue();
        if (connected.getSettingValue()) {
            WorldRenderUtil.drawBoxes(mergedBoxes, argb, true);
            return;
        }
        double h = Math.max(0.05, height.getSettingValue());
        List<AxisAlignedBB> batch = new ArrayList<>(64);
        for (List<TunnelBlock> sliceList : slices) {
            for (TunnelBlock tb : sliceList) {
                if (tb.box == null || Math.abs((tb.box.maxY - tb.box.minY) - h) > 1.0E-6) {
                    BlockPos pos = tb.pos;
                    tb.box = new AxisAlignedBB(
                            pos.getX(), pos.getY(), pos.getZ(),
                            pos.getX() + 1, pos.getY() + h, pos.getZ() + 1);
                }
                batch.add(tb.box);
            }
        }
        WorldRenderUtil.drawBoxes(batch, argb, true);
    }

    @Override
    public void onWorldUnload() {
        lastWorld = null;
    }
}
