package dev.dogehax.feature.impl.render;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.ColorSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.util.WorldRenderUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.tileentity.TileEntityDispenser;
import net.minecraft.tileentity.TileEntityEnderChest;
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraft.tileentity.TileEntityHopper;
import net.minecraft.tileentity.TileEntityShulkerBox;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.List;

public class StorageESPFeature extends Feature {

    public static DoubleSetting range = new DoubleSetting("Range", 64, 8, 128, 1);
    public static BooleanSetting tracers = new BooleanSetting("Tracers", false);
    public static ColorSetting tracerColor = new ColorSetting("TracerColor", 0xFFFFA000);
    public static DoubleSetting fadeDistance = new DoubleSetting("FadeDistance", 0, 0, 12, 0.5);
    public static BooleanSetting hideOpened = new BooleanSetting("HideOpened", false);
    public static ColorSetting chestColor = new ColorSetting("Chest", 0xFFFFA000);
    public static ColorSetting trappedChestColor = new ColorSetting("TrappedChest", 0xFFFF0000);
    public static ColorSetting enderChestColor = new ColorSetting("EnderChest", 0xFF7800FF);
    public static BooleanSetting shulkers = new BooleanSetting("Shulkers", true);
    public static ColorSetting shulkerColor = new ColorSetting("Shulker", 0xFF00FFCC);
    public static BooleanSetting other = new BooleanSetting("OtherContainers", true);
    public static ColorSetting otherColor = new ColorSetting("Other", 0xFF8C8C8C);

    private static class Entry {
        final BlockPos pos;
        final int argb;
        final int drawArgb;
        // the box never moves with the camera: built once at tick time
        final net.minecraft.util.math.AxisAlignedBB box;

        Entry(BlockPos pos, int argb, int drawArgb) {
            this.pos = pos;
            this.argb = argb;
            this.drawArgb = drawArgb;
            box = new net.minecraft.util.math.AxisAlignedBB(
                    pos.getX(), pos.getY(), pos.getZ(),
                    pos.getX() + 1, pos.getY() + 1, pos.getZ() + 1);
        }
    }

    private final List<Entry> entries = new ArrayList<>();

    public StorageESPFeature() {
        super("StorageESP", Category.Render, "Draws boxes on chests and other containers");
        settings.add(range);
        settings.add(tracers);
        settings.add(tracerColor);
        settings.add(fadeDistance);
        settings.add(hideOpened);
        settings.add(chestColor);
        settings.add(trappedChestColor);
        settings.add(enderChestColor);
        settings.add(shulkers);
        settings.add(shulkerColor);
        settings.add(other);
        settings.add(otherColor);
    }

    @Override
    public void onDisable() {
        entries.clear();
        runCount = 0;
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        entries.clear();
        runCount = 0;
        if (mc.player == null || mc.world == null) return;
        // stale viewerPos window right after a world load
        if (!WorldRenderUtil.overlaysReady()) return;

        double rangeSq = Math.max(8.0, range.getSettingValue());
        rangeSq *= rangeSq;

        for (TileEntity te : mc.world.loadedTileEntityList) {
            if (te == null) continue;
            int argb;
            if (te instanceof TileEntityChest) {
                // trapped chests share the tile entity class, so tell them apart by block
                boolean trapped = mc.world.getBlockState(te.getPos()).getBlock()
                        == net.minecraft.init.Blocks.TRAPPED_CHEST;
                argb = trapped ? trappedChestColor.getSettingValue() : chestColor.getSettingValue();
            }
            else if (te instanceof TileEntityEnderChest) argb = enderChestColor.getSettingValue();
            else if (te instanceof TileEntityShulkerBox) {
                if (!shulkers.getSettingValue()) continue;
                argb = shulkerColor.getSettingValue();
            }
            else if (te instanceof TileEntityDispenser || te instanceof TileEntityHopper
                    || te instanceof TileEntityFurnace) {
                if (!other.getSettingValue()) continue;
                argb = otherColor.getSettingValue();
            }
            else continue;

            BlockPos pos = te.getPos();
            double distSq = mc.player.getDistanceSq(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
            if (distSq > rangeSq) continue;
            // 1.12 has no interact events here, so a container within 2.5 blocks is assumed to be the open one
            if (hideOpened.getSettingValue() && distSq <= 2.5 * 2.5) continue;

            int draw = argb;
            double fade = fadeDistance.getSettingValue();
            if (fade > 0.0) {
                // alpha fades in over FadeDistance, quantised to 10% steps to bound the number of draw colors
                double m = Math.min(1.0, Math.sqrt(distSq) / fade);
                if (m < 0.075) continue;
                m = Math.round(m * 10.0) / 10.0;
                int alpha = (argb >>> 24) & 0xFF;
                draw = ((int) Math.round(alpha * m) << 24) | (argb & 0x00FFFFFF);
            }
            entries.add(new Entry(pos, argb, draw));
        }

        // sorted by color once per tick so the render pass can batch runs of one color
        entries.sort((a, b) -> Integer.compare(a.drawArgb, b.drawArgb));
        buildRuns();
    }

    // colour runs built once per tick from pooled lists; the render pass only refreshes the tracer start
    private final List<List<AxisAlignedBB>> boxRuns = new ArrayList<>();
    private final List<List<double[]>> lineRuns = new ArrayList<>();
    private final List<Integer> runColors = new ArrayList<>();
    private final List<double[]> segmentPool = new ArrayList<>();
    private int runCount;
    private int segmentCount;

    private void buildRuns() {
        runCount = 0;
        segmentCount = 0;
        List<AxisAlignedBB> boxes = null;
        List<double[]> lines = null;
        boolean any = false;
        int currentArgb = 0;
        for (Entry entry : entries) {
            if (any && entry.drawArgb != currentArgb) {
                boxes = null;
                lines = null;
            }
            if (boxes == null) {
                if (runCount == boxRuns.size()) {
                    boxRuns.add(new ArrayList<>());
                    lineRuns.add(new ArrayList<>());
                    runColors.add(0);
                }
                boxes = boxRuns.get(runCount);
                lines = lineRuns.get(runCount);
                boxes.clear();
                lines.clear();
                runColors.set(runCount, entry.drawArgb);
                runCount++;
            }
            currentArgb = entry.drawArgb;
            any = true;
            BlockPos pos = entry.pos;
            boxes.add(entry.box);
            double[] seg = segmentCount < segmentPool.size() ? segmentPool.get(segmentCount) : null;
            if (seg == null) {
                seg = new double[6];
                segmentPool.add(seg);
            }
            segmentCount++;
            seg[3] = pos.getX() + 0.5;
            seg[4] = pos.getY() + 0.5;
            seg[5] = pos.getZ() + 0.5;
            lines.add(seg);
        }
    }

    @Override
    public void onRender3D(float partialTicks) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) return;
        // stale viewerPos window right after a world load
        if (!WorldRenderUtil.overlaysReady()) return;

        net.minecraft.entity.Entity view = mc.getRenderViewEntity();
        if (view == null) view = mc.player;
        double ex = view.prevPosX + (view.posX - view.prevPosX) * partialTicks;
        double ey = view.prevPosY + (view.posY - view.prevPosY) * partialTicks + view.getEyeHeight();
        double ez = view.prevPosZ + (view.posZ - view.prevPosZ) * partialTicks;

        boolean lines = tracers.getSettingValue();
        for (int r = 0; r < runCount; r++) {
            List<double[]> tracerBatch = lineRuns.get(r);
            if (lines) {
                for (int i = 0; i < tracerBatch.size(); i++) {
                    double[] seg = tracerBatch.get(i);
                    seg[0] = ex;
                    seg[1] = ey;
                    seg[2] = ez;
                }
            }
            WorldRenderUtil.drawBoxes(boxRuns.get(r), runColors.get(r), true);
            if (lines && !tracerBatch.isEmpty()) {
                WorldRenderUtil.drawLines(tracerBatch, tracerColor.getSettingValue(), true);
            }
        }
    }
}
