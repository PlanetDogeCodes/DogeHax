package dev.dogehax.util;

import net.minecraft.client.Minecraft;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.item.EntityEnderCrystal;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.MobEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Explosion;

import java.util.ArrayList;
import java.util.List;

public abstract class DamageUtils {

    public static final float CRYSTAL_SIZE = 6.0F;
    public static final float BED_SIZE = 5.0F;

    public static double crystalDamage(EntityLivingBase entity, Vec3d pos) {
        return explosionDamage(entity, pos, CRYSTAL_SIZE);
    }

    public static double crystalDamage(EntityLivingBase entity, Vec3d pos, Vec3d entityAt) {
        if (entity == null || entityAt == null) return 0.0;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) return 0.0;
        double dx = entityAt.xCoord - entity.posX;
        double dy = entityAt.yCoord - entity.posY;
        double dz = entityAt.zCoord - entity.posZ;
        double d = Math.sqrt(pos.squareDistanceTo(entityAt.xCoord, entityAt.yCoord, entityAt.zCoord));
        double radius = CRYSTAL_SIZE * 2.0D;
        if (d >= radius) return 0.0;
        double exposure = exposure(pos, entity.getEntityBoundingBox().offset(dx, dy, dz));
        double impact = (1.0D - d / radius) * exposure;
        if (impact <= 0.0D) return 0.0;
        double damage = (impact * impact + impact) / 2.0D * 7.0D * radius + 1.0D;
        return applyReductions(entity, damage);
    }

    public static double bedDamage(EntityLivingBase entity, Vec3d pos) {
        return explosionDamage(entity, pos, BED_SIZE);
    }

    public static double explosionDamage(EntityLivingBase entity, Vec3d pos, float size) {
        if (entity == null) return 0.0;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) return 0.0;

        double d = entity.getDistance(pos.xCoord, pos.yCoord, pos.zCoord);
        double radius = size * 2.0D;
        if (d >= radius) return 0.0;

        double exposure = exposure(pos, entity.getEntityBoundingBox());
        double impact = (1.0D - d / radius) * exposure;
        if (impact <= 0.0D) return 0.0;

        double damage = (impact * impact + impact) / 2.0D * 7.0D * radius + 1.0D;
        return applyReductions(entity, damage);
    }

    // 3x3x3 sample grid instead of vanilla's 5x5x5 getBlockDensity sweep
    public static double exposure(Vec3d pos, AxisAlignedBB box) {
        Minecraft mc = Minecraft.getMinecraft();
        int unblocked = 0;
        int total = 0;
        for (int i = 0; i < 3; i++) {
            double x = box.minX + (box.maxX - box.minX) * (i + 0.5) / 3.0D;
            for (int j = 0; j < 3; j++) {
                double y = box.minY + (box.maxY - box.minY) * (j + 0.5) / 3.0D;
                for (int k = 0; k < 3; k++) {
                    double z = box.minZ + (box.maxZ - box.minZ) * (k + 0.5) / 3.0D;
                    total++;
                    RayTraceResult hit = mc.world.rayTraceBlocks(pos, new Vec3d(x, y, z),
                            false, true, false);
                    if (hit == null || hit.typeOfHit != RayTraceResult.Type.BLOCK) unblocked++;
                }
            }
        }
        return total == 0 ? 1.0D : (double) unblocked / total;
    }

    public static double applyReductions(EntityLivingBase entity, double damage) {
        if (entity instanceof EntityPlayer) {
            EntityPlayer p = (EntityPlayer) entity;

            // difficulty scaling comes first, as in EntityPlayer.attackEntityFrom
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.world != null) {
                net.minecraft.world.EnumDifficulty diff = mc.world.getDifficulty();
                if (diff == net.minecraft.world.EnumDifficulty.HARD) {
                    damage *= 1.5D;
                } else if (diff == net.minecraft.world.EnumDifficulty.EASY) {
                    damage = Math.min(damage / 2.0D + 1.0D, damage);
                }
            }

            float armor = p.getTotalArmorValue();
            double toughness = 0.0D;
            IAttributeInstance inst = p.getEntityAttribute(SharedMonsterAttributes.ARMOR_TOUGHNESS);
            if (inst != null) toughness = inst.getAttributeValue();
            damage = net.minecraft.util.CombatRules.getDamageAfterAbsorb(
                    (float) damage, armor, (float) toughness);

            DamageSource source = DamageSource.causeExplosionDamage((Explosion) null);
            int epf = EnchantmentHelper.getEnchantmentModifierDamage(
                    p.inventory.armorInventory, source);
            if (epf > 20) epf = 20;
            damage *= 1.0D - epf / 25.0D;
        }

        // resistance: -20% per level, capped at 100%
        if (entity.isPotionActive(MobEffects.RESISTANCE)) {
            int amp = entity.getActivePotionEffect(MobEffects.RESISTANCE).getAmplifier() + 1;
            if (amp > 5) amp = 5;
            damage *= (1.0D - 0.2D * amp);
        }
        return damage;
    }

    public static double possibleHealthReductions(boolean entities, boolean fall) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) return 0.0D;

        double max = 0.0D;
        if (entities) {
            // vanilla crystal range is 12
            List<EntityEnderCrystal> crystals = new ArrayList<>();
            for (Entity e : mc.world.loadedEntityList) {
                if (e instanceof EntityEnderCrystal && !e.isDead) {
                    if (mc.player.getDistanceSqToEntity(e) <= 12.0D * 12.0D) {
                        crystals.add((EntityEnderCrystal) e);
                    }
                }
            }
            for (EntityEnderCrystal c : crystals) {
                double d = crystalDamage(mc.player, new Vec3d(c.posX, c.posY, c.posZ));
                if (d > max) max = d;
            }
        }

        if (fall) {
            // fall damage starts past a 3 block fall
            if (mc.player.fallDistance > 3.0F
                    && !mc.player.isInWater()
                    && !mc.player.isOnLadder()
                    && mc.player.capabilities.disableDamage == false) {
                double d = mc.player.fallDistance - 3.0F;
                if (d > max) max = d;
            }
        }
        return max;
    }

    public static boolean bedsExplodeHere(Minecraft mc) {
        return mc.world != null && mc.world.provider != null
                && !mc.world.provider.canRespawnHere();
    }

    public static Vec3d crystalCenterOf(BlockPos base) {
        return new Vec3d(base.getX() + 0.5D, base.getY() + 1.0D, base.getZ() + 0.5D);
    }
}
