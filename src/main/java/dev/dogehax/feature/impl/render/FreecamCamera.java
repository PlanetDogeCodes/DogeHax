package dev.dogehax.feature.impl.render;

import com.mojang.authlib.GameProfile;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;

// extends EntityPlayer because vanilla casts the render view entity to EntityPlayer in several places
public class FreecamCamera extends EntityPlayer {

    public FreecamCamera(World worldIn, GameProfile gameProfileIn) {
        super(worldIn, gameProfileIn);
        this.noClip = true;
        this.setEntityInvulnerable(true);
    }

    @Override
    public boolean isSpectator() {
        return false;
    }

    @Override
    public boolean isCreative() {
        return false;
    }

    // camera positions already hold eye height; the vanilla lift must not be applied again
    @Override
    public float getEyeHeight() {
        return 0.0F;
    }

    @Override
    public boolean isEntityInsideOpaqueBlock() {
        return false;
    }

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    public boolean canBePushed() {
        return false;
    }

    @Override
    public boolean canBeAttackedWithItem() {
        return false;
    }
}
