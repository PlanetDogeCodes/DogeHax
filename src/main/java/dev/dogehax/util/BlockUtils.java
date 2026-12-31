package dev.dogehax.util;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

public abstract class BlockUtils {

    public static boolean isCrystalBase(Block block) {
        return block == Blocks.OBSIDIAN || block == Blocks.BEDROCK;
    }

    public static boolean isPlaceablePosition(Minecraft mc, BlockPos pos) {
        if (!mc.world.isBlockLoaded(pos)) return false;
        IBlockState state = mc.world.getBlockState(pos);
        return state.getMaterial() == net.minecraft.block.material.Material.AIR
                || state.getBlock().isReplaceable(mc.world, pos);
    }

    private static final EnumFacing[] PLACE_ORDER = { EnumFacing.UP, EnumFacing.DOWN, EnumFacing.NORTH,
            EnumFacing.SOUTH, EnumFacing.WEST, EnumFacing.EAST };

    public static boolean place(Minecraft mc, BlockPos pos, EnumHand hand, boolean rotate) {
        return place(mc, pos, hand, rotate, false);
    }

    public static boolean place(Minecraft mc, BlockPos pos, EnumHand hand, boolean rotate, boolean airPlace) {
        for (EnumFacing dir : PLACE_ORDER) {
            BlockPos neighbour = pos.offset(dir);
            if (!mc.world.isBlockLoaded(neighbour)) continue;
            IBlockState nState = mc.world.getBlockState(neighbour);
            if (!nState.getMaterial().isSolid()) continue;
            if (nState.getBlock().hasTileEntity()
                    || nState.getBlock() instanceof net.minecraft.block.BlockButton
                    || nState.getBlock() instanceof net.minecraft.block.BlockDoor
                    || nState.getBlock() instanceof net.minecraft.block.BlockLever
                    || nState.getBlock() instanceof net.minecraft.block.BlockFenceGate
                    || nState.getBlock() instanceof net.minecraft.block.BlockTrapDoor
                    || nState.getBlock() instanceof net.minecraft.block.BlockBed
                    || nState.getBlock() instanceof net.minecraft.block.BlockRedstoneDiode
                    || nState.getBlock() instanceof net.minecraft.block.BlockCake) {
                continue;
            }

            EnumFacing side = dir.getOpposite();
            Vec3d hitVec = new Vec3d(
                    neighbour.getX() + 0.5D + side.getFrontOffsetX() * 0.5D,
                    neighbour.getY() + 0.5D + side.getFrontOffsetY() * 0.5D,
                    neighbour.getZ() + 0.5D + side.getFrontOffsetZ() * 0.5D);

            if (rotate) aimAndFace(mc, hitVec);

            EnumActionResult result = mc.playerController.processRightClickBlock(
                    mc.player, mc.world, neighbour, side, hitVec, hand);
            if (result == EnumActionResult.SUCCESS) return true;
        }

        // vanilla places into a replaceable clicked position, so the target itself can be clicked
        if (airPlace && mc.world.isBlockLoaded(pos)) {
            Vec3d hitVec = new Vec3d(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D);
            if (rotate) aimAndFace(mc, hitVec);
            EnumActionResult result = mc.playerController.processRightClickBlock(
                    mc.player, mc.world, pos, EnumFacing.UP, hitVec, hand);
            return result == EnumActionResult.SUCCESS;
        }
        return false;
    }

    public static boolean interact(Minecraft mc, BlockPos pos, EnumHand hand, boolean rotate) {
        IBlockState state = mc.world.getBlockState(pos);
        if (!state.getMaterial().isSolid()) return false;
        Vec3d hitVec = new Vec3d(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D);
        Vec3d face = new Vec3d(pos.getX() + 0.5D, pos.getY() + 1.0D, pos.getZ() + 0.5D);
        if (rotate) aimPacket(mc, face);
        return mc.playerController.processRightClickBlock(
                mc.player, mc.world, pos, EnumFacing.UP, face, hand) == EnumActionResult.SUCCESS;
    }

    public static void rotateTo(Minecraft mc, Vec3d target) {
        double dx = target.xCoord - mc.player.posX;
        double dy = target.yCoord - (mc.player.posY + mc.player.getEyeHeight());
        double dz = target.zCoord - mc.player.posZ;
        double distSq = dx * dx + dz * dz;
        mc.player.rotationYaw = net.minecraft.util.math.MathHelper.wrapDegrees((float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0D));
        mc.player.rotationPitch = (float) (-Math.toDegrees(Math.atan2(dy, Math.sqrt(distSq))));
    }

    private static float lastSpoofYaw = Float.NaN;
    private static float lastSpoofPitch = Float.NaN;
    private static int lastSpoofTick = Integer.MIN_VALUE;

    private static float[] anglesTo(Minecraft mc, Vec3d target) {
        double dx = target.xCoord - mc.player.posX;
        double dy = target.yCoord - (mc.player.posY + mc.player.getEyeHeight());
        double dz = target.zCoord - mc.player.posZ;
        double distSq = dx * dx + dz * dz;
        return new float[] {
                net.minecraft.util.math.MathHelper.wrapDegrees((float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0D)),
                (float) (-Math.toDegrees(Math.atan2(dy, Math.sqrt(distSq))))
        };
    }

    // the camera only reaches the server with the end-of-tick move packet, so the look is sent as its own packet first
    public static float[] aimPacket(Minecraft mc, Vec3d target) {
        if (mc.player == null || mc.getConnection() == null) return null;
        // while Blink holds packets the spoof would not arrive first: skip without recording it
        if (dev.dogehax.feature.impl.movement.BlinkFeature.active) return null;
        // a MaceKill charge or landing owns the movement packets and would cancel the spoof
        if (dev.dogehax.feature.impl.combat.MaceKillFeature.machineActive()) return null;
        float[] a = anglesTo(mc, target);
        // dedup per tick: the next real move packet overwrites the look, so a later tick must send again
        if (a[0] == lastSpoofYaw && a[1] == lastSpoofPitch
                && lastSpoofTick == mc.player.ticksExisted) {
            return a;
        }
        lastSpoofYaw = a[0];
        lastSpoofPitch = a[1];
        lastSpoofTick = mc.player.ticksExisted;
        mc.getConnection().sendPacket(new net.minecraft.network.play.client.CPacketPlayer.Rotation(
                a[0], a[1], mc.player.onGround));
        return a;
    }

    public static void aimAndFace(Minecraft mc, Vec3d target) {
        float[] a = aimPacket(mc, target);
        // while KillAura is steering, the camera stays with it; the spoof packet above still aims the placement for the server
        if (a != null && !dev.dogehax.feature.impl.combat.KillAuraFeature.steeringNow()) {
            mc.player.rotationYaw = a[0];
            mc.player.rotationPitch = a[1];
        }
    }

    public static int findHotbarBlock(Minecraft mc, Block block) {
        for (int i = 0; i < 9; i++) {
            ItemStack s = mc.player.inventory.getStackInSlot(i);
            if (!s.func_190926_b() && s.getItem() instanceof ItemBlock
                    && ((ItemBlock) s.getItem()).getBlock() == block) {
                return i;
            }
        }
        return -1;
    }

    public static int findAnyHotbarBlock(Minecraft mc) {
        for (int i = 0; i < 9; i++) {
            ItemStack s = mc.player.inventory.getStackInSlot(i);
            if (!s.func_190926_b() && s.getItem() instanceof ItemBlock) return i;
        }
        return -1;
    }
}
