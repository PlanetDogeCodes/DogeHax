package dev.dogehax.feature.impl.misc;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.settings.impl.ModeSetting;
import dev.dogehax.util.WorldRenderUtil;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class NukerFeature extends Feature {

    public static DoubleSetting range = new DoubleSetting("Range", 4, 1, 6, 0.1);
    public static DoubleSetting blocksPerTick = new DoubleSetting("Blocks Per Tick", 1, 1, 10, 1);
    public static DoubleSetting delay = new DoubleSetting("Delay", 0, 0, 20, 1);
    public static ModeSetting<NukeMode> mode = new ModeSetting<>("Mode", NukeMode.Flatten);
    public static BooleanSetting skipUnbreakables = new BooleanSetting("Skip Unbreakables", true);
    public static BooleanSetting swing = new BooleanSetting("Swing", true);
    public static ModeSetting<SortMode> sortMode = new ModeSetting<>("SortMode", SortMode.Closest);
    public static DoubleSetting wallRange = new DoubleSetting("WallRange", 4, 0, 6, 0.25);
    public static BooleanSetting renderTargets = new BooleanSetting("RenderTargets", false);

    public static dev.dogehax.settings.impl.BlockFilterSetting filter =
            new dev.dogehax.settings.impl.BlockFilterSetting("Filter");

    // Flatten never mines below your feet, Smash only hardness-0 blocks
    public enum NukeMode { All, Flatten, Smash }

    public enum SortMode { Closest, Furthest, TopDown, None }

    private int timer = 0;
    private int scanTick = 0;
    private int lastPX = Integer.MIN_VALUE, lastPY, lastPZ;
    private final List<BlockPos> targets = new ArrayList<>();
    private net.minecraft.world.World lastWorld;

    public NukerFeature() {
        super("Nuker", Category.Miscellaneous, "Automatically breaks all blocks around you");
        settings.add(range);
        settings.add(blocksPerTick);
        settings.add(delay);
        settings.add(mode);
        settings.add(skipUnbreakables);
        settings.add(swing);
        settings.add(sortMode);
        settings.add(wallRange);
        settings.add(renderTargets);
        settings.add(filter);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        // after a dimension change or relog the cached targets belong to the old world
        if (mc.world != lastWorld) {
            lastWorld = mc.world;
            targets.clear();
            lastPX = lastPY = lastPZ = Integer.MIN_VALUE;
            scanTick = 0;
        }
        if (timer > 0) {
            timer--;
            return;
        }
        if (mc.player == null || mc.world == null || mc.playerController == null) return;
        if (mc.currentScreen != null) return;
        if (mc.player.isSpectator()) return;

        int px = MathHelper.floor(mc.player.posX);
        int py = MathHelper.floor(mc.player.posY);
        int pz = MathHelper.floor(mc.player.posZ);
        int r = (int) Math.ceil(range.getSettingValue());
        double rangeSq = range.getSettingValue() * range.getSettingValue();

        boolean moved = px != lastPX || py != lastPY || pz != lastPZ;
        if (moved || scanTick <= 0) {
            // not on targets.isEmpty(): an empty area would then rescan every tick
            lastPX = px;
            lastPY = py;
            lastPZ = pz;
            scanTick = 5;
            targets.clear();
            for (int dx = -r; dx <= r; dx++) {
                for (int dy = -r; dy <= r; dy++) {
                    for (int dz = -r; dz <= r; dz++) {
                        int bx = px + dx, by = py + dy, bz = pz + dz;
                        if (mc.player.getDistanceSq(bx + 0.5, by + 0.5, bz + 0.5) > rangeSq) continue;
                        BlockPos pos = new BlockPos(bx, by, bz);
                        if (!isBreakableTarget(mc, pos)) continue;
                        targets.add(pos);
                    }
                }
            }
            switch (sortMode.getSettingValue()) {
                case Furthest:
                    targets.sort(Comparator.comparingDouble(
                            p -> -mc.player.getDistanceSq(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5)));
                    break;
                case TopDown:
                    targets.sort(Comparator.comparingDouble(p -> -p.getY()));
                    break;
                case None:
                    break;
                default:
                    targets.sort(Comparator.comparingDouble(
                            p -> mc.player.getDistanceSq(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5)));
            }
        } else {
            scanTick--;
        }
        if (targets.isEmpty()) return;

        targets.removeIf(pos -> mc.player.getDistanceSq(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > rangeSq
                || mc.world.isAirBlock(pos) || !isBreakableTarget(mc, pos));
        if (targets.isEmpty()) return;

        int broken = 0;
        for (BlockPos pos : targets) {
            if (broken >= blocksPerTick.getSettingValue().intValue()) break;

            EnumFacing side = facingFromPlayerTo(mc, pos);
            mc.playerController.clickBlock(pos, side);
            // an insta-mined block is already air; damaging it would send dig packets at air
            if (!mc.world.isAirBlock(pos)) {
                mc.playerController.onPlayerDamageBlock(pos, side);
            }
            if (swing.getSettingValue()) mc.player.swingArm(EnumHand.MAIN_HAND);
            broken++;

            if (!instaBreakable(mc, pos)) break;
        }

        int delayTicks = (int) delay.getSettingValue().doubleValue();
        if (broken > 0 && delayTicks > 0) timer = delayTicks;
    }

    @Override
    public void onRender3D(float partialTicks) {
        if (!renderTargets.getSettingValue()) return;
        List<AxisAlignedBB> batch = new ArrayList<>(targets.size());
        for (BlockPos pos : targets) {
            batch.add(new AxisAlignedBB(
                    pos.getX(), pos.getY(), pos.getZ(),
                    pos.getX() + 1, pos.getY() + 1, pos.getZ() + 1));
        }
        WorldRenderUtil.drawBoxes(batch, 0x80FF0000, true);
    }

    @Override
    public void onDisable() {
        super.onDisable();
        timer = 0;
        targets.clear();
        scanTick = 0;
        lastPX = Integer.MIN_VALUE;
    }

    private boolean isBreakableTarget(Minecraft mc, BlockPos pos) {
        if (!mc.world.isBlockLoaded(pos)) return false;
        IBlockState state = mc.world.getBlockState(pos);
        if (state.getMaterial().isLiquid() || !state.getMaterial().isSolid()) return false;
        if (!filter.passes(state.getBlock())) return false;
        if (mode.getSettingValue() == NukeMode.Flatten && pos.getY() < mc.player.getPosition().getY()) {
            return false;
        }
        if (mode.getSettingValue() == NukeMode.Smash
                && state.getBlockHardness(mc.world, pos) != 0.0F) {
            return false;
        }
        double wall = wallRange.getSettingValue();
        if (wall < range.getSettingValue()) {
            double distSq = mc.player.getDistanceSq(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
            if (distSq > wall * wall && !hasLineOfSight(mc, pos)) return false;
        }
        float hardness = state.getBlockHardness(mc.world, pos);
        if (hardness < 0.0F) return false; // negative hardness is unbreakable (bedrock, portal frames)
        if (skipUnbreakables.getSettingValue()
                && (state.getBlock() == Blocks.OBSIDIAN || state.getBlock() == Blocks.BEDROCK)) {
            return false;
        }
        return true;
    }

    private static boolean instaBreakable(Minecraft mc, BlockPos pos) {
        return mc.world.getBlockState(pos).getPlayerRelativeBlockHardness(mc.player, mc.world, pos) >= 1.0F;
    }

    private static boolean hasLineOfSight(Minecraft mc, BlockPos pos) {
        Vec3d eye = new Vec3d(mc.player.posX, mc.player.posY + mc.player.getEyeHeight(), mc.player.posZ);
        Vec3d center = new Vec3d(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        RayTraceResult hit = mc.world.rayTraceBlocks(eye, center);
        return hit == null || hit.typeOfHit != RayTraceResult.Type.BLOCK
                || pos.equals(hit.getBlockPos());
    }

    private static EnumFacing facingFromPlayerTo(Minecraft mc, BlockPos pos) {
        float vx = (float) (mc.player.posX - (pos.getX() + 0.5));
        float vy = (float) (mc.player.posY + mc.player.getEyeHeight() - (pos.getY() + 0.5));
        float vz = (float) (mc.player.posZ - (pos.getZ() + 0.5));
        return EnumFacing.getFacingFromVector(vx, vy, vz);
    }

    @Override
    public void onWorldUnload() {
        lastWorld = null;
    }
}
