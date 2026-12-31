package dev.dogehax.feature.impl.movement;

import dev.dogehax.Category;
import dev.dogehax.event.Event;
import dev.dogehax.event.impl.EventSendPacket;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.DoubleSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.play.client.CPacketInput;
import net.minecraft.network.play.client.CPacketPlayer;
import net.minecraft.network.play.client.CPacketVehicleMove;

public class BlinkFeature extends Feature {

    public static DoubleSetting pulseDelay = new DoubleSetting("PulseDelay", 0, 0, 60, 1);

    public static volatile boolean active = false;

    private static boolean flushing = false;

    public static boolean isFlushing() {
        return flushing;
    }

    // vanilla kicks for "flying is not enabled" after ~80 floating ticks
    private static final int HARD_HOLD_CAP_TICKS = 60;

    private int ticks = 0;
    private int ticksSinceFlush = 0;

    public BlinkFeature() {
        super("Blink", Category.Movement, "Freezes your movement packets while on, sends them when you turn it off");
        settings.add(pulseDelay);
    }

    private boolean maceWasActive;

    @Override
    public void onUpdate() {
        boolean maceNow = dev.dogehax.feature.impl.combat.MaceKillFeature.machineActive();
        if (maceWasActive && !maceNow) {
            flush(); // the charge ended: catch up before the next real move
        }
        maceWasActive = maceNow;
        int pulse = pulseDelay.getSettingValue().intValue();
        if (pulse > 0 && ++ticks >= pulse) {
            ticks = 0;
            flush();
            return;
        }
        if (++ticksSinceFlush >= HARD_HOLD_CAP_TICKS) {
            ticks = 0;
            flush();
        }
    }

    @Override
    public void onEvent(Event e) {
        if (!(e instanceof EventSendPacket)) return;
        Object packet = ((EventSendPacket) e).getPacket();

        // while riding, the server tracks the player through CPacketInput/CPacketVehicleMove
        if (!flushing
                && !dev.dogehax.feature.impl.combat.MaceKillFeature.isSendingOwnPackets()
                && (packet instanceof CPacketPlayer || packet instanceof CPacketInput
                        || packet instanceof CPacketVehicleMove)) {
            e.setCancelled(true);
        }
    }

    @Override
    public void onEnable() {
        super.onEnable();
        active = true;
    }

    @Override
    public void onDisable() {
        super.onDisable();
        active = false;
        ticks = 0;
        ticksSinceFlush = 0;
        flush();
    
        maceWasActive = false; // no stale flush on re-enable
    }

    private void flush() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.getConnection() == null) return;

        // the held packets carried NoFall's onGround claim, so the catch-up packet must too
        boolean ground = mc.player.onGround;
        if (!ground) {
            try {
                dev.dogehax.feature.Feature noFall =
                        dev.dogehax.DogeHax.featureManager.getFeature(dev.dogehax.feature.impl.player.NoFallFeature.class);
                if (noFall != null && noFall.isEnabled()) {
                    dev.dogehax.feature.impl.player.NoFallFeature.Mode nf =
                            dev.dogehax.feature.impl.player.NoFallFeature.mode.getSettingValue();
                    if (nf == dev.dogehax.feature.impl.player.NoFallFeature.Mode.Packet) {
                        ground = true;
                    } else if (nf == dev.dogehax.feature.impl.player.NoFallFeature.Mode.NoGround) {
                        ground = false; // NoGround claims false on every packet, this one included
                    }
                }
            } catch (Throwable ignored) {
            }
        }

        flushing = true;
        try {
            mc.getConnection().sendPacket(new CPacketPlayer.PositionRotation(
                    mc.player.posX, mc.player.getEntityBoundingBox().minY, mc.player.posZ,
                    mc.player.rotationYaw, mc.player.rotationPitch, ground));
        } finally {
            flushing = false;
            ticksSinceFlush = 0;
        }
    }
}
