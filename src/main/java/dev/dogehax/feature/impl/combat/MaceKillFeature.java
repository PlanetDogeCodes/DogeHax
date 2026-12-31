package dev.dogehax.feature.impl.combat;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.settings.impl.ModeSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.client.CPacketPlayer;
import net.minecraft.network.play.server.SPacketPlayerPosLook;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.text.TextComponentString;

public class MaceKillFeature extends Feature {

    public static DoubleSetting fallHeight = new DoubleSetting("FallHeight", 22.0, 1.0, 2000.0, 1.0);

    public static BooleanSetting onlyClearSpace = new BooleanSetting("OnlyClearSpace", false);

    // BURST is a one-tick warp, TICKSPREAD a tick-spaced staircase; AUTO picks BURST on the integrated server
    public enum WarpMode { AUTO, BURST, TICKSPREAD }
    public static ModeSetting<WarpMode> warpMode = new ModeSetting<>("WarpMode", WarpMode.AUTO);

    public static volatile boolean on = false;

    public MaceKillFeature() {
        super("MaceKill", Category.Combat,
                "Fakes a huge fall when you swing a mace, so the smash lands with the full damage of that height");
        settings.add(fallHeight);
        settings.add(warpMode);
        settings.add(onlyClearSpace);
    }

    @Override
    public void onEnable() {
        on = true;
    }

    @Override
    public void onDisable() {
        on = false;
        requestAbort("module off");
    }

    // false means hold the swing: the module releases it when the charge completes
    public static boolean preAttackPacket(net.minecraft.entity.Entity target) {
        if (!on) return true;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null || mc.getConnection() == null) return true;
        if (!isMace(mc.player.getHeldItemMainhand())) return true;
        if (mc.player.isRiding() || mc.player.isSpectator()) return true;
        if (dev.dogehax.feature.impl.movement.BlinkFeature.active) return true;

        WarpMode mode = warpMode.getSettingValue();
        if (mode == WarpMode.AUTO) {
            mode = mc.isSingleplayer() ? WarpMode.BURST : WarpMode.TICKSPREAD;
        }

        if (mode == WarpMode.BURST) {
            burstWarp(mc);
            return true;
        }

        if (machineActive()) {
            if (state == ABORTING) return true;
            if (target instanceof EntityLivingBase && isWorthSmashing((EntityLivingBase) target)) {
                pendingTarget = (EntityLivingBase) target;
            }
            return false;
        }
        if (mc.player.ticksExisted == releaseTick) {
            return true;
        }
        if (mc.player.ticksExisted - abortBackoffTick < 20) {
            return true;
        }
        if (!(target instanceof EntityLivingBase)
                || !isWorthSmashing((EntityLivingBase) target)
                || !dev.dogehax.util.EntityHelper.inAttackRange(mc, target, RELEASE_RANGE)) {
            return true;
        }

        int height = determineHeight(mc, true);
        if (height < 2) return true;

        startMachine(mc, height, target);
        return false;
    }

    // for callers that cannot hold a swing: never starts a charge
    public static void preAttackPacket() {
        if (!on) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null || mc.getConnection() == null) return;
        if (!isMace(mc.player.getHeldItemMainhand())) return;
        if (mc.player.isRiding() || mc.player.isSpectator()) return;
        if (dev.dogehax.feature.impl.movement.BlinkFeature.active) return;
        if (machineActive()) return;
        WarpMode mode = warpMode.getSettingValue();
        if (mode == WarpMode.AUTO) {
            mode = mc.isSingleplayer() ? WarpMode.BURST : WarpMode.TICKSPREAD;
        }
        if (mode == WarpMode.BURST) {
            burstWarp(mc);
        }
    }

    private static void burstWarp(Minecraft mc) {
        if (mc.player.ticksExisted == lastWarpTick) return;
        lastWarpTick = mc.player.ticksExisted;

        int height = determineHeight(mc, onlyClearSpace.getSettingValue());
        if (height <= 0) return;

        double x = mc.player.posX, y = mc.player.posY, z = mc.player.posZ;
        if (height > 10) {
            // one status packet per 10 blocks of height, or enough packets for height squared at 100 each
            int n = (int) Math.max(Math.ceil(height / 10.0),
                    Math.ceil(height * (double) height / 100.0D - 1.0D));
            if (n > 17) n = 17; // a spam kick would be worse than a rubber-band
            for (int i = 0; i < n; i++) {
                mc.getConnection().sendPacket(new CPacketPlayer(false));
            }
        } else {
            mc.getConnection().sendPacket(new CPacketPlayer(mc.player.onGround));
            mc.getConnection().sendPacket(new CPacketPlayer(mc.player.onGround));
        }
        // up to the fake height, then back: the server reads the fall distance from this pair
        mc.getConnection().sendPacket(new CPacketPlayer.Position(x, y + height, z, false));
        mc.getConnection().sendPacket(new CPacketPlayer.Position(x, y, z, false));
    }

    // 4.4 stays under every vanilla "moved too quickly" allowance
    private static final double STEP_UP = 4.4D;
    private static final double STEP_DOWN = 4.4D;
    // a small downward claim ends each burst, resetting the server's floating flag so a long climb is not a "flying" kick
    private static final double FLOAT_CHASER = 0.06D;
    // the claim ends hovering this far above the ground so the last descent step never collides
    private static final double HOVER = 0.1D;
    // every other tick and 100 ms apart on the wall clock, so two bursts never share a server tick
    private static final int BURST_SPACING_TICKS = 2;
    // inside the server's melee allowance (6 blocks seen, 3 unseen)
    private static final double RELEASE_RANGE = 5.5D;

    // the swing releases from the frozen frame, so drifting further than this drops the charge
    private static final double MAX_DRIFT = 4.0D;
    private static final int MAX_WARP_TICKS = 1200;

    private static final int IDLE = 0, CLIMB = 1, FALL = 2, ABORTING = 3;
    private static int state = IDLE;

    private static EntityLivingBase pendingTarget;
    private static double originX, originY, originZ;
    private static double claimedY;
    private static int targetHeight;
    private static int startTick, lastBurstTick, releaseTick = Integer.MIN_VALUE;
    private static long lastBurstWallMs;
    // -1000, not MIN_VALUE: the backoff subtraction must never overflow
    private static int abortBackoffTick = -1000;
    private static String abortReason;
    private static Object warpWorld;

    public static boolean machineActive() {
        return state != IDLE;
    }

    private static void startMachine(Minecraft mc, int height, net.minecraft.entity.Entity target) {
        state = CLIMB;
        pendingTarget = (target instanceof EntityLivingBase && isWorthSmashing((EntityLivingBase) target))
                ? (EntityLivingBase) target : null;
        originX = mc.player.posX;
        originY = mc.player.posY;
        originZ = mc.player.posZ;
        claimedY = originY;
        targetHeight = height;
        warpWorld = mc.world;
        startTick = mc.player.ticksExisted;
        lastBurstTick = mc.player.ticksExisted - BURST_SPACING_TICKS;
        lastBurstWallMs = 0L;
        abortReason = null;
    }

    private static void tickMachine(Minecraft mc) {
        if (mc.player == null || mc.world == null || mc.getConnection() == null
                || mc.player.isDead || mc.player.getHealth() <= 0.0F) {
            hardStop("you died");
            return;
        }
        if (mc.world != warpWorld) {
            hardStop("dimension change");
            return;
        }
        if (!isMace(mc.player.getHeldItemMainhand())) {
            requestAbort("no mace held");
            return;
        }
        if (dev.dogehax.feature.impl.movement.BlinkFeature.active && state != ABORTING) {
            // Blink lets these packets through, so the charge can descend instead of stopping mid-air
            requestAbort("blink is holding packets");
            return;
        }
        if (mc.player.ticksExisted - startTick > MAX_WARP_TICKS && state != ABORTING) {
            requestAbort("timeout");
            return;
        }
        if (mc.player.isRiding()) {
            hardStop("riding");
            return;
        }
        double dx = mc.player.posX - originX, dz = mc.player.posZ - originZ;
        if (dx * dx + dz * dz > MAX_DRIFT * MAX_DRIFT) {
            requestAbort("you walked away");
            return;
        }
        if (Math.abs(mc.player.posY - originY) > MAX_DRIFT) {
            requestAbort("you moved vertically");
            return;
        }
        if (state != ABORTING && !shaftClear(mc, claimedY - originY)) {
            requestAbort("the ceiling is in the way");
            return;
        }

        long nowMs = System.currentTimeMillis();
        if (mc.player.ticksExisted - lastBurstTick < BURST_SPACING_TICKS) return;
        if (lastBurstWallMs != 0L && nowMs - lastBurstWallMs < 100L) return;
        lastBurstTick = mc.player.ticksExisted;
        lastBurstWallMs = nowMs;

        if (state == ABORTING) {
            double remaining = claimedY - originY;
            int steps = (int) Math.min(5.0D, Math.ceil(remaining / STEP_DOWN));
            if (steps <= 0) {
                landAndStop(mc);
                return;
            }
            beginOwnPackets();
            try {
                for (int i = 0; i < steps; i++) {
                    claimedY = Math.max(claimedY - STEP_DOWN, originY);
                    mc.getConnection().sendPacket(new CPacketPlayer.Position(originX, claimedY, originZ, false));
                }
            } finally {
                endOwnPackets();
            }
            if (claimedY <= originY + 0.001D) {
                landAndStop(mc);
            }
            return;
        }

        if (state == CLIMB) {
            double remaining = (originY + targetHeight) - claimedY;
            int steps = (int) Math.min(4.0D, Math.ceil(remaining / STEP_UP));
            if (steps <= 0) {
                state = FALL;
                return;
            }
            // check the top of the burst, not just the current offset, so a mid-span ceiling cannot clamp the climb
            double burstTop = Math.min(claimedY + steps * STEP_UP, originY + targetHeight);
            if (!shaftClear(mc, burstTop - originY)) {
                requestAbort("the ceiling is in the way");
                return;
            }
            beginOwnPackets();
            try {
                for (int i = 0; i < steps; i++) {
                    claimedY = Math.min(claimedY + STEP_UP, originY + targetHeight);
                    mc.getConnection().sendPacket(new CPacketPlayer.Position(originX, claimedY, originZ, false));
                }
                mc.getConnection().sendPacket(new CPacketPlayer.Position(originX,
                        Math.max(claimedY - FLOAT_CHASER, originY + HOVER), originZ, false));
            } finally {
                endOwnPackets();
            }
            if (claimedY >= originY + targetHeight - 0.001D) {
                state = FALL;
            }
            return;
        }

        if (state == FALL) {
            double remaining = claimedY - (originY + HOVER);
            int steps = (int) Math.min(5.0D, Math.ceil(remaining / STEP_DOWN));
            if (steps <= 0) {
                release(mc);
                return;
            }
            beginOwnPackets();
            try {
                for (int i = 0; i < steps; i++) {
                    claimedY = Math.max(claimedY - STEP_DOWN, originY + HOVER);
                    mc.getConnection().sendPacket(new CPacketPlayer.Position(originX, claimedY, originZ, false));
                }
            } finally {
                endOwnPackets();
            }
            if (claimedY <= originY + HOVER + 0.001D) {
                release(mc);
            }
        }
    }

    private static void release(Minecraft mc) {
        int nowTick = mc.player.ticksExisted;
        EntityLivingBase target = validTarget(mc, pendingTarget);

        // stop first so the packets below are not eaten by the charge's own filter
        releaseTick = nowTick;
        stopMachine();

        if (target == null) {
            // the fall is real on the server now, so land it; the own-packet window keeps the landing packet alive
            beginOwnPackets();
            try {
                mc.getConnection().sendPacket(new CPacketPlayer.Position(originX, originY, originZ, true));
            } finally {
                endOwnPackets();
            }
            chat(mc, "[MaceKill] Charge dropped - no target in reach");
            return;
        }

        if (dev.dogehax.feature.impl.combat.CriticalsFeature.on) {
            dev.dogehax.feature.impl.combat.CriticalsFeature.preAttackPacket();
        }
        beginOwnPackets();
        try {
            mc.getConnection().sendPacket(new CPacketPlayer.Position(originX, originY + HOVER, originZ, false));
        } finally {
            endOwnPackets();
        }
        mc.playerController.attackEntity(mc.player, target);
        mc.player.swingArm(EnumHand.MAIN_HAND);
        dev.dogehax.util.RotationUtil.noteSwing();
    }

    private static void requestAbort(String reason) {
        if (!machineActive()) return;
        abortReason = reason;
        state = ABORTING;
        pendingTarget = null;
    }

    private static void landAndStop(Minecraft mc) {
        beginOwnPackets();
        try {
            mc.getConnection().sendPacket(new CPacketPlayer.Position(originX, originY, originZ, true));
        } catch (Throwable ignored) {
        } finally {
            endOwnPackets();
        }
        if (abortReason != null) {
            chat(mc, "[MaceKill] Charge cancelled: " + abortReason);
        }
        abortBackoffTick = mc.player.ticksExisted;
        releaseTick = mc.player.ticksExisted;
        stopMachine();
    }

    private static void hardStop(String reason) {
        if (!machineActive()) return;
        stopMachine();
        Minecraft mc = Minecraft.getMinecraft();
        if (mc != null && mc.player != null) {
            chat(mc, "[MaceKill] Charge cancelled: " + reason);
        }
    }

    // a server teleport means the claim was rejected: never fight a sync
    private static void abortOnServerTeleport() {
        if (!machineActive()) return;
        stopMachine();
        Minecraft mc = Minecraft.getMinecraft();
        if (mc != null && mc.player != null) {
            chat(mc, "[MaceKill] Charge cancelled: server teleport");
        }
    }

    private static void stopMachine() {
        state = IDLE;
        pendingTarget = null;
        warpWorld = null;
        abortReason = null;
    }

    private static boolean isWorthSmashing(EntityLivingBase e) {
        if (e == null || e.isDead || !e.isEntityAlive()) return false;
        if (e == Minecraft.getMinecraft().player) return false;
        return !dev.dogehax.util.EntityHelper.isFriend(e);
    }

    private static EntityLivingBase validTarget(Minecraft mc, EntityLivingBase preferred) {
        // measured from the frame, where the server believes we stand when the smash lands
        if (isWorthSmashing(preferred) && inFrameRange(preferred) && frameCanSee(mc, preferred)) {
            return preferred;
        }
        try {
            for (EntityLivingBase e : dev.dogehax.util.EntityHelper.getTargets(RELEASE_RANGE, true, true, false)) {
                if (inFrameRange(e) && frameCanSee(mc, e)) {
                    return e;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static boolean inFrameRange(EntityLivingBase e) {
        if (e == null) return false;
        double dx = e.posX - originX;
        double dy = e.posY - (originY + HOVER);
        double dz = e.posZ - originZ;
        return dx * dx + dy * dy + dz * dz <= RELEASE_RANGE * RELEASE_RANGE;
    }

    private static boolean frameCanSee(Minecraft mc, EntityLivingBase e) {
        try {
            // 1.62 is the player eye height
            return mc.world.rayTraceBlocks(
                    new net.minecraft.util.math.Vec3d(originX, originY + HOVER + 1.62D, originZ),
                    new net.minecraft.util.math.Vec3d(e.posX, e.posY + e.getEyeHeight(), e.posZ)) == null;
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean shaftClear(Minecraft mc, double offset) {
        if (offset <= 0.05D) return true;
        try {
            AxisAlignedBB bb = mc.player.getEntityBoundingBox();
            if (bb == null) return false;
            AxisAlignedBB atOrigin = bb.offset(originX - mc.player.posX, offset, originZ - mc.player.posZ);
            return mc.world.getCollisionBoxes(null, atOrigin).isEmpty();
        } catch (Throwable t) {
            return false;
        }
    }

    // while charging, every other outgoing movement packet is cancelled; these let the staircase through
    private static boolean sendingOwn;
    private static void beginOwnPackets() { sendingOwn = true; }
    private static void endOwnPackets() { sendingOwn = false; }

    @Override
    public void onUpdate() {
        if (state == IDLE) return;
        if (!on && state != ABORTING) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) { stopMachine(); return; }
        try {
            tickMachine(mc);
        } catch (Throwable t) {
            stopMachine();
            chat(mc, "[MaceKill] Charge dropped: " + t);
        }
    }

    // PacketCanceller checks this so the staircase survives
    public static boolean isSendingOwnPackets() {
        return sendingOwn;
    }

    // drives the ABORTING descent while the module is disabled
    public static void tickLanding() {
        if (state != ABORTING || on) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null || mc.getConnection() == null
                || mc.player.isDead || mc.player.getHealth() <= 0.0F || mc.world != warpWorld) {
            stopMachine();
            return;
        }
        try {
            tickMachine(mc);
        } catch (Throwable t) {
            stopMachine();
        }
    }

    // while a charge is in flight, cancel the client's own movement packets; a server teleport aborts
    public static void interceptAlways(dev.dogehax.event.Event e) {
        if (state == IDLE) return;
        if (e instanceof dev.dogehax.event.impl.EventSendPacket) {
            if (sendingOwn) return;
            Object packet = ((dev.dogehax.event.impl.EventSendPacket) e).getPacket();
            if (packet instanceof CPacketPlayer) {
                e.setCancelled(true);
            }
            return;
        }
        if (e instanceof dev.dogehax.event.impl.EventReceivePacket) {
            Object packet = ((dev.dogehax.event.impl.EventReceivePacket) e).getPacket();
            if (packet instanceof SPacketPlayerPosLook) {
                abortOnServerTeleport();
            }
        }
    }

    // runs on the integrated server thread: no client classes or settings here
    public static float serverSmashBonus(EntityPlayer attacker) {
        if (attacker == null || attacker.world == null || attacker.world.isRemote) return 0.0F;
        float fall = attacker.fallDistance;
        if (fall <= 1.5F) return 0.0F; // below the smash threshold
        ItemStack held = attacker.getHeldItemMainhand();
        if (!isMace(held)) return 0.0F;
        float first = Math.min(fall, 3.0F) * 4.0F;
        float second = Math.min(Math.max(fall - 3.0F, 0.0F), 5.0F) * 2.0F;
        float rest = Math.max(fall - 8.0F, 0.0F);
        return first + second + rest;
    }

    // a mace swing burns the fall, whiffed or not, so a faked claim never lands on the attacker
    public static void serverConsumeSmashFall(EntityPlayer attacker) {
        if (attacker == null || attacker.world == null || attacker.world.isRemote) return;
        if (attacker.fallDistance <= 1.5F) return;
        if (!isMace(attacker.getHeldItemMainhand())) return;
        attacker.fallDistance = 0.0F;
    }

    // integrated-server "moved too quickly" exemption; 17.5 is above any legitimate vertical speed
    public static boolean isWarpPacket(double dx, double dy, double dz, boolean onGround) {
        return on && !onGround && Math.abs(dy) > 17.5D && (dx * dx + dz * dz) < 9.0D;
    }

    private static boolean isMace(ItemStack stack) {
        if (stack == null || stack.func_190926_b()) return false;
        try {
            return dev.dogehax.modern.ModernResolver.is(stack, "mace");
        } catch (Throwable t) {
            return false;
        }
    }

    private static int lastWarpTick = Integer.MIN_VALUE;
    private static int cacheX = Integer.MIN_VALUE, cacheY, cacheZ, cacheTick = Integer.MIN_VALUE, cacheResult, cacheTarget;

    private static int determineHeight(Minecraft mc, boolean forceClear) {
        double want = fallHeight.getSettingValue();
        if (want < 1.0) return 0;
        if (want > 2000.0) want = 2000.0;
        int target = (int) Math.floor(want);
        if (!forceClear && !onlyClearSpace.getSettingValue()) {
            return target;
        }
        AxisAlignedBB bb = mc.player.getEntityBoundingBox();
        if (bb == null) return 0;
        int bx = (int) Math.floor(mc.player.posX);
        int by = (int) Math.floor(mc.player.posY);
        int bz = (int) Math.floor(mc.player.posZ);
        if (bx == cacheX && by == cacheY && bz == cacheZ
                && target == cacheTarget
                && mc.player.ticksExisted >= cacheTick
                && mc.player.ticksExisted - cacheTick < 10) {
            return cacheResult; // >= guards the tick reset on a dimension change
        }
        int result = 0;
        for (int i = target; i >= 1; i--) {
            AxisAlignedBB moved = bb.offset(0.0D, (double) i, 0.0D);
            try {
                if (mc.world.getCollisionBoxes(null, moved).isEmpty()) {
                    result = i;
                    break;
                }
            } catch (Throwable t) {
                result = 0;
                break;
            }
        }
        cacheX = bx; cacheY = by; cacheZ = bz;
        cacheTick = mc.player.ticksExisted;
        cacheResult = result;
        cacheTarget = target;
        return result;
    }

    private static void chat(Minecraft mc, String message) {
        try {
            if (mc != null && mc.player != null) {
                mc.player.addChatMessage(new TextComponentString(message));
            }
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onWorldUnload() {
        warpWorld = null;
    }
}
