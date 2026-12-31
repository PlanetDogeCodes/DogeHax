package dev.dogehax.feature.impl.render;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.ColorSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.util.WorldRenderUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.List;

public class VoidESPFeature extends Feature {

    public static DoubleSetting horizontalRadius = new DoubleSetting("HorizontalRadius", 32, 4, 64, 4);
    public static BooleanSetting airOnly = new BooleanSetting("AirOnly", true);
    public static DoubleSetting holeHeight = new DoubleSetting("HoleHeight", 1, 1, 5, 1);
    public static ColorSetting color = new ColorSetting("Color", 0xCCE119FF);

    private static class Slice {
        final List<BlockPos> holes = new ArrayList<>();
        // the same holes as boxes, built once per scan instead of once per frame
        final List<AxisAlignedBB> boxes = new ArrayList<>();

        void clear() {
            holes.clear();
            boxes.clear();
        }
    }

    private final Slice[] slices = new Slice[8];
    private final List<AxisAlignedBB> flat = new ArrayList<>();
    private Object lastWorld = null;
    private int slice = 0;

    public VoidESPFeature() {
        super("VoidESP", Category.Render, "Draws boxes over holes that lead into the void");
        settings.add(horizontalRadius);
        settings.add(airOnly);
        settings.add(holeHeight);
        settings.add(color);
        for (int i = 0; i < 8; i++) slices[i] = new Slice();
    }

    @Override
    public void onDisable() {
        for (Slice s : slices) s.clear();
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) {
            for (Slice s : slices) s.clear();
            return;
        }
        if (lastWorld != mc.world) {
            // a dimension change swaps the world with no null tick in between
            lastWorld = mc.world;
            for (Slice s : slices) s.clear();
        }

        // the End has no bedrock floor, so a scan would flag almost every column
        if (mc.player.dimension == 1) {
            for (Slice s : slices) s.clear();
            return;
        }

        // round-robin: columns are split into 8 slices by x & 7 and one slice is rescanned per tick
        int s = slice;
        slice = (slice + 1) & 7;

        int px = (int) Math.floor(mc.player.posX);
        int pz = (int) Math.floor(mc.player.posZ);
        int r = (int) Math.min(64, horizontalRadius.getSettingValue());

        // the floor is y=0; on the nether roof (above y=120) the holes are in the y=127 layer
        boolean roof = mc.player.dimension == -1 && mc.player.posY > 120.0D;
        int y = roof ? 127 : 0;

        List<BlockPos> out = new ArrayList<>();
        for (int x = px - r; x <= px + r; x++) {
            if ((x & 7) != s) continue;
            for (int z = pz - r; z <= pz + r; z++) {
                if (isVoidHole(mc, x, y, z, roof)) {
                    out.add(new BlockPos(x, y, z));
                }
            }
        }
        slices[s].clear();
        slices[s].holes.addAll(out);
        List<AxisAlignedBB> boxes = slices[s].boxes;
        for (BlockPos pos : out) {
            boxes.add(new AxisAlignedBB(
                    pos.getX(), pos.getY(), pos.getZ(),
                    pos.getX() + 1, pos.getY() + 1, pos.getZ() + 1));
        }
    }

    // the floor is checked upwards and the nether roof downwards
    private boolean isVoidHole(Minecraft mc, int x, int y, int z, boolean roof) {
        int hh = Math.max(1, holeHeight.getSettingValue().intValue());
        for (int i = 0; i < hh; i++) {
            BlockPos pos = new BlockPos(x, roof ? y - i : y + i, z);
            if (airOnly.getSettingValue()) {
                if (!mc.world.isAirBlock(pos)) return false;
            } else if (mc.world.getBlockState(pos).getBlock() == Blocks.BEDROCK) {
                return false;
            }
        }
        return true;
    }

    @Override
    public void onRender3D(float partialTicks) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) return;
        // stale viewerPos window right after a world load
        if (!WorldRenderUtil.overlaysReady()) return;

        List<AxisAlignedBB> boxes = flat;
        boxes.clear();
        for (Slice s : slices) boxes.addAll(s.boxes);
        WorldRenderUtil.drawBoxes(boxes, color.getSettingValue(), true);
    }

    @Override
    public void onWorldUnload() {
        lastWorld = null;
    }
}
