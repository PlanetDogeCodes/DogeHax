package dev.dogehax.feature.impl.combat;

import dev.dogehax.Category;
import dev.dogehax.event.Event;
import dev.dogehax.event.impl.EventReceivePacket;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.play.server.SPacketEntityVelocity;
import net.minecraft.network.play.server.SPacketExplosion;

public class VelocityFeature extends Feature {

    public static BooleanSetting knockback = new BooleanSetting("Knockback", true);
    public static DoubleSetting knockbackHorizontal = new DoubleSetting("KnockbackHorizontal", 0.0, 0.0, 1.0, 0.05);
    public static DoubleSetting knockbackVertical = new DoubleSetting("KnockbackVertical", 0.0, 0.0, 1.0, 0.05);
    public static DoubleSetting knockbackJitter = new DoubleSetting("KnockbackJitter", 0.0, 0.0, 0.25, 0.01);
    public static BooleanSetting explosions = new BooleanSetting("Explosions", true);
    public static DoubleSetting explosionsHorizontal = new DoubleSetting("ExplosionsHorizontal", 0.0, 0.0, 1.0, 0.05);
    public static DoubleSetting explosionsVertical = new DoubleSetting("ExplosionsVertical", 0.0, 0.0, 1.0, 0.05);
    public static BooleanSetting liquids = new BooleanSetting("Liquids", true);
    public static DoubleSetting liquidsHorizontal = new DoubleSetting("LiquidsHorizontal", 0.0, 0.0, 1.0, 0.05);
    public static DoubleSetting liquidsVertical = new DoubleSetting("LiquidsVertical", 0.0, 0.0, 1.0, 0.05);
    public static BooleanSetting entityPush = new BooleanSetting("EntityPush", true);
    public static DoubleSetting entityPushAmount = new DoubleSetting("EntityPushAmount", 0.0, 0.0, 1.0, 0.05);
    // when off, the anti-suffocation push out of blocks is suppressed
    public static BooleanSetting blocks = new BooleanSetting("Blocks", true);
    // when on, hold your depth in water instead of drifting down
    public static BooleanSetting sinking = new BooleanSetting("Sinking", false);

    public VelocityFeature() {
        super("Velocity", Category.Combat, "Changes the knockback you take from hits and explosions");
        instance = this;
        settings.add(knockback);
        settings.add(knockbackHorizontal);
        settings.add(knockbackVertical);
        settings.add(knockbackJitter);
        settings.add(explosions);
        settings.add(explosionsHorizontal);
        settings.add(explosionsVertical);
        settings.add(liquids);
        settings.add(liquidsHorizontal);
        settings.add(liquidsVertical);
        settings.add(entityPush);
        settings.add(entityPushAmount);
        settings.add(blocks);
        settings.add(sinking);
    }

    public static boolean scalingEntityPush(net.minecraft.entity.Entity a, net.minecraft.entity.Entity b) {
        if (instance == null || !instance.isEnabled() || !entityPush.getSettingValue()) return false;
        Minecraft mc = Minecraft.getMinecraft();
        return mc.player != null && (a == mc.player || b == mc.player);
    }

    public static double entityPushScale() {
        return entityPushAmount.getSettingValue();
    }

    public static double liquidScaleH(net.minecraft.entity.Entity e) {
        if (instance == null || !instance.isEnabled() || !liquids.getSettingValue()) return 1.0;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || e != mc.player) return 1.0;
        return liquidsHorizontal.getSettingValue();
    }

    public static double liquidScaleV(net.minecraft.entity.Entity e) {
        if (instance == null || !instance.isEnabled() || !liquids.getSettingValue()) return 1.0;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || e != mc.player) return 1.0;
        return liquidsVertical.getSettingValue();
    }

    public static boolean suppressingBlockPush() {
        return instance != null && instance.isEnabled() && !blocks.getSettingValue();
    }

    private static VelocityFeature instance;

    @Override
    public void onEvent(Event event) {
        if (!(event instanceof EventReceivePacket)) return;
        Object packet = ((EventReceivePacket) event).getPacket();
        Minecraft mc = Minecraft.getMinecraft();

        if (knockback.getSettingValue() && packet instanceof SPacketEntityVelocity) {
            SPacketEntityVelocity p = (SPacketEntityVelocity) packet;
            if (mc.player != null && p.getEntityID() == mc.player.getEntityId()) {
                ((EventReceivePacket) event).setCancelled(true);
                // vanilla sets motion from this packet; the wire value is motion * 8000
                double jh = knockbackHorizontal.getSettingValue();
                double jv = knockbackVertical.getSettingValue();
                double jj = knockbackJitter.getSettingValue();
                if (jj > 0.0) {
                    jh = dev.dogehax.util.RotationUtil.jitter(jh, jj);
                    jv = dev.dogehax.util.RotationUtil.jitter(jv, jj);
                    // jitter multiplies, so a zero base stays zero: bleed in a little motion instead
                    if (jh <= 0.0) jh = dev.dogehax.util.RotationUtil.jitterFromZero(jj, 0.05);
                    if (jv <= 0.0) jv = dev.dogehax.util.RotationUtil.jitterFromZero(jj, 0.03);
                }
                mc.player.motionX = (p.getMotionX() / 8000.0D) * jh;
                mc.player.motionY = (p.getMotionY() / 8000.0D) * jv;
                mc.player.motionZ = (p.getMotionZ() / 8000.0D) * jh;
            }
            return;
        }

        if (explosions.getSettingValue() && packet instanceof SPacketExplosion) {
            SPacketExplosion p = (SPacketExplosion) packet;
            double kx = p.getMotionX(), ky = p.getMotionY(), kz = p.getMotionZ();
            // patched in place, not cancelled: cancelling would also drop the sound and particles
            if ((kx != 0.0D || ky != 0.0D || kz != 0.0D) && mc.player != null) {
                p.setMotion(
                        (float) (kx * explosionsHorizontal.getSettingValue()),
                        (float) (ky * explosionsVertical.getSettingValue()),
                        (float) (kz * explosionsHorizontal.getSettingValue()));
            }
        }
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) return;

        if (sinking.getSettingValue() && mc.player.isInWater() && mc.player.motionY < 0.0D) {
            mc.player.motionY = 0.0D;
        }
    }
}
