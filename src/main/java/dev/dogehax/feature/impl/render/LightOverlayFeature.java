package dev.dogehax.feature.impl.render;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.ColorSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.util.WorldRenderUtil;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.EnumSkyBlock;

import java.util.ArrayList;
import java.util.List;

public class LightOverlayFeature extends Feature {

    public static DoubleSetting range = new DoubleSetting("Range", 32, 8, 64, 1);
    public static DoubleSetting lightLevel = new DoubleSetting("LightLevel", 7, 0, 15, 1); // 7 is the vanilla hostile spawn gate
    public static ColorSetting color = new ColorSetting("Color", 0xFFE11919);
    public static ColorSetting potentialColor = new ColorSetting("PotentialColor", 0xFFE1E119);
    public static BooleanSetting throughWallsSetting = new BooleanSetting("ThroughWalls", true);

    private static class Spot {
        final int x, y, z;
        final int argb;
        private java.util.List<AxisAlignedBB> batch;

        Spot(int x, int y, int z, int argb) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.argb = argb;
        }

        java.util.List<AxisAlignedBB> batch() {
            if (batch == null) {
                batch = new ArrayList<>(1);
                batch.add(new AxisAlignedBB(x, y, z, x + 1, y + 0.1, z + 1));
            }
            return batch;
        }
    }

    // per-color draw batches, reused across frames
    private static final int[] DRAW_COLOR = new int[4];
    private static final List<AxisAlignedBB>[] DRAW_BATCH = makeBatches();

    @SuppressWarnings("unchecked")
    private static List<AxisAlignedBB>[] makeBatches() {
        List<AxisAlignedBB>[] out = new List[4];
        for (int i = 0; i < out.length; i++) out[i] = new ArrayList<>();
        return out;
    }

    private static List<AxisAlignedBB> getBatch(int argb) {
        for (int i = 0; i < DRAW_COLOR.length; i++) {
            if (DRAW_BATCH[i].isEmpty() && DRAW_COLOR[i] == 0) DRAW_COLOR[i] = argb;
            if (DRAW_COLOR[i] == argb) return DRAW_BATCH[i];
        }
        return DRAW_BATCH[0];
    }

    @SuppressWarnings("unchecked")
    private final List<Spot>[] slices = new List[8];
    private Object lastWorld = null;
    private int slice = 0;

    public LightOverlayFeature() {
        super("LightOverlay", Category.Render, "Shows dark spots where hostiles can spawn");
        settings.add(lightLevel);
        settings.add(range);
        settings.add(color);
        settings.add(potentialColor);
        settings.add(throughWallsSetting);
        for (int i = 0; i < slices.length; i++) slices[i] = new ArrayList<>();
    }

    @Override
    public void onDisable() {
        for (List<Spot> list : slices) list.clear();
        refillBatches();
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) {
            for (List<Spot> list : slices) list.clear();
            refillBatches();
            return;
        }
        if (lastWorld != mc.world) {
            // a dimension change swaps the world with no null tick in between
            lastWorld = mc.world;
            for (List<Spot> list : slices) list.clear();
        }

        // round-robin: columns are split into 8 slices by x & 7 and one slice is rescanned per tick
        int s = slice;
        slice = (slice + 1) & 7;

        int px = (int) Math.floor(mc.player.posX);
        int py = (int) Math.floor(mc.player.posY);
        int pz = (int) Math.floor(mc.player.posZ);

        int r = Math.max(8, (int) Math.min(64, range.getSettingValue()));
        List<Spot> out = new ArrayList<>();

        for (int x = px - r; x <= px + r; x++) {
            if ((x & 7) != s) continue;

            for (int z = pz - r; z <= pz + r; z++) {
                for (int y = py - 4; y <= py + 4; y++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (!mc.world.isAirBlock(pos)) continue;

                    Block below = mc.world.getBlockState(pos.down()).getBlock();
                    if (below.isPassable(mc.world, pos.down())) continue;

                    if (mc.world.getLightFor(EnumSkyBlock.BLOCK, pos) >= lightLevel.getSettingValue().intValue() + 1) continue;

                    // sky light > 0 means the spot can spawn hostiles at night: draw it in potentialColor
                    int argb = mc.world.getLightFor(EnumSkyBlock.SKY, pos) > 0
                            ? potentialColor.getSettingValue()
                            : color.getSettingValue();
                    out.add(new Spot(pos.getX(), pos.getY(), pos.getZ(), argb));
                }
            }
        }

        slices[s] = out;
        refillBatches();
    }

    // the spots only change in onUpdate, so the colour batches are refilled there and just drawn per frame
    private void refillBatches() {
        java.util.Arrays.fill(DRAW_COLOR, 0); // a fresh colour set every refill
        for (int i = 0; i < DRAW_BATCH.length; i++) DRAW_BATCH[i].clear();
        for (List<Spot> sliceList : slices) {
            for (Spot spot : sliceList) {
                List<AxisAlignedBB> batch = spot.batch();
                if (batch == null || batch.isEmpty()) continue;
                getBatch(spot.argb).addAll(batch);
            }
        }
    }

    @Override
    public void onRender3D(float partialTicks) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) return;
        if (!WorldRenderUtil.overlaysReady()) return; // stale viewerPos window after world load

        boolean throughWalls = throughWallsSetting.getSettingValue();
        for (int i = 0; i < DRAW_BATCH.length; i++) {
            if (!DRAW_BATCH[i].isEmpty()) {
                WorldRenderUtil.drawBoxes(DRAW_BATCH[i], DRAW_COLOR[i], throughWalls);
            }
        }
    }

    @Override
    public void onWorldUnload() {
        lastWorld = null;
    }
}
