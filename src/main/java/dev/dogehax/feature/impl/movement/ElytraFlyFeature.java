package dev.dogehax.feature.impl.movement;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import dev.dogehax.settings.impl.ModeSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.init.Items;
import net.minecraft.inventory.ClickType;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.client.CPacketEntityAction;
import net.minecraft.network.play.client.CPacketPlayer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

public class ElytraFlyFeature extends Feature {

    public enum Mode { Vanilla, Pitch40, Packet, Bounce }

    public static ModeSetting<Mode> mode = new ModeSetting<>("Mode", Mode.Vanilla);
    public static BooleanSetting autoTakeOff = new BooleanSetting("AutoTakeOff", true);
    public static DoubleSetting fallMultiplier = new DoubleSetting("FallMultiplier", 0.01, 0, 2, 0.01);
    public static DoubleSetting horizontalSpeed = new DoubleSetting("HorizontalSpeed", 1.0, 0, 5, 0.05);
    public static DoubleSetting verticalSpeed = new DoubleSetting("VerticalSpeed", 1.0, 0, 3, 0.05);
    public static BooleanSetting acceleration = new BooleanSetting("Acceleration", false);
    public static DoubleSetting accelerationStep = new DoubleSetting("AccelerationStep", 1.0, 0.1, 2, 0.05);
    public static DoubleSetting accelerationStart = new DoubleSetting("AccelerationStart", 0.1, 0, 2, 0.05);
    public static BooleanSetting stopInWater = new BooleanSetting("StopInWater", true);
    public static BooleanSetting noUnloadedChunks = new BooleanSetting("NoUnloadedChunks", true);
    public static BooleanSetting noCrash = new BooleanSetting("NoCrash", false);
    public static DoubleSetting crashLookAhead = new DoubleSetting("CrashLookAhead", 5, 1, 15, 1);
    public static BooleanSetting instaDrop = new BooleanSetting("InstaDrop", false);
    public static DoubleSetting pitch40Lower = new DoubleSetting("Pitch40Lower", 180, -64, 360, 1);
    public static DoubleSetting pitch40Upper = new DoubleSetting("Pitch40Upper", 220, -64, 512, 1);
    public static DoubleSetting pitch40SpeedUp = new DoubleSetting("Pitch40RotateUp", 5.45, 1, 20, 0.05);
    public static DoubleSetting pitch40SpeedDown = new DoubleSetting("Pitch40RotateDown", 0.90, 0.5, 2, 0.05);
    public static BooleanSetting replace = new BooleanSetting("ElytraReplace", false);
    public static DoubleSetting replaceDurability = new DoubleSetting("ReplaceDurability", 10, 1, 400, 1);
    public static BooleanSetting autoPilot = new BooleanSetting("AutoPilot", false);
    public static DoubleSetting autopilotHeight = new DoubleSetting("AutopilotHeight", 120, -64, 300, 1);

    private boolean pitchingDown = true;
    private float pitch = 37.72F;
    private double accelX, accelZ;
    private int bounceJumpCooldown = 0;
    private int spareCooldown = 0;
    private boolean wasFlying = false;

    public ElytraFlyFeature() {
        super("ElytraFly", Category.Movement, "Elytra flight with Vanilla, Pitch40, Packet and Bounce modes");
        settings.add(mode);
        settings.add(autoTakeOff);
        settings.add(fallMultiplier);
        settings.add(horizontalSpeed);
        settings.add(verticalSpeed);
        settings.add(acceleration);
        settings.add(accelerationStep);
        settings.add(accelerationStart);
        settings.add(stopInWater);
        settings.add(noUnloadedChunks);
        settings.add(noCrash);
        settings.add(crashLookAhead);
        settings.add(instaDrop);
        settings.add(pitch40Lower);
        settings.add(pitch40Upper);
        settings.add(pitch40SpeedUp);
        settings.add(pitch40SpeedDown);
        settings.add(replace);
        settings.add(replaceDurability);
        settings.add(autoPilot);
        settings.add(autopilotHeight);
    }

    private static boolean wearingElytra(Minecraft mc) {
        try {
            return mc.player.getItemStackFromSlot(
                    net.minecraft.inventory.EntityEquipmentSlot.CHEST).getItem() == Items.ELYTRA;
        } catch (Throwable t) {
            return false;
        }
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) return;
        if (mc.player.isSpectator() || mc.player.isDead) return;

        if (spareCooldown > 0) spareCooldown--;
        if (replace.getSettingValue() && spareCooldown == 0) tryReplace(mc);

        if (!wearingElytra(mc)) return;

        boolean flying = mc.player.isElytraFlying();

        switch (mode.getSettingValue()) {
            case Vanilla -> tickVanilla(mc, flying);
            case Pitch40 -> tickPitch40(mc, flying);
            case Packet -> tickPacket(mc, flying);
            case Bounce -> tickBounce(mc, flying);
        }

        if (wasFlying && !flying && instaDrop.getSettingValue()) {
            mc.player.motionX = 0;
            mc.player.motionY = 0;
            mc.player.motionZ = 0;
            try {
                mc.player.connection.sendPacket(new CPacketPlayer(true));
            } catch (Throwable ignored) {
            }
        }
        wasFlying = flying;
    }

    private void tickVanilla(Minecraft mc, boolean flying) {
        if (autoTakeOff.getSettingValue() && !flying && mc.player.onGround
                && mc.player.movementInput.jump && !mc.player.isInWater()) {
            mc.player.jump();
            mc.player.dogehaxHoldJump(); // no double jump when the key is held
            return;
        }
        if (!flying) return;
        if (mc.currentScreen != null) return;

        // 1.12 has no STOP_FALL_FLYING packet; water clears the flying flag by itself
        if (mc.player.isInWater() && stopInWater.getSettingValue()) {
            mc.player.motionY += 0.1;
            return;
        }

        double forward = mc.player.movementInput.field_192832_b;
        double strafe = mc.player.movementInput.moveStrafe;
        double yawRad = Math.toRadians(mc.player.rotationYaw);

        double velX = -Math.sin(yawRad) * forward + Math.cos(yawRad) * strafe;
        double velZ = Math.cos(yawRad) * forward + Math.sin(yawRad) * strafe;

        if (acceleration.getSettingValue()) {
            double start = Math.max(0.1, accelerationStart.getSettingValue());
            accelX += velX * accelerationStep.getSettingValue() * 0.1;
            accelZ += velZ * accelerationStep.getSettingValue() * 0.1;
            double len = Math.sqrt(accelX * accelX + accelZ * accelZ);
            double cap = horizontalSpeed.getSettingValue();
            if (len > 0) {
                double target = Math.max(start, Math.min(cap, len));
                accelX = accelX / len * target;
                accelZ = accelZ / len * target;
            }
            velX = accelX;
            velZ = accelZ;
        } else {
            velX *= horizontalSpeed.getSettingValue();
            velZ *= horizontalSpeed.getSettingValue();
            accelX = 0;
            accelZ = 0;
        }

        double velY = mc.player.motionY;
        if (mc.player.movementInput.jump) {
            velY = verticalSpeed.getSettingValue() * 0.5;
        } else if (mc.player.movementInput.sneak) {
            velY = -verticalSpeed.getSettingValue() * 0.5;
        } else if (velY < 0) {
            velY *= Math.max(0.0, 1.0 - fallMultiplier.getSettingValue());
        }

        applyMove(mc, velX, velY, velZ);
    }

    private void tickPitch40(Minecraft mc, boolean flying) {
        if (!flying) {
            if (mc.player.onGround && autoTakeOff.getSettingValue()
                    && mc.player.movementInput.field_192832_b > 0) {
                mc.player.jump();
                mc.player.dogehaxHoldJump();
            }
            return;
        }

        if (pitchingDown && mc.player.posY <= pitch40Lower.getSettingValue()) {
            pitchingDown = false;
        } else if (!pitchingDown && mc.player.posY >= pitch40Upper.getSettingValue()) {
            pitchingDown = true;
        }

        if (!pitchingDown) {
            pitch -= randPitch(pitch40SpeedUp.getSettingValue().floatValue(), 1.0F);
            if (pitch < -54.77F) {
                pitch = -54.77F;
                pitchingDown = true;
            }
        } else if (pitch < 37.72F) {
            pitch += randPitch(pitch40SpeedDown.getSettingValue().floatValue(), 0.50F);
        }

        mc.player.rotationPitch = pitch;
    }

    private static float randPitch(float pitch, float bound) {
        return (float) (pitch + (bound * (Math.random() - 0.5)));
    }

    private void tickPacket(Minecraft mc, boolean flying) {
        if (mc.player.onGround || mc.player.fallDistance <= 0.2) {
            if (mc.player.onGround && autoTakeOff.getSettingValue()
                    && mc.player.movementInput.jump) {
                mc.player.jump();
                mc.player.dogehaxHoldJump();
            }
            return;
        }
        if (mc.currentScreen != null) return;

        double forward = mc.player.movementInput.field_192832_b;
        double strafe = mc.player.movementInput.moveStrafe;
        double yawRad = Math.toRadians(mc.player.rotationYaw);

        double velX = -Math.sin(yawRad) * forward + Math.cos(yawRad) * strafe;
        double velZ = Math.cos(yawRad) * forward + Math.sin(yawRad) * strafe;
        velX *= horizontalSpeed.getSettingValue() * 0.5;
        velZ *= horizontalSpeed.getSettingValue() * 0.5;

        double velY = mc.player.movementInput.jump
                ? verticalSpeed.getSettingValue() * 0.5
                : -verticalSpeed.getSettingValue() * 0.25;

        mc.player.connection.sendPacket(new CPacketEntityAction(mc.player,
                CPacketEntityAction.Action.START_FALL_FLYING));
        mc.player.motionX = velX;
        mc.player.motionY = velY;
        mc.player.motionZ = velZ;
    }

    private void tickBounce(Minecraft mc, boolean flying) {
        if (mc.player.onGround) {
            if (bounceJumpCooldown > 0) bounceJumpCooldown--;
            if (bounceJumpCooldown == 0 && mc.player.movementInput.field_192832_b > 0) {
                mc.player.jump();
                mc.player.dogehaxHoldJump();
                bounceJumpCooldown = 3;
            }
            return;
        }
        if (!flying && mc.player.fallDistance > 0.6F) {
            mc.player.connection.sendPacket(new CPacketEntityAction(mc.player,
                    CPacketEntityAction.Action.START_FALL_FLYING));
            mc.player.motionY = Math.max(mc.player.motionY, 0.42D);
            return;
        }
        if (!flying) return;

        double forward = 1.0;
        double yawRad = Math.toRadians(mc.player.rotationYaw);
        double velX = -Math.sin(yawRad) * forward * horizontalSpeed.getSettingValue() * 0.5;
        double velZ = Math.cos(yawRad) * forward * horizontalSpeed.getSettingValue() * 0.5;
        double velY = mc.player.movementInput.jump ? verticalSpeed.getSettingValue() * 0.4
                : -0.02; // nearly level descent
        applyMove(mc, velX, velY, velZ);
    }

    private void applyMove(Minecraft mc, double velX, double velY, double velZ) {
        if (autoPilot.getSettingValue() && !mc.player.movementInput.sneak) {
            double yawRad = Math.toRadians(mc.player.rotationYaw);
            velX = -Math.sin(yawRad) * horizontalSpeed.getSettingValue() * 0.5;
            velZ = Math.cos(yawRad) * horizontalSpeed.getSettingValue() * 0.5;
            if (mc.player.posY < autopilotHeight.getSettingValue()) {
                velY = Math.max(velY, 0.3);
            } else if (mc.player.posY > autopilotHeight.getSettingValue() + 4) {
                velY = Math.min(velY, -0.1);
            }
        }
        if (noUnloadedChunks.getSettingValue()) {
            BlockPos ahead = new BlockPos(mc.player.posX + velX * 4, mc.player.posY, mc.player.posZ + velZ * 4);
            if (!mc.world.isBlockLoaded(ahead)) {
                velX = 0;
                velZ = 0;
            }
        }
        if (noCrash.getSettingValue() && (velX != 0 || velZ != 0)) {
            double len = Math.sqrt(velX * velX + velZ * velZ);
            if (len > 1e-6) {
                Vec3d eye = new Vec3d(mc.player.posX, mc.player.posY + 1.5, mc.player.posZ);
                Vec3d end = new Vec3d(
                        mc.player.posX + velX / len * crashLookAhead.getSettingValue(),
                        mc.player.posY,
                        mc.player.posZ + velZ / len * crashLookAhead.getSettingValue());
                net.minecraft.util.math.RayTraceResult hit =
                        mc.world.rayTraceBlocks(eye, end, false, true, false);
                if (hit != null && hit.typeOfHit == net.minecraft.util.math.RayTraceResult.Type.BLOCK) {
                    velX = 0;
                    velZ = 0;
                }
            }
        }
        mc.player.motionX = velX;
        mc.player.motionY = velY;
        mc.player.motionZ = velZ;
    }

    private void tryReplace(Minecraft mc) {
        try {
            // windowClick goes to the open container, so never click behind a gui
            if (mc.currentScreen != null) return;
            ItemStack chest = mc.player.getItemStackFromSlot(net.minecraft.inventory.EntityEquipmentSlot.CHEST);
            if (chest.func_190926_b() || chest.getItem() != Items.ELYTRA) return;
            if (chest.getMaxDamage() - chest.getItemDamage() > replaceDurability.getSettingValue()) return;

            // container slot 6 = chestplate; 9..44 = main inventory
            int freshSlot = -1;
            for (int i = 9; i < 45; i++) {
                ItemStack s = mc.player.inventoryContainer.getSlot(i).getStack();
                if (!s.func_190926_b() && s.getItem() == Items.ELYTRA
                        && s.getMaxDamage() - s.getItemDamage() > replaceDurability.getSettingValue()) {
                    freshSlot = i;
                    break;
                }
            }
            if (freshSlot == -1) {
                spareCooldown = 40; // no spare around: look again in two seconds
                return;
            }

            mc.playerController.windowClick(0, freshSlot, 0, ClickType.PICKUP, mc.player);
            mc.playerController.windowClick(0, 6, 0, ClickType.PICKUP, mc.player);
            mc.playerController.windowClick(0, freshSlot, 0, ClickType.PICKUP, mc.player);
        } catch (Throwable t) {
            System.err.println("[DogeHax] ElytraFly replace error: " + t);
        }
    }

    private static void chat(String msg) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.ingameGUI == null) return;
        try {
            mc.ingameGUI.getChatGUI().printChatMessage(
                    new net.minecraft.util.text.TextComponentString("[DogeHax] " + msg));
        } catch (Throwable ignored) {
        }
    }

    // bounds are checked once on enable: Pitch40 dips below the upper bound mid-flight
    @Override
    public void onEnable() {
        super.onEnable();
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.player == null) return;
        if (mode.getSettingValue() != Mode.Pitch40) return;
        if (mc.player.posY < pitch40Upper.getSettingValue()) {
            chat("Pitch40: player must be above the upper bounds!");
            toggle();
        } else if (mc.player.posY - 40 < pitch40Lower.getSettingValue()) {
            chat("Pitch40: player must be at least 40 blocks above the lower bounds!");
            toggle();
        }
    }

    @Override
    public void onDisable() {
        super.onDisable();
        pitchingDown = true;
        pitch = 37.72F;
        accelX = 0;
        accelZ = 0;
        bounceJumpCooldown = 0;
        wasFlying = false;
    }
}
