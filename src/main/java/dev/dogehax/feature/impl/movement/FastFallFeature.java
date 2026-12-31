package dev.dogehax.feature.impl.movement;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.util.math.MathHelper;

public class FastFallFeature extends Feature {

    public static DoubleSetting boost = new DoubleSetting("Boost", 0.6, 0.0, 2.0, 0.05);
    public static DoubleSetting maxSpeed = new DoubleSetting("MaxSpeed", 2.5, 0.5, 4.0, 0.1);
    public static BooleanSetting onlyFalling = new BooleanSetting("OnlyFalling", true);
    public static BooleanSetting inWater = new BooleanSetting("InWater", false);
    public static BooleanSetting whileSneaking = new BooleanSetting("WhileSneaking", true);

    public FastFallFeature() {
        super("FastFall", Category.Movement, "Falls several times faster while airborne");
        settings.add(boost);
        settings.add(maxSpeed);
        settings.add(onlyFalling);
        settings.add(inWater);
        settings.add(whileSneaking);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) return;
        if (mc.player.onGround) return;
        if (mc.player.isSpectator() || mc.player.isDead) return;
        if (mc.player.isElytraFlying()) return;
        if (mc.player.isOnLadder()) return;
        if (!inWater.getSettingValue() && (mc.player.isInWater() || mc.player.isInLava())) return;
        if (!whileSneaking.getSettingValue() && mc.player.isSneaking()) return;

        double b = boost.getSettingValue();
        if (b <= 0) return;

        if (onlyFalling.getSettingValue() && mc.player.motionY >= 0) return;

        double newY = mc.player.motionY - b;
        mc.player.motionY = MathHelper.clamp(newY, -maxSpeed.getSettingValue(), 0.0);
    }
}
