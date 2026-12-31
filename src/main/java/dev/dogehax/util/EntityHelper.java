package dev.dogehax.util;

import dev.dogehax.command.impl.FriendCommand;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.passive.EntityAmbientCreature;
import net.minecraft.entity.passive.EntityAnimal;
import net.minecraft.entity.passive.EntityWaterMob;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.MathHelper;

import java.util.ArrayList;
import java.util.List;

public abstract class EntityHelper {

    public enum Kind {
        PLAYER, MONSTER, ANIMAL, WATER_ANIMAL, AMBIENT, ITEM, MISC
    }

    public static Kind classify(Entity e) {
        if (e instanceof EntityPlayer) return Kind.PLAYER;
        if (e instanceof IMob) return Kind.MONSTER;
        if (e instanceof EntityAmbientCreature) return Kind.AMBIENT;
        if (e instanceof EntityWaterMob) return Kind.WATER_ANIMAL;
        if (e instanceof EntityAnimal) return Kind.ANIMAL;
        if (e instanceof EntityItem) return Kind.ITEM;
        return Kind.MISC;
    }
    public static boolean isPlayer(Entity e) {
        return e instanceof EntityPlayer;
    }

    public static boolean isMonster(Entity e) {
        return e instanceof IMob;
    }

    public static boolean isAnimal(Entity e) {
        return e instanceof EntityAnimal;
    }

    public static boolean isFriend(Entity e) {
        return e instanceof EntityPlayer && FriendCommand.isFriend(e.getName());
    }

    public static boolean isCandidate(Entity e) {
        if (!(e instanceof EntityLivingBase)) return false;
        EntityLivingBase living = (EntityLivingBase) e;
        Minecraft mc = Minecraft.getMinecraft();
        if (e == mc.player) return false;
        if (e.isDead || living.getHealth() <= 0.0F) return false;
        if (e instanceof EntityPlayer && ((EntityPlayer) e).isSpectator()) return false;
        if (dev.dogehax.feature.impl.combat.AntiBotFeature.isBot(living)) return false;
        return !isFriend(e);
    }

    public static boolean passesFilters(Entity e, boolean players, boolean monsters, boolean animals) {
        if (isPlayer(e)) return players;
        if (isMonster(e)) return monsters;
        if (isAnimal(e)) return animals;
        return false;
    }

    public static boolean passesFilters(Entity e, boolean players, boolean monsters,
                                        boolean animals,
                                        dev.dogehax.settings.impl.EntityFilterSetting filter) {
        if (filter != null && !filter.filter().isOff()) {
            return filter.passes(e);
        }
        return passesFilters(e, players, monsters, animals);
    }

    public static List<EntityLivingBase> getTargets(double range, boolean players, boolean monsters,
                                                    boolean animals) {
        return getTargets(range, players, monsters, animals, null);
    }

    public static List<EntityLivingBase> getTargets(double range, boolean players, boolean monsters,
                                                    boolean animals,
                                                    dev.dogehax.settings.impl.EntityFilterSetting filter) {
        Minecraft mc = Minecraft.getMinecraft();
        List<EntityLivingBase> out = new ArrayList<>();
        if (mc.player == null || mc.world == null) return out;
        double rangeSq = range * range;
        EntityPlayer me = mc.player;
        for (Entity e : mc.world.loadedEntityList) {
            if (!isCandidate(e)) continue;
            if (!passesFilters(e, players, monsters, animals, filter)) continue;
            double dx = e.posX - me.posX, dy = e.posY - me.posY, dz = e.posZ - me.posZ;
            if (dx * dx + dy * dy + dz * dz > rangeSq) continue;
            out.add((EntityLivingBase) e);
        }
        if (out.size() > 1) {
            // distance is computed once per candidate, then a paired insertion sort
            double[] dists = new double[out.size()];
            for (int i = 0; i < dists.length; i++) {
                EntityLivingBase e = out.get(i);
                dists[i] = me.getDistanceSq(e.posX, e.posY, e.posZ);
            }
            for (int i = 1; i < dists.length; i++) {
                EntityLivingBase e = out.get(i);
                double d = dists[i];
                int j = i - 1;
                while (j >= 0 && dists[j] > d) {
                    out.set(j + 1, out.get(j));
                    dists[j + 1] = dists[j];
                    j--;
                }
                out.set(j + 1, e);
                dists[j + 1] = d;
            }
        }
        return out;
    }

    public static EntityLivingBase getTarget(double range, boolean players, boolean monsters, boolean animals) {
        return getTarget(range, players, monsters, animals, null);
    }

    public static EntityLivingBase getTarget(double range, boolean players, boolean monsters,
                                             boolean animals,
                                             dev.dogehax.settings.impl.EntityFilterSetting filter) {
        Minecraft mc = Minecraft.getMinecraft();
        EntityLivingBase best = null;
        if (mc.player == null || mc.world == null) return best;
        double rangeSq = range * range;
        double bestSq = Double.MAX_VALUE;
        for (Entity e : mc.world.loadedEntityList) {
            if (!(e instanceof EntityLivingBase)) continue;
            if (!isCandidate(e)) continue;
            if (!passesFilters(e, players, monsters, animals, filter)) continue;
            double d = mc.player.getDistanceSq(e.posX, e.posY, e.posZ);
            if (d > rangeSq) continue;
            if (d < bestSq) {
                bestSq = d;
                best = (EntityLivingBase) e;
            }
        }
        return best;
    }

    public static boolean inAttackRange(Minecraft mc, Entity target, double range) {
        if (mc.player == null || target == null) return false;
        return inAttackRange(mc, target, range, mc.player.canEntityBeSeen(target));
    }

    // server rule (NetHandlerPlayServer): 6 blocks seen, 3 unseen; 0.25 margin for the server's lagged view of our position
    public static boolean inAttackRange(Minecraft mc, Entity target, double range, boolean seen) {
        if (mc.player == null || target == null) return false;
        double distSq = mc.player.getDistanceSqToEntity(target);
        double allowed = seen ? Math.min(range, 5.75D) : Math.min(range, 2.75D);
        return distSq <= allowed * allowed;
    }

    public static float yawTo(Entity target) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) return 0.0F;
        return yawTo(mc.player, new net.minecraft.util.math.Vec3d(
                target.posX, target.posY + target.height * 0.5, target.posZ));
    }

    public static float pitchTo(Entity target) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) return 0.0F;
        return pitchTo(mc.player, new net.minecraft.util.math.Vec3d(
                target.posX, target.posY + target.height * 0.5, target.posZ));
    }

    public static float yawTo(EntityPlayer from, net.minecraft.util.math.Vec3d to) {
        double dx = to.xCoord - from.posX;
        double dz = to.zCoord - from.posZ;
        return MathHelper.wrapDegrees((float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0));
    }

    public static float pitchTo(EntityPlayer from, net.minecraft.util.math.Vec3d to) {
        double dx = to.xCoord - from.posX;
        double dz = to.zCoord - from.posZ;
        double dy = to.yCoord - (from.posY + from.getEyeHeight());
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        return (float) (-Math.toDegrees(Math.atan2(dy, horizontal)));
    }

    // vanilla per-tick physics: drag 0.91 horizontal, 0.98 vertical, gravity 0.08, terminal velocity 3.92
    public static net.minecraft.util.math.Vec3d predict(net.minecraft.entity.EntityLivingBase e, int ticks) {
        double x = e.posX, y = e.posY, z = e.posZ;
        double mx = e.motionX, my = e.motionY, mz = e.motionZ;
        for (int i = 0; i < ticks; i++) {
            x += mx;
            y += my;
            z += mz;
            mx *= 0.91D;
            mz *= 0.91D;
            my = (my - 0.08D) * 0.98D;
            if (my < -3.92D) my = -3.92D;
        }
        return new net.minecraft.util.math.Vec3d(x, y, z);
    }

    public static float angleTo(Entity target) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) return 360.0F;
        float dyaw = MathHelper.wrapDegrees(yawTo(target) - mc.player.rotationYaw);
        float dpitch = MathHelper.wrapDegrees(pitchTo(target) - mc.player.rotationPitch);
        return (float) Math.sqrt(dyaw * dyaw + dpitch * dpitch);
    }

    // spectators stay hidden unless InvisSee shows them; bots are dropped everywhere at once
    public static boolean hiddenByClient(Entity e) {
        if (e instanceof net.minecraft.entity.player.EntityPlayer
                && ((net.minecraft.entity.player.EntityPlayer) e).isSpectator()
                && !dev.dogehax.feature.impl.render.InvisSeeFeature.showSpectators()) return true;
        return e instanceof net.minecraft.entity.EntityLivingBase
                && dev.dogehax.feature.impl.combat.AntiBotFeature.isBot((net.minecraft.entity.EntityLivingBase) e);
    }
}
