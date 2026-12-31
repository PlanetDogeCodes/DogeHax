package dev.dogehax.feature.impl.misc;

import dev.dogehax.Category;
import dev.dogehax.event.Event;
import dev.dogehax.event.impl.EventSendPacket;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.util.WorldRenderUtil;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.CPacketPlayerDigging;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class VeinMinerFeature extends Feature {

    public static DoubleSetting maxBlocks = new DoubleSetting("Max Blocks", 32, 1, 128, 1);
    public static DoubleSetting delay = new DoubleSetting("Delay", 0, 0, 20, 1);
    public static BooleanSetting includeDiagonals = new BooleanSetting("Diagonals", false);

    public static dev.dogehax.settings.impl.BlockFilterSetting filter =
            new dev.dogehax.settings.impl.BlockFilterSetting("Filter");
    public static BooleanSetting render = new BooleanSetting("Render", true);

    private final List<BlockPos> queue = new ArrayList<>();
    private final Set<BlockPos> queuedSet = new HashSet<>();
    private Block veinBlock = null;
    private int timer = 0;
    // our own clickBlock fires START_DESTROY_BLOCK back through onEvent; this guard blocks it
    private boolean selfClick = false;

    public VeinMinerFeature() {
        super("VeinMiner", Category.Miscellaneous, "Mines whole veins of the block you start breaking");
        settings.add(maxBlocks);
        settings.add(delay);
        settings.add(includeDiagonals);
        settings.add(filter);
        settings.add(render);
    }

    private static Feature nukerModule;
    private static Feature excavatorModule;
    private static Feature autoCityModule;

    @Override
    public void onEvent(Event e) {
        if (!(e instanceof EventSendPacket)) return;
        Packet<?> packet = ((EventSendPacket) e).packet;
        if (!(packet instanceof CPacketPlayerDigging)) return;
        CPacketPlayerDigging dig = (CPacketPlayerDigging) packet;
        if (dig.getAction() != CPacketPlayerDigging.Action.START_DESTROY_BLOCK) return;
        if (selfClick) return;

        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) return;
        // NoSlow sends synthetic dig packets while an item is in use; never treat them as a click
        if (mc.player.isHandActive()) return;

        // stand down while Nuker or Excavator work: their dig packets would start a vein
        if (dev.dogehax.DogeHax.featureManager != null) {
            if (nukerModule == null) nukerModule = dev.dogehax.DogeHax.featureManager.getFeature(NukerFeature.class);
            if (nukerModule != null && nukerModule.isEnabled()) return;
            if (excavatorModule == null) excavatorModule = dev.dogehax.DogeHax.featureManager.getFeature(ExcavatorFeature.class);
            if (excavatorModule != null && excavatorModule.isEnabled()) return;
            // AutoCity digs on its own too
            if (autoCityModule == null) autoCityModule = dev.dogehax.DogeHax.featureManager
                            .getFeature(dev.dogehax.feature.impl.combat.AutoCityFeature.class);
            if (autoCityModule != null && autoCityModule.isEnabled()) return;
        }

        BlockPos pos = dig.getPosition();
        if (queuedSet.contains(pos)) return;

        startVein(mc, pos);
    }

    @Override
    public void onUpdate() {
        if (dev.dogehax.DogeHax.featureManager != null) {
            Feature nuker = dev.dogehax.DogeHax.featureManager.getFeature(NukerFeature.class);
            Feature excavator = dev.dogehax.DogeHax.featureManager.getFeature(ExcavatorFeature.class);
            Feature autoCity = dev.dogehax.DogeHax.featureManager.getFeature(dev.dogehax.feature.impl.combat.AutoCityFeature.class);
            boolean standDown = (nuker != null && nuker.isEnabled()) || (excavator != null && excavator.isEnabled())
                    || (autoCity != null && autoCity.isEnabled());
            if (standDown) {
                queue.clear();
                queuedSet.clear();
                veinBlock = null;
                return;
            }
        }

        if (timer > 0) {
            timer--;
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null || mc.playerController == null) return;
        if (mc.currentScreen != null) return;
        if (mc.player.isSpectator()) return;
        if (veinBlock == null) return;
        if (queue.isEmpty()) {
            // reset so positions found but never queued (vein over Max Blocks) can start a new vein
            queue.clear();
            queuedSet.clear();
            veinBlock = null;
            return;
        }

        // 20.25 is 4.5 squared, the vanilla block interaction reach
        queue.removeIf(pos -> mc.player.getDistanceSq(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 20.25
                || mc.world.getBlockState(pos).getBlock() != veinBlock);
        queuedSet.retainAll(queue);
        if (queue.isEmpty()) {
            veinBlock = null;
            return;
        }

        queue.sort(Comparator.comparingDouble(
                p -> mc.player.getDistanceSq(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5)));

        BlockPos pos = queue.remove(0);
        queuedSet.remove(pos);

        float vx = (float) (mc.player.posX - (pos.getX() + 0.5));
        float vy = (float) (mc.player.posY + mc.player.getEyeHeight() - (pos.getY() + 0.5));
        float vz = (float) (mc.player.posZ - (pos.getZ() + 0.5));
        EnumFacing side = EnumFacing.getFacingFromVector(vx, vy, vz);

        selfClick = true;
        try {
            mc.playerController.clickBlock(pos, side);
            // an insta-mined block is already air; damaging it would send dig packets at air
            if (!mc.world.isAirBlock(pos)) {
                mc.playerController.onPlayerDamageBlock(pos, side);
            }
            mc.player.swingArm(EnumHand.MAIN_HAND);
        } finally {
            selfClick = false;
        }

        int delayTicks = (int) delay.getSettingValue().doubleValue();
        if (delayTicks > 0) timer = delayTicks;
    }

    @Override
    public void onRender3D(float partialTicks) {
        if (!render.getSettingValue()) return;
        java.util.List<AxisAlignedBB> batch = new java.util.ArrayList<>(queue.size());
        for (BlockPos pos : queue) {
            batch.add(new AxisAlignedBB(
                    pos.getX(), pos.getY(), pos.getZ(),
                    pos.getX() + 1, pos.getY() + 1, pos.getZ() + 1));
        }
        WorldRenderUtil.drawBoxes(batch, 0x80FF0000, true);
    }

    @Override
    public void onDisable() {
        super.onDisable();
        queue.clear();
        queuedSet.clear();
        veinBlock = null;
        timer = 0;
    }

    private void startVein(Minecraft mc, BlockPos pos) {
        if (!mc.world.isBlockLoaded(pos)) return;
        IBlockState state = mc.world.getBlockState(pos);
        if (state.getBlockHardness(mc.world, pos) < 0.0F) return;
        if (!filter.passes(state.getBlock())) return;

        veinBlock = state.getBlock();
        queue.clear();
        queuedSet.clear();

        int limit = Math.max(1, maxBlocks.getSettingValue().intValue());
        Deque<BlockPos> frontier = new ArrayDeque<>();
        frontier.add(pos);
        queuedSet.add(pos);

        int[][] offs = neighbourTable();
        while (!frontier.isEmpty() && queue.size() < limit) {
            BlockPos cur = frontier.poll();
            queue.add(cur);

            for (int[] off : offs) {
                if (queue.size() + frontier.size() >= limit) break;
                BlockPos next = cur.add(off[0], off[1], off[2]);
                if (next.getY() < 0 || next.getY() > 255) continue;
                if (!mc.world.isBlockLoaded(next)) continue;
                if (queuedSet.contains(next)) continue;
                if (mc.player.getDistanceSq(next.getX() + 0.5, next.getY() + 0.5, next.getZ() + 0.5) > 20.25) continue;
                if (mc.world.getBlockState(next).getBlock() != veinBlock) continue;
                queuedSet.add(next);
                frontier.add(next);
            }
        }
        queuedSet.addAll(queue);
    }

    private static int[][] cachedNeighbours;
    private static boolean cachedNeighboursDiag;

    private static int[][] neighbourTable() {
        boolean diag = includeDiagonals.getSettingValue();
        if (cachedNeighbours == null || diag != cachedNeighboursDiag) {
            cachedNeighbours = neighbours();
            cachedNeighboursDiag = diag;
        }
        return cachedNeighbours;
    }

    private static int[][] neighbours() {
        if (!includeDiagonals.getSettingValue()) {
            return new int[][] { { 1, 0, 0 }, { -1, 0, 0 }, { 0, 1, 0 }, { 0, -1, 0 }, { 0, 0, 1 }, { 0, 0, -1 } };
        }
        int[][] out = new int[26][];
        int i = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dy == 0 && dz == 0) continue;
                    out[i++] = new int[] { dx, dy, dz };
                }
            }
        }
        return out;
    }
}
