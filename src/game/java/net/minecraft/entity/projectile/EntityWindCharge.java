package net.minecraft.entity.projectile;

import java.util.List;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

// DogeHax: the 26.4 wind charge - no gravity, its impact is a wind burst that shoves nearby entities
public class EntityWindCharge extends EntitySnowball {

    /** Burst radius (26.4 wind charge explosion pushes within ~1.2 + falloff). */
    private static final double BURST_RADIUS = 3.5D;
    /** Knockback strength applied at the epicentre (falls off linearly). */
    private static final double BURST_STRENGTH = 1.9D;

    public EntityWindCharge(World worldIn) {
        super(worldIn);
    }

    public EntityWindCharge(World worldIn, EntityLivingBase throwerIn) {
        super(worldIn, throwerIn);
    }

    public EntityWindCharge(World worldIn, double x, double y, double z) {
        super(worldIn, x, y, z);
    }

    /** The modern wind charge flies dead straight. */
    @Override
    protected float getGravityVelocity() {
        return 0.0F;
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (this.world.isRemote && this.ticksExisted % 2 == 0) {
            this.world.spawnParticle(EnumParticleTypes.CLOUD,
                    this.posX, this.posY, this.posZ,
                    -this.motionX * 0.08D, -this.motionY * 0.08D, -this.motionZ * 0.08D);
        }
    }

    @Override
    protected void onImpact(RayTraceResult result) {
        // the burst position: a hair back along the flight path so the shove
        // originates at the surface the charge hit
        Vec3d burst = new Vec3d(this.posX, this.posY, this.posZ);
        boolean directHit = result != null && result.entityHit != null;

        // the burst sound plays server-side only: the server broadcast reaches
        // every player exactly once (playing it here too would double it)
        if (!this.world.isRemote) {
            this.world.playSound(null, this.posX, this.posY, this.posZ,
                    SoundEvents.ENTITY_GHAST_SHOOT,
                    SoundCategory.NEUTRAL, 0.8F,
                    1.6F / (this.rand.nextFloat() * 0.4F + 0.8F) + 0.4F);
        }

        if (this.world.isRemote) {
            for (int i = 0; i < 14; i++) {
                double a = this.rand.nextDouble() * Math.PI * 2.0D;
                double r = 0.4D + this.rand.nextDouble() * 0.9D;
                this.world.spawnParticle(EnumParticleTypes.CLOUD,
                        burst.xCoord + Math.cos(a) * r, burst.yCoord + 0.1D, burst.zCoord + Math.sin(a) * r,
                        Math.cos(a) * 0.25D, 0.12D, Math.sin(a) * 0.25D);
            }
            this.setDead();
            return;
        }

        // server side: shove every entity in range, thrower included
        AxisAlignedBB box = new AxisAlignedBB(burst.xCoord - BURST_RADIUS, burst.yCoord - BURST_RADIUS,
                burst.zCoord - BURST_RADIUS, burst.xCoord + BURST_RADIUS, burst.yCoord + BURST_RADIUS,
                burst.zCoord + BURST_RADIUS);
        List<Entity> nearby = this.world.getEntitiesWithinAABBExcludingEntity(this, box);
        EntityLivingBase thrower = getThrower();
        for (Entity e : nearby) {
            if (e == null || e.isDead) {
                continue;
            }
            if (e instanceof EntityPlayer && ((EntityPlayer) e).isSpectator()) {
                continue; // vanilla explosions never shove spectators
            }
            double dx = e.posX - burst.xCoord;
            double dy = (e.getEntityBoundingBox().minY + e.height * 0.6D) - burst.yCoord;
            double dz = e.posZ - burst.zCoord;
            double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (dist > BURST_RADIUS || dist < 0.01D) {
                continue;
            }
            double falloff = 1.0D - dist / BURST_RADIUS;
            double strength = BURST_STRENGTH * falloff;
            double len = Math.sqrt(dx * dx + dz * dz);
            if (len < 0.01D) {
                dx = 0.0D;
                dz = 0.0D;
            } else {
                dx /= len;
                dz /= len;
            }
            // wind charges shove entities THROUGH projectile-protection-free
            // paths only (the modern burst ignores armor entirely)
            e.motionX += dx * strength;
            e.motionY += Math.max(0.35D, 0.6D * falloff) + dy * 0.15D * falloff;
            e.motionZ += dz * strength;
            e.isAirBorne = true;
            if (directHit && e == result.entityHit) {
                e.attackEntityFrom(new net.minecraft.util.DamageSource("wind_charge") {
                    @Override
                    public net.minecraft.entity.Entity getEntity() {
                        return thrower != null ? thrower : EntityWindCharge.this;
                    }
                }, 1.0F);
            }
            // players need the server to trust the new motion: flag it
            if (e instanceof EntityPlayer) {
                e.velocityChanged = true;
            }
        }

        this.setDead();
    }
}
