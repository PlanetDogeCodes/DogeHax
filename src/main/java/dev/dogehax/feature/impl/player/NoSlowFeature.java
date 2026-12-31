package dev.dogehax.feature.impl.player;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.ModeSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemShield;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraft.network.play.client.CPacketPlayerDigging;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.EnumFacing;

public class NoSlowFeature extends Feature {

    public enum Mode { None, Packet, Strict }

    public static ModeSetting<Mode> mode = new ModeSetting<>("Mode", Mode.Packet);
    public static BooleanSetting onlyBlocking = new BooleanSetting("OnlyBlocking", false);

    public static boolean unslowed() {
        return INSTANCE != null && INSTANCE.isEnabled()
                && mode.getSettingValue() != Mode.None
                && !blockingFilterBlocks();
    }

    private static NoSlowFeature INSTANCE;

    private static boolean blockingFilterBlocks() {
        // 1.12 shields usually live in the offhand, so read the active hand
        if (!onlyBlocking.getSettingValue()) return false;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) return true;
        ItemStack held = null;
        try {
            if (mc.player.isHandActive()) held = mc.player.getHeldItem(mc.player.getActiveHand());
        } catch (Throwable ignored) {
        }
        if (held == null || held.func_190926_b()) held = mc.player.getHeldItemMainhand();
        if (held.func_190926_b()) return true;
        return !(held.getItem() instanceof ItemShield || held.getItem() instanceof ItemSword);
    }

    private boolean wasUsing = false;

    public NoSlowFeature() {
        super("NoSlow", Category.Player, "Move at full speed while eating, drinking or blocking");
        INSTANCE = this;
        settings.add(mode);
        settings.add(onlyBlocking);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.getConnection() == null) return;
        if (mode.getSettingValue() == Mode.None) return;
        if (blockingFilterBlocks()) {
            wasUsing = false;
            return;
        }

        boolean using = mc.player.isHandActive();
        if (using && !wasUsing) {
            // START+ABORT is the "clicked, stopped using" story; ABORT must repeat the position (6-block dig range)
            DigTarget target = sendDigStart(mc);
            if (target != null) {
                mc.getConnection().sendPacket(new CPacketPlayerDigging(
                        CPacketPlayerDigging.Action.ABORT_DESTROY_BLOCK,
                        target.pos, target.face));
            }
        }
        wasUsing = using;

        // Strict keeps the pair flowing every tick, same target for both halves
        if (using && mode.getSettingValue() == Mode.Strict) {
            DigTarget t = sendDigStart(mc);
            if (t != null) {
                mc.getConnection().sendPacket(new CPacketPlayerDigging(
                        CPacketPlayerDigging.Action.ABORT_DESTROY_BLOCK,
                        t.pos, t.face));
            }
        }
    }

    public static final class DigTarget {
        public final BlockPos pos;
        public final EnumFacing face;

        DigTarget(BlockPos pos, EnumFacing face) {
            this.pos = pos;
            this.face = face;
        }
    }

    private static DigTarget sendDigStart(Minecraft mc) {
        // a real click hits the crosshair block; digging elsewhere trips direction checks
        BlockPos target = new BlockPos(mc.player.posX, mc.player.getEntityBoundingBox().minY - 1.0D, mc.player.posZ);
        EnumFacing face = EnumFacing.UP;
        try {
            if (mc.objectMouseOver != null
                    && mc.objectMouseOver.typeOfHit == net.minecraft.util.math.RayTraceResult.Type.BLOCK
                    && mc.objectMouseOver.getBlockPos() != null) {
                target = mc.objectMouseOver.getBlockPos();
                if (mc.objectMouseOver.sideHit != null) face = mc.objectMouseOver.sideHit;
            }
        } catch (Throwable ignored) {
        }
        mc.getConnection().sendPacket(new CPacketPlayerDigging(
                CPacketPlayerDigging.Action.START_DESTROY_BLOCK,
                target, face));
        return new DigTarget(target, face);
    }

    @Override
    public void onDisable() {
        super.onDisable();
        wasUsing = false;
    }
}
