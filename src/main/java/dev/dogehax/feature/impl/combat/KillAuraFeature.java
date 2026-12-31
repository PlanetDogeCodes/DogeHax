package dev.dogehax.feature.impl.combat;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.feature.impl.player.AutoEatFeature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.settings.impl.ModeSetting;
import dev.dogehax.settings.impl.PresetSetting;
import dev.dogehax.util.EntityHelper;
import dev.dogehax.util.RotationUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.passive.EntityTameable;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemAxe;
import net.minecraft.item.ItemSword;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.Vec3d;

import java.util.Map;
import java.util.Comparator;
import java.util.List;

public class KillAuraFeature extends Feature {

    public enum Priority { LowestDistance, HighestDistance, LowestHealth, HighestHealth, ClosestAngle }

    public enum Rotations { None, Snap, Smooth }

    public enum Preset { Safe, Balanced, Rage, Custom }

    public static PresetSetting<Preset> preset = new PresetSetting<>("Preset", Preset.Balanced, p -> applyPreset(p));
    public static ModeSetting<Rotations> rotations = new ModeSetting<>("Rotations", Rotations.Smooth);
    public static DoubleSetting smoothSpeed = new DoubleSetting("SmoothSpeed", 30, 5, 90, 5);
    public static BooleanSetting gcdAlign = new BooleanSetting("GcdAlign", true);
    public static DoubleSetting aimJitter = new DoubleSetting("AimJitter", 0.3, 0, 2, 0.1);
    public static DoubleSetting fov = new DoubleSetting("FOV", 180, 15, 180, 15);
    public static DoubleSetting minDelay = new DoubleSetting("MinDelay", 0, 0, 20, 1);
    public static DoubleSetting maxDelay = new DoubleSetting("MaxDelay", 2, 0, 20, 1);
    public static DoubleSetting range = new DoubleSetting("Range", 4.0, 2.0, 6.0, 0.1);
    public static DoubleSetting rangeJitter = new DoubleSetting("RangeJitter", 0.05, 0, 0.25, 0.01);
    public static DoubleSetting wallRange = new DoubleSetting("WallRange", 3.0, 0.0, 6.0, 0.25);
    public static ModeSetting<Priority> priority = new ModeSetting<>("Priority", Priority.LowestDistance);
    public static DoubleSetting maxTargets = new DoubleSetting("MaxTargets", 1, 1, 5, 1);
    public static DoubleSetting switchDelay = new DoubleSetting("SwitchDelay", 0, 0, 10, 1);
    public static BooleanSetting smartDelay = new BooleanSetting("SmartDelay", false);
    public static BooleanSetting throughWalls = new BooleanSetting("ThroughWalls", true);
    public static BooleanSetting hitSelect = new BooleanSetting("HitSelect", true);
    public static BooleanSetting predictAim = new BooleanSetting("PredictAim", true);
    public static DoubleSetting predictTicks = new DoubleSetting("PredictTicks", 2, 1, 5, 1);
    public static BooleanSetting ignoreNakeds = new BooleanSetting("IgnoreNakeds", false);
    public static BooleanSetting ignoreNamed = new BooleanSetting("IgnoreNamed", false);
    public static BooleanSetting ignoreTamed = new BooleanSetting("IgnoreTamed", false);
    public static BooleanSetting pauseOnUse = new BooleanSetting("PauseOnUse", false);
    public static BooleanSetting onlyWeapon = new BooleanSetting("OnlyWeapon", false);
    public static BooleanSetting onlyOnClick = new BooleanSetting("OnlyOnClick", false);
    public static BooleanSetting cooldown = new BooleanSetting("WaitCooldown", true);
    public static BooleanSetting players = new BooleanSetting("Players", true);
    public static BooleanSetting monsters = new BooleanSetting("Monsters", true);
    public static BooleanSetting animals = new BooleanSetting("Animals", false);

    public static dev.dogehax.settings.impl.EntityFilterSetting filter =
            new dev.dogehax.settings.impl.EntityFilterSetting("Filter");

    private int cooldownTicks = 0;
    private int switchTicks = 0;
    private int lastHotbarSlot = -1;
    private int steerTargetId = -1;
    private int steerTicks = 0;
    // per-swing aim jitter, re-rolled only when the steered target changes so the camera does not vibrate
    private double jitterX, jitterY, jitterZ;
    // true while KillAura steered the camera this tick; placement modules check it before aiming
    private static volatile boolean steering;

    public static boolean steeringNow() {
        return steering;
    }

    public KillAuraFeature() {
        super("KillAura", Category.Combat, "Attacks the best valid target automatically");
        settings.add(preset);
        settings.add(rotations);
        settings.add(smoothSpeed);
        settings.add(gcdAlign);
        settings.add(aimJitter);
        settings.add(fov);
        settings.add(minDelay);
        settings.add(maxDelay);
        settings.add(range);
        settings.add(rangeJitter);
        settings.add(wallRange);
        settings.add(throughWalls);
        settings.add(priority);
        settings.add(hitSelect);
        settings.add(predictAim);
        settings.add(predictTicks);
        settings.add(maxTargets);
        settings.add(switchDelay);
        settings.add(smartDelay);
        settings.add(ignoreNakeds);
        settings.add(ignoreNamed);
        settings.add(ignoreTamed);
        settings.add(pauseOnUse);
        settings.add(onlyWeapon);
        settings.add(onlyOnClick);
        settings.add(cooldown);
        settings.add(players);
        settings.add(monsters);
        settings.add(animals);
        settings.add(filter);
    }

    private static void applyPreset(Preset p) {
        switch (p) {
            case Safe:
                range.setSettingValue(3.05);
                rangeJitter.setSettingValue(0.03);
                wallRange.setSettingValue(3.0);
                throughWalls.setSettingValue(false);
                rotations.setSettingValue(Rotations.Smooth);
                smoothSpeed.setSettingValue(25.0);
                gcdAlign.setSettingValue(true);
                aimJitter.setSettingValue(0.5);
                minDelay.setSettingValue(1.0);
                maxDelay.setSettingValue(3.0);
                fov.setSettingValue(90.0);
                smartDelay.setSettingValue(true);
                cooldown.setSettingValue(true);
                maxTargets.setSettingValue(1.0);
                hitSelect.setSettingValue(true);
                predictAim.setSettingValue(true);
                break;
            case Balanced:
                range.setSettingValue(4.0);
                rangeJitter.setSettingValue(0.05);
                wallRange.setSettingValue(3.0);
                throughWalls.setSettingValue(true);
                rotations.setSettingValue(Rotations.Smooth);
                smoothSpeed.setSettingValue(30.0);
                gcdAlign.setSettingValue(true);
                aimJitter.setSettingValue(0.3);
                minDelay.setSettingValue(0.0);
                maxDelay.setSettingValue(2.0);
                fov.setSettingValue(180.0);
                smartDelay.setSettingValue(false);
                cooldown.setSettingValue(true);
                maxTargets.setSettingValue(1.0);
                break;
            case Rage:
                range.setSettingValue(5.0);
                rangeJitter.setSettingValue(0.0);
                wallRange.setSettingValue(6.0);
                throughWalls.setSettingValue(true);
                rotations.setSettingValue(Rotations.Snap);
                gcdAlign.setSettingValue(true);
                aimJitter.setSettingValue(0.0);
                minDelay.setSettingValue(0.0);
                maxDelay.setSettingValue(0.0);
                fov.setSettingValue(180.0);
                smartDelay.setSettingValue(false);
                cooldown.setSettingValue(false);
                maxTargets.setSettingValue(3.0);
                break;
            case Custom:
            default:
                break;
        }
    }

    private static Vec3d aimPoint(EntityLivingBase target) {
        if (predictAim.getSettingValue()) {
            Vec3d p = EntityHelper.predict(target, Math.max(1, predictTicks.getSettingValue().intValue()));
            return new Vec3d(p.xCoord, p.yCoord + target.height * 0.5, p.zCoord);
        }
        return new Vec3d(target.posX, target.posY + target.height * 0.5, target.posZ);
    }

    private double swingRange() {
        double r = range.getSettingValue();
        double j = rangeJitter.getSettingValue();
        if (j > 0.0) {
            r = RotationUtil.jitter(r, j);
        }
        if (r < 1.0) r = 1.0;
        if (r > 6.0) r = 6.0; // the server's hard melee ceiling
        return r;
    }

    private boolean steer(Minecraft mc, EntityLivingBase target, Vec3d aim) {
        float targetYaw = EntityHelper.yawTo(mc.player, aim);
        float targetPitch = EntityHelper.pitchTo(mc.player, aim);

        if (rotations.getSettingValue() == Rotations.Snap) {
            mc.player.rotationYaw = targetYaw;
            mc.player.rotationPitch = targetPitch;
            return true;
        }

        // swing once the aim is inside the tolerance, or after a patience cap
        float step = Math.max(5.0F, smoothSpeed.getSettingValue().floatValue());
        mc.player.rotationYaw = RotationUtil.turn(mc.player.rotationYaw, targetYaw, step,
                gcdAlign.getSettingValue());
        mc.player.rotationPitch = RotationUtil.turn(mc.player.rotationPitch, targetPitch, step,
                gcdAlign.getSettingValue());
        float tolerance = Math.max(12.0F, step * 0.75F);
        return RotationUtil.aimed(mc.player.rotationYaw, mc.player.rotationPitch,
                targetYaw, targetPitch, tolerance)
                || steerTicks >= 10;
    }

    @Override
    public void onUpdate() {
        steering = false; // set again below when a target is steered
        if (AutoEatFeature.pauseAuras.getSettingValue() && AutoEatFeature.isEating()) return;

        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null || mc.playerController == null) return;
        if (mc.player.isSpectator() || mc.player.isDead) return;
        // no screen pause: the aura keeps fighting behind an open gui

        if (lastHotbarSlot == -1) lastHotbarSlot = mc.player.inventory.currentItem;
        if (mc.player.inventory.currentItem != lastHotbarSlot) {
            lastHotbarSlot = mc.player.inventory.currentItem;
            if (switchDelay.getSettingValue() > 0) switchTicks = switchDelay.getSettingValue().intValue();
        }
        if (switchTicks > 0) {
            switchTicks--;
            return;
        }
        if (cooldownTicks > 0) {
            cooldownTicks--;
            return;
        }

        if (pauseOnUse.getSettingValue() && mc.player.isHandActive()) return;

        if (onlyWeapon.getSettingValue()) {
            net.minecraft.item.ItemStack held = mc.player.getHeldItemMainhand();
            if (held.func_190926_b() || !(held.getItem() instanceof ItemSword
                    || held.getItem() instanceof ItemAxe)) return;
        }

        if (onlyOnClick.getSettingValue() && !mc.gameSettings.keyBindAttack.isKeyDown()) return;

        double swingRange = swingRange();

        // priority order first, then hit-select on top; both sorts are stable
        List<EntityLivingBase> candidates = EntityHelper.getTargets(swingRange,
                players.getSettingValue(), monsters.getSettingValue(), animals.getSettingValue(), filter);
        if (candidates.isEmpty()) {
            steerTargetId = -1;
            steerTicks = 0;
            return;
        }
        ordered(candidates, mc);
        if (hitSelect.getSettingValue()) {
            hitSelected(candidates, mc);
        }

        double maxDistSq = swingRange * swingRange;
        double fovLimit = fov.getSettingValue();
        int limit = Math.max(1, maxTargets.getSettingValue().intValue());
        int swings = 0;
        EntityLivingBase steerTarget = null;

        for (EntityLivingBase target : candidates) {
            if (swings >= limit) break;

            if (ignoreNakeds.getSettingValue() && target instanceof EntityPlayer
                    && isNaked((EntityPlayer) target)) continue;

            if (ignoreNamed.getSettingValue() && target.hasCustomName()) continue;

            if (ignoreTamed.getSettingValue() && target instanceof EntityTameable
                    && ((EntityTameable) target).isTamed()) continue;

            if (smartDelay.getSettingValue() && target.hurtTime > 0) continue;

            double distSq = mc.player.getDistanceSq(target.posX, target.posY, target.posZ);
            boolean seen = mc.player.canEntityBeSeen(target);
            if (throughWalls.getSettingValue()) {
                if (distSq > maxDistSq) continue;
                if (!seen && distSq > wallRange.getSettingValue() * wallRange.getSettingValue()) continue;
            } else {
                if (!seen && distSq > wallRange.getSettingValue() * wallRange.getSettingValue()) continue;
                if (distSq > maxDistSq) continue;
                // the server's own reach rule (visible 6 blocks, blind 3), with a margin for lag
                if (!EntityHelper.inAttackRange(mc, target, swingRange, seen)) continue;
            }

            if (fovLimit < 180.0 && EntityHelper.angleTo(target) > fovLimit) continue;

            // the attack cooldown is player-global, so wait for it before any further target
            if (cooldown.getSettingValue() && mc.player.getCooledAttackStrength(0.5F) < 0.95F) break;

            if (target.getEntityId() != steerTargetId) {
                steerTargetId = target.getEntityId();
                steerTicks = 0;
                float jr = aimJitter.getSettingValue().floatValue();
                if (jr > 0.0F) {
                    // 0.3 is the player half-width: the aim point moves without leaving the hitbox
                    jitterX = clampJitter(RotationUtil.wobble(jr) * 0.3F);
                    jitterY = clampJitter(RotationUtil.wobble(jr) * 0.3F);
                    jitterZ = clampJitter(RotationUtil.wobble(jr) * 0.3F);
                } else {
                    jitterX = jitterY = jitterZ = 0.0;
                }
            } else {
                steerTicks++;
            }
            steerTarget = target;

            Vec3d aim = aimPoint(target).addVector(jitterX, jitterY, jitterZ);

            if (rotations.getSettingValue() != Rotations.None) {
                if (!steer(mc, target, aim)) {
                    break; // still turning onto the target
                }
            } else {
                steerTargetId = -1;
            }

            if (MaceKillFeature.preAttackPacket(target)) {
                CriticalsFeature.preAttackPacket();
                mc.playerController.attackEntity(mc.player, target);
                mc.player.swingArm(EnumHand.MAIN_HAND);
                RotationUtil.noteSwing(); // TriggerBot and the others yield the rest of this tick
                swings++;
            }
        }

        if (steerTarget == null) {
            steerTargetId = -1;
            steerTicks = 0;
        } else if (rotations.getSettingValue() != Rotations.None) {
            steering = true;
        }

        if (swings > 0) {
            cooldownTicks = RotationUtil.humanDelay(
                    Math.min(minDelay.getSettingValue().intValue(), maxDelay.getSettingValue().intValue()),
                    Math.max(minDelay.getSettingValue().intValue(), maxDelay.getSettingValue().intValue()));
        }
    }

    private void hitSelected(List<EntityLivingBase> list, Minecraft mc) {
        double hit = estimateHitDamage(mc);
        cacheAngles(list);
        list.sort(Comparator
                .comparingDouble((EntityLivingBase e) -> wouldDie(e, hit) ? 0.0 : 1.0)
                .thenComparingDouble(EntityLivingBase::getHealth)
                .thenComparingDouble(e -> angleCache.get(e)));
    }

    // the sort calls the angle key O(n log n) times; positions and rotation do not move during a sort
    private final java.util.Map<EntityLivingBase, Double> angleCache = new java.util.HashMap<>();

    private void cacheAngles(List<EntityLivingBase> list) {
        angleCache.clear();
        for (int i = 0; i < list.size(); i++) {
            EntityLivingBase e = list.get(i);
            angleCache.put(e, (double) EntityHelper.angleTo(e));
        }
    }

    private net.minecraft.item.ItemStack cachedHeld;
    private int cachedHeldDamage = Integer.MIN_VALUE;
    private double cachedHitDamage = 1.0;

    private double estimateHitDamage(Minecraft mc) {
        net.minecraft.item.ItemStack held = mc.player.getHeldItemMainhand();
        if (held.func_190926_b()) return 1.0;
        if (held == cachedHeld && held.getItemDamage() == cachedHeldDamage) return cachedHitDamage;
        cachedHeld = held;
        cachedHeldDamage = held.getItemDamage();
        cachedHitDamage = 1.0;
        try {
            com.google.common.collect.Multimap<String, net.minecraft.entity.ai.attributes.AttributeModifier> mods
                            = held.getItem().getItemAttributeModifiers(net.minecraft.inventory.EntityEquipmentSlot.MAINHAND);
            for (Map.Entry<String, net.minecraft.entity.ai.attributes.AttributeModifier> e : mods.entries()) {
                if (e.getKey().equals(net.minecraft.entity.SharedMonsterAttributes.ATTACK_DAMAGE
                                .getAttributeUnlocalizedName())) {
                    cachedHitDamage = 1.0 + e.getValue().getAmount();
                    break;
                }
            }
        } catch (Throwable ignored) {
        }
        return cachedHitDamage;
    }

    private static boolean wouldDie(EntityLivingBase e, double hit) {
        return e.getHealth() + e.getAbsorptionAmount() <= hit;
    }

    private void ordered(List<EntityLivingBase> out, Minecraft mc) {
        switch (priority.getSettingValue()) {
            case HighestDistance:
                out.sort(Comparator.comparingDouble((EntityLivingBase e) ->
                        mc.player.getDistanceSq(e.posX, e.posY, e.posZ)).reversed());
                break;
            case LowestHealth:
                out.sort(Comparator.comparingDouble(EntityLivingBase::getHealth));
                break;
            case HighestHealth:
                out.sort(Comparator.comparingDouble(EntityLivingBase::getHealth).reversed());
                break;
            case ClosestAngle:
                cacheAngles(out);
                out.sort(Comparator.comparingDouble(e -> angleCache.get(e)));
                break;
            case LowestDistance:
            default:
                break;
        }
    }

    private static boolean isNaked(EntityPlayer p) {
        if (!p.getHeldItemMainhand().func_190926_b()) return false;
        if (!p.getHeldItemOffhand().func_190926_b()) return false;
        for (int i = 0; i < 4; i++) {
            if (!p.inventory.armorInventory.get(i).func_190926_b()) return false;
        }
        return true;
    }

    @Override
    public void onDisable() {
        super.onDisable();
        cooldownTicks = 0;
        switchTicks = 0;
        lastHotbarSlot = -1;
        angleCache.clear();
        steerTargetId = -1;
        steerTicks = 0;
        steering = false;
        jitterX = jitterY = jitterZ = 0.0;
    }

    private static float clampJitter(float v) {
        if (v > 0.25F) return 0.25F;
        if (v < -0.25F) return -0.25F;
        return v;
    }
}
