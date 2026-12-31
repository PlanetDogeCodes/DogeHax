package dev.dogehax.feature.impl.movement;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.DoubleSetting;
import net.lax1dude.eaglercraft.Keyboard;
import net.minecraft.client.Minecraft;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;

public class ClickTPFeature extends Feature {

    public static DoubleSetting distance = new DoubleSetting("Distance", 5.0, 1.0, 6.0, 0.5);
    public static DoubleSetting cooldownSetting = new DoubleSetting("Cooldown", 10, 0, 40, 1);

    private int cooldown = 0;
    private boolean keyWasDown = false;

    public ClickTPFeature() {
        super("ClickTP", Category.Movement, "Teleports you to the block you look at");
        settings.add(distance);
        settings.add(cooldownSetting);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) return;
        if (mc.currentScreen != null) return;
        if (bind.isUnbound()) return;

        if (cooldown > 0) {
            cooldown--;
            keyWasDown = true; // a key held through the cooldown is not a fresh press
            return;
        }

        boolean down = Keyboard.isKeyDown(bind.getKeyCode());
        boolean pressed = down && !keyWasDown;
        keyWasDown = down;
        if (!pressed) return;

        RayTraceResult hit = mc.objectMouseOver;
        if (hit == null || hit.typeOfHit != RayTraceResult.Type.BLOCK) return;

        double max = distance.getSettingValue();
        if (mc.player.getDistanceSq(hit.hitVec.xCoord, hit.hitVec.yCoord, hit.hitVec.zCoord) > max * max) return;

        BlockPos base = hit.getBlockPos();
        BlockPos landing = base.up(1);
        BlockPos headroom = base.up(2);

        if (mc.world != null
                && (!mc.world.getBlockState(landing).getMaterial().isReplaceable()
                        || !mc.world.getBlockState(headroom).getMaterial().isReplaceable())) {
            return;
        }

        double tx = base.getX() + 0.5D, ty = base.getY() + 1.0D, tz = base.getZ() + 0.5D;

        // pre-send one empty packet per 10 blocks so plugin anticheats accept the jump
        double dist = mc.player.getDistance(tx, ty, tz);
        int hops = (int) Math.ceil(dist / 10.0D) - 1;
        if (hops > 19) hops = 19;
        if (mc.getConnection() != null) {
            for (int i = 0; i < hops; i++) {
                mc.getConnection().sendPacket(
                        new net.minecraft.network.play.client.CPacketPlayer(true));
            }
            mc.getConnection().sendPacket(
                    new net.minecraft.network.play.client.CPacketPlayer.Position(tx, ty, tz, mc.player.onGround));
        }

        mc.player.setPosition(tx, ty, tz);
        mc.player.fallDistance = 0.0F;

        cooldown = cooldownSetting.getSettingValue().intValue();
    }

    @Override
    public void onDisable() {
        super.onDisable();
        cooldown = 0;
        keyWasDown = false;
    }
}
