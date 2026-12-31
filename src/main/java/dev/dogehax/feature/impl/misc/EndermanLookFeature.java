package dev.dogehax.feature.impl.misc;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.monster.EntityEnderman;

import net.minecraft.util.math.Vec3d;

public class EndermanLookFeature extends Feature {

    public static dev.dogehax.settings.impl.DoubleSetting range =
            new dev.dogehax.settings.impl.DoubleSetting("Range", 64, 8, 128, 8);

    public static dev.dogehax.settings.impl.EntityFilterSetting filter =
            new dev.dogehax.settings.impl.EntityFilterSetting("Filter");
    // staring when dot > 1 - ANGLE_K / distance
    private static final double ANGLE_K = 0.025;

    // Away dodges a calm enderman, At stares down an angry one
    public enum LookMode { Away, At, Both }
    public static dev.dogehax.settings.impl.ModeSetting<LookMode> mode =
            new dev.dogehax.settings.impl.ModeSetting<>("Mode", LookMode.Away);

    public EndermanLookFeature() {
        super("EndermanLook", Category.Miscellaneous, "Looks down before your crosshair reaches an enderman's face");
        settings.add(range);
        settings.add(filter);
        settings.add(mode);
    }

    private int scanGap;

    @Override
    public void onUpdate() {
        if (scanGap > 0) {
            scanGap--;
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) return;
        if (mc.currentScreen != null) return;

        // a carved pumpkin on the head stops endermen from ever aggroing
        net.minecraft.item.ItemStack head = mc.player
                .getItemStackFromSlot(net.minecraft.inventory.EntityEquipmentSlot.HEAD);
        if (!head.func_190926_b() && head.getItem() == net.minecraft.item.Item
                .getItemFromBlock(net.minecraft.init.Blocks.PUMPKIN)) {
            return;
        }

        Vec3d look = null;
        for (Entity e : mc.world.loadedEntityList) {
            if (!(e instanceof EntityEnderman)) continue;
            if (!filter.passes(e)) continue;
            EntityEnderman enderman = (EntityEnderman) e;
            if (enderman.isDead || !enderman.isEntityAlive()) continue;
            if (look == null) look = mc.player.getLook(1.0F);

            double dx = enderman.posX - mc.player.posX;
            double dy = (enderman.posY + enderman.getEyeHeight())
                    - (mc.player.posY + mc.player.getEyeHeight());
            double dz = enderman.posZ - mc.player.posZ;
            double distSq = dx * dx + dy * dy + dz * dz;
            double r = range.getSettingValue();
            if (distSq > r * r) continue;

            boolean angry = enderman.isScreaming();
            boolean staring;
            if (distSq > 1.0E-4) {
                double dist = Math.sqrt(distSq);
                Vec3d dir = new Vec3d(dx / dist, dy / dist, dz / dist);
                double dot = look.dotProduct(dir);
                staring = dot > 1.0 - ANGLE_K / dist;
            } else {
                staring = true;
            }
            if (!angry && !staring) continue;

            LookMode m = mode.getSettingValue();
            boolean doStun = angry && (m == LookMode.At || m == LookMode.Both);
            boolean doDodge = !angry && (m == LookMode.Away || m == LookMode.Both);
            if (!doStun && !doDodge) continue;

            // an aura steering the camera owns it this tick - our write would clobber it
            if (dev.dogehax.feature.impl.combat.KillAuraFeature.steeringNow()) return;

            if (doStun && angry && distSq > 1.0E-4) {
                // staring at an angry enderman interrupts its teleport
                double distXZ = Math.sqrt(dx * dx + dz * dz);
                mc.player.rotationYaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0D);
                mc.player.rotationPitch = (float) (-Math.toDegrees(Math.atan2(dy, distXZ)));
            } else if (doDodge) {
                mc.player.rotationPitch = 90.0F;
            }
            return;
        }
        scanGap = 3; // nothing found: next scan in 4 ticks
    }
}
