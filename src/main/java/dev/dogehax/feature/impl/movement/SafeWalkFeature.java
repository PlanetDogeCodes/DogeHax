package dev.dogehax.feature.impl.movement;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.DoubleSetting;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.util.math.BlockPos;

public class SafeWalkFeature extends Feature {

    public static DoubleSetting minFallDistance = new DoubleSetting("MinFallDistance", 1, 1, 20, 1);

    public SafeWalkFeature() {
        super("SafeWalk", Category.Movement, "Stops you at block edges");
        settings.add(minFallDistance);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) return;
        if (mc.currentScreen != null) return;
        if (!mc.player.onGround) return;
        if (mc.player.isInWater() || mc.player.isOnLadder() || mc.player.isRiding()) return;

        int cx = (int) Math.floor(mc.player.posX);
        int cy = (int) Math.floor(mc.player.posY - 1.0D);
        int cz = (int) Math.floor(mc.player.posZ);

        boolean overSolid = mc.world.getBlockState(new BlockPos(cx, cy, cz)).getMaterial().isSolid();

        if (mc.player.motionX != 0.0D && wouldFallAt(mc.player.posX + mc.player.motionX, mc.player.posZ)) {
            // vanilla rebuilds motion from input in travel(), so clamp the body to the edge too
            if (overSolid) {
                // support under the center: keep most of the body in it
                double hi = Math.floor(mc.player.posX) + 0.69D;
                double lo = Math.floor(mc.player.posX) + 0.31D;
                mc.player.posX = mc.player.motionX > 0.0D ? hi : lo;
            } else {
                boolean supportBehind = mc.world.getBlockState(new BlockPos(
                        cx + (mc.player.motionX > 0.0D ? -1 : 1), cy, cz)).getMaterial().isSolid();
                if (supportBehind) {
                    // keep at least 0.01 of the body over the support behind
                    double hi = Math.floor(mc.player.posX) + 0.29D;
                    double lo = Math.floor(mc.player.posX) + 0.71D;
                    mc.player.posX = mc.player.motionX > 0.0D ? hi : lo;
                }
                // support ahead: any clamp would teleport off it, so only zero the motion
            }
            mc.player.motionX = 0.0D;
        }

        if (mc.player.motionZ != 0.0D && wouldFallAt(mc.player.posX, mc.player.posZ + mc.player.motionZ)) {
            if (overSolid) {
                double hi = Math.floor(mc.player.posZ) + 0.69D;
                double lo = Math.floor(mc.player.posZ) + 0.31D;
                mc.player.posZ = mc.player.motionZ > 0.0D ? hi : lo;
            } else {
                boolean supportBehind = mc.world.getBlockState(new BlockPos(
                        cx, cy, cz + (mc.player.motionZ > 0.0D ? -1 : 1))).getMaterial().isSolid();
                if (supportBehind) {
                    double hi = Math.floor(mc.player.posZ) + 0.29D;
                    double lo = Math.floor(mc.player.posZ) + 0.71D;
                    mc.player.posZ = mc.player.motionZ > 0.0D ? hi : lo;
                }
            }
            mc.player.motionZ = 0.0D;
        }
    }

    private static boolean wouldFallAt(double x, double z) {
        Minecraft mc = Minecraft.getMinecraft();
        Material feet = mc.world.getBlockState(new BlockPos(x, mc.player.posY, z)).getMaterial();
        Material below = mc.world.getBlockState(new BlockPos(x, mc.player.posY - 1.0D, z)).getMaterial();

        // drops shorter than MinFallDistance are allowed
        int minFall = (int) Math.max(1.0D, minFallDistance.getSettingValue());
        for (int d = 1; d < minFall; d++) {
            Material m = mc.world.getBlockState(new BlockPos(x, mc.player.posY - 1.0D - d, z)).getMaterial();
            if (m.isSolid() || m.isLiquid()) return false;
        }

        return !feet.isSolid() && !below.isSolid() && !feet.isLiquid() && !below.isLiquid();
    }
}
