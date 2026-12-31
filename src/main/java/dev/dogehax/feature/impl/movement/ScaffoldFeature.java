package dev.dogehax.feature.impl.movement;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.settings.impl.ModeSetting;
import dev.dogehax.util.BlockUtils;
import dev.dogehax.util.InvUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;

public class ScaffoldFeature extends Feature {

    public enum RotateMode { None, Legit }

    public static ModeSetting<RotateMode> rotate = new ModeSetting<>("Rotate", RotateMode.Legit);
    public static BooleanSetting tower = new BooleanSetting("Tower", true);
    public static DoubleSetting placeDelay = new DoubleSetting("PlaceDelay", 0, 0, 10, 1);
    public static BooleanSetting safePlace = new BooleanSetting("SafePlace", true);
    public static BooleanSetting swing = new BooleanSetting("Swing", true);
    public static DoubleSetting range = new DoubleSetting("Range", 4.5, 2, 6, 0.25);

    private int timer = 0;
    private int lastPlacedSlot = -1;

    public ScaffoldFeature() {
        super("Scaffold", Category.Movement, "Places blocks under you as you walk, like a bridge");
        settings.add(rotate);
        settings.add(tower);
        settings.add(placeDelay);
        settings.add(safePlace);
        settings.add(swing);
        settings.add(range);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null || mc.playerController == null) return;
        if (mc.player.isSpectator() || mc.player.isRiding()) return;
        if (mc.currentScreen != null) return;
        if (mc.player.isHandActive()) return;

        if (timer > 0) {
            timer--;
            return;
        }

        int slot = BlockUtils.findAnyHotbarBlock(mc);
        if (slot == -1) return;

        BlockPos target = pickTarget(mc);
        if (target == null) return;

        // swap instead of writing currentItem so the server's held item stays in sync
        int prevSlot = mc.player.inventory.currentItem;
        boolean placed;
        try {
            if (slot != prevSlot) InvUtils.swap(slot);
            placed = BlockUtils.place(mc, target, EnumHand.MAIN_HAND,
                    rotate.getSettingValue() == RotateMode.Legit, false);
        } finally {
            if (slot != prevSlot) InvUtils.swapBack(prevSlot);
        }

        if (placed) {
            if (swing.getSettingValue()) mc.player.swingArm(EnumHand.MAIN_HAND);
            lastPlacedSlot = slot;
            int delay = placeDelay.getSettingValue().intValue();
            if (delay > 0) timer = delay;
        }
    }

    private BlockPos pickTarget(Minecraft mc) {
        double mx = mc.player.motionX, mz = mc.player.motionZ;
        double speed = Math.sqrt(mx * mx + mz * mz);

        boolean towering = tower.getSettingValue() && mc.gameSettings.keyBindJump.isKeyDown() && speed < 0.05;

        if (towering && mc.player.onGround && mc.player.isCollidedVertically) {
            mc.player.jump();
            mc.player.dogehaxHoldJump(); // no double jump when the key is held
        }

        double nextX, nextZ;
        if (towering || speed < 0.03) {
            nextX = mc.player.posX;
            nextZ = mc.player.posZ;
        } else {
            // about two ticks of travel ahead
            nextX = mc.player.posX + mx * 2.2;
            nextZ = mc.player.posZ + mz * 2.2;
        }

        int feetY = MathHelper.floor(mc.player.getEntityBoundingBox().minY);
        BlockPos target = new BlockPos(MathHelper.floor(nextX), feetY - 1, MathHelper.floor(nextZ));

        if (target.getY() > feetY - 1) return null;

        if (!BlockUtils.isPlaceablePosition(mc, target)) return null;

        double dx = target.getX() + 0.5 - mc.player.posX;
        double dy = target.getY() + 0.5 - (mc.player.posY + mc.player.getEyeHeight());
        double dz = target.getZ() + 0.5 - mc.player.posZ;
        if (dx * dx + dy * dy + dz * dz > range.getSettingValue() * range.getSettingValue()) return null;

        if (safePlace.getSettingValue()) {
            AxisAlignedBB blockBox = new AxisAlignedBB(target);
            if (mc.player.getEntityBoundingBox().contract(0.01).intersectsWith(blockBox)) {
                return null;
            }
        }

        return target;
    }

    @Override
    public void onDisable() {
        super.onDisable();
        timer = 0;
        lastPlacedSlot = -1;
    }

    public int lastPlacedHotbarSlot() {
        return lastPlacedSlot;
    }
}
