package dev.dogehax.feature.impl.player;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import net.minecraft.block.BlockHopper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiHopper;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.ContainerHopper;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentString;

public class HopperDupeFeature extends Feature {

    public static BooleanSetting slot1 = new BooleanSetting("Slot1", true);
    public static BooleanSetting slot2 = new BooleanSetting("Slot2", false);
    public static BooleanSetting slot3 = new BooleanSetting("Slot3", false);
    public static BooleanSetting slot4 = new BooleanSetting("Slot4", false);
    public static BooleanSetting slot5 = new BooleanSetting("Slot5", false);
    public static BooleanSetting slot6 = new BooleanSetting("Slot6", false);
    public static BooleanSetting slot7 = new BooleanSetting("Slot7", false);
    public static BooleanSetting slot8 = new BooleanSetting("Slot8", false);
    public static BooleanSetting slot9 = new BooleanSetting("Slot9", false);

    public static DoubleSetting range = new DoubleSetting("Range", 4.5, 1.0, 6.0, 0.5);

    public static DoubleSetting delay = new DoubleSetting("Delay", 2, 0, 10, 1);

    public static BooleanSetting toggleOff = new BooleanSetting("ToggleOff", true);

    // wait for the server to confirm every deposit click before moving on
    public static BooleanSetting confirm = new BooleanSetting("Confirm", true);

    public HopperDupeFeature() {
        super("HopperDupe", Category.Player,
                "Opens the nearest hopper, drops your picked hotbar slots into it, reopens it and force-disconnects");
        settings.add(range);
        settings.add(delay);
        for (int i = 1; i <= 9; i++) settings.add(slotSetting(i));
        settings.add(toggleOff);
        settings.add(confirm);
    }

    private static BooleanSetting slotSetting(int i) {
        switch (i) {
            case 1: return slot1;
            case 2: return slot2;
            case 3: return slot3;
            case 4: return slot4;
            case 5: return slot5;
            case 6: return slot6;
            case 7: return slot7;
            case 8: return slot8;
            default: return slot9;
        }
    }

    private static final int SCAN = 0, OPEN = 1, WAIT_OPEN = 2, DEPOSIT = 3,
            CLOSE = 4, REOPEN = 5, WAIT_REOPEN = 6, DISCONNECT = 7;

    private int phase = SCAN;
    private BlockPos hopperPos;
    private int waitTicks;
    private int delayTicks;
    private int depositIdx;
    private int openRetries;
    private boolean depositedAny;
    private int scanCooldown;
    private short pendingAction = -1;
    private boolean actionRejected;
    private int pendingWindow = -1;
    private boolean clickSent;

    @Override
    public void onEnable() {
        super.onEnable();
        resetState();
    }

    @Override
    public void onDisable() {
        super.onDisable();
        // a hopper the player opened by hand is theirs to close
        Minecraft mc = Minecraft.getMinecraft();
        if (phase != SCAN && mc != null && mc.player != null && mc.currentScreen instanceof GuiHopper) {
            try {
                mc.player.closeScreen();
            } catch (Throwable ignored) {
            }
        }
        resetState();
    }

    private void resetState() {
        phase = SCAN;
        hopperPos = null;
        waitTicks = 0;
        delayTicks = 0;
        depositIdx = 0;
        openRetries = 0;
        depositedAny = false;
        pendingAction = -1;
        actionRejected = false;
        clickSent = false;
        scanCooldown = 0;
    }

    @Override
    public void onEvent(dev.dogehax.event.Event e) {
        if (pendingAction < 0) return;
        net.minecraft.network.Packet<?> p;
        if (e instanceof dev.dogehax.event.impl.EventSendPacket send) {
            p = send.getPacket();
            if (p instanceof net.minecraft.network.play.client.CPacketClickWindow click
                    && click.getWindowId() == Minecraft.getMinecraft().player.openContainer.windowId) {
                pendingAction = click.getActionNumber();
                pendingWindow = click.getWindowId();
                clickSent = true;
            }
            return;
        }
        if (e instanceof dev.dogehax.event.impl.EventReceivePacket recv) {
            p = recv.getPacket();
        } else {
            return;
        }
        if (p instanceof net.minecraft.network.play.server.SPacketConfirmTransaction tr
                && tr.getActionNumber() == pendingAction && tr.getWindowId() == pendingWindow) {
            if (!tr.wasAccepted()) actionRejected = true;
            pendingAction = -1;
        }
    }

    // True when the last click is confirmed (or Confirm is off).
    private boolean clickSettled() {
        return !confirm.getSettingValue() || pendingAction < 0;
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null || mc.playerController == null) {
            resetState();
            return;
        }

        if (waitTicks > 100) { // 5 s without progress = something is wrong
            if (pendingAction >= 0) {
                chat(mc, "[HopperDupe] The server never confirmed the deposit. Cancelled.");
            } else {
                chat(mc, "[HopperDupe] Timed out - the hopper never opened. Cancelled.");
            }
            fail(mc);
            return;
        }
        waitTicks++;

        if (delayTicks > 0) {
            delayTicks--;
            return;
        }

        switch (phase) {
            case SCAN: {
                if (--scanCooldown > 0) return;
                scanCooldown = 10;
                hopperPos = findHopper(mc);
                if (hopperPos == null) {
                    waitTicks = 0;
                    return;
                }
                chat(mc, "[HopperDupe] Hopper found - opening it");
                phase = OPEN;
                delayTicks = delay.getSettingValue().intValue();
                return;
            }
            case OPEN: {
                // sneaking with an item in hand would place the block instead
                boolean holding = !mc.player.getHeldItemMainhand().func_190926_b();
                if (mc.player.isSpectator() || (mc.player.isSneaking() && holding)) {
                    chat(mc, "[HopperDupe] Cannot open the hopper (spectating or sneaking with an item)");
                    fail(mc);
                    return;
                }
                if (!stillClose(mc)) { fail(mc); return; }
                if (mc.currentScreen != null) {
                    mc.player.closeScreen();
                    delayTicks = 3;
                    return;
                }
                openHopper(mc);
                phase = WAIT_OPEN;
                waitTicks = 0;
                openRetries = 0;
                delayTicks = 0;
                return;
            }
            case WAIT_OPEN: {
                if (hopperOpen(mc)) {
                    phase = DEPOSIT;
                    waitTicks = 0;
                    depositIdx = 0;
                    depositedAny = false;
                    delayTicks = delay.getSettingValue().intValue();
                } else if (mc.currentScreen == null && waitTicks > 10) {
                    if (++openRetries > 3) {
                        chat(mc, "[HopperDupe] The hopper never opened. Cancelled.");
                        fail(mc);
                        return;
                    }
                    phase = OPEN;
                    waitTicks = 0;
                    delayTicks = 3;
                }
                return;
            }
            case DEPOSIT: {
                Container container = mc.player.openContainer;
                if (!hopperOpen(mc) || container == null) {
                    chat(mc, "[HopperDupe] The hopper closed itself - cancelled");
                    fail(mc);
                    return;
                }
                if (actionRejected) {
                    chat(mc, "[HopperDupe] The server rejected a deposit - cancelled");
                    fail(mc);
                    return;
                }
                if (!clickSettled()) return;
                if (containerFull(mc, container)) {
                    chat(mc, depositedAny
                            ? "[HopperDupe] The hopper is full - stopped, earlier deposits went through"
                            : "[HopperDupe] The hopper is full - cancelled before anything moved");
                    fail(mc);
                    return;
                }
                while (depositIdx < 9
                        && (!slotSetting(depositIdx + 1).getSettingValue()
                            || mc.player.inventory.getStackInSlot(depositIdx).func_190926_b())) {
                    depositIdx++;
                }
                if (depositIdx >= 9) {
                    if (!depositedAny) {
                        chat(mc, "[HopperDupe] Nothing to deposit - cancelled");
                        fail(mc);
                        return;
                    }
                    if (!clickSettled()) return;
                    phase = CLOSE;
                    delayTicks = delay.getSettingValue().intValue();
                    return;
                }
                // the hotbar is always the last nine slots of the container layout
                int hotbarBase = container.inventorySlots.size() - 9;
                pendingAction = 0;
                clickSent = false;
                try {
                    mc.playerController.windowClick(
                            container.windowId, hotbarBase + depositIdx, 0, ClickType.QUICK_MOVE, mc.player);
                } finally {
                    if (!clickSent) pendingAction = -1;
                }
                depositedAny = true;
                depositIdx++;
                waitTicks = 0;
                delayTicks = delay.getSettingValue().intValue();
                return;
            }
            case CLOSE: {
                mc.player.closeScreen();
                chat(mc, "[HopperDupe] Deposited the items - reopening the hopper");
                phase = REOPEN;
                delayTicks = delay.getSettingValue().intValue();
                return;
            }
            case REOPEN: {
                if (!stillClose(mc)) { fail(mc); return; }
                if (mc.currentScreen != null) {
                    mc.player.closeScreen();
                    delayTicks = 3;
                    return;
                }
                openHopper(mc);
                phase = WAIT_REOPEN;
                waitTicks = 0;
                openRetries = 0;
                delayTicks = 0;
                return;
            }
            case WAIT_REOPEN: {
                if (hopperOpen(mc)) {
                    phase = DISCONNECT;
                    delayTicks = delay.getSettingValue().intValue();
                } else if (mc.currentScreen == null && waitTicks > 10) {
                    if (++openRetries > 3) {
                        chat(mc, "[HopperDupe] The hopper never reopened. Cancelled.");
                        fail(mc);
                        return;
                    }
                    phase = REOPEN;
                    waitTicks = 0;
                    delayTicks = 3;
                }
                return;
            }
            case DISCONNECT: {
                if (!hopperOpen(mc)) {
                    chat(mc, "[HopperDupe] The hopper closed before the cut - cancelled");
                    fail(mc);
                    return;
                }
                forceDisconnect(mc);
                return;
            }
            default:
                resetState();
        }
    }

    private static boolean containerFull(Minecraft mc, Container container) {
        try {
            int invStart = container.inventorySlots.size() - 36;
            for (int i = 0; i < invStart; i++) {
                net.minecraft.item.ItemStack st = container.getSlot(i).getStack();
                if (st == null || st.func_190926_b()) return false;
            }
        } catch (Throwable t) {
            return false;
        }
        return true;
    }

    private static boolean hopperOpen(Minecraft mc) {
        return mc.currentScreen instanceof GuiHopper && mc.player != null
                && mc.player.openContainer instanceof ContainerHopper;
    }

    private void openHopper(Minecraft mc) {
        Vec3d center = new Vec3d(hopperPos.getX() + 0.5D, hopperPos.getY() + 0.5D, hopperPos.getZ() + 0.5D);
        try {
            dev.dogehax.util.BlockUtils.aimPacket(mc, center);
        } catch (Throwable ignored) {
        }
        double dx = center.xCoord - mc.player.posX;
        double dy = center.yCoord - (mc.player.posY + mc.player.getEyeHeight());
        double dz = center.zCoord - mc.player.posZ;
        Vec3d look = new Vec3d(dx, dy, dz).normalize();
        EnumFacing face = EnumFacing.getFacingFromVector(
                (float) look.xCoord, (float) look.yCoord, (float) look.zCoord).getOpposite();
        Vec3d hit = new Vec3d(
                hopperPos.getX() + 0.5D + face.getFrontOffsetX() * 0.5D,
                hopperPos.getY() + 0.5D + face.getFrontOffsetY() * 0.5D,
                hopperPos.getZ() + 0.5D + face.getFrontOffsetZ() * 0.5D);
        mc.playerController.processRightClickBlock(mc.player, mc.world, hopperPos, face, hit, EnumHand.MAIN_HAND);
        mc.player.swingArm(EnumHand.MAIN_HAND);
    }

    private static BlockPos findHopper(Minecraft mc) {
        BlockPos aimed = mc.objectMouseOver != null && mc.objectMouseOver.typeOfHit == net.minecraft.util.math.RayTraceResult.Type.BLOCK
                ? mc.objectMouseOver.getBlockPos() : null;
        if (aimed != null && mc.world.getBlockState(aimed).getBlock() instanceof BlockHopper
                && mc.player.getDistanceSq(aimed.getX() + 0.5D, aimed.getY() + 0.5D, aimed.getZ() + 0.5D)
                        <= range.getSettingValue() * range.getSettingValue()) {
            return aimed;
        }
        int r = (int) Math.ceil(range.getSettingValue());
        BlockPos feet = new BlockPos(mc.player.posX, mc.player.posY, mc.player.posZ);
        BlockPos best = null;
        double bestSq = Double.MAX_VALUE;
        double maxSq = range.getSettingValue() * range.getSettingValue();
        for (int dy = -r; dy <= r; dy++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (dx * dx + dz * dz > maxSq) continue;
                    BlockPos p = feet.add(dx, dy, dz);
                    if (!(mc.world.getBlockState(p).getBlock() instanceof BlockHopper)) continue;
                    double sq = mc.player.getDistanceSq(p.getX() + 0.5D, p.getY() + 0.5D, p.getZ() + 0.5D);
                    if (sq <= maxSq && sq < bestSq) {
                        bestSq = sq;
                        best = p;
                    }
                }
            }
        }
        return best;
    }

    private boolean stillClose(Minecraft mc) {
        if (hopperPos == null) return false;
        double max = range.getSettingValue() + 1.0D;
        return mc.player.getDistanceSq(hopperPos.getX() + 0.5D, hopperPos.getY() + 0.5D, hopperPos.getZ() + 0.5D)
                <= max * max;
    }

    // cut the connection without a CloseWindow packet so the hopper stays open server-side
    private void forceDisconnect(Minecraft mc) {
        try {
            mc.getConnection().getNetworkManager()
                    .closeChannel(new TextComponentString("Connection closed"));
        } catch (Throwable ignored) {
        }
        mc.loadWorld(null);
        mc.shutdownIntegratedServer(new GuiMainMenu());
        if (toggleOff.getSettingValue()) {
            resetState();
            toggle();
            // no world means no config tick, so flush the toggle now or it comes back enabled
            try {
                dev.dogehax.config.ConfigManager.flush();
            } catch (Throwable ignored) {
            }
        } else {
            resetState();
        }
    }

    private void fail(Minecraft mc) {
        try {
            // a hopper the player opened by hand is theirs to close
            if (phase != SCAN && mc.player != null && mc.currentScreen instanceof GuiHopper) {
                mc.player.closeScreen();
            }
        } catch (Throwable ignored) {
        }
        resetState();
        if (toggleOff.getSettingValue()) {
            toggle();
        }
    }

    private static void chat(Minecraft mc, String message) {
        try {
            if (mc != null && mc.player != null) {
                mc.player.addChatMessage(new TextComponentString(message));
            }
        } catch (Throwable ignored) {
        }
    }
}
