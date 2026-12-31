package dev.dogehax.feature.impl.combat;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.settings.impl.ModeSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.entity.projectile.EntityEgg;
import net.minecraft.entity.item.EntityEnderPearl;
import net.minecraft.entity.projectile.EntityFireball;
import net.minecraft.entity.projectile.EntityPotion;
import net.minecraft.entity.projectile.EntityShulkerBullet;
import net.minecraft.entity.projectile.EntitySmallFireball;
import net.minecraft.entity.projectile.EntitySnowball;
import net.minecraft.network.play.client.CPacketPlayer;
import net.minecraft.util.math.AxisAlignedBB;

public class ArrowDodgeFeature extends Feature {

    public enum MoveType { Velocity, Packet }

    public static ModeSetting<MoveType> moveType = new ModeSetting<>("MoveType", MoveType.Velocity);
    public static DoubleSetting moveSpeed = new DoubleSetting("MoveSpeed", 0.6, 0.01, 2.0, 0.05);
    public static DoubleSetting distanceCheck = new DoubleSetting("DistanceCheck", 1.0, 0.25, 3.0, 0.25);
    public static DoubleSetting simulationTicks = new DoubleSetting("SimulationTicks", 100, 20, 300, 10);
    public static BooleanSetting allProjectiles = new BooleanSetting("AllProjectiles", false);

    public static dev.dogehax.settings.impl.EntityFilterSetting filter =
            new dev.dogehax.settings.impl.EntityFilterSetting("Filter");
    public static BooleanSetting groundCheck = new BooleanSetting("GroundCheck", true);
    public static BooleanSetting ignoreOwn = new BooleanSetting("IgnoreOwn", true);

    public ArrowDodgeFeature() {
        super("ArrowDodge", Category.Combat, "Sidesteps arrows (and other projectiles) flying at you");
        settings.add(moveType);
        settings.add(moveSpeed);
        settings.add(distanceCheck);
        settings.add(simulationTicks);
        settings.add(allProjectiles);
        settings.add(filter);
        settings.add(groundCheck);
        settings.add(ignoreOwn);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) return;
        if (groundCheck.getSettingValue() && !mc.player.onGround) return;
        if (mc.currentScreen != null) return;

        AxisAlignedBB danger = mc.player.getEntityBoundingBox().expand(
                distanceCheck.getSettingValue(), distanceCheck.getSettingValue(), distanceCheck.getSettingValue());

        for (Entity e : mc.world.loadedEntityList) {
            if (!isProjectile(e)) continue;
            if (!filter.passes(e)) continue;
            if (e.isDead) continue;
            double speedSq = e.motionX * e.motionX + e.motionY * e.motionY + e.motionZ * e.motionZ;
            if (speedSq < 0.01) continue; // stuck or grounded
            if (ignoreOwn.getSettingValue() && isOwn(mc, e)) continue;

            if (pathHits(e, danger)) {
                dodge(mc, e);
                return;
            }
        }
    }

    private static boolean isProjectile(Entity e) {
        if (e instanceof EntityArrow) return true;
        if (!allProjectiles.getSettingValue()) return false;
        return e instanceof EntitySnowball || e instanceof EntityEgg
                || e instanceof EntityFireball || e instanceof EntitySmallFireball
                || e instanceof EntityPotion || e instanceof EntityShulkerBullet
                || e instanceof EntityEnderPearl;
    }

    private static boolean isOwn(Minecraft mc, Entity e) {
        if (e instanceof EntityArrow) {
            return ((EntityArrow) e).shootingEntity == mc.player;
        }
        if (e instanceof net.minecraft.entity.projectile.EntityThrowable) {
            return ((net.minecraft.entity.projectile.EntityThrowable) e).getThrower() == mc.player;
        }
        if (e instanceof EntityFireball) {
            return ((EntityFireball) e).shootingEntity == mc.player;
        }
        return false;
    }

    private boolean pathHits(Entity e, AxisAlignedBB danger) {
        double x = e.posX, y = e.posY, z = e.posZ;
        double mx = e.motionX, my = e.motionY, mz = e.motionZ;
        boolean arrow = e instanceof EntityArrow;
        boolean thrown = e instanceof net.minecraft.entity.projectile.EntityThrowable;
        boolean potion = e instanceof net.minecraft.entity.projectile.EntityPotion;
        int steps = Math.max(20, (int) simulationTicks.getSettingValue().doubleValue());

        // per-tick gravity: arrows and potions 0.05, other throwables 0.03
        for (int step = 0; step < steps; step++) {
            x += mx;
            y += my;
            z += mz;
            mx *= 0.99;
            my *= 0.99;
            mz *= 0.99;
            if (arrow) my -= 0.05;
            else if (potion) my -= 0.05;
            else if (thrown) my -= 0.03;

            if (x >= danger.minX && x <= danger.maxX
                    && y >= danger.minY && y <= danger.maxY
                    && z >= danger.minZ && z <= danger.maxZ) return true;
            if (my < -3.0 && step > 40) break;
        }
        return false;
    }

    private void dodge(Minecraft mc, Entity e) {
        double dx = e.motionX, dz = e.motionZ;
        double len = Math.sqrt(dx * dx + dz * dz);
        if (len < 0.01) len = 0.01; // falling straight down: any sideways is fine
        double px = -dz / len, pz = dx / len; // perpendicular unit vector

        // pick the side that moves away from the projectile
        double toPlayerX = mc.player.posX - e.posX;
        double toPlayerZ = mc.player.posZ - e.posZ;
        double sign = (toPlayerX * px + toPlayerZ * pz) >= 0 ? 1.0 : -1.0;
        px *= sign * moveSpeed.getSettingValue();
        pz *= sign * moveSpeed.getSettingValue();

        if (moveType.getSettingValue() == MoveType.Velocity) {
            mc.player.motionX += px;
            mc.player.motionZ += pz;
        } else {
            double nx = mc.player.posX + px;
            double nz = mc.player.posZ + pz;
            // never dodge into a wall: the server would deal suffocation damage
            if (!mc.world.getCollisionBoxes(null,
                    mc.player.getEntityBoundingBox().offset(px, 0.0D, pz)).isEmpty()) {
                return;
            }
            mc.player.connection.sendPacket(new CPacketPlayer.Position(nx, mc.player.posY, nz, false));
            mc.player.connection.sendPacket(new CPacketPlayer.Position(nx, mc.player.posY - 0.01, nz, true));
            mc.player.setPosition(nx, mc.player.posY, nz); // the next regular move packet would otherwise snap us back
        }
    }
}
