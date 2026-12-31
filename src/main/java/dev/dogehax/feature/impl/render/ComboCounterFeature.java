package dev.dogehax.feature.impl.render;

import dev.dogehax.Category;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.network.play.client.CPacketUseEntity;
import net.minecraft.network.play.server.SPacketAnimation;
import net.minecraft.network.play.server.SPacketEntityStatus;

public class ComboCounterFeature extends Feature {

    public static DoubleSetting posX = new DoubleSetting("X", 4, 0, 2000, 1);
    public static DoubleSetting posY = new DoubleSetting("Y", 56, 0, 2000, 1);
    public static DoubleSetting resetAfter = new DoubleSetting("ResetTicks", 80, 20, 400, 10);
    public static BooleanSetting playersOnly = new BooleanSetting("PlayersOnly", false);

    private static int combo;
    private static int lastHitTick = Integer.MIN_VALUE;
    private static Object seenWorld;

    public ComboCounterFeature() {
        super("ComboCounter", Category.Render, "Counts the hits you land in a row without getting hit back");
        settings.add(posX);
        settings.add(posY);
        settings.add(resetAfter);
        settings.add(playersOnly);
    }

    @Override
    public void onDisable() {
        super.onDisable();
        combo = 0;
    }

    @Override
    public void onEvent(dev.dogehax.event.Event e) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) return;
        try {
            if (e instanceof dev.dogehax.event.impl.EventSendPacket) {
                if (e.isCancelled()) return; // a module ate this packet: it never landed
                Object packet = ((dev.dogehax.event.impl.EventSendPacket) e).getPacket();
                if (packet instanceof CPacketUseEntity) {
                    CPacketUseEntity use = (CPacketUseEntity) packet;
                    if (use.getAction() == CPacketUseEntity.Action.ATTACK && mc.world != null) {
                        net.minecraft.entity.Entity hit = use.getEntityFromWorld(mc.world);
                        boolean isPlayer = hit instanceof net.minecraft.entity.player.EntityPlayer;
                        if (hit instanceof EntityLivingBase
                                && (!playersOnly.getSettingValue() || isPlayer)) {
                            combo++;
                            lastHitTick = mc.player.ticksExisted;
                        }
                    }
                }
                return;
            }
            // being hurt arrives as entity status 2 or animation type 1 on your own entity
            if (e instanceof dev.dogehax.event.impl.EventReceivePacket) {
                Object packet = ((dev.dogehax.event.impl.EventReceivePacket) e).getPacket();
                if (packet instanceof SPacketEntityStatus) {
                    SPacketEntityStatus status = (SPacketEntityStatus) packet;
                    if (status.getOpCode() == 2 && mc.world != null
                            && status.getEntity(mc.world) == mc.player) {
                        combo = 0;
                    }
                } else if (packet instanceof SPacketAnimation) {
                    SPacketAnimation anim = (SPacketAnimation) packet;
                    if (anim.getAnimationType() == 1 && anim.getEntityID() == mc.player.getEntityId()) {
                        combo = 0;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) return;
        // a new world resets the tick clock, so an old combo must not survive
        if (seenWorld != mc.world) {
            seenWorld = mc.world;
            combo = 0;
            return;
        }
        if (combo > 0 && mc.player.ticksExisted - lastHitTick > resetAfter.getSettingValue().intValue()) {
            combo = 0;
        }
    }

    @Override
    public void onRender2D() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.fontRendererObj == null) return;
        if (mc.currentScreen != null) return;
        if (combo <= 0) return;

        int x = posX.getSettingValue().intValue();
        int y = posY.getSettingValue().intValue();
        String text = combo + " combo";

        int accent = 0xFF000000 | (0x00FFFFFF
                & dev.dogehax.feature.impl.core.ClickGuiFeature.enabledColor.getSettingValue());
        int w = mc.fontRendererObj.getStringWidth(text) + 10;
        net.minecraft.client.gui.Gui.drawRect(x, y, x + w, y + 14, 0x90101418);
        net.minecraft.client.gui.Gui.drawRect(x, y, x + 2, y + 14, accent);
        mc.fontRendererObj.drawStringWithShadow(text, x + 5, y + 3, 0xFFE8E8E8);
    }

    @Override
    public void onWorldUnload() {
        seenWorld = null;
    }
}
