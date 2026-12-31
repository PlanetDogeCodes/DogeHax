package dev.dogehax.feature.impl.movement;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.DoubleSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

public class ParkourFeature extends Feature {

    public static DoubleSetting edgeDistance = new DoubleSetting("Edge Distance", 0.05, 0.05, 0.5, 0.05);

    public ParkourFeature() {
        super("Parkour", Category.Movement, "Jumps automatically at block edges");
        settings.add(edgeDistance);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) return;
        if (mc.currentScreen != null) return;
        if (!mc.player.onGround) return;
        if (mc.player.isSneaking()) return;
        if (mc.player.isInWater() || mc.player.isOnLadder() || mc.player.isRiding()) return;
        if (mc.gameSettings.keyBindJump.isKeyDown()) return;

        double moving = mc.player.motionX * mc.player.motionX + mc.player.motionZ * mc.player.motionZ;
        boolean pushing = mc.player.movementInput.field_192832_b != 0.0F;
        if (moving < 1.0E-4D && !pushing) return;

        double d = edgeDistance.getSettingValue();
        double len = Math.sqrt(moving);
        double px, pz;
        if (len > 1.0E-4D) {
            px = mc.player.posX + (mc.player.motionX / len) * d;
            pz = mc.player.posZ + (mc.player.motionZ / len) * d;
        } else {
            // not moving (walled up): probe the facing instead
            EnumFacing facing = mc.player.getHorizontalFacing();
            px = mc.player.posX + facing.getFrontOffsetX() * d;
            pz = mc.player.posZ + facing.getFrontOffsetZ() * d;
        }

        BlockPos feetAhead = new BlockPos(px, mc.player.posY, pz);
        BlockPos belowAhead = new BlockPos(px, mc.player.posY - 1.0D, pz);
        if (!mc.world.getBlockState(feetAhead).getMaterial().isReplaceable()) return;
        if (!mc.world.getBlockState(belowAhead).getMaterial().isReplaceable()) return;

        mc.player.motionY = 0.42D; // vanilla 1.12 jump velocity
    }
}
