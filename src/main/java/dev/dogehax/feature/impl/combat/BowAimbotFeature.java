package dev.dogehax.feature.impl.combat;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.settings.impl.ModeSetting;
import dev.dogehax.util.EntityHelper;
import dev.dogehax.util.RotationUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.init.Items;
import net.minecraft.item.ItemBow;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;

public class BowAimbotFeature extends Feature {

    public enum RotationMode { Snap, Smooth }

    public static DoubleSetting range = new DoubleSetting("Range", 20, 4, 100, 1);
    public static ModeSetting<RotationMode> rotationMode = new ModeSetting<>("RotationMode", RotationMode.Snap);
    public static DoubleSetting smoothSpeed = new DoubleSetting("SmoothSpeed", 45, 5, 180, 5);
    public static BooleanSetting gcdAlign = new BooleanSetting("GcdAlign", true);
    public static BooleanSetting predict = new BooleanSetting("TargetPrediction", true);
    public static BooleanSetting ignoreWalls = new BooleanSetting("IgnoreWalls", false);
    public static BooleanSetting players = new BooleanSetting("Players", true);
    public static BooleanSetting monsters = new BooleanSetting("Monsters", true);
    public static BooleanSetting animals = new BooleanSetting("Animals", false);

    public static dev.dogehax.settings.impl.EntityFilterSetting filter =
            new dev.dogehax.settings.impl.EntityFilterSetting("Filter");

    public BowAimbotFeature() {
        super("BowAimbot", Category.Combat, "Aims your bow at the best target while charging");
        settings.add(range);
        settings.add(rotationMode);
        settings.add(smoothSpeed);
        settings.add(gcdAlign);
        settings.add(predict);
        settings.add(ignoreWalls);
        settings.add(players);
        settings.add(monsters);
        settings.add(animals);
        settings.add(filter);
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) return;
        if (mc.currentScreen != null) return;

        if (!mc.player.isHandActive()) return;
        ItemStack held = mc.player.getActiveItemStack();
        if (held.func_190926_b() || !(held.getItem() instanceof ItemBow)) return;
        if (!hasArrows(mc)) return;

        // KillAura owns the camera while it works
        try {
            dev.dogehax.feature.Feature killAura =
                    dev.dogehax.DogeHax.featureManager.getFeature(dev.dogehax.feature.impl.combat.KillAuraFeature.class);
            if (killAura != null && killAura.isEnabled()) {
                return;
            }
        } catch (Throwable ignored) {
        }

        EntityLivingBase target = null;
        double bestSq = range.getSettingValue() * range.getSettingValue();
        for (Object o : mc.world.loadedEntityList) {
            if (!(o instanceof EntityLivingBase)) continue;
            EntityLivingBase e = (EntityLivingBase) o;
            double d = mc.player.getDistanceSqToEntity(e);
            if (d > bestSq) continue;
            if (!EntityHelper.isCandidate(e)) continue;
            if (!EntityHelper.passesFilters(e, players.getSettingValue(),
                    monsters.getSettingValue(), animals.getSettingValue(), filter)) continue;
            if (!ignoreWalls.getSettingValue() && !mc.player.canEntityBeSeen(e)) continue;
            bestSq = d;
            target = e;
        }
        if (target == null) return;

        aim(mc, target);
    }

    private static void aim(Minecraft mc, EntityLivingBase target) {
        float velocity = ItemBow.getArrowVelocity(mc.player.getItemInUseMaxCount());
        double vx = 3.0D * velocity; // blocks per tick, as ItemBow launches the arrow

        double eyeY = mc.player.posY + mc.player.getEyeHeight();
        double px = target.posX;
        double py = target.posY + target.height / 2.0D;
        double pz = target.posZ;

        if (predict.getSettingValue()) {
            double dx0 = px - mc.player.posX;
            double dz0 = pz - mc.player.posZ;
            double t = MathHelper.sqrt(dx0 * dx0 + dz0 * dz0) / Math.max(0.01D, vx);
            px += target.motionX * t;
            py += target.motionY * t;
            pz += target.motionZ * t;
        }

        double dx = px - mc.player.posX;
        double dz = pz - mc.player.posZ;
        double hDistance = MathHelper.sqrt(dx * dx + dz * dz);
        double relY = py - eyeY;

        float targetYaw = net.minecraft.util.math.MathHelper.wrapDegrees((float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0D));
        if (rotationMode.getSettingValue() == RotationMode.Smooth) {
            float step = Math.max(5.0F, smoothSpeed.getSettingValue().floatValue());
            mc.player.rotationYaw = RotationUtil.turn(mc.player.rotationYaw, targetYaw, step,
                    gcdAlign.getSettingValue());
        } else {
            mc.player.rotationYaw = targetYaw;
        }

        float targetPitch;
        if (hDistance < 1.0E-4D) {
            // straight above or below: the arc math divides by zero, and a NaN pitch is a kick
            targetPitch = relY >= 0.0D ? -90.0F : 90.0F;
        } else {
            double v2 = vx * vx;
            double g = 0.05D; // vanilla arrow gravity per tick
            double disc = v2 * v2 - g * (g * hDistance * hDistance + 2.0D * relY * v2);
            if (disc < 0.0D) {
                targetPitch = (float) (-Math.toDegrees(
                        Math.atan2(relY, hDistance)));
            } else {
                double pitchRad = Math.atan((v2 - Math.sqrt(disc)) / (g * hDistance));
                targetPitch = (float) -Math.toDegrees(pitchRad);
            }
        }
        if (rotationMode.getSettingValue() == RotationMode.Smooth) {
            float step = Math.max(5.0F, smoothSpeed.getSettingValue().floatValue());
            mc.player.rotationPitch = RotationUtil.turn(mc.player.rotationPitch, targetPitch, step,
                    gcdAlign.getSettingValue());
        } else {
            mc.player.rotationPitch = targetPitch;
        }
    }

    private static boolean hasArrows(Minecraft mc) {
        if (mc.player.capabilities.isCreativeMode) return true;
        for (int i = 0; i < 36; i++) {
            ItemStack s = mc.player.inventory.getStackInSlot(i);
            if (!s.func_190926_b() && s.getItem() == Items.ARROW) return true;
        }
        // slot 40 is the offhand
        ItemStack off = mc.player.inventory.getStackInSlot(40);
        if (off != null && !off.func_190926_b() && off.getItem() == Items.ARROW) return true;
        return false;
    }
}
