package dev.dogehax.feature.impl.combat;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.util.EntityHelper;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.math.MathHelper;

public class AimAssistFeature extends Feature {

    public static DoubleSetting fov = new DoubleSetting("FOV", 60, 10, 180, 5);
    public static DoubleSetting speed = new DoubleSetting("Speed", 0.3, 0.05, 1.0, 0.05);
    public static BooleanSetting gcdAlign = new BooleanSetting("GcdAlign", true);
    public static DoubleSetting wobble = new DoubleSetting("Wobble", 0.0, 0.0, 1.0, 0.1);
    public static BooleanSetting players = new BooleanSetting("Players", true);
    public static BooleanSetting monsters = new BooleanSetting("Monsters", true);
    public static BooleanSetting animals = new BooleanSetting("Animals", false);

    public static dev.dogehax.settings.impl.EntityFilterSetting filter =
            new dev.dogehax.settings.impl.EntityFilterSetting("Filter");

    public static DoubleSetting range = new DoubleSetting("Range", 4.5, 1, 8, 0.25);

    public AimAssistFeature() {
        super("AimAssist", Category.Combat, "Softly rotates your aim toward nearby targets");
        settings.add(range);
        settings.add(fov);
        settings.add(speed);
        settings.add(gcdAlign);
        settings.add(wobble);
        settings.add(players);
        settings.add(monsters);
        settings.add(animals);
        settings.add(filter);
    }

    @Override
    public void onUpdate() {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) return;
        if (mc.currentScreen != null) return;

        // KillAura owns the camera while it works, and so does a charging bow
        try {
            dev.dogehax.feature.Feature killAura =
                    dev.dogehax.DogeHax.featureManager.getFeature(dev.dogehax.feature.impl.combat.KillAuraFeature.class);
            if (killAura != null && killAura.isEnabled()) {
                return;
            }
            dev.dogehax.feature.Feature bow =
                    dev.dogehax.DogeHax.featureManager.getFeature(dev.dogehax.feature.impl.combat.BowAimbotFeature.class);
            if (bow != null && bow.isEnabled()
                    && net.minecraft.client.Minecraft.getMinecraft().player != null
                    && net.minecraft.client.Minecraft.getMinecraft().player.isHandActive()) {
                return;
            }
        } catch (Throwable ignored) {
        }

        EntityLivingBase target = EntityHelper.getTarget(range.getSettingValue(),
                players.getSettingValue(), monsters.getSettingValue(), animals.getSettingValue(), filter);
        if (target == null) return;

        // one pass for both the fov test and the step; EntityHelper.angleTo would repeat the trig
        float dyaw = MathHelper.wrapDegrees(EntityHelper.yawTo(target) - mc.player.rotationYaw);
        float dpitch = MathHelper.wrapDegrees(EntityHelper.pitchTo(target) - mc.player.rotationPitch);
        if ((float) Math.sqrt(dyaw * dyaw + dpitch * dpitch) > fov.getSettingValue()) return;
        float step = speed.getSettingValue().floatValue();

        float yawDelta = dyaw * step;
        float pitchDelta = dpitch * step;

        float wob = wobble.getSettingValue().floatValue();
        if (wob > 0.0F) {
            yawDelta += dev.dogehax.util.RotationUtil.wobble(wob);
            pitchDelta += dev.dogehax.util.RotationUtil.wobble(wob * 0.5F);
        }

        if (gcdAlign.getSettingValue()) {
            // each nudge must be a whole multiple of one mouse count at the player's sensitivity
            float grid = dev.dogehax.util.RotationUtil.sensitivityStep();
            if (grid > 0.0F && grid < 5.0F) {
                float q = Math.round(yawDelta / grid) * grid;
                if (q == 0.0F && Math.abs(dyaw) > 0.05F) q = Math.signum(yawDelta) * grid;
                yawDelta = q;
                q = Math.round(pitchDelta / grid) * grid;
                if (q == 0.0F && Math.abs(dpitch) > 0.05F) q = Math.signum(pitchDelta) * grid;
                pitchDelta = q;
            }
        }

        mc.player.rotationYaw += yawDelta;
        mc.player.rotationPitch = MathHelper.clamp(
                mc.player.rotationPitch + pitchDelta, -90.0F, 90.0F);
    }
}
