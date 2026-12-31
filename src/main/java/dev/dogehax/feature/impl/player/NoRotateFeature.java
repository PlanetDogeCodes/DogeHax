package dev.dogehax.feature.impl.player;

import dev.dogehax.Category;
import dev.dogehax.event.Event;
import dev.dogehax.event.impl.EventReceivePacket;
import dev.dogehax.feature.Feature;
import net.minecraft.network.play.server.SPacketPlayerPosLook;

public class NoRotateFeature extends Feature {

    public static boolean on = false;

    public static float savedYaw = 0.0F;
    public static float savedPitch = 0.0F;

    public NoRotateFeature() {
        super("NoRotate", Category.Player, "Server cannot rotate your head anymore");
    }

    @Override
    public void onEnable() {
        super.onEnable();
        on = true;
    }

    @Override
    public void onDisable() {
        super.onDisable();
        on = false;
    }

    @Override
    public void onEvent(Event e) {
        if (!(e instanceof EventReceivePacket)) return;
        Object packet = ((EventReceivePacket) e).getPacket();

        if (packet instanceof SPacketPlayerPosLook) {
            // saved before vanilla applies the rotation; the NetHandlerPlayClient hook restores it
            savedYaw = savedLookYaw();
            savedPitch = savedLookPitch();
        }
    }

    private static float savedLookYaw() {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
        return mc.player == null ? 0.0F : mc.player.rotationYaw;
    }

    private static float savedLookPitch() {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
        return mc.player == null ? 0.0F : mc.player.rotationPitch;
    }
}
