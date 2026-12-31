package dev.dogehax.feature.impl.misc;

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
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class StashFinderFeature extends Feature {

    public static DoubleSetting minContainers = new DoubleSetting("Min Containers", 4, 1, 20, 1);
    public static BooleanSetting chatReport = new BooleanSetting("Chat Report", true);
    public static BooleanSetting renderBoxes = new BooleanSetting("Render Boxes", true);
    public static ColorSetting boxColor = new ColorSetting("Box Color", 0x80FFA500);

    public static dev.dogehax.settings.impl.BlockFilterSetting filter =
            new dev.dogehax.settings.impl.BlockFilterSetting("Filter");

    private static final double RENDER_DIST = 128.0;
    private static final double RENDER_DIST_SQ = RENDER_DIST * RENDER_DIST;
    private static final int SCAN_INTERVAL = 40;
    private static final int BOX_REFRESH = 10;

    private static final String[] TYPE_NAMES =
            { "chest(s)", "ender chest(s)", "furnace(s)", "dispenser/dropper(s)", "hopper(s)", "shulker box(es)" };

    private final Set<Long> reportedChunks = new HashSet<>();
    private final List<BlockPos> boxes = new ArrayList<>();
    private int scanTimer = 0;
    private Object lastWorld = null;

    public StashFinderFeature() {
        super("StashFinder", Category.Miscellaneous, "Finds and reports storage container stashes in loaded chunks");
        settings.add(minContainers);
        settings.add(chatReport);
        settings.add(renderBoxes);
        settings.add(boxColor);
        settings.add(filter);
    }

    @Override
    public void onEnable() {
        reportedChunks.clear();
        boxes.clear();
        scanTimer = 0;
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null || mc.player == null) {
            boxes.clear();
            return;
        }
        if (lastWorld != mc.world) {
            // chunk keys repeat between dimensions and servers, so stale keys would mute real stashes
            lastWorld = mc.world;
            reportedChunks.clear();
            boxes.clear();
        }

        scanTimer++;

        if (scanTimer % BOX_REFRESH == 0) {
            boxes.clear();
            for (TileEntity te : mc.world.loadedTileEntityList) {
                if (te == null || te.isInvalid()) continue;
                if (classify(te) < 0) continue;
                if (!filter.passes(te.getBlockType())) continue;
                BlockPos pos = te.getPos();
                if (mc.player.getDistanceSq(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > RENDER_DIST_SQ) continue;
                boxes.add(pos);
            }
        }

        if (scanTimer % SCAN_INTERVAL == 0) {
            Map<Long, int[]> chunks = new HashMap<>();
            for (TileEntity te : mc.world.loadedTileEntityList) {
                if (te == null || te.isInvalid()) continue;
                int type = classify(te);
                if (type < 0) continue;
                if (!filter.passes(te.getBlockType())) continue;
                BlockPos pos = te.getPos();
                long chunkKey = chunkKey(pos.getX() >> 4, pos.getZ() >> 4);
                int[] counts = chunks.computeIfAbsent(chunkKey, k -> new int[TYPE_NAMES.length]);
                counts[type]++;
            }

            int min = Math.max(1, minContainers.getSettingValue().intValue());
            for (Map.Entry<Long, int[]> entry : chunks.entrySet()) {
                int[] counts = entry.getValue();
                int total = 0;
                for (int c : counts) total += c;
                if (total < min) continue;
                if (!reportedChunks.add(entry.getKey())) continue;

                if (chatReport.getSettingValue()) {
                    reportChunk(entry.getKey(), counts, total);
                }
            }
        }
    }

    @Override
    public void onRender3D(float partialTicks) {
        if (!renderBoxes.getSettingValue()) return;
        int argb = boxColor.getSettingValue();
        java.util.List<AxisAlignedBB> batch = new java.util.ArrayList<>(boxes.size());
        for (BlockPos pos : boxes) {
            batch.add(new AxisAlignedBB(
                    pos.getX(), pos.getY(), pos.getZ(),
                    pos.getX() + 1, pos.getY() + 1, pos.getZ() + 1));
        }
        WorldRenderUtil.drawBoxes(batch, argb, true);
    }

    @Override
    public void onDisable() {
        super.onDisable();
        boxes.clear();
        reportedChunks.clear();
        scanTimer = 0;
    }

    private static int classify(TileEntity te) {
        if (te instanceof TileEntityChest) return 0; // trapped chests share this class in 1.12

        if (te instanceof TileEntityEnderChest) return 1;
        if (te instanceof TileEntityFurnace) return 2;
        if (te instanceof TileEntityDispenser) return 3; // droppers extend dispensers
        if (te instanceof TileEntityHopper) return 4;
        if (te instanceof net.minecraft.tileentity.TileEntityShulkerBox) return 5;
        return -1;
    }

    private static long chunkKey(int chunkX, int chunkZ) {
        return (((long) chunkX) << 32) | (chunkZ & 0xFFFFFFFFL);
    }

    private static void reportChunk(long chunkKey, int[] counts, int total) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.ingameGUI == null) return;
        int chunkX = (int) (chunkKey >> 32);
        int chunkZ = (int) chunkKey;

        StringBuilder sb = new StringBuilder();
        sb.append("[DogeHax] Stash (").append(total).append(") at ")
                .append(chunkX * 16 + 8).append(", ").append(chunkZ * 16 + 8).append(": ");
        boolean first = true;
        for (int i = 0; i < counts.length; i++) {
            if (counts[i] <= 0) continue;
            if (!first) sb.append(", ");
            sb.append(counts[i]).append(' ').append(TYPE_NAMES[i]);
            first = false;
        }
        mc.ingameGUI.getChatGUI().printChatMessage(new TextComponentString(sb.toString()));
    }

    @Override
    public void onWorldUnload() {
        lastWorld = null;
    }
}
