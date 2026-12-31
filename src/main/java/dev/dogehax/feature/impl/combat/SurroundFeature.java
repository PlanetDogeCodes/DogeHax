package dev.dogehax.feature.impl.combat;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.ColorSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.settings.impl.ModeSetting;
import dev.dogehax.util.BlockUtils;
import dev.dogehax.util.InvUtils;
import dev.dogehax.util.WorldRenderUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.item.EntityEnderCrystal;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.List;

public class SurroundFeature extends Feature {

    public enum CenterMode { Never, OnActivate, Incomplete, Always }

    public enum AutoMode { Off, Always, Threat }

    public static ModeSetting<AutoMode> auto = new ModeSetting<>("Auto", AutoMode.Off);
    public static DoubleSetting threatRange = new DoubleSetting("ThreatRange", 3.5, 1, 8, 0.5);

    public static dev.dogehax.settings.impl.EntityFilterSetting filter =
            new dev.dogehax.settings.impl.EntityFilterSetting("Filter");
    public static DoubleSetting threatStandDown = new DoubleSetting("ThreatStandDown", 8, 2, 16, 0.5);
    public static BooleanSetting autoAnnounce = new BooleanSetting("AutoAnnounce", true);
    public static DoubleSetting delay = new DoubleSetting("Delay", 0, 0, 20, 1);
    public static DoubleSetting blocksPerTick = new DoubleSetting("BlocksPerTick", 1, 1, 8, 1);
    public static ModeSetting<CenterMode> center = new ModeSetting<>("Center", CenterMode.Incomplete);
    public static BooleanSetting airPlace = new BooleanSetting("AirPlace", true);
    public static BooleanSetting protect = new BooleanSetting("Protect", true);
    public static BooleanSetting toggleOnComplete = new BooleanSetting("ToggleOnComplete", false);
    public static BooleanSetting render = new BooleanSetting("Render", true);
    public static ColorSetting renderColor = new ColorSetting("RenderColor", 0xFF00FFC8);
    public static BooleanSetting doubleHeight = new BooleanSetting("DoubleHeight", false);
    public static BooleanSetting onlyOnGround = new BooleanSetting("OnlyOnGround", true);
    public static BooleanSetting toggleOnYChange = new BooleanSetting("ToggleOnYChange", true);
    public static BooleanSetting toggleOnDeath = new BooleanSetting("ToggleOnDeath", true);
    public static BooleanSetting rotate = new BooleanSetting("Rotate", true);

    private int timer = 0;
    private double lastY = Double.NaN;
    private final List<AxisAlignedBB> renderHoles = new ArrayList<>();
    private boolean threatActive;
    private boolean autoBuilding = true;
    private int lastThreatTick;
    // grace ticks after a threat trip: placement runs even while airborne
    private int skipGroundGate;

    public SurroundFeature() {
        super("Surround", Category.Combat, "Places obsidian around your feet to block crystals");
        settings.add(auto);
        settings.add(threatRange);
        settings.add(filter);
        settings.add(threatStandDown);
        settings.add(autoAnnounce);
        settings.add(delay);
        settings.add(blocksPerTick);
        settings.add(center);
        settings.add(airPlace);
        settings.add(protect);
        settings.add(toggleOnComplete);
        settings.add(render);
        settings.add(renderColor);
        settings.add(doubleHeight);
        settings.add(onlyOnGround);
        settings.add(toggleOnYChange);
        settings.add(toggleOnDeath);
        settings.add(rotate);
    }

    @Override
    public void onEnable() {
        super.onEnable();
        Minecraft mc = Minecraft.getMinecraft();
        lastY = mc.player == null ? Double.NaN : mc.player.posY; // NaN: not yet in a world
        if (mc.player == null) return;
        if (auto.getSettingValue() == AutoMode.Off
                        && (center.getSettingValue() == CenterMode.OnActivate
                                        || center.getSettingValue() == CenterMode.Incomplete)) {
            centerPlayer(mc);
        }
        timer = 0;
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null || mc.playerController == null) return;

        // threat detection runs even behind a screen; only the building below pauses
        if (auto.getSettingValue() == AutoMode.Threat) {
            if (!threatActive) {
                if (enemyWithin(mc, threatRange.getSettingValue())) {
                    threatActive = true;
                    lastThreatTick = mc.player.ticksExisted;
                    skipGroundGate = 2; // this tick and the next
                    if (autoAnnounce.getSettingValue()) {
                        try {
                            mc.player.addChatMessage(new net.minecraft.util.text.TextComponentString(
                                            "\u00a7b[DogeHax] \u00a77Surround: enemy close - surrounding"));
                        } catch (Throwable ignored) {
                        }
                    }
                }
            } else if (enemyWithin(mc, threatStandDown.getSettingValue())) {
                lastThreatTick = mc.player.ticksExisted;
            } else if (mc.player.ticksExisted - lastThreatTick > 40) { // two seconds clear
                threatActive = false;
            }
        } else if (auto.getSettingValue() == AutoMode.Always) {
            threatActive = true;
        }
        autoBuilding = auto.getSettingValue() == AutoMode.Off
                        || auto.getSettingValue() == AutoMode.Always
                        || (auto.getSettingValue() == AutoMode.Threat && threatActive);

        if (toggleOnDeath.getSettingValue() && (mc.player.isDead || mc.player.getHealth() <= 0.0F)) {
            if (auto.getSettingValue() != AutoMode.Off) {
                threatActive = false;
                // NaN: the Y-change check skips it, so the respawn position re-seeds the reference
                lastY = Double.NaN;
                return;
            }
            toggle();
            return;
        }
        if (mc.currentScreen != null) {
            // keep the reference Y fresh, or the stale delta fires the toggle when the screen closes
            lastY = mc.player.posY;
            return;
        }
        // only a real fall or push of more than half a block counts, not a slab step or jitter
        if (toggleOnYChange.getSettingValue() && !Double.isNaN(lastY)
                && Math.abs(mc.player.posY - lastY) > 0.5D) {
            if (auto.getSettingValue() != AutoMode.Off) {
                lastY = mc.player.posY;
                if (skipGroundGate <= 0) {
                    return;
                }
            } else {
                toggle();
                return;
            }
        }
        lastY = mc.player.posY;

        BlockPos feet = new BlockPos(mc.player.posX, mc.player.posY, mc.player.posZ);

        if (!autoBuilding && auto.getSettingValue() == AutoMode.Threat) {
            if (render.getSettingValue()) rebuildRenderHoles(mc, feet);
            return;
        }

        if (render.getSettingValue() && (!mc.player.onGround || onlyOnGround.getSettingValue())) {
            rebuildRenderHoles(mc, feet);
        }

        if (onlyOnGround.getSettingValue() && !mc.player.onGround && skipGroundGate <= 0) return;
        if (skipGroundGate > 0) {
            skipGroundGate--;
        }

        if (center.getSettingValue() == CenterMode.Always) centerPlayer(mc);
        if (center.getSettingValue() == CenterMode.Incomplete && !isComplete(mc)) centerPlayer(mc);

        // a crystal on a shell spot is broken first; 4.5 is the vanilla reach
        if (protect.getSettingValue()) {
            for (Object o : mc.world.loadedEntityList) {
                if (!(o instanceof EntityEnderCrystal)) continue;
                EntityEnderCrystal crystal = (EntityEnderCrystal) o;
                if (mc.player.getDistanceSqToEntity(crystal) > 20.25D) continue;
                BlockPos base = new BlockPos(crystal.posX, crystal.posY - 1.0D, crystal.posZ);
                if (isShellPosition(feet, base)
                        && dev.dogehax.util.EntityHelper.inAttackRange(mc, crystal, 4.5D)) {
                    if (rotate.getSettingValue()) {
                        BlockUtils.aimPacket(mc, new net.minecraft.util.math.Vec3d(
                                crystal.posX, crystal.posY + 0.5D, crystal.posZ));
                    }
                    if (MaceKillFeature.preAttackPacket(crystal)) {
                        mc.playerController.attackEntity(mc.player, crystal);
                        mc.player.swingArm(EnumHand.MAIN_HAND);
                    }
                    break;
                }
            }
        }

        if (timer < delay.getSettingValue().intValue()) {
            timer++;
            if (render.getSettingValue()) rebuildRenderHoles(mc, feet);
            return;
        }

        int blockSlot = BlockUtils.findHotbarBlock(mc, Blocks.OBSIDIAN);
        if (blockSlot == -1) blockSlot = BlockUtils.findHotbarBlock(mc, Blocks.ENDER_CHEST);
        if (blockSlot == -1) {
            if (render.getSettingValue()) rebuildRenderHoles(mc, feet);
            return;
        }

        int placed = 0;
        int max = blocksPerTick.getSettingValue().intValue();
        boolean air = airPlace.getSettingValue();

        int prevSlot = InvUtils.swap(blockSlot);
        try {
            for (net.minecraft.util.EnumFacing dir : net.minecraft.util.EnumFacing.HORIZONTALS) {
                if (placed >= max) break;
                BlockPos pos = feet.offset(dir);
                if (!BlockUtils.isPlaceablePosition(mc, pos)) continue;
                if (BlockUtils.place(mc, pos, EnumHand.MAIN_HAND, rotate.getSettingValue(), air)) {
                    mc.player.swingArm(EnumHand.MAIN_HAND);
                    placed++;
                }
            }

            if (doubleHeight.getSettingValue() && firstLayerComplete(mc, feet)) {
                for (net.minecraft.util.EnumFacing dir : net.minecraft.util.EnumFacing.HORIZONTALS) {
                    if (placed >= max) break;
                    BlockPos pos = feet.offset(dir).up();
                    if (!BlockUtils.isPlaceablePosition(mc, pos)) continue;
                    if (BlockUtils.place(mc, pos, EnumHand.MAIN_HAND, rotate.getSettingValue(), air)) {
                        mc.player.swingArm(EnumHand.MAIN_HAND);
                        placed++;
                    }
                }
            }
        } finally {
            InvUtils.swapBack(prevSlot);
        }

        if (render.getSettingValue()) rebuildRenderHoles(mc, feet);

        if (toggleOnComplete.getSettingValue() && isComplete(mc)
                && (!doubleHeight.getSettingValue() || secondLayerComplete(mc, feet))) {
            if (auto.getSettingValue() == AutoMode.Off) {
                toggle();
                return;
            }
            threatActive = false;
            return;
        }

        timer = 0;
    }

    @Override
    public void onDisable() {
        super.onDisable();
        timer = 0;
        renderHoles.clear();
    }

    private static boolean enemyWithin(Minecraft mc, double range) {
        for (Object o : mc.world.playerEntities) {
            if (!(o instanceof EntityPlayer)) continue;
            EntityPlayer p = (EntityPlayer) o;
            if (p == mc.player || p.isDead || p.isSpectator() || !p.isEntityAlive()) continue;
            if (dev.dogehax.util.EntityHelper.isFriend(p)) continue;
            if (!filter.passes(p)) continue;
            if (mc.player.getDistanceSqToEntity(p) <= range * range) return true;
        }
        return false;
    }

    private static boolean isShellPosition(BlockPos feet, BlockPos pos) {
        for (net.minecraft.util.EnumFacing dir : net.minecraft.util.EnumFacing.HORIZONTALS) {
            if (feet.offset(dir).equals(pos)) return true;
        }
        return false;
    }

    private static boolean secondLayerComplete(Minecraft mc, BlockPos feet) {
        for (net.minecraft.util.EnumFacing dir : net.minecraft.util.EnumFacing.HORIZONTALS) {
            BlockPos pos = feet.offset(dir).up();
            net.minecraft.block.state.IBlockState state = mc.world.getBlockState(pos);
            if (state.getMaterial() == net.minecraft.block.material.Material.AIR || state.getBlock().isReplaceable(mc.world, pos)) {
                return false;
            }
        }
        return true;
    }

    private void rebuildRenderHoles(Minecraft mc, BlockPos feet) {
        renderHoles.clear();
        for (net.minecraft.util.EnumFacing dir : net.minecraft.util.EnumFacing.HORIZONTALS) {
            BlockPos pos = feet.offset(dir);
            if (BlockUtils.isPlaceablePosition(mc, pos)) {
                renderHoles.add(new AxisAlignedBB(pos.getX(), pos.getY(), pos.getZ(),
                        pos.getX() + 1, pos.getY() + 1, pos.getZ() + 1));
            }
        }
        if (doubleHeight.getSettingValue()) {
            for (net.minecraft.util.EnumFacing dir : net.minecraft.util.EnumFacing.HORIZONTALS) {
                BlockPos pos = feet.offset(dir).up();
                if (BlockUtils.isPlaceablePosition(mc, pos)) {
                    renderHoles.add(new AxisAlignedBB(pos.getX(), pos.getY(), pos.getZ(),
                            pos.getX() + 1, pos.getY() + 1, pos.getZ() + 1));
                }
            }
        }
    }

    @Override
    public void onRender3D(float partialTicks) {
        if (!render.getSettingValue() || renderHoles.isEmpty()) return;
        if (!WorldRenderUtil.overlaysReady()) return;
        WorldRenderUtil.drawBoxes(renderHoles, renderColor.getSettingValue(), true);
    }

    private static void centerPlayer(Minecraft mc) {
        double x = Math.floor(mc.player.posX) + 0.5D;
        double z = Math.floor(mc.player.posZ) + 0.5D;
        mc.player.setPosition(x, mc.player.posY, z);
    }

    private static boolean isComplete(Minecraft mc) {
        BlockPos feet = new BlockPos(mc.player.posX, mc.player.posY, mc.player.posZ);
        return firstLayerComplete(mc, feet);
    }

    private static boolean firstLayerComplete(Minecraft mc, BlockPos feet) {
        for (net.minecraft.util.EnumFacing dir : net.minecraft.util.EnumFacing.HORIZONTALS) {
            BlockPos pos = feet.offset(dir);
            net.minecraft.block.state.IBlockState state = mc.world.getBlockState(pos);
            if (state.getMaterial() == net.minecraft.block.material.Material.AIR || state.getBlock().isReplaceable(mc.world, pos)) {
                return false;
            }
        }
        return true;
    }
}
