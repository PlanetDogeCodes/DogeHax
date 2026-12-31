package dev.dogehax.feature.impl.combat;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.ColorSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.util.BlockUtils;
import dev.dogehax.util.DamageUtils;
import dev.dogehax.util.EntityHelper;
import dev.dogehax.util.InvUtils;
import dev.dogehax.util.WorldRenderUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

public class AnchorAuraFeature extends Feature {

    public enum Preset { Safe, Balanced, Rage, Custom }

    public static dev.dogehax.settings.impl.PresetSetting<Preset> preset =
            new dev.dogehax.settings.impl.PresetSetting<>("Preset", Preset.Balanced, p -> applyPreset(p));

    public static DoubleSetting targetRange = new DoubleSetting("TargetRange", 10, 4, 16, 0.5);

    public static dev.dogehax.settings.impl.EntityFilterSetting filter =
            new dev.dogehax.settings.impl.EntityFilterSetting("Filter");
    public static DoubleSetting minDamage = new DoubleSetting("MinDamage", 7, 0, 36, 0.5);
    public static DoubleSetting maxSelfDamage = new DoubleSetting("MaxSelfDamage", 7, 0, 36, 0.5);
    public static BooleanSetting antiSuicide = new BooleanSetting("AntiSuicide", true);
    public static BooleanSetting swapBack = new BooleanSetting("SwapBack", true);
    public static BooleanSetting rotate = new BooleanSetting("Rotate", true);
    public static BooleanSetting place = new BooleanSetting("Place", true);
    public static DoubleSetting placeDelay = new DoubleSetting("PlaceDelay", 5, 0, 10, 1);
    public static DoubleSetting placeRange = new DoubleSetting("PlaceRange", 4, 0, 6, 0.25);
    public static DoubleSetting placeWallsRange = new DoubleSetting("PlaceWallsRange", 4, 0, 6, 0.25);
    public static BooleanSetting airPlace = new BooleanSetting("AirPlace", true);
    public static DoubleSetting chargeDelay = new DoubleSetting("ChargeDelay", 1, 0, 10, 1);
    public static DoubleSetting breakDelay = new DoubleSetting("BreakDelay", 1, 0, 10, 1);
    public static DoubleSetting breakRange = new DoubleSetting("BreakRange", 4.5, 0, 6, 0.25);
    public static DoubleSetting breakWallsRange = new DoubleSetting("BreakWallsRange", 4.5, 0, 6, 0.25);
    public static BooleanSetting pauseOnUse = new BooleanSetting("PauseOnUse", true);
    public static BooleanSetting pauseOnMine = new BooleanSetting("PauseOnMine", true);
    public static BooleanSetting pauseOnCA = new BooleanSetting("PauseOnCA", true);
    public static BooleanSetting swing = new BooleanSetting("Swing", true);
    public static BooleanSetting render = new BooleanSetting("Render", true);
    public static ColorSetting renderColor = new ColorSetting("RenderColor", 0xFF0FFFD3);

    private int placeDelayLeft, chargeDelayLeft, breakDelayLeft;
    private EntityLivingBase target;
    private BlockPos renderPos;
    private final List<AxisAlignedBB> renderBoxes = new ArrayList<>();

    public AnchorAuraFeature() {
        super("AnchorAura", Category.Combat,
                        "Places and detonates respawn anchors around your target");
        settings.add(preset);
        settings.add(targetRange);
        settings.add(filter);
        settings.add(minDamage);
        settings.add(maxSelfDamage);
        settings.add(antiSuicide);
        settings.add(swapBack);
        settings.add(rotate);
        settings.add(place);
        settings.add(placeDelay);
        settings.add(placeRange);
        settings.add(placeWallsRange);
        settings.add(airPlace);
        settings.add(chargeDelay);
        settings.add(breakDelay);
        settings.add(breakRange);
        settings.add(breakWallsRange);
        settings.add(pauseOnUse);
        settings.add(pauseOnMine);
        settings.add(pauseOnCA);
        settings.add(swing);
        settings.add(render);
        settings.add(renderColor);
    }

    private static void applyPreset(Preset p) {
        switch (p) {
            case Safe:
                placeRange.setSettingValue(4.0);
                placeWallsRange.setSettingValue(3.0);
                placeDelay.setSettingValue(6.0);
                chargeDelay.setSettingValue(2.0);
                breakRange.setSettingValue(4.4);
                breakWallsRange.setSettingValue(3.0);
                breakDelay.setSettingValue(2.0);
                rotate.setSettingValue(true);
                swapBack.setSettingValue(true);
                antiSuicide.setSettingValue(true);
                break;
            case Balanced:
                placeRange.setSettingValue(4.0);
                placeWallsRange.setSettingValue(4.0);
                placeDelay.setSettingValue(5.0);
                chargeDelay.setSettingValue(1.0);
                breakRange.setSettingValue(4.5);
                breakWallsRange.setSettingValue(4.5);
                breakDelay.setSettingValue(1.0);
                break;
            case Rage:
                placeRange.setSettingValue(5.75);
                placeWallsRange.setSettingValue(6.0);
                placeDelay.setSettingValue(0.0);
                chargeDelay.setSettingValue(0.0);
                breakRange.setSettingValue(5.75);
                breakWallsRange.setSettingValue(6.0);
                breakDelay.setSettingValue(0.0);
                break;
            case Custom:
            default:
                break;
        }
    }

    @Override
    public void onEnable() {
        super.onEnable();
        target = null;
        renderPos = null;
        renderBoxes.clear();
        placeDelayLeft = placeDelay.getSettingValue().intValue();
        chargeDelayLeft = 0;
        breakDelayLeft = 0;
    }

    @Override
    public void onDisable() {
        super.onDisable();
        target = null;
        renderPos = null;
        renderBoxes.clear();
        CHARGE_ATTEMPTS.clear();
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null || mc.playerController == null) return;

        if (mc.world != lastWorld) {
            lastWorld = mc.world;
            CHARGE_ATTEMPTS.clear();
        }

        // anchors do not explode in the nether
        if (mc.player.dimension == -1) {
            try {
                mc.player.addChatMessage(new net.minecraft.util.text.TextComponentString(
                                "\u00a7c[DogeHax] \u00a77AnchorAura: anchors are safe in the nether - disabling"));
            } catch (Throwable ignored) {
            }
            toggle();
            return;
        }

        if (paused(mc)) {
            renderPos = null;
            renderBoxes.clear();
            return;
        }

        if (target == null || target.isDead || !target.isEntityAlive()
                        || mc.player.getDistanceSqToEntity(target) > targetRange.getSettingValue()
                                        * targetRange.getSettingValue()) {
            target = bestTarget(mc);
        }
        if (target == null) {
            renderPos = null;
            renderBoxes.clear();
            return;
        }

        double bestPlaceDamage = 0;
        BlockPos bestPlacePos = null;
        double bestBreakDamage = 0;
        BlockPos bestBreakPos = null;
        int r = (int) Math.ceil(Math.max(breakRange.getSettingValue(),
                        Math.max(placeRange.getSettingValue(), breakRange.getSettingValue())));

        // each damage check is 27 ray traces, so only the closest 16 cells are evaluated
        List<BlockPos> placeCandidates = new ArrayList<>();
        java.util.Map<BlockPos, Double> placeDist = new java.util.HashMap<>();
        for (BlockPos pos : placementRing(target)) {
            if (!place.getSettingValue()) break;
            if (outOfRange(mc, pos, placeRange.getSettingValue(), placeWallsRange.getSettingValue())) continue;
            if (!BlockUtils.isPlaceablePosition(mc, pos)) continue;
            if (!airPlace.getSettingValue() && isAirPlace(mc, pos)) continue;
            if (isEntityOccupied(mc, pos)) continue; // the server refuses cells inside any hitbox
            double dsq = target.getDistanceSq(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
            placeCandidates.add(pos);
            placeDist.put(pos, dsq);
        }
        placeCandidates.sort((a, b) -> Double.compare(placeDist.get(a), placeDist.get(b)));
        int evaluated = 0;
        for (BlockPos pos : placeCandidates) {
            if (evaluated++ >= 16) break;
            double dmg = anchorDamage(target, pos);
            if (!(dmg >= minDamage.getSettingValue() && dmg > bestPlaceDamage)) continue;
            // 27 ray traces: only worth it for a cell that already beats the best damage
            double self = selfDamage(mc, pos);
            if ((!antiSuicide.getSettingValue()
                                            || self <= maxSelfDamage.getSettingValue())
                            && (!antiSuicide.getSettingValue()
                                            || mc.player.getHealth() - self > 0)) {
                bestPlaceDamage = dmg;
                bestPlacePos = pos;
            }
        }

        int breakEvaluated = 0;
        for (BlockPos pos : existingAnchorScan(mc, target, r, breakRange.getSettingValue())) {
            if (outOfRange(mc, pos, breakRange.getSettingValue(), breakWallsRange.getSettingValue())) continue;
            if (anchorCharges(mc, pos) < 0 && chargeAttempts(pos) > 8) continue;
            if (breakEvaluated++ >= 16) break;
            double dmg = anchorDamage(target, pos);
            if (!(dmg >= minDamage.getSettingValue() && dmg > bestBreakDamage)) continue;
            double self = selfDamage(mc, pos);
            if ((!antiSuicide.getSettingValue()
                                            || self <= maxSelfDamage.getSettingValue())
                            && (!antiSuicide.getSettingValue()
                                            || mc.player.getHealth() - self > 0)) {
                bestBreakDamage = dmg;
                bestBreakPos = pos;
            }
        }

        renderPos = bestBreakPos != null ? bestBreakPos : bestPlacePos;
        renderBoxes.clear();
        if (renderPos != null && render.getSettingValue()) {
            renderBoxes.add(new AxisAlignedBB(renderPos.getX(), renderPos.getY(), renderPos.getZ(),
                            renderPos.getX() + 1, renderPos.getY() + 1, renderPos.getZ() + 1));
        }

        if (bestBreakPos != null) {
            doDetonate(mc, bestBreakPos);
        } else if (bestPlacePos != null) {
            doPlace(mc, bestPlacePos);
        }
    }

    private void doPlace(Minecraft mc, BlockPos pos) {
        if (placeDelayLeft < 1_000_000) {
            placeDelayLeft++; // capped: the idle branch cannot grow it forever
        }
        if (placeDelayLeft < placeDelay.getSettingValue().intValue()) {
            return;
        }

        Item anchor = dev.dogehax.modern.ModernItems.findByName("respawn_anchor");
        if (anchor == null) return;
        int slot = findAnchorSlot(mc, anchor);
        if (slot == -1) return;

        int prev = InvUtils.swap(slot);
        try {
            // one use packet per delay; the delay resets whether or not the use worked
            if (singleShotUse(mc, pos, rotate.getSettingValue(), airPlace.getSettingValue())) {
                if (swing.getSettingValue()) mc.player.swingArm(EnumHand.MAIN_HAND);
            }
            placeDelayLeft = 0;
        } finally {
            if (swapBack.getSettingValue()) InvUtils.swapBack(prev);
        }
    }

    private static final EnumFacing[] PLACE_ORDER = {EnumFacing.UP, EnumFacing.DOWN, EnumFacing.NORTH,
                    EnumFacing.SOUTH, EnumFacing.WEST, EnumFacing.EAST};

    private static boolean singleShotUse(Minecraft mc, BlockPos pos, boolean rotate, boolean airPlace) {
        for (EnumFacing dir : PLACE_ORDER) {
            BlockPos neighbour = pos.offset(dir);
            if (!mc.world.isBlockLoaded(neighbour)) continue;
            net.minecraft.block.state.IBlockState nState = mc.world.getBlockState(neighbour);
            if (!nState.getMaterial().isSolid()) continue;
            if (nState.getBlock().hasTileEntity()
                            || nState.getBlock() instanceof net.minecraft.block.BlockButton
                            || nState.getBlock() instanceof net.minecraft.block.BlockDoor
                            || nState.getBlock() instanceof net.minecraft.block.BlockLever
                            || nState.getBlock() instanceof net.minecraft.block.BlockFenceGate
                            || nState.getBlock() instanceof net.minecraft.block.BlockTrapDoor) {
                continue;
            }
            EnumFacing side = dir.getOpposite();
            Vec3d hitVec = new Vec3d(
                            neighbour.getX() + 0.5D + side.getFrontOffsetX() * 0.5D,
                            neighbour.getY() + 0.5D + side.getFrontOffsetY() * 0.5D,
                            neighbour.getZ() + 0.5D + side.getFrontOffsetZ() * 0.5D);
            if (rotate) BlockUtils.aimPacket(mc, hitVec);
            mc.playerController.processRightClickBlock(
                            mc.player, mc.world, neighbour, side, hitVec, EnumHand.MAIN_HAND);
            return true;
        }
        // no solid neighbour: AirPlace clicks the cell itself (the anchor is not an ItemBlock, so the use is sent)
        if (airPlace && mc.world.isBlockLoaded(pos)) {
            Vec3d hitVec = new Vec3d(pos.getX() + 0.5D, pos.getY() + 1.0D, pos.getZ() + 0.5D);
            if (rotate) BlockUtils.aimPacket(mc, hitVec);
            mc.playerController.processRightClickBlock(
                            mc.player, mc.world, pos, EnumFacing.UP, hitVec, EnumHand.MAIN_HAND);
            return true;
        }
        return false;
    }

    private void doDetonate(Minecraft mc, BlockPos pos) {
        int glowstone = InvUtils.findInHotbar(mc, Item.getItemFromBlock(Blocks.GLOWSTONE));
        int other = findNonGlowstoneSlot(mc);
        if (glowstone == -1 && other == -1) return;

        int charges = anchorCharges(mc, pos);
        // when the charge state is unknown (-1), stop charging after a few tries and detonate anyway
        boolean chargesUnknown = charges < 0;
        int attempts = chargeAttempts(pos);
        if (chargesUnknown && attempts > 4 && attempts <= 8) {
            charges = 4;
        } else if (chargesUnknown && attempts > 8) {
            return;
        }
        if (charges <= 0 && glowstone != -1 && chargeDelayLeft++ >= chargeDelay.getSettingValue().intValue()) {
            int prev = InvUtils.swap(glowstone);
            try {
                // glowstone is an ItemBlock: the use packet only goes out when the clicked face's neighbour is placeable
                EnumFacing chargeFace = openChargeFace(mc, pos);
                if (chargeFace == null) {
                    return;
                }
                Vec3d hit = new Vec3d(pos.getX() + 0.5 + chargeFace.getFrontOffsetX() * 0.5,
                                pos.getY() + 0.5 + chargeFace.getFrontOffsetY() * 0.5,
                                pos.getZ() + 0.5 + chargeFace.getFrontOffsetZ() * 0.5);
                if (rotate.getSettingValue()) {
                    BlockUtils.aimPacket(mc, new Vec3d(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5));
                }
                mc.playerController.processRightClickBlock(mc.player, mc.world, pos, chargeFace, hit, EnumHand.MAIN_HAND);
                if (swing.getSettingValue()) mc.player.swingArm(EnumHand.MAIN_HAND);
                chargeDelayLeft = 0;
                if (chargesUnknown) {
                    noteChargeAttempt(pos);
                }
                return;
            } finally {
                if (swapBack.getSettingValue()) InvUtils.swapBack(prev);
            }
        }

        if (charges > 0 && other != -1 && breakDelayLeft++ >= breakDelay.getSettingValue().intValue()) {
            if (chargesUnknown) {
                noteChargeAttempt(pos);
            }
            int prev = InvUtils.swap(other);
            try {
                if (rotate.getSettingValue()) {
                    BlockUtils.aimPacket(mc, new Vec3d(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5));
                }
                mc.playerController.processRightClickBlock(mc.player, mc.world, pos,
                                EnumFacing.UP, new Vec3d(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5),
                                EnumHand.MAIN_HAND);
                if (swing.getSettingValue()) mc.player.swingArm(EnumHand.MAIN_HAND);
                breakDelayLeft = 0;
            } finally {
                if (swapBack.getSettingValue()) InvUtils.swapBack(prev);
            }
        }
    }

    private static double anchorDamage(EntityLivingBase target, BlockPos pos) {
        Vec3d center = new Vec3d(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        return DamageUtils.explosionDamage(target, center, 5.0F); // anchor blast power
    }

    private static boolean isEntityOccupied(Minecraft mc, BlockPos pos) {
        try {
            return !mc.world.checkNoEntityCollision(new net.minecraft.util.math.AxisAlignedBB(pos));
        } catch (Throwable t) {
            return false;
        }
    }

    private static EnumFacing openChargeFace(Minecraft mc, BlockPos pos) {
        EnumFacing[] order = {EnumFacing.UP, EnumFacing.NORTH, EnumFacing.SOUTH,
                        EnumFacing.EAST, EnumFacing.WEST};
        for (EnumFacing f : order) {
            BlockPos n = pos.offset(f);
            try {
                net.minecraft.block.state.IBlockState s = mc.world.getBlockState(n);
                if (!s.getBlock().isReplaceable(mc.world, n)) {
                    continue;
                }
                if (!mc.world.checkNoEntityCollision(new net.minecraft.util.math.AxisAlignedBB(n))) {
                    continue;
                }
                return f;
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static final java.util.Map<BlockPos, Integer> CHARGE_ATTEMPTS = new java.util.HashMap<>();

    private static net.minecraft.world.World lastWorld;

    private static int chargeAttempts(BlockPos pos) {
        Integer n = CHARGE_ATTEMPTS.get(pos);
        return n == null ? 0 : n;
    }

    private static void noteChargeAttempt(BlockPos pos) {
        CHARGE_ATTEMPTS.put(pos, chargeAttempts(pos) + 1);
        if (CHARGE_ATTEMPTS.size() > 64) {
            CHARGE_ATTEMPTS.clear();
        }
    }

    private static double selfDamage(Minecraft mc, BlockPos pos) {
        Vec3d center = new Vec3d(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        return DamageUtils.explosionDamage(mc.player, center, 5.0F);
    }

    private EntityLivingBase bestTarget(Minecraft mc) {
        EntityLivingBase best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        for (EntityLivingBase e : EntityHelper.getTargets(targetRange.getSettingValue(),
                        true, false, false, filter)) {
            double hp = e.getHealth();
            double score = -hp;
            if (score > bestScore) {
                bestScore = score;
                best = e;
            }
        }
        return best;
    }

    private static List<BlockPos> placementRing(EntityLivingBase target) {
        List<BlockPos> out = new ArrayList<>();
        BlockPos base = new BlockPos(target.posX, target.posY, target.posZ);
        for (int dy = -1; dy <= 1; dy++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dx = -1; dx <= 1; dx++) {
                    if (dx == 0 && dy == 0 && dz == 0) continue;
                    out.add(base.add(dx, dy, dz));
                }
            }
        }
        return out;
    }

    private static List<BlockPos> existingAnchorScan(Minecraft mc, EntityLivingBase target, int r, double breakRange) {
        List<BlockPos> out = new ArrayList<>();
        if (!dev.dogehax.tuffx.ModernBlocks.hasClientData()
                        && dev.dogehax.tuffx.ModernBlocks.positionCount() == 0) {
            return out;
        }
        BlockPos base = new BlockPos(target.posX, target.posY, target.posZ);
        double ex = mc.player.posX, ey = mc.player.posY + mc.player.getEyeHeight(), ez = mc.player.posZ;
        double maxSq = breakRange * breakRange;
        int dYMin = Math.max(-r, -3), dYMax = Math.min(r, 3); // anchors sit within 3 blocks of the target's height
        for (int dy = dYMin; dy <= dYMax; dy++) {
            for (int dz = -r; dz <= r; dz++) {
                for (int dx = -r; dx <= r; dx++) {
                    if (dx == 0 && dy == 0 && dz == 0) continue;
                    int cx = base.getX() + dx, cy = base.getY() + dy, cz = base.getZ() + dz;
                    double ddx = cx + 0.5 - ex, ddy = cy + 0.5 - ey, ddz = cz + 0.5 - ez;
                    if (ddx * ddx + ddy * ddy + ddz * ddz > maxSq) continue;
                    BlockPos pos = new BlockPos(cx, cy, cz);
                    if (isAnchorAt(mc, pos)) {
                        out.add(pos);
                    }
                }
            }
        }
        return out;
    }

    private static int findAnchorSlot(Minecraft mc, Item anchor) {
        int slot = InvUtils.findInHotbar(mc, anchor);
        if (slot != -1) return slot;
        try {
            for (int i = 0; i < 9; i++) {
                if (dev.dogehax.tuffx.ModernInventory.isDisplayedAs(mc, i, "respawn_anchor")) {
                    return i;
                }
            }
        } catch (Throwable ignored) {
        }
        return -1;
    }

    private static boolean isAnchorAt(Minecraft mc, BlockPos pos) {
        String state = dev.dogehax.tuffx.ModernBlocks.getModernBlockAt(pos);
        if (state != null && state.contains("respawn_anchor")) return true;
        // without overlay data the substitute is obsidian, which must not count as an anchor
        return false;
    }

    // -1 when the charge state is unknown
    private static int anchorCharges(Minecraft mc, BlockPos pos) {
        String state = dev.dogehax.tuffx.ModernBlocks.getModernBlockAt(pos);
        if (state == null) return -1;
        int at = state.indexOf("charges=");
        if (at < 0) return -1;
        try {
            return parseDigits(state.substring(at + 8));
        } catch (Throwable t) {
            return -1;
        }
    }

    private static int parseDigits(String s) {
        int end = 0;
        while (end < s.length() && s.charAt(end) >= '0' && s.charAt(end) <= '9') end++;
        return end == 0 ? 0 : Integer.parseInt(s.substring(0, end));
    }

    private static boolean outOfRange(Minecraft mc, BlockPos pos, double range, double wallsRange) {
        double dx = pos.getX() + 0.5 - mc.player.posX;
        double dy = pos.getY() + 0.5 - (mc.player.posY + mc.player.getEyeHeight());
        double dz = pos.getZ() + 0.5 - mc.player.posZ;
        double distSq = dx * dx + dy * dy + dz * dz;
        if (distSq > range * range) return true;
        if (distSq <= wallsRange * wallsRange) return false; // close enough that a wall cannot matter
        Vec3d eyes = new Vec3d(mc.player.posX, mc.player.posY + mc.player.getEyeHeight(), mc.player.posZ);
        Vec3d center = new Vec3d(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        Object hit = mc.world.rayTraceBlocks(eyes, center, false, true, false);
        if (hit != null) {
            return distSq > wallsRange * wallsRange;
        }
        return false;
    }

    private static boolean isAirPlace(Minecraft mc, BlockPos pos) {
        return !mc.world.getBlockState(pos.down()).isNormalCube()
                        && !mc.world.getBlockState(pos.up()).isNormalCube()
                        && !mc.world.getBlockState(pos.north()).isNormalCube()
                        && !mc.world.getBlockState(pos.south()).isNormalCube()
                        && !mc.world.getBlockState(pos.west()).isNormalCube()
                        && !mc.world.getBlockState(pos.east()).isNormalCube();
    }

    // never an ItemBlock: it can fail before its packet is sent, or leave a ghost block
    private static int findNonGlowstoneSlot(Minecraft mc) {
        int fallback = -1;
        for (int i = 0; i < 9; i++) {
            ItemStack s = mc.player.inventory.getStackInSlot(i);
            if (s == null || s.func_190926_b()) continue;
            if (s.getItem() == Item.getItemFromBlock(Blocks.GLOWSTONE)
                            || s.getItem() == Items.AIR) {
                continue;
            }
            if (!(s.getItem() instanceof net.minecraft.item.ItemBlock)) {
                return i;
            }
            if (fallback == -1) {
                fallback = i;
            }
        }
        return fallback;
    }

    private boolean paused(Minecraft mc) {
        if (pauseOnUse.getSettingValue() && mc.player.isHandActive()) return true;
        if (pauseOnMine.getSettingValue() && mc.playerController.getIsHittingBlock()) return true;
        if (pauseOnCA.getSettingValue()) {
            try {
                dev.dogehax.feature.Feature ca =
                        dev.dogehax.DogeHax.featureManager.getFeature(dev.dogehax.feature.impl.combat.CrystalAuraFeature.class);
                if (ca != null && ca != this && ca.isEnabled()) {
                    return true;
                }
            } catch (Throwable ignored) {
            }
        }
        return false;
    }

    @Override
    public void onRender3D(float partialTicks) {
        if (!render.getSettingValue() || renderBoxes.isEmpty()) return;
        if (!WorldRenderUtil.overlaysReady()) return;
        WorldRenderUtil.drawBoxes(renderBoxes, renderColor.getSettingValue(), true);
    }

    @Override
    public void onWorldUnload() {
        lastWorld = null;
    }
}
