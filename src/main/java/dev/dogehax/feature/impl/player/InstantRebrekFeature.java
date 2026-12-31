package dev.dogehax.feature.impl.player;

import dev.dogehax.Category;
import dev.dogehax.event.Event;
import dev.dogehax.event.impl.EventReceivePacket;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.play.server.SPacketBlockChange;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;

public class InstantRebrekFeature extends Feature {

    public static BooleanSetting onlyPick = new BooleanSetting("OnlyPickaxe", true);

    private int cooldownTicks = 0;

    public InstantRebrekFeature() {
        super("InstantRebrek", Category.Player, "Instantly restarts mining a block that got blocked mid-break");
        settings.add(onlyPick);
    }

    @Override
    public void onUpdate() {
        if (cooldownTicks > 0) {
            cooldownTicks--;
        }
    }

    @Override
    public void onEvent(Event e) {
        if (!(e instanceof EventReceivePacket)) return;
        if (cooldownTicks > 0) return;
        Object packet = ((EventReceivePacket) e).getPacket();
        if (!(packet instanceof SPacketBlockChange)) return;

        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.playerController == null) return;
        if (!mc.playerController.getIsHittingBlock()) return;

        if (onlyPick.getSettingValue()) {
            net.minecraft.item.ItemStack held = mc.player.getHeldItemMainhand();
            if (held.func_190926_b()
                    || !(held.getItem() instanceof net.minecraft.item.ItemPickaxe)) {
                return;
            }
        }

        SPacketBlockChange change = (SPacketBlockChange) packet;
        BlockPos dug = mc.playerController.getCurrentBlock();
        if (dug == null || !dug.equals(change.getBlockPosition())) return;

        // clickBlock is a no-op on the block already being hit, so reset first
        EnumFacing face = EnumFacing.UP;
        if (mc.objectMouseOver != null && mc.objectMouseOver.typeOfHit == RayTraceResult.Type.BLOCK
                && mc.objectMouseOver.getBlockPos().equals(change.getBlockPosition())) {
            face = mc.objectMouseOver.sideHit;
        }
        mc.playerController.resetBlockRemoving();
        mc.playerController.clickBlock(change.getBlockPosition(), face);
        cooldownTicks = 2;
    }
}
