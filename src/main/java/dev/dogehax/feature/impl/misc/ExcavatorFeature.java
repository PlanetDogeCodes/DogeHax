package dev.dogehax.feature.impl.misc;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class ExcavatorFeature extends Feature {

    public static DoubleSetting size = new DoubleSetting("Size", 3, 1, 10, 1);
    public static DoubleSetting depth = new DoubleSetting("Depth", 4, 1, 16, 1);

    public static dev.dogehax.settings.impl.BlockFilterSetting filter =
            new dev.dogehax.settings.impl.BlockFilterSetting("Filter");
    public static DoubleSetting blocksPerTick = new DoubleSetting("Blocks Per Tick", 1, 1, 10, 1);
    public static DoubleSetting delay = new DoubleSetting("Delay", 0, 0, 20, 1);
    public static BooleanSetting skipUnbreakables = new BooleanSetting("Skip Unbreakables", true);

    private int timer = 0;
    private int scanTick = 0;
    private int lastPX = Integer.MIN_VALUE, lastPY, lastPZ;
    private EnumFacing lastFacing = null;
    private final List<BlockPos> targets = new ArrayList<>();
    private net.minecraft.world.World lastWorld;

    public ExcavatorFeature() {
        super("Excavator", Category.Miscellaneous, "Excavates a cuboid tunnel in the direction you face");
        settings.add(size);
        settings.add(filter);
        settings.add(depth);
        settings.add(blocksPerTick);
        settings.add(delay);
        settings.add(skipUnbreakables);
    }

    @Override
    public void onUpdate() {
        if (timer > 0) {
            timer--;
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        // after a dimension change or relog the cached targets belong to the old world
        if (mc.world != lastWorld) {
            lastWorld = mc.world;
            targets.clear();
            lastPX = Integer.MIN_VALUE;
            lastFacing = null;
            scanTick = 0;
        }
        if (mc.player == null || mc.world == null || mc.playerController == null) return;
        if (mc.currentScreen != null) return;
        if (mc.player.isSpectator()) return;

        EnumFacing facing = mc.player.getHorizontalFacing();
        EnumFacing perp = facing.rotateY();

        int baseX = MathHelper.floor(mc.player.posX);
        int baseY = MathHelper.floor(mc.player.posY);
        int baseZ = MathHelper.floor(mc.player.posZ);

        boolean moved = baseX != lastPX || baseY != lastPY || baseZ != lastPZ || facing != lastFacing;
        if (moved || scanTick <= 0) {
            // not on targets.isEmpty(): an empty shaft would then rescan every tick
            lastPX = baseX;
            lastPY = baseY;
            lastPZ = baseZ;
            lastFacing = facing;
            scanTick = 5;
            targets.clear();

            int s = Math.max(1, size.getSettingValue().intValue());
            int half = (s - 1) / 2;
            int d = Math.max(1, depth.getSettingValue().intValue());

            for (int forward = 0; forward < d; forward++) {
                for (int across = -half; across <= s - 1 - half; across++) {
                    for (int up = 0; up < s; up++) {
                        BlockPos pos = new BlockPos(
                                baseX + facing.getFrontOffsetX() * forward + perp.getFrontOffsetX() * across,
                                baseY + up,
                                baseZ + facing.getFrontOffsetZ() * forward + perp.getFrontOffsetZ() * across);
                        if (!isBreakableTarget(mc, pos)) continue;
                        targets.add(pos);
                    }
                }
            }
            targets.sort(Comparator.comparingDouble(
                    p -> mc.player.getDistanceSq(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5)));
        } else {
            scanTick--;
        }
        // only the head is revalidated every tick; the rest wait for the next scan
        while (!targets.isEmpty() && !isBreakableTarget(mc, targets.get(0))) {
            targets.remove(0);
        }
        if (targets.isEmpty()) return;

        int broken = 0;
        for (BlockPos pos : targets) {
            if (broken >= blocksPerTick.getSettingValue().intValue()) break;

            float vx = (float) (mc.player.posX - (pos.getX() + 0.5));
            float vy = (float) (mc.player.posY + mc.player.getEyeHeight() - (pos.getY() + 0.5));
            float vz = (float) (mc.player.posZ - (pos.getZ() + 0.5));
            EnumFacing side = EnumFacing.getFacingFromVector(vx, vy, vz);

            mc.playerController.clickBlock(pos, side);
            // an insta-mined block is already air; damaging it would send dig packets at air
            if (!mc.world.isAirBlock(pos)) {
                mc.playerController.onPlayerDamageBlock(pos, side);
            }
            mc.player.swingArm(EnumHand.MAIN_HAND);
            broken++;

            if (mc.world.getBlockState(pos).getPlayerRelativeBlockHardness(mc.player, mc.world, pos) < 1.0F) {
                break; // slow block: keep focus on it
            }
        }

        int delayTicks = (int) delay.getSettingValue().doubleValue();
        if (broken > 0 && delayTicks > 0) timer = delayTicks;
    }

    @Override
    public void onDisable() {
        super.onDisable();
        timer = 0;
        targets.clear();
        scanTick = 0;
        lastPX = Integer.MIN_VALUE;
        lastFacing = null;
    }

    private boolean isBreakableTarget(Minecraft mc, BlockPos pos) {
        if (!mc.world.isBlockLoaded(pos)) return false;
        IBlockState state = mc.world.getBlockState(pos);
        if (state.getMaterial().isLiquid() || !state.getMaterial().isSolid()) return false;
        if (!filter.passes(state.getBlock())) return false;
        float hardness = state.getBlockHardness(mc.world, pos);
        if (hardness < 0.0F) return false; // negative hardness is unbreakable (bedrock, portal frames)
        if (skipUnbreakables.getSettingValue()
                && (state.getBlock() == Blocks.OBSIDIAN || state.getBlock() == Blocks.BEDROCK)) {
            return false;
        }
        return true;
    }

    @Override
    public void onWorldUnload() {
        lastWorld = null;
    }
}
