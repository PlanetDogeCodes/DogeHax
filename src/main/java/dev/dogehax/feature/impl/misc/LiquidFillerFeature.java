package dev.dogehax.feature.impl.misc;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.settings.impl.ModeSetting;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class LiquidFillerFeature extends Feature {

    public static DoubleSetting radius = new DoubleSetting("Radius", 4, 1, 6, 0.1);
    public static DoubleSetting depth = new DoubleSetting("Depth", 4, 1, 16, 1);
    public static DoubleSetting blocksPerTick = new DoubleSetting("Blocks Per Tick", 1, 1, 10, 1);
    public static DoubleSetting delay = new DoubleSetting("Delay", 0, 0, 20, 1);
    public static ModeSetting<PlaceIn> placeIn = new ModeSetting<>("PlaceIn", PlaceIn.Both);
    public static BooleanSetting swing = new BooleanSetting("Swing", true);

    public enum PlaceIn { Both, Water, Lava }

    private int timer = 0;

    private int scanTick = 0;
    private double lastX = Double.NaN, lastY = Double.NaN, lastZ = Double.NaN;
    private final List<BlockPos> cachedLiquids = new ArrayList<>();

    public LiquidFillerFeature() {
        super("LiquidFiller", Category.Miscellaneous, "Fills nearby liquid source blocks with blocks from your hotbar");
        settings.add(radius);
        settings.add(depth);
        settings.add(blocksPerTick);
        settings.add(delay);
        settings.add(placeIn);
        settings.add(swing);
    }

    @Override
    public void onUpdate() {
        if (timer > 0) {
            timer--;
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null || mc.playerController == null) return;

        if (mc.currentScreen != null) return;
        if (mc.player.isSpectator()) return;

        int slot = findBlockSlot(mc);
        if (slot < 0) return;

        int px = MathHelper.floor(mc.player.posX);
        int py = MathHelper.floor(mc.player.posY);
        int pz = MathHelper.floor(mc.player.posZ);
        int r = (int) Math.ceil(radius.getSettingValue());
        int d = (int) Math.max(1, depth.getSettingValue().intValue());
        double radiusSq = radius.getSettingValue() * radius.getSettingValue();

        // rescan at most every 5 ticks; the full scan is ~2.7k block reads at max settings
        if (scanTick <= 0 || lastX != px || lastY != py || lastZ != pz) {
            scanTick = 5;
            lastX = px; lastY = py; lastZ = pz;
            cachedLiquids.clear();
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (dx * dx + dz * dz > radiusSq) continue;
                    for (int dy = 0; dy < d; dy++) {
                        BlockPos pos = new BlockPos(px + dx, py - dy, pz + dz);
                        if (!mc.world.isBlockLoaded(pos)) continue;
                        if (isLiquidSource(mc, pos)) cachedLiquids.add(pos);
                    }
                }
            }
            cachedLiquids.sort(Comparator.comparingDouble(
                    q -> mc.player.getDistanceSq(q.getX() + 0.5, q.getY() + 0.5, q.getZ() + 0.5)));
        } else {
            scanTick--;
        }
        if (cachedLiquids.isEmpty()) return;
        List<BlockPos> liquids = cachedLiquids;

        AxisAlignedBB playerBox = mc.player.getEntityBoundingBox();

        int prevSlot = dev.dogehax.util.InvUtils.swap(slot);
        int placed = 0;
        try {
            for (BlockPos pos : liquids) {
                if (placed >= blocksPerTick.getSettingValue().intValue()) break;
                if (playerBox != null && playerBox.intersectsWith(new AxisAlignedBB(pos))) continue;
                if (place(mc, pos)) placed++;
            }
        } finally {
            // swapBack also re-syncs the server's held item
            dev.dogehax.util.InvUtils.swapBack(prevSlot);
        }

        if (placed > 0) {
            if (swing.getSettingValue()) mc.player.swingArm(EnumHand.MAIN_HAND);
            int delayTicks = (int) delay.getSettingValue().doubleValue();
            if (delayTicks > 0) timer = delayTicks;
        }
    }

    @Override
    public void onDisable() {
        super.onDisable();
        timer = 0;
    }

    private static boolean isLiquidSource(Minecraft mc, BlockPos pos) {
        IBlockState state = mc.world.getBlockState(pos);
        if (!state.getMaterial().isLiquid()) return false;
        boolean isWater = state.getMaterial() == net.minecraft.block.material.Material.WATER;
        boolean isLava = state.getMaterial() == net.minecraft.block.material.Material.LAVA;
        if (placeIn.getSettingValue() == PlaceIn.Water && !isWater) return false;
        if (placeIn.getSettingValue() == PlaceIn.Lava && !isLava) return false;
        // LEVEL 0 is a source, higher levels are flowing
        return state.getBlock() instanceof BlockLiquid
                && ((Integer) state.getValue(BlockLiquid.LEVEL)) == 0;
    }

    private static final EnumFacing[] PLACE_ORDER = { EnumFacing.DOWN, EnumFacing.NORTH, EnumFacing.SOUTH,
            EnumFacing.WEST, EnumFacing.EAST, EnumFacing.UP };

    private static boolean place(Minecraft mc, BlockPos liquidPos) {
        // clicking the block below the liquid is the most reliable, so try it first
        for (EnumFacing dir : PLACE_ORDER) {
            BlockPos neighbor = liquidPos.offset(dir);
            if (!mc.world.isBlockLoaded(neighbor)) continue;
            IBlockState nState = mc.world.getBlockState(neighbor);
            if (nState.getMaterial().isLiquid() || !nState.getMaterial().isSolid()) continue;
            // interactive blocks swallow the click and open a GUI instead of placing
            if (nState.getBlock().hasTileEntity()
                    || nState.getBlock() instanceof net.minecraft.block.BlockButton
                    || nState.getBlock() instanceof net.minecraft.block.BlockDoor) {
                continue;
            }

            EnumFacing side = dir.getOpposite();
            Vec3d hitVec = new Vec3d(
                    neighbor.getX() + 0.5 + side.getFrontOffsetX() * 0.5,
                    neighbor.getY() + 0.5 + side.getFrontOffsetY() * 0.5,
                    neighbor.getZ() + 0.5 + side.getFrontOffsetZ() * 0.5);

            EnumActionResult result = mc.playerController.processRightClickBlock(
                    mc.player, mc.world, neighbor, side, hitVec, EnumHand.MAIN_HAND);
            return result == EnumActionResult.SUCCESS;
        }
        return false;
    }

    private static int findBlockSlot(Minecraft mc) {
        for (int i = 0; i < 9; i++) {
            ItemStack stack = mc.player.inventory.mainInventory.get(i);
            if (stack.func_190926_b()) continue;
            if (stack.getItem() instanceof ItemBlock) return i;
        }
        return -1;
    }
}
