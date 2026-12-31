package dev.dogehax.feature.impl.misc;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.ColorSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.util.WorldRenderUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.EnumSkyBlock;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class SpawnProoferFeature extends Feature {

    public static DoubleSetting range = new DoubleSetting("Range", 16, 4, 32, 1);
    public static DoubleSetting lightLevel = new DoubleSetting("LightLevel", 7, 0, 15, 1); // 0 shows every spot, 7 is the vanilla hostile spawn gate
    public static BooleanSetting render = new BooleanSetting("Render", true);
    public static BooleanSetting chatCount = new BooleanSetting("Chat Count", false);
    public static ColorSetting color = new ColorSetting("Color", 0x80FF0000);

    private static final int VERTICAL_SPAN = 16;
    private static final int MAX_RENDERED = 96;

    private final List<BlockPos> spots = new ArrayList<>();
    private final List<BlockPos> found = new ArrayList<>();
    // scan cursors: the world only reads their coordinates
    private final BlockPos SCAN = new BlockPos(0, 0, 0);
    private final BlockPos BELOW = new BlockPos(0, 0, 0);
    private int bandTick = 0;
    private int lastCount = -1;

    public SpawnProoferFeature() {
        super("SpawnProofer", Category.Miscellaneous, "Highlights positions where hostile mobs can spawn");
        settings.add(lightLevel);
        settings.add(range);
        settings.add(render);
        settings.add(chatCount);
        settings.add(color);
    }

    @Override
    public void onUpdate() {
        // one dy-band per tick so a full sweep never stalls a frame
        int band = (bandTick++ % (2 * VERTICAL_SPAN + 1)) - VERTICAL_SPAN;

        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) {
            spots.clear();
            lastCount = -1;
            return;
        }

        int px = MathHelper.floor(mc.player.posX);
        int py = MathHelper.floor(mc.player.posY);
        int pz = MathHelper.floor(mc.player.posZ);
        int r = Math.max(1, range.getSettingValue().intValue());
        double rSq = (double) r * r;

        List<BlockPos> found = this.found;
        found.clear();
        for (int i = 0; i < spots.size(); i++) {
            BlockPos keep = spots.get(i);
            int dy = keep.getY() - py;
            // spots outside the span are dropped: they left the scanned column for good
            if (dy != band && dy >= -VERTICAL_SPAN && dy <= VERTICAL_SPAN) {
                found.add(keep);
            }
        }
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if ((double) (dx * dx + dz * dz) > rSq) continue;
                int y = py + band;
                if (y < 0 || y > 255) continue;
                SCAN.setPos(px + dx, y, pz + dz);
                if (!mc.world.isBlockLoaded(SCAN)) continue;
                if (!mc.world.isAirBlock(SCAN)) continue;
                BELOW.setPos(px + dx, y - 1, pz + dz);
                if (!mc.world.getBlockState(BELOW).isNormalCube()) continue;
                if (mc.world.getLightFor(EnumSkyBlock.BLOCK, SCAN) >= lightLevel.getSettingValue().intValue() + 1) continue;
                // sky light 8 with nothing subtracted is full daylight: never spawnable
                if (mc.world.getLightFor(EnumSkyBlock.SKY, SCAN) >= 8
                        && mc.world.getSkylightSubtracted() == 0) continue;
                found.add(new BlockPos(SCAN.getX(), SCAN.getY(), SCAN.getZ()));
            }
        }

        // announce only on the last band of a pass, not on every band tick
        if (band == VERTICAL_SPAN) {
            if (chatCount.getSettingValue() && found.size() != lastCount) {
                lastCount = found.size();
                if (mc.ingameGUI != null) {
                    mc.ingameGUI.getChatGUI().printChatMessage(new TextComponentString(
                            "[DogeHax] SpawnProofer: " + lastCount + " spawnable spot(s) within " + r + " blocks"));
                }
            } else if (found.size() != lastCount) {
                lastCount = found.size();
            }
        }

        spots.clear();
        if (found.size() > MAX_RENDERED) {
            found.sort(Comparator.comparingDouble(
                    p -> mc.player.getDistanceSq(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5)));
            spots.addAll(found.subList(0, MAX_RENDERED));
        } else {
            spots.addAll(found);
        }
    }

    @Override
    public void onRender3D(float partialTicks) {
        if (!render.getSettingValue()) return;
        int argb = color.getSettingValue();
        java.util.List<AxisAlignedBB> batch = new java.util.ArrayList<>(spots.size());
        for (BlockPos pos : spots) {
            batch.add(new AxisAlignedBB(
                    pos.getX(), pos.getY(), pos.getZ(),
                    pos.getX() + 1, pos.getY() + 1, pos.getZ() + 1));
        }
        WorldRenderUtil.drawBoxes(batch, argb, true);
    }

    @Override
    public void onDisable() {
        super.onDisable();
        spots.clear();
        lastCount = -1;
        bandTick = 0;
    }
}
